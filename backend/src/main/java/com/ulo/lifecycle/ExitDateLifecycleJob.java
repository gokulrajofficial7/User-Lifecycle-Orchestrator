package com.ulo.lifecycle;

import com.ulo.approvals.ApprovalService;
import com.ulo.audit.AuditService;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.policies.PolicyTrigger;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;

/**
 * Automatically triggers LEAVER orchestration for employees whose configured expiry/exit date
 * has become due, without requiring any logged-in operator.
 */
@Component
public class ExitDateLifecycleJob {

    private static final Logger log = LoggerFactory.getLogger(ExitDateLifecycleJob.class);

    private static final List<EmployeeStatus> ELIGIBLE_STATUSES = List.of(
            EmployeeStatus.PROVISIONED,
            EmployeeStatus.PROVISIONING,
            EmployeeStatus.PENDING_APPROVAL,
            EmployeeStatus.CHANGE_REQUIRES_REVIEW,
            EmployeeStatus.PARTIAL_FAILURE,
            EmployeeStatus.SCHEDULED_REVOCATION
    );

    private final HrEventProperties hrEventProperties;
    private final EmployeeRepository employeeRepository;
    private final HrEventRepository hrEventRepository;
    private final ApprovalService approvalService;
    private final AuditService auditService;

    public ExitDateLifecycleJob(HrEventProperties hrEventProperties,
                                EmployeeRepository employeeRepository,
                                HrEventRepository hrEventRepository,
                                ApprovalService approvalService,
                                AuditService auditService) {
        this.hrEventProperties = hrEventProperties;
        this.employeeRepository = employeeRepository;
        this.hrEventRepository = hrEventRepository;
        this.approvalService = approvalService;
        this.auditService = auditService;
    }

    @Scheduled(fixedDelayString = "${ulo.hr-events.exit-date-poll-ms:60000}")
    @Transactional
    public void processDueExitDates() {
        if (!hrEventProperties.isExitDateSchedulerEnabled()) {
            return;
        }
        ZoneId zone = ZoneId.of(hrEventProperties.getBusinessZone());
        LocalDate today = LocalDate.now(zone);
        List<Employee> dueEmployees = employeeRepository.findAllByExpiryDateLessThanEqualAndStatusIn(today, ELIGIBLE_STATUSES);

        for (Employee candidate : dueEmployees) {
            Employee locked = employeeRepository.findByIdForUpdate(candidate.getId()).orElse(null);
            if (locked == null || locked.getExpiryDate() == null || locked.getExpiryDate().isAfter(today)) {
                continue;
            }
            if (!ELIGIBLE_STATUSES.contains(locked.getStatus())) {
                continue;
            }
            String eventId = "exit-date:" + locked.getId() + ":" + locked.getExpiryDate();
            if (hrEventRepository.existsByEventId(eventId)) {
                continue;
            }

            HrEvent ev = new HrEvent();
            ev.setEventId(eventId);
            ev.setSource("EXIT_DATE_SCHEDULER");
            ev.setEventType(PolicyTrigger.LEAVER);
            ev.setEmployeeCode(locked.getEmployeeCode());
            ev.setEmployeeId(locked.getId());
            ev.setEmploymentStatus("EXPIRED");
            ev.setExitDate(locked.getExpiryDate());
            ev.setOccurredAt(locked.getExpiryDate().atStartOfDay(ZoneOffset.UTC).toInstant());
            ev.setStatus(HrEventStatus.PROCESSING);
            ev.setPayloadJson("{\"eventId\":\"" + eventId + "\",\"employeeId\":" + locked.getId() + "}");
            try {
                hrEventRepository.saveAndFlush(ev);
            } catch (DataIntegrityViolationException dup) {
                continue;
            }

            try {
                approvalService.triggerSystemLifecycle(
                        locked.getId(),
                        PolicyTrigger.LEAVER,
                        "system:exit-date-scheduler",
                        locked.getExpiryDate().atStartOfDay(ZoneOffset.UTC).toInstant(),
                        false
                );
                ev.setStatus(HrEventStatus.PROCESSED);
                ev.setProcessedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
                hrEventRepository.save(ev);
                auditService.record(
                        "system:exit-date-scheduler",
                        "EXIT_DATE_LEAVER_TRIGGERED",
                        "EMPLOYEE",
                        String.valueOf(locked.getId()),
                        Map.of("eventId", eventId, "expiryDate", locked.getExpiryDate().toString())
                );
            } catch (RuntimeException ex) {
                log.warn("Exit-date leaver trigger failed for employeeId={}: {}", locked.getId(), ex.getMessage());
                ev.setStatus(HrEventStatus.FAILED_PERMANENT);
                ev.setFailureReason(ex.getMessage());
                hrEventRepository.save(ev);
            }
        }
    }
}
