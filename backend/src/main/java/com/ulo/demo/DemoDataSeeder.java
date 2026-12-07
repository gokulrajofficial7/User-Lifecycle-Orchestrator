package com.ulo.demo;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import com.ulo.approvals.ApprovalRequest;
import com.ulo.approvals.ApprovalRequestRepository;
import com.ulo.approvals.ApprovalStatus;
import com.ulo.audit.AuditService;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.policies.Policy;
import com.ulo.policies.PolicyAction;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.policies.PolicyCondition;
import com.ulo.policies.PolicyConditions;
import com.ulo.policies.PolicyField;
import com.ulo.policies.PolicyOperator;
import com.ulo.policies.PolicyRepository;
import com.ulo.policies.PolicySimulationResponse;
import com.ulo.policies.PolicyTrigger;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import com.ulo.users.Role;
import com.ulo.users.User;
import com.ulo.users.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Opt-in, idempotent demo-data initializer for TechNova Solutions Pvt. Ltd.
 * Activated only when app.demo.seed-enabled=true.
 */
@Component
@Order(10)
@ConditionalOnProperty(name = "app.demo.seed-enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final DemoDataProperties props;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmployeeRepository employeeRepository;
    private final PolicyRepository policyRepository;
    private final ApprovalRequestRepository approvalRequestRepository;
    private final AccessGrantRepository accessGrantRepository;
    private final ProvisioningTaskRepository provisioningTaskRepository;
    private final AuditService auditService;
    private final ObjectMapper objectMapper;

    public DemoDataSeeder(
            DemoDataProperties props,
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            EmployeeRepository employeeRepository,
            PolicyRepository policyRepository,
            ApprovalRequestRepository approvalRequestRepository,
            AccessGrantRepository accessGrantRepository,
            ProvisioningTaskRepository provisioningTaskRepository,
            AuditService auditService,
            ObjectMapper objectMapper
    ) {
        this.props = props;
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.employeeRepository = employeeRepository;
        this.policyRepository = policyRepository;
        this.approvalRequestRepository = approvalRequestRepository;
        this.accessGrantRepository = accessGrantRepository;
        this.provisioningTaskRepository = provisioningTaskRepository;
        this.auditService = auditService;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        DemoSeedReport report = seedDemoData();
        log.info(
                "TechNova demo seed complete: inserted={}, existing={}, skipped={}",
                report.inserted(),
                report.existing(),
                report.skipped()
        );
    }

    @Transactional
    public DemoSeedReport seedDemoData() {
        Counter counter = new Counter();

        User hrAdmin = ensureUser(
                props.getAdminEmail(),
                props.getAdminPassword(),
                props.getAdminName(),
                Role.HR_ADMIN,
                counter
        );
        User manager = ensureUser(
                props.getManagerEmail(),
                props.getManagerPassword(),
                props.getManagerName(),
                Role.MANAGER,
                counter
        );
        User employeeUser = ensureUser(
                props.getEmployeeEmail(),
                props.getEmployeePassword(),
                props.getEmployeeName(),
                Role.EMPLOYEE,
                counter
        );

        Policy engGithubPolicy = ensurePolicy(
                "TechNova Engineering Joiner GitHub",
                PolicyTrigger.JOINER,
                List.of(new PolicyCondition(PolicyField.DEPARTMENT, PolicyOperator.EQ, TextNode.valueOf("Engineering"))),
                PolicyApp.GITHUB,
                PolicyActionType.ADD_TO_TEAM,
                Map.of("team", "eng-core"),
                "eng-core",
                true,
                "MANAGER",
                null,
                10,
                counter
        );

        Policy engDiscordPolicy = ensurePolicy(
                "TechNova Engineering Joiner Discord",
                PolicyTrigger.JOINER,
                List.of(new PolicyCondition(PolicyField.DEPARTMENT, PolicyOperator.EQ, TextNode.valueOf("Engineering"))),
                PolicyApp.DISCORD,
                PolicyActionType.ASSIGN_ROLE,
                Map.of("role", "engineering"),
                "engineering",
                true,
                "MANAGER",
                null,
                20,
                counter
        );

        Policy moverLeadPolicy = ensurePolicy(
                "TechNova Lead Promotion Access",
                PolicyTrigger.MOVER,
                List.of(new PolicyCondition(PolicyField.ROLE, PolicyOperator.EQ, TextNode.valueOf("Team Lead"))),
                PolicyApp.GITHUB,
                PolicyActionType.ADD_TO_TEAM,
                Map.of("team", "eng-leads"),
                "eng-leads",
                true,
                "MANAGER",
                null,
                30,
                counter
        );

        ensurePolicy(
                "TechNova Leaver GitHub Revocation",
                PolicyTrigger.LEAVER,
                List.of(new PolicyCondition(PolicyField.DEPARTMENT, PolicyOperator.NEQ, TextNode.valueOf("None"))),
                PolicyApp.GITHUB,
                PolicyActionType.REMOVE_FROM_TEAM,
                Map.of("team", "eng-core"),
                "eng-core",
                false,
                null,
                null,
                40,
                counter
        );

        ensurePolicy(
                "TechNova Contractor Expiry Notice",
                PolicyTrigger.LEAVER,
                List.of(new PolicyCondition(PolicyField.EMPLOYMENT_TYPE, PolicyOperator.EQ, TextNode.valueOf("CONTRACTOR"))),
                PolicyApp.EMAIL,
                PolicyActionType.SEND_EMAIL,
                Map.of("template", "contractor-offboarding-notice"),
                "contractor-offboarding-notice",
                false,
                null,
                90,
                50,
                counter
        );

        Map<String, Employee> employees = new HashMap<>();
        List<EmployeeSpec> specs = buildTechNovaEmployees();
        for (EmployeeSpec spec : specs) {
            Employee emp = ensureEmployee(spec, manager, hrAdmin, counter);
            employees.put(spec.code(), emp);
        }

        Employee arun = employees.get("TN-1001");
        Employee divya = employees.get("TN-1002");
        Employee priya = employees.get("TN-1004");
        Employee karthik = employees.get("TN-1005");
        Employee nithya = employees.get("TN-1008");
        Employee hari = employees.get("TN-1009");
        Employee ananya = employees.get("TN-1010");
        Employee deepak = employees.get("TN-1019");
        Employee kavita = employees.get("TN-1020");

        // Pending Joiner Approval for Arun Kumar (Software Engineer)
        ensureApproval(
                arun,
                hrAdmin,
                manager,
                PolicyTrigger.JOINER,
                ApprovalStatus.PENDING,
                "demo-token-arun-joiner-v1",
                buildPlanJson(List.of(engGithubPolicy, engDiscordPolicy)),
                null,
                null,
                counter
        );

        // Pending Mover Approval for Divya S (Software Engineer -> Team Lead)
        ensureApproval(
                divya,
                hrAdmin,
                manager,
                PolicyTrigger.MOVER,
                ApprovalStatus.PENDING,
                "demo-token-divya-mover-v1",
                buildPlanJson(List.of(moverLeadPolicy)),
                null,
                null,
                counter
        );

        // Historical Approved Joiner for Nithya M
        ensureApproval(
                nithya,
                hrAdmin,
                manager,
                PolicyTrigger.JOINER,
                ApprovalStatus.APPROVED,
                "demo-token-nithya-joiner-v1",
                buildPlanJson(List.of(engGithubPolicy)),
                "Approved for Engineering core repository access.",
                Instant.now().minus(14, ChronoUnit.DAYS),
                counter
        );

        // Historical Rejected Mover for Hari K
        ensureApproval(
                hari,
                hrAdmin,
                manager,
                PolicyTrigger.MOVER,
                ApprovalStatus.REJECTED,
                "demo-token-hari-mover-v1",
                buildPlanJson(List.of(moverLeadPolicy)),
                "Sales Executive role does not require eng-leads GitHub team.",
                Instant.now().minus(7, ChronoUnit.DAYS),
                counter
        );

        // Simulated Access Grants (clearly labeled DEMO-SIMULATED in externalAccountId)
        ensureGrant(nithya, PolicyApp.GITHUB, "eng-core", "DEMO-SIMULATED:gh-nithya-m", AccessGrantStatus.ACTIVE, null, null, counter);
        ensureGrant(nithya, PolicyApp.DISCORD, "engineering", "DEMO-SIMULATED:dc-nithya-m", AccessGrantStatus.ACTIVE, null, null, counter);
        ensureGrant(ananya, PolicyApp.GITHUB, "eng-leads", "DEMO-SIMULATED:gh-ananya-r", AccessGrantStatus.ACTIVE, null, null, counter);
        ensureGrant(karthik, PolicyApp.GITHUB, "sec-ops", "DEMO-SIMULATED:gh-karthik-r", AccessGrantStatus.ACTIVE, null, null, counter);
        ensureGrant(priya, PolicyApp.EMAIL, "hr-directory", "DEMO-SIMULATED:mail-priya-n", AccessGrantStatus.ACTIVE, null, null, counter);
        ensureGrant(
                deepak,
                PolicyApp.GITHUB,
                "sales-portal",
                "DEMO-SIMULATED:gh-deepak-s",
                AccessGrantStatus.REVOKED,
                null,
                Instant.now().minus(3, ChronoUnit.DAYS),
                counter
        );

        // Simulated/Unconfigured Provisioning Task for Kavita Reddy (PARTIAL_FAILURE)
        ensureProvisioningTask(
                kavita,
                PolicyApp.GITHUB,
                PolicyActionType.ADD_TO_TEAM,
                "eng-core",
                ProvisioningTaskStatus.DEAD,
                "DEMO-TASK-TN-1020-GITHUB",
                "UNCONFIGURED",
                "DEMO/SIMULATED: GITHUB_TOKEN and GITHUB_ORG are not configured; manual retry available.",
                counter
        );

        if (employeeUser != null) {
            employeeRepository.findByEmailIgnoreCase(employeeUser.getEmail())
                    .ifPresent(emp -> {
                        if (emp.getUserId() == null) {
                            emp.setUserId(employeeUser.getId());
                            employeeRepository.save(emp);
                        }
                    });
        }

        return new DemoSeedReport(counter.inserted, counter.existing, counter.skipped);
    }

    private User ensureUser(String email, String rawPassword, String name, Role role, Counter counter) {
        if (email == null || email.isBlank()) {
            counter.skipped++;
            return null;
        }
        String normalized = email.trim().toLowerCase(Locale.ROOT);
        User existing = userRepository.findByEmailIgnoreCase(normalized).orElse(null);
        if (existing != null) {
            counter.existing++;
            return existing;
        }
        if (rawPassword == null || rawPassword.isBlank()) {
            log.warn("Demo password not set for {} ({}); skipping user creation.", normalized, role);
            counter.skipped++;
            return null;
        }

        User user = new User();
        user.setEmail(normalized);
        user.setName(name);
        user.setRole(role);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        User saved = userRepository.save(user);
        counter.inserted++;

        auditService.record(
                "system",
                "DEMO_USER_SEEDED",
                "User",
                String.valueOf(saved.getId()),
                Map.of("email", saved.getEmail(), "role", saved.getRole().name(), "org", "TechNova Solutions Pvt. Ltd.")
        );
        return saved;
    }

    private Policy ensurePolicy(
            String name,
            PolicyTrigger trigger,
            List<PolicyCondition> conditions,
            PolicyApp app,
            PolicyActionType actionType,
            Map<String, String> params,
            String entitlementKey,
            boolean requiresApproval,
            String approver,
            Integer defaultExpiryDays,
            int priority,
            Counter counter
    ) {
        if (policyRepository.existsByNameIgnoreCase(name)) {
            counter.existing++;
            return policyRepository.findAllByOrderByPriorityAscIdAsc().stream()
                    .filter(p -> p.getName().equalsIgnoreCase(name))
                    .findFirst()
                    .orElseThrow();
        }

        Policy policy = new Policy();
        policy.setName(name);
        policy.setTrigger(trigger);
        policy.setConditionsJson(toJson(new PolicyConditions(conditions, List.of())));
        policy.setActionsJson(toJson(List.of(new PolicyAction(app, actionType, params))));
        policy.setTargetSystem(app.name());
        policy.setEntitlementKey(entitlementKey);
        policy.setRequiresApproval(requiresApproval);
        policy.setApprover(approver);
        policy.setDefaultExpiryDays(defaultExpiryDays);
        policy.setPriority(priority);
        policy.setEnabled(true);

        Policy saved = policyRepository.save(policy);
        counter.inserted++;
        return saved;
    }

    private Employee ensureEmployee(EmployeeSpec spec, User manager, User actor, Counter counter) {
        Employee existing = employeeRepository.findByEmailIgnoreCase(spec.email()).orElse(null);
        if (existing != null) {
            counter.existing++;
            return existing;
        }

        Employee emp = new Employee();
        emp.setEmployeeCode(spec.code());
        emp.setName(spec.name());
        emp.setEmail(spec.email());
        emp.setGithubUsername(spec.githubUsername());
        emp.setDiscordId(spec.discordId());
        emp.setDepartment(spec.department());
        emp.setJobRole(spec.jobRole());
        emp.setEmploymentType(spec.employmentType());
        emp.setLocation(spec.location());
        emp.setManager(spec.assignManager() ? manager : null);
        emp.setStatus(spec.status());
        emp.setStartDate(spec.startDate());
        emp.setExpiryDate(spec.expiryDate());
        emp.setEndDate(spec.endDate());
        emp.setPlanVersion(1L);

        Employee saved = employeeRepository.save(emp);
        counter.inserted++;

        String auditActor = actor != null ? actor.getEmail() : "system";
        auditService.record(
                auditActor,
                "EMPLOYEE_CREATED",
                "Employee",
                String.valueOf(saved.getId()),
                Map.of(
                        "employeeCode", saved.getEmployeeCode(),
                        "name", saved.getName(),
                        "department", saved.getDepartment(),
                        "jobRole", saved.getJobRole(),
                        "status", saved.getStatus().name(),
                        "demoOrg", "TechNova Solutions Pvt. Ltd."
                )
        );
        return saved;
    }

    private void ensureApproval(
            Employee employee,
            User requestedBy,
            User approver,
            PolicyTrigger trigger,
            ApprovalStatus status,
            String tokenHash,
            String planJson,
            String decisionReason,
            Instant decidedAt,
            Counter counter
    ) {
        if (employee == null) {
            counter.skipped++;
            return;
        }
        if (tokenHash != null && approvalRequestRepository.existsByTokenHash(tokenHash)) {
            counter.existing++;
            return;
        }

        ApprovalRequest req = new ApprovalRequest();
        req.setEmployee(employee);
        req.setRequestedByUser(requestedBy);
        req.setApproverUser(approver);
        req.setLifecycleAction(trigger);
        req.setStatus(status);
        req.setTokenHash(tokenHash);
        req.setExpiresAt(Instant.now().plus(7, ChronoUnit.DAYS));
        req.setPlanJson(planJson);
        req.setPlanVersion(1L);
        req.setDecisionReason(decisionReason);
        req.setDecidedAt(decidedAt);

        ApprovalRequest saved = approvalRequestRepository.save(req);
        counter.inserted++;

        auditService.record(
                requestedBy != null ? requestedBy.getEmail() : "system",
                "APPROVAL_" + status.name(),
                "ApprovalRequest",
                String.valueOf(saved.getId()),
                Map.of(
                        "employeeId", employee.getId(),
                        "employeeName", employee.getName(),
                        "trigger", trigger.name(),
                        "status", status.name()
                )
        );
    }

    private void ensureGrant(
            Employee employee,
            PolicyApp system,
            String entitlementKey,
            String externalAccountId,
            AccessGrantStatus status,
            Instant expiresAt,
            Instant revokedAt,
            Counter counter
    ) {
        if (employee == null) {
            counter.skipped++;
            return;
        }
        boolean exists = accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId()).stream()
                .anyMatch(g -> g.getTargetSystem() == system && g.getEntitlementKey().equals(entitlementKey));
        if (exists) {
            counter.existing++;
            return;
        }

        AccessGrant grant = new AccessGrant();
        grant.setEmployee(employee);
        grant.setTargetSystem(system);
        grant.setEntitlementKey(entitlementKey);
        grant.setExternalAccountId(externalAccountId);
        grant.setStatus(status);
        grant.setGrantedAt(Instant.now().minus(10, ChronoUnit.DAYS).truncatedTo(ChronoUnit.MICROS));
        grant.setExpiresAt(expiresAt);
        grant.setRevokedAt(revokedAt);

        accessGrantRepository.save(grant);
        counter.inserted++;
    }

    private void ensureProvisioningTask(
            Employee employee,
            PolicyApp system,
            PolicyActionType operation,
            String entitlementKey,
            ProvisioningTaskStatus status,
            String idempotencyKey,
            String errorCode,
            String errorMessage,
            Counter counter
    ) {
        if (employee == null) {
            counter.skipped++;
            return;
        }
        if (provisioningTaskRepository.existsByIdempotencyKey(idempotencyKey)) {
            counter.existing++;
            return;
        }

        ProvisioningTask task = new ProvisioningTask();
        task.setEmployee(employee);
        task.setTargetSystem(system);
        task.setOperation(operation);
        task.setEntitlementKey(entitlementKey);
        task.setStatus(status);
        task.setAttemptCount(3);
        task.setMaxAttempts(3);
        task.setIdempotencyKey(idempotencyKey);
        task.setErrorCode(errorCode);
        task.setErrorMessage(errorMessage);
        task.setPlanVersion(1L);

        provisioningTaskRepository.save(task);
        counter.inserted++;
    }

    private String buildPlanJson(List<Policy> policies) {
        List<PolicySimulationResponse.MatchedPolicy> matched = policies.stream()
                .map(p -> new PolicySimulationResponse.MatchedPolicy(p.getId(), p.getName(), p.getPriority()))
                .toList();
        List<PolicySimulationResponse.SimulatedAction> actions = policies.stream()
                .map(p -> new PolicySimulationResponse.SimulatedAction(
                        PolicyApp.valueOf(p.getTargetSystem()),
                        p.getTrigger() == PolicyTrigger.LEAVER ? PolicyActionType.REMOVE_FROM_TEAM : PolicyActionType.ADD_TO_TEAM,
                        Map.of("entitlement", p.getEntitlementKey()),
                        List.of(p.getId())
                ))
                .toList();
        return toJson(new PolicySimulationResponse(matched, List.of(), actions, true, null, List.of()));
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize demo JSON", ex);
        }
    }

    private List<EmployeeSpec> buildTechNovaEmployees() {
        LocalDate today = LocalDate.now();
        return List.of(
                new EmployeeSpec("TN-1001", "Arun Kumar", "arun.kumar@technova.example", "arunkumar-tn", "arun#1001", "Engineering", "Software Engineer", EmploymentType.FULL_TIME, "Bengaluru", true, EmployeeStatus.PENDING_APPROVAL, today.plusDays(3), null, null),
                new EmployeeSpec("TN-1002", "Divya S", "divya.s@technova.example", "divyas-tn", "divya#1002", "Engineering", "Software Engineer", EmploymentType.FULL_TIME, "Bengaluru", true, EmployeeStatus.CHANGE_REQUIRES_REVIEW, today.minusMonths(14), null, null),
                new EmployeeSpec("TN-1003", "Rahul Kumar", "rahul.kumar@technova.example", "rahulk-tn", "rahul#1003", "Finance", "Finance Analyst", EmploymentType.FULL_TIME, "Mumbai", true, EmployeeStatus.SCHEDULED_REVOCATION, today.minusMonths(18), null, today.plusDays(5)),
                new EmployeeSpec("TN-1004", "Priya N", "priya.n@technova.example", "priyan-tn", "priya#1004", "Human Resources", "HR Executive", EmploymentType.FULL_TIME, "Chennai", true, EmployeeStatus.PROVISIONED, today.minusMonths(24), null, null),
                new EmployeeSpec("TN-1005", "Karthik R", "karthik.r@technova.example", "karthikr-tn", "karthik#1005", "Security", "Security Analyst", EmploymentType.FULL_TIME, "Bengaluru", true, EmployeeStatus.PROVISIONED, today.minusMonths(20), null, null),
                new EmployeeSpec("TN-1006", "Meena P", "meena.p@technova.example", "meenap-tn", "meena#1006", "Product", "Product Manager", EmploymentType.FULL_TIME, "Hyderabad", true, EmployeeStatus.PROVISIONED, today.minusMonths(16), null, null),
                new EmployeeSpec("TN-1007", "Sanjay V", "sanjay.v@technova.example", "sanjayv-tn", "sanjay#1007", "Operations", "Operations Executive", EmploymentType.FULL_TIME, "Pune", true, EmployeeStatus.PROVISIONED, today.minusMonths(12), null, null),
                new EmployeeSpec("TN-1008", "Nithya M", "nithya.m@technova.example", "nithyam-tn", "nithya#1008", "Engineering", "Senior Software Engineer", EmploymentType.FULL_TIME, "Bengaluru", true, EmployeeStatus.PROVISIONED, today.minusMonths(28), null, null),
                new EmployeeSpec("TN-1009", "Hari K", "hari.k@technova.example", "harik-tn", "hari#1009", "Sales", "Sales Executive", EmploymentType.FULL_TIME, "Delhi NCR", true, EmployeeStatus.PROVISIONED, today.minusMonths(10), null, null),
                new EmployeeSpec("TN-1010", "Ananya R", "ananya.r@technova.example", "ananyar-tn", "ananya#1010", "Engineering", "Team Lead", EmploymentType.FULL_TIME, "Bengaluru", true, EmployeeStatus.PROVISIONED, today.minusMonths(30), null, null),
                new EmployeeSpec("TN-1011", "Vikram Desai", "vikram.desai@technova.example", "vikramd-tn", "vikram#1011", "Engineering", "Engineering Manager", EmploymentType.FULL_TIME, "Bengaluru", false, EmployeeStatus.PROVISIONED, today.minusMonths(36), null, null),
                new EmployeeSpec("TN-1012", "Sneha Iyer", "sneha.iyer@technova.example", "snehai-tn", "sneha#1012", "Security", "Security Analyst", EmploymentType.FULL_TIME, "Chennai", true, EmployeeStatus.PROVISIONED, today.minusMonths(11), null, null),
                new EmployeeSpec("TN-1013", "Rohan Verma", "rohan.verma@technova.example", "rohanv-tn", "rohan#1013", "Engineering", "Software Engineer", EmploymentType.INTERN, "Bengaluru", true, EmployeeStatus.PROVISIONED, today.minusMonths(2), today.plusDays(4), null),
                new EmployeeSpec("TN-1014", "Pooja Nair", "pooja.nair@technova.example", "poojan-tn", "pooja#1014", "Finance", "Finance Analyst", EmploymentType.FULL_TIME, "Mumbai", true, EmployeeStatus.PROVISIONED, today.minusMonths(15), null, null),
                new EmployeeSpec("TN-1015", "Aditya Joshi", "aditya.joshi@technova.example", "adityaj-tn", "aditya#1015", "Product", "Product Manager", EmploymentType.FULL_TIME, "Pune", true, EmployeeStatus.DRAFT, today.plusDays(7), null, null),
                new EmployeeSpec("TN-1016", "Lakshmi Menon", "lakshmi.menon@technova.example", "lakshmim-tn", "lakshmi#1016", "Operations", "Operations Executive", EmploymentType.FULL_TIME, "Kochi", true, EmployeeStatus.PROVISIONED, today.minusMonths(9), null, null),
                new EmployeeSpec("TN-1017", "Nikhil Rao", "nikhil.rao@technova.example", "nikhilr-tn", "nikhil#1017", "Engineering", "Senior Software Engineer", EmploymentType.CONTRACTOR, "Hyderabad", true, EmployeeStatus.PROVISIONED, today.minusMonths(4), today.plusDays(6), null),
                new EmployeeSpec("TN-1018", "Swati Kulkarni", "swati.kulkarni@technova.example", "swatik-tn", "swati#1018", "Human Resources", "HR Executive", EmploymentType.FULL_TIME, "Pune", true, EmployeeStatus.PROVISIONED, today.minusMonths(19), null, null),
                new EmployeeSpec("TN-1019", "Deepak Sharma", "deepak.sharma@technova.example", "deepaks-tn", "deepak#1019", "Sales", "Sales Executive", EmploymentType.FULL_TIME, "Delhi NCR", true, EmployeeStatus.REVOKED, today.minusMonths(22), null, today.minusDays(3)),
                new EmployeeSpec("TN-1020", "Kavita Reddy", "kavita.reddy@technova.example", "kavitar-tn", "kavita#1020", "Engineering", "Software Engineer", EmploymentType.FULL_TIME, "Hyderabad", true, EmployeeStatus.PARTIAL_FAILURE, today.minusMonths(1), null, null)
        );
    }

    private record EmployeeSpec(
            String code,
            String name,
            String email,
            String githubUsername,
            String discordId,
            String department,
            String jobRole,
            EmploymentType employmentType,
            String location,
            boolean assignManager,
            EmployeeStatus status,
            LocalDate startDate,
            LocalDate expiryDate,
            LocalDate endDate
    ) {
    }

    private static final class Counter {
        int inserted;
        int existing;
        int skipped;
    }
}
