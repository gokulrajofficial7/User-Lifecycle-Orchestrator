package com.ulo.lifecycle;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ulo.approvals.ApprovalService;
import com.ulo.approvals.LifecycleTriggerResponse;
import com.ulo.audit.AuditService;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmploymentType;
import com.ulo.notifications.NotificationService;
import com.ulo.policies.PolicyTrigger;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Validates, persists, deduplicates, and orchestrates incoming HR lifecycle events
 * across JOINER, MOVER, and LEAVER triggers.
 */
@Service
public class HrEventOrchestrationService {

    private final HrEventRepository hrEventRepository;
    private final EmployeeRepository employeeRepository;
    private final ApprovalService approvalService;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final ObjectMapper objectMapper;

    public HrEventOrchestrationService(HrEventRepository hrEventRepository,
                                       EmployeeRepository employeeRepository,
                                       ApprovalService approvalService,
                                       AuditService auditService,
                                       NotificationService notificationService,
                                       ObjectMapper objectMapper) {
        this.hrEventRepository = hrEventRepository;
        this.employeeRepository = employeeRepository;
        this.approvalService = approvalService;
        this.auditService = auditService;
        this.notificationService = notificationService;
        this.objectMapper = objectMapper;
    }

    public HrWebhookResult processWebhookEvent(byte[] rawBody) {
        String payload = rawBody != null ? new String(rawBody, StandardCharsets.UTF_8) : "";
        JsonNode root;
        try {
            root = objectMapper.readTree(payload);
        } catch (Exception ex) {
            return HrWebhookResult.rejected("MALFORMED_JSON", "Invalid JSON payload");
        }

        String eventId = textOrNull(root, "eventId");
        String source = textOrNull(root, "source");
        if (eventId == null || source == null) {
            return HrWebhookResult.rejected("MISSING_FIELDS", "eventId and source are required");
        }

        Optional<HrEvent> existing = hrEventRepository.findByEventId(eventId);
        if (existing.isPresent()) {
            HrEvent prev = existing.get();
            return new HrWebhookResult(
                    true,
                    true,
                    prev.getEventId(),
                    prev.getStatus().name(),
                    prev.getEmployeeId(),
                    prev.getEventType() != null ? prev.getEventType().name() : null,
                    "Duplicate event ignored idempotently"
            );
        }

        String empCode = textOrNull(root, "employeeId");
        if (empCode == null) {
            empCode = textOrNull(root, "employeeCode");
        }
        String email = textOrNull(root, "email");
        String employmentStatus = textOrNull(root, "employmentStatus");
        String eventTypeRaw = textOrNull(root, "eventType");
        boolean emergency = root.path("emergency").asBoolean(false);
        LocalDate exitDate = parseLocalDate(textOrNull(root, "exitDate"));
        Instant occurredAt = parseInstant(textOrNull(root, "occurredAt"));

        PolicyTrigger trigger = resolveTrigger(eventTypeRaw, employmentStatus);
        if (trigger == null) {
            HrEvent quarantined = persistEvent(
                    eventId, source, PolicyTrigger.LEAVER, empCode, null,
                    employmentStatus, exitDate, occurredAt, HrEventStatus.QUARANTINED,
                    payload, "Unrecognized eventType or employmentStatus", emergency
            );
            auditAndAlertQuarantine(quarantined, "Unrecognized eventType or employmentStatus");
            return HrWebhookResult.quarantined(quarantined);
        }

        HrEvent event = persistEvent(
                eventId, source, trigger, empCode, null,
                employmentStatus, exitDate, occurredAt, HrEventStatus.RECEIVED,
                payload, null, emergency
        );

        Optional<Employee> resolved = resolveEmployee(empCode, email);
        if (trigger == PolicyTrigger.JOINER) {
            if (resolved.isEmpty()) {
                Employee created = tryCreateJoinerEmployee(root, empCode, email);
                if (created == null) {
                    return quarantineEvent(event, "Missing required JOINER employee attributes (name, email, department, jobRole, employmentType)");
                }
                resolved = Optional.of(created);
            }
        } else if (resolved.isEmpty()) {
            return quarantineEvent(event, "Unknown employee for " + trigger + " event");
        }

        Employee employee = resolved.get();
        event.setEmployeeId(employee.getId());
        event.setStatus(HrEventStatus.VALIDATED);
        hrEventRepository.save(event);

        if (trigger == PolicyTrigger.MOVER) {
            applyMoverAttributes(employee, root);
        } else if (trigger == PolicyTrigger.LEAVER && exitDate != null) {
            employee.setExpiryDate(exitDate);
            employee.setEndDate(exitDate);
            employeeRepository.save(employee);
        }

        if (trigger == PolicyTrigger.LEAVER && exitDate != null && !emergency) {
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            if (exitDate.isAfter(today)) {
                event.setStatus(HrEventStatus.PROCESSED);
                event.setProcessedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
                event.setFailureReason("Scheduled for future exit date " + exitDate);
                hrEventRepository.save(event);
                auditService.record(
                        "hr-webhook:" + source,
                        "HR_EVENT_SCHEDULED_FUTURE_EXIT",
                        "HR_EVENT",
                        String.valueOf(event.getId()),
                        Map.of("eventId", eventId, "employeeId", employee.getId(), "exitDate", exitDate.toString())
                );
                return new HrWebhookResult(true, false, eventId, event.getStatus().name(), employee.getId(), trigger.name(), "Scheduled for exit date " + exitDate);
            }
        }

        event.setStatus(HrEventStatus.PROCESSING);
        hrEventRepository.save(event);

        Instant dueAt = exitDate != null
                ? exitDate.atStartOfDay(ZoneOffset.UTC).toInstant()
                : occurredAt;
        try {
            LifecycleTriggerResponse triggerResponse = approvalService.triggerSystemLifecycle(
                    employee.getId(),
                    trigger,
                    "hr-webhook:" + source,
                    dueAt,
                    emergency
            );
            event.setStatus(HrEventStatus.PROCESSED);
            event.setProcessedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
            hrEventRepository.save(event);

            auditService.record(
                    "hr-webhook:" + source,
                    "HR_EVENT_PROCESSED",
                    "HR_EVENT",
                    String.valueOf(event.getId()),
                    Map.of(
                            "eventId", eventId,
                            "employeeId", employee.getId(),
                            "trigger", trigger.name(),
                            "planVersion", triggerResponse.planVersion(),
                            "tasksCreated", triggerResponse.tasksCreated()
                    )
            );
            return new HrWebhookResult(
                    true,
                    false,
                    eventId,
                    event.getStatus().name(),
                    employee.getId(),
                    trigger.name(),
                    "Processed lifecycle plan v" + triggerResponse.planVersion()
            );
        } catch (RuntimeException ex) {
            event.setStatus(HrEventStatus.FAILED_PERMANENT);
            event.setFailureReason(truncate(ex.getMessage(), 490));
            hrEventRepository.save(event);
            auditService.record(
                    "hr-webhook:" + source,
                    "HR_EVENT_FAILED",
                    "HR_EVENT",
                    String.valueOf(event.getId()),
                    Map.of("eventId", eventId, "employeeId", employee.getId(), "error", truncate(ex.getMessage(), 200))
            );
            return new HrWebhookResult(
                    false,
                    false,
                    eventId,
                    event.getStatus().name(),
                    employee.getId(),
                    trigger.name(),
                    event.getFailureReason()
            );
        }
    }

    @Transactional(readOnly = true)
    public List<HrEvent> listRecentEvents() {
        return hrEventRepository.findTop50ByOrderByCreatedAtDesc();
    }

    private HrEvent persistEvent(String eventId,
                                 String source,
                                 PolicyTrigger eventType,
                                 String employeeCode,
                                 Long employeeId,
                                 String employmentStatus,
                                 LocalDate exitDate,
                                 Instant occurredAt,
                                 HrEventStatus status,
                                 String payloadJson,
                                 String failureReason,
                                 boolean emergency) {
        HrEvent ev = new HrEvent();
        ev.setEventId(eventId);
        ev.setSource(source);
        ev.setEventType(eventType);
        ev.setEmployeeCode(employeeCode);
        ev.setEmployeeId(employeeId);
        ev.setEmploymentStatus(employmentStatus);
        ev.setExitDate(exitDate);
        ev.setOccurredAt(occurredAt);
        ev.setStatus(status);
        ev.setPayloadJson(payloadJson);
        ev.setFailureReason(failureReason);
        ev.setEmergency(emergency);
        try {
            return hrEventRepository.save(ev);
        } catch (DataIntegrityViolationException ex) {
            return hrEventRepository.findByEventId(eventId).orElseThrow(() -> ex);
        }
    }

    private HrWebhookResult quarantineEvent(HrEvent event, String reason) {
        event.setStatus(HrEventStatus.QUARANTINED);
        event.setFailureReason(truncate(reason, 490));
        HrEvent saved = hrEventRepository.save(event);
        auditAndAlertQuarantine(saved, reason);
        return HrWebhookResult.quarantined(saved);
    }

    private void auditAndAlertQuarantine(HrEvent event, String reason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("eventId", event.getEventId());
        payload.put("source", event.getSource());
        payload.put("reason", reason);
        auditService.record(
                "hr-webhook:" + event.getSource(),
                "HR_EVENT_QUARANTINED",
                "HR_EVENT",
                String.valueOf(event.getId()),
                payload
        );
        if (notificationService != null) {
            notificationService.notifyHrAdmins(
                    "HR_EVENT_QUARANTINED",
                    "HR event quarantined: " + event.getEventId(),
                    reason,
                    "INTEGRATION",
                    event.getId(),
                    "hr-event:quarantined:" + event.getEventId()
            );
        }
    }

    private Optional<Employee> resolveEmployee(String employeeCode, String email) {
        if (employeeCode != null) {
            Optional<Employee> byCode = employeeRepository.findByEmployeeCodeIgnoreCase(employeeCode);
            if (byCode.isPresent()) {
                return byCode;
            }
        }
        if (email != null) {
            return employeeRepository.findByEmailIgnoreCase(email);
        }
        return Optional.empty();
    }

    private Employee tryCreateJoinerEmployee(JsonNode root, String empCode, String email) {
        String name = textOrNull(root, "name");
        String department = textOrNull(root, "department");
        String jobRole = textOrNull(root, "jobRole");
        String empTypeRaw = textOrNull(root, "employmentType");
        if (name == null || email == null || department == null || jobRole == null || empTypeRaw == null) {
            return null;
        }
        EmploymentType employmentType;
        try {
            employmentType = EmploymentType.valueOf(empTypeRaw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
        Employee emp = new Employee();
        if (empCode != null) {
            emp.setEmployeeCode(empCode);
        }
        emp.setName(name);
        emp.setEmail(email.toLowerCase(Locale.ROOT));
        emp.setDepartment(department);
        emp.setJobRole(jobRole);
        emp.setEmploymentType(employmentType);
        emp.setLocation(textOrNull(root, "location"));
        emp.setGithubUsername(textOrNull(root, "githubUsername"));
        emp.setDiscordId(textOrNull(root, "discordId"));
        emp.setStatus(EmployeeStatus.DRAFT);
        return employeeRepository.save(emp);
    }

    private void applyMoverAttributes(Employee employee, JsonNode root) {
        String dept = textOrNull(root, "department");
        String role = textOrNull(root, "jobRole");
        String location = textOrNull(root, "location");
        String empTypeRaw = textOrNull(root, "employmentType");
        if (dept != null) employee.setDepartment(dept);
        if (role != null) employee.setJobRole(role);
        if (location != null) employee.setLocation(location);
        if (empTypeRaw != null) {
            try {
                employee.setEmploymentType(EmploymentType.valueOf(empTypeRaw.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        employeeRepository.save(employee);
    }

    private PolicyTrigger resolveTrigger(String eventTypeRaw, String employmentStatus) {
        if (eventTypeRaw != null) {
            try {
                return PolicyTrigger.valueOf(eventTypeRaw.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (employmentStatus == null) {
            return null;
        }
        return switch (employmentStatus.trim().toUpperCase(Locale.ROOT)) {
            case "ACTIVE", "HIRED", "ONBOARDING", "JOINED" -> PolicyTrigger.JOINER;
            case "TRANSFERRED", "PROMOTED", "ROLE_CHANGED", "MOVED" -> PolicyTrigger.MOVER;
            case "TERMINATED", "OFFBOARDED", "RESIGNED", "EXITED", "SEPARATED" -> PolicyTrigger.LEAVER;
            default -> null;
        };
    }

    private String textOrNull(JsonNode root, String field) {
        JsonNode node = root.get(field);
        if (node == null || node.isNull()) return null;
        String val = node.asText().trim();
        return val.isEmpty() ? null : val;
    }

    private LocalDate parseLocalDate(String value) {
        if (value == null) return null;
        try {
            return LocalDate.parse(value);
        } catch (Exception ex) {
            return null;
        }
    }

    private Instant parseInstant(String value) {
        if (value == null) return Instant.now().truncatedTo(ChronoUnit.MICROS);
        try {
            return Instant.parse(value).truncatedTo(ChronoUnit.MICROS);
        } catch (Exception ex) {
            return Instant.now().truncatedTo(ChronoUnit.MICROS);
        }
    }

    private String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    public record HrWebhookResult(
            boolean accepted,
            boolean duplicate,
            String eventId,
            String status,
            Long employeeId,
            String trigger,
            String detail
    ) {
        public static HrWebhookResult rejected(String code, String detail) {
            return new HrWebhookResult(false, false, null, code, null, null, detail);
        }

        public static HrWebhookResult quarantined(HrEvent event) {
            return new HrWebhookResult(false, false, event.getEventId(), event.getStatus().name(), event.getEmployeeId(), null, event.getFailureReason());
        }
    }
}
