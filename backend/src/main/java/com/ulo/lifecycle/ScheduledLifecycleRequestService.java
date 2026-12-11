package com.ulo.lifecycle;

import com.ulo.approvals.ApprovalRequest;
import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.approvals.ApprovalResponse;
import com.ulo.approvals.ApprovalService;
import com.ulo.approvals.ApprovalStatus;
import com.ulo.audit.AuditService;
import com.ulo.auth.UserPrincipal;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.policies.Policy;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicyRepository;
import com.ulo.users.AccountSecurityStatus;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Generates 4-5 realistic employee application access requests (GitHub, Discord, Slack)
 * per configured hourly window at randomly distributed times within that window,
 * backed by MySQL uniqueness and pessimistic locking.
 * Does NOT generate JOINER, MOVER, or LEAVER lifecycle workflows.
 */
@Service
public class ScheduledLifecycleRequestService {

    private static final Logger log = LoggerFactory.getLogger(ScheduledLifecycleRequestService.class);
    private static final DateTimeFormatter HOUR_WINDOW_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH");

    private static final List<ResourceOption> RESOURCE_CATALOG = List.of(
            new ResourceOption(PolicyApp.GITHUB, "eng-core", "Project repository contributor access"),
            new ResourceOption(PolicyApp.DISCORD, "engineering", "Engineering workspace collaboration role"),
            new ResourceOption(PolicyApp.SLACK, "eng-updates", "Engineering channel access request")
    );

    private final RequestGeneratorProperties props;
    private final ScheduledRequestWindowRepository windowRepository;
    private final EmployeeRepository employeeRepository;
    private final UserRepository userRepository;
    private final PolicyRepository policyRepository;
    private final ApprovalRequestRepository approvalRequestRepository;
    private final AccessGrantRepository accessGrantRepository;
    private final ApprovalService approvalService;
    private final AuditService auditService;
    private final TransactionTemplate txTemplate;
    private final SecureRandom random = new SecureRandom();

    public ScheduledLifecycleRequestService(
            RequestGeneratorProperties props,
            ScheduledRequestWindowRepository windowRepository,
            EmployeeRepository employeeRepository,
            UserRepository userRepository,
            PolicyRepository policyRepository,
            ApprovalRequestRepository approvalRequestRepository,
            AccessGrantRepository accessGrantRepository,
            ApprovalService approvalService,
            AuditService auditService,
            PlatformTransactionManager transactionManager
    ) {
        this.props = props;
        this.windowRepository = windowRepository;
        this.employeeRepository = employeeRepository;
        this.userRepository = userRepository;
        this.policyRepository = policyRepository;
        this.approvalRequestRepository = approvalRequestRepository;
        this.accessGrantRepository = accessGrantRepository;
        this.approvalService = approvalService;
        this.auditService = auditService;
        this.txTemplate = new TransactionTemplate(transactionManager);
    }

    /**
     * Plans the current hourly bucket (4-5 random slots) if absent and executes
     * at most one due slot per tick. Never replays missed past windows.
     */
    public Optional<ScheduledRequestWindow> tick(Instant now) {
        if (!props.isEnabled() || props.getMaxPerWindow() <= 0) {
            return Optional.empty();
        }
        WindowSpec spec = computeWindow(now);
        List<ScheduledRequestWindow> slots = planOrLoadBucket(spec, now);
        if (slots.isEmpty()) {
            return Optional.empty();
        }

        Optional<ScheduledRequestWindow> dueSlot = slots.stream()
                .filter(s -> "PLANNED".equals(s.getStatus()) && !now.isBefore(s.getScheduledExecuteAt()))
                .findFirst();

        if (dueSlot.isEmpty()) {
            return Optional.of(slots.get(0));
        }
        return Optional.ofNullable(txTemplate.execute(status -> executeSlot(dueSlot.get().getWindowKey(), spec.bucketKey(), now)));
    }

    public WindowSpec computeWindow(Instant now) {
        Duration interval = sanitizeInterval(props.getInterval());
        ZoneId zone = resolveZone(props.getTimeZone());
        if (interval.equals(Duration.ofHours(1))) {
            ZonedDateTime zdt = now.atZone(zone).truncatedTo(ChronoUnit.HOURS);
            Instant start = zdt.toInstant();
            Instant end = start.plus(interval);
            return new WindowSpec(HOUR_WINDOW_FORMAT.format(zdt) + "@" + zone.getId(), start, end);
        }
        long intervalMs = interval.toMillis();
        long bucket = Math.floorDiv(now.toEpochMilli(), intervalMs);
        Instant start = Instant.ofEpochMilli(bucket * intervalMs);
        Instant end = start.plus(interval);
        return new WindowSpec("bucket:" + intervalMs + ":" + bucket, start, end);
    }

    private List<ScheduledRequestWindow> planOrLoadBucket(WindowSpec spec, Instant now) {
        try {
            return txTemplate.execute(status -> ensureBucketPlanned(spec, now));
        } catch (DataIntegrityViolationException ex) {
            List<ScheduledRequestWindow> loaded = txTemplate.execute(
                    status -> windowRepository.findAllByWindowBucketOrderBySlotIndexAsc(spec.bucketKey())
            );
            return loaded != null ? loaded : List.of();
        }
    }

    private List<ScheduledRequestWindow> ensureBucketPlanned(WindowSpec spec, Instant now) {
        List<ScheduledRequestWindow> existing = windowRepository.findAllByWindowBucketOrderBySlotIndexAsc(spec.bucketKey());
        if (!existing.isEmpty()) {
            return existing;
        }
        Optional<ScheduledRequestWindow> anchor = windowRepository.findByWindowKey(slotKey(spec.bucketKey(), 0));
        if (anchor.isPresent()) {
            return List.of(anchor.get());
        }

        int min = Math.max(1, props.getMinPerWindow());
        int max = Math.max(min, props.getMaxPerWindow());
        int targetSlots = min + (max > min ? (int) nextRandomLong((long) max - min + 1L) : 0);

        Instant earliest = now.isAfter(spec.start()) ? now : spec.start();
        Instant latest = computeLatestExecutionTime(spec);
        if (latest.isBefore(earliest)) {
            latest = earliest;
        }

        long spanMs = Math.max(0L, Duration.between(earliest, latest).toMillis());
        List<Instant> scheduleTimes = new ArrayList<>(targetSlots);
        for (int i = 0; i < targetSlots; i++) {
            long offsetMs = spanMs > 0 ? nextRandomLong(spanMs + 1) : 0L;
            scheduleTimes.add(earliest.plusMillis(offsetMs).truncatedTo(ChronoUnit.MICROS));
        }
        Collections.sort(scheduleTimes);

        List<ScheduledRequestWindow> created = new ArrayList<>(targetSlots);
        for (int i = 0; i < targetSlots; i++) {
            ScheduledRequestWindow slot = new ScheduledRequestWindow();
            slot.setWindowKey(slotKey(spec.bucketKey(), i));
            slot.setWindowBucket(spec.bucketKey());
            slot.setSlotIndex(i);
            slot.setTargetSlots(targetSlots);
            slot.setScheduledExecuteAt(scheduleTimes.get(i));
            slot.setStatus("PLANNED");
            slot.setCreatedAt(now.truncatedTo(ChronoUnit.MICROS));
            created.add(windowRepository.saveAndFlush(slot));
        }
        return created;
    }

    private ScheduledRequestWindow executeSlot(String windowKey, String bucketKey, Instant now) {
        ScheduledRequestWindow locked = windowRepository.findByWindowKeyForUpdate(windowKey)
                .orElseThrow();
        if (!"PLANNED".equals(locked.getStatus())) {
            return locked;
        }

        User systemActor = userRepository.findAllByRoleOrderByNameAsc(Role.HR_ADMIN)
                .stream()
                .filter(User::isActive)
                .findFirst()
                .orElse(null);
        if (systemActor == null) {
            return markSkipped(locked, now, "No active HR_ADMIN actor available");
        }

        Set<Long> usedEmployeesInBucket = windowRepository.findAllByWindowBucketOrderBySlotIndexAsc(bucketKey)
                .stream()
                .map(ScheduledRequestWindow::getSelectedEmployeeId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());

        Optional<Candidate> selected = selectCandidate(usedEmployeesInBucket);
        if (selected.isEmpty()) {
            return markSkipped(locked, now, "No eligible employees or available application resources");
        }

        Candidate candidate = selected.get();
        UserPrincipal actorPrincipal = new UserPrincipal(
                systemActor.getId(),
                systemActor.getEmail(),
                systemActor.getName(),
                systemActor.getRole()
        );

        ApprovalResponse res = approvalService.createScheduledResourceAccessRequest(
                candidate.employee().getId(),
                candidate.resourceOption().app(),
                candidate.resourceOption().entitlementKey(),
                candidate.resourceOption().reason(),
                actorPrincipal
        );
        String triggerLabel = "ACCESS:" + candidate.resourceOption().app().name();

        locked.setStatus("COMPLETED");
        locked.setSelectedEmployeeId(candidate.employee().getId());
        locked.setSelectedTrigger(triggerLabel);
        locked.setApprovalRequestId(res.id());
        locked.setExecutedAt(now.truncatedTo(ChronoUnit.MICROS));
        locked.setNotes("Created pending application access request via approval workflow");
        ScheduledRequestWindow saved = windowRepository.save(locked);

        auditService.record(
                systemActor.getEmail(),
                "SCHEDULED_REQUEST_GENERATED",
                "SCHEDULED_REQUEST_WINDOW",
                saved.getWindowKey(),
                Map.of(
                        "windowKey", saved.getWindowKey(),
                        "windowBucket", bucketKey,
                        "employeeId", candidate.employee().getId(),
                        "targetSystem", candidate.resourceOption().app().name(),
                        "entitlementKey", candidate.resourceOption().entitlementKey(),
                        "approvalRequired", true,
                        "approvalRequestId", res.id()
                )
        );
        log.info("Generated scheduled {} request for employeeId={} (approvalId={}) in slot {}",
                triggerLabel, candidate.employee().getId(), res.id(), saved.getWindowKey());
        return saved;
    }

    private ScheduledRequestWindow markSkipped(ScheduledRequestWindow window, Instant now, String reason) {
        window.setStatus("SKIPPED");
        window.setExecutedAt(now.truncatedTo(ChronoUnit.MICROS));
        window.setNotes(reason);
        return windowRepository.save(window);
    }

    private Optional<Candidate> selectCandidate(Set<Long> usedEmployeesInBucket) {
        List<Policy> policies = policyRepository.findAllByOrderByPriorityAscIdAsc();
        if (policies.stream().noneMatch(Policy::isEnabled)) {
            return Optional.empty();
        }
        List<Employee> employees = employeeRepository.findAll();

        List<Candidate> freshEmployeePool = new ArrayList<>();
        List<Candidate> fallbackPool = new ArrayList<>();

        for (Employee emp : employees) {
            if (!isBaseEligible(emp)) {
                continue;
            }
            boolean alreadyUsedThisBucket = usedEmployeesInBucket.contains(emp.getId());
            List<ApprovalRequest> empApprovals = approvalRequestRepository.findAllByEmployeeIdOrderByCreatedAtDesc(emp.getId());
            boolean hasAnyPending = empApprovals.stream().anyMatch(a -> a.getStatus() == ApprovalStatus.PENDING);
            if (hasAnyPending) {
                continue;
            }

            Set<PolicyApp> activeApps = accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(emp.getId())
                    .stream()
                    .filter(g -> g.getStatus() == AccessGrantStatus.ACTIVE || g.getStatus() == AccessGrantStatus.PENDING_USER)
                    .map(AccessGrant::getTargetSystem)
                    .collect(Collectors.toCollection(HashSet::new));

            for (ResourceOption option : RESOURCE_CATALOG) {
                if (activeApps.contains(option.app())) {
                    continue;
                }
                Candidate c = new Candidate(emp, option);
                if (!alreadyUsedThisBucket) {
                    freshEmployeePool.add(c);
                } else {
                    fallbackPool.add(c);
                }
            }
        }

        List<Candidate> pool = !freshEmployeePool.isEmpty() ? freshEmployeePool : fallbackPool;
        if (pool.isEmpty()) {
            return Optional.empty();
        }
        Collections.shuffle(pool, random);
        return Optional.of(pool.get(0));
    }

    private static boolean isBaseEligible(Employee emp) {
        if (emp.getAccountSecurityStatus() != AccountSecurityStatus.ACTIVE) {
            return false;
        }
        if (emp.getManager() == null) {
            return false;
        }
        return emp.getStatus() != EmployeeStatus.REVOKED
                && emp.getStatus() != EmployeeStatus.AUTO_REVOKING;
    }

    private Instant computeLatestExecutionTime(WindowSpec spec) {
        Duration interval = sanitizeInterval(props.getInterval());
        Duration delay = props.getRandomDelay() != null ? props.getRandomDelay() : interval;
        if (delay.isNegative()) {
            delay = Duration.ZERO;
        }
        if (delay.compareTo(interval) > 0) {
            delay = interval;
        }
        Instant byDelay = spec.start().plus(delay);
        return byDelay.isAfter(spec.end()) ? spec.end() : byDelay;
    }

    private static String slotKey(String bucketKey, int index) {
        return bucketKey + "#" + index;
    }

    private static Duration sanitizeInterval(Duration interval) {
        if (interval == null || interval.isNegative() || interval.isZero()) {
            return Duration.ofHours(1);
        }
        return interval;
    }

    private static ZoneId resolveZone(String zoneId) {
        try {
            return zoneId != null && !zoneId.isBlank() ? ZoneId.of(zoneId) : ZoneId.of("UTC");
        } catch (Exception ex) {
            return ZoneId.of("UTC");
        }
    }

    private long nextRandomLong(long boundExclusive) {
        if (boundExclusive <= 1L) {
            return 0L;
        }
        return Math.floorMod(random.nextLong(), boundExclusive);
    }

    public record WindowSpec(String bucketKey, Instant start, Instant end) {
    }

    private record ResourceOption(PolicyApp app, String entitlementKey, String reason) {
    }

    private record Candidate(Employee employee, ResourceOption resourceOption) {
    }
}
