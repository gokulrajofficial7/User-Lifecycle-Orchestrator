package com.ulo.connectors;

import com.ulo.audit.AuditService;
import com.ulo.employees.Employee;
import com.ulo.employees.EmployeeRepository;
import com.ulo.employees.EmployeeStatus;
import com.ulo.employees.EmployeeStatusService;
import com.ulo.grants.AccessGrant;
import com.ulo.grants.AccessGrantRepository;
import com.ulo.grants.AccessGrantStatus;
import com.ulo.integrations.IntegrationConfig;
import com.ulo.integrations.IntegrationConfigRepository;
import com.ulo.policies.PolicyActionType;
import com.ulo.policies.PolicyApp;
import com.ulo.provisioning.ConnectorOutcome;
import com.ulo.provisioning.ProvisioningTask;
import com.ulo.provisioning.ProvisioningTaskRepository;
import com.ulo.provisioning.ProvisioningTaskStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Processes Discord GuildMemberJoin events safely without holding DB transactions
 * across Discord network calls: validate -> execute -> verify -> finalize.
 */
@Service
public class DiscordGuildMemberJoinService {

    private final ConnectorProperties properties;
    private final EmployeeRepository employeeRepository;
    private final AccessGrantRepository accessGrantRepository;
    private final ProvisioningTaskRepository taskRepository;
    private final IntegrationConfigRepository integrationConfigRepository;
    private final DiscordConnector discordConnector;
    private final EmployeeStatusService employeeStatusService;
    private final AuditService auditService;
    private final TransactionTemplate transactionTemplate;

    public DiscordGuildMemberJoinService(ConnectorProperties properties,
                                         EmployeeRepository employeeRepository,
                                         AccessGrantRepository accessGrantRepository,
                                         ProvisioningTaskRepository taskRepository,
                                         IntegrationConfigRepository integrationConfigRepository,
                                         DiscordConnector discordConnector,
                                         EmployeeStatusService employeeStatusService,
                                         AuditService auditService,
                                         TransactionTemplate transactionTemplate) {
        this.properties = properties;
        this.employeeRepository = employeeRepository;
        this.accessGrantRepository = accessGrantRepository;
        this.taskRepository = taskRepository;
        this.integrationConfigRepository = integrationConfigRepository;
        this.discordConnector = discordConnector;
        this.employeeStatusService = employeeStatusService;
        this.auditService = auditService;
        this.transactionTemplate = transactionTemplate;
    }

    public JoinProcessOutcome handleMemberJoin(String guildId, String discordUserId) {
        if (properties.getDiscordGuildId() == null || !properties.getDiscordGuildId().equals(guildId)) {
            return JoinProcessOutcome.IGNORED;
        }
        if (discordUserId == null || discordUserId.isBlank()) {
            return JoinProcessOutcome.IGNORED;
        }

        Employee employee = employeeRepository.findByDiscordId(discordUserId.trim()).orElse(null);
        if (employee == null) {
            auditService.record(
                    "system:discord-jda",
                    "DISCORD_JOIN_IGNORED",
                    "DISCORD_EVENT",
                    discordUserId,
                    Map.of("reason", "unknown_discord_user", "guildId", guildId)
            );
            return JoinProcessOutcome.IGNORED;
        }

        if (employee.getStatus() == EmployeeStatus.SCHEDULED_REVOCATION
                || employee.getStatus() == EmployeeStatus.AUTO_REVOKING
                || employee.getStatus() == EmployeeStatus.REVOKED) {
            auditService.record(
                    "system:discord-jda",
                    "DISCORD_JOIN_REJECTED",
                    "EMPLOYEE",
                    String.valueOf(employee.getId()),
                    Map.of("reason", "employee_" + employee.getStatus().name().toLowerCase(), "guildId", guildId)
            );
            return JoinProcessOutcome.REJECTED_REVOKED;
        }

        List<AccessGrant> pendingGrants = accessGrantRepository.findAllByEmployeeIdOrderByGrantedAtDesc(employee.getId())
                .stream()
                .filter(g -> g.getTargetSystem() == PolicyApp.DISCORD && g.getStatus() == AccessGrantStatus.PENDING_USER)
                .toList();
        if (pendingGrants.isEmpty()) {
            auditService.record(
                    "system:discord-jda",
                    "DISCORD_JOIN_IGNORED",
                    "EMPLOYEE",
                    String.valueOf(employee.getId()),
                    Map.of("reason", "no_pending_discord_grant")
            );
            return JoinProcessOutcome.IGNORED;
        }

        List<ProvisioningTask> awaitingTasks = taskRepository.findAllByEmployeeIdAndTargetSystemAndStatus(
                employee.getId(), PolicyApp.DISCORD, ProvisioningTaskStatus.AWAITING_USER
        );
        if (awaitingTasks.isEmpty()) {
            auditService.record(
                    "system:discord-jda",
                    "DISCORD_JOIN_IGNORED",
                    "EMPLOYEE",
                    String.valueOf(employee.getId()),
                    Map.of("reason", "no_awaiting_user_task")
            );
            return JoinProcessOutcome.IGNORED;
        }

        Instant now = Instant.now().truncatedTo(ChronoUnit.MICROS);
        IntegrationConfig config = integrationConfigRepository.findBySystemName(PolicyApp.DISCORD).orElse(null);
        boolean anyAssigned = false;

        for (ProvisioningTask task : awaitingTasks) {
            if (task.getOperation() != PolicyActionType.ASSIGN_ROLE) {
                continue;
            }
            if (!Objects.equals(task.getPlanVersion(), employee.getPlanVersion())) {
                auditService.record(
                        "system:discord-jda",
                        "DISCORD_JOIN_IGNORED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("reason", "superseded_plan_version", "employeeId", employee.getId())
                );
                continue;
            }
            AccessGrant matchingGrant = pendingGrants.stream()
                    .filter(g -> g.getEntitlementKey().equalsIgnoreCase(task.getEntitlementKey()))
                    .findFirst()
                    .orElse(null);
            if (matchingGrant == null) {
                continue;
            }
            if (matchingGrant.getExpiresAt() != null && matchingGrant.getExpiresAt().isBefore(now)) {
                transactionTemplate.executeWithoutResult(tx -> {
                    task.setStatus(ProvisioningTaskStatus.CANCELLED);
                    task.setErrorCode("INVITE_EXPIRED");
                    task.setErrorMessage("Discord invitation expired before user joined");
                    taskRepository.save(task);
                    auditService.record(
                            "system:discord-jda",
                            "DISCORD_INVITE_EXPIRED",
                            "PROVISIONING_TASK",
                            String.valueOf(task.getId()),
                            Map.of("employeeId", employee.getId(), "role", task.getEntitlementKey())
                    );
                });
                return JoinProcessOutcome.EXPIRED;
            }

            // Network calls outside DB transaction
            ConnectorOutcome assignOutcome = discordConnector.execute(task, employee, config);
            if (!assignOutcome.success()) {
                auditService.record(
                        "system:discord-jda",
                        "DISCORD_ROLE_ASSIGN_FAILED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("employeeId", employee.getId(), "errorCode", String.valueOf(assignOutcome.errorCode()))
                );
                return JoinProcessOutcome.FAILED;
            }

            boolean verified = discordConnector.verifyEntitlementPresent(task, employee, config);
            if (!verified) {
                auditService.record(
                        "system:discord-jda",
                        "DISCORD_ROLE_VERIFY_FAILED",
                        "PROVISIONING_TASK",
                        String.valueOf(task.getId()),
                        Map.of("employeeId", employee.getId(), "role", task.getEntitlementKey())
                );
                return JoinProcessOutcome.FAILED;
            }

            transactionTemplate.executeWithoutResult(tx -> {
                Instant completedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
                task.setStatus(ProvisioningTaskStatus.DONE);
                task.setExecutedAt(completedAt);
                task.setErrorCode(null);
                task.setErrorMessage(null);
                taskRepository.save(task);

                matchingGrant.setStatus(AccessGrantStatus.ACTIVE);
                matchingGrant.setExternalAccountId(employee.getDiscordId());
                accessGrantRepository.save(matchingGrant);

                employeeStatusService.recomputeStatus(employee, "system:discord-jda");
                auditService.record(
                        "system:discord-jda",
                        "DISCORD_ROLE_ASSIGNED_ON_JOIN",
                        "ACCESS_GRANT",
                        String.valueOf(matchingGrant.getId()),
                        Map.of(
                                "employeeId", employee.getId(),
                                "taskId", task.getId(),
                                "role", matchingGrant.getEntitlementKey()
                        )
                );
            });
            anyAssigned = true;
        }

        return anyAssigned ? JoinProcessOutcome.ASSIGNED : JoinProcessOutcome.IGNORED;
    }

    public enum JoinProcessOutcome {
        ASSIGNED,
        IGNORED,
        REJECTED_REVOKED,
        EXPIRED,
        FAILED
    }
}
