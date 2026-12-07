# Joiner–Mover–Leaver (JML) Lifecycle Workflow

ULO automates identity provisioning and deprovisioning across `JOINER`, `MOVER`, and `LEAVER` transitions.

```mermaid
flowchart TD
  Start(["HR_ADMIN or MANAGER creates Employee (DRAFT)"]) --> Trigger["Trigger Lifecycle Event (JOINER / MOVER / LEAVER)"]
  Trigger --> Eval["PolicyEvaluationService evaluates active department/title rules"]
  Eval -->|"requiresApproval = true"| Pending["ApprovalRequest (PENDING) + Employee (PENDING_APPROVAL)"]
  Pending -->|"Approve"| Tasks["Dispatch ProvisioningTasks (PENDING) in Outbox"]
  Pending -->|"Reject / Cancel"| Closed["Approval CLOSED; no provisioning dispatched"]
  Eval -->|"requiresApproval = false"| Tasks
  Tasks --> Exec["ProvisioningService executes due tasks via ConnectorRouter"]
  Exec -->|"Success"| GrantState["Update AccessGrant (ACTIVE or REVOKED) & Employee Status"]
  Exec -->|"Transient Failure"| Retry["Exponential backoff retry (FAILED_RETRYING -> DEAD after max attempts)"]
  GrantState --> Audit["Append SHA-256 chained AuditLog entry"]
```

## Lifecycle Stages

1. **Joiner (Onboarding):**
   - Employee is created in `DRAFT` (`POST /api/v1/employees`) and triggered with `JOINER`.
   - Active policies matching `department` and `title` determine target systems (`GITHUB`, `SLACK`, `DISCORD`, `EMAIL`) and whether approval is required.
   - Once approved (or auto-approved), outbox tasks provision each entitlement and record `ACTIVE` rows in `access_grants`.

2. **Mover (Role / Department Transfer):**
   - Employee attributes are updated (`PUT /api/v1/employees/{id}`) and triggered with `MOVER`.
   - ULO computes the entitlement diff: newly required systems are provisioned, and systems no longer authorized under the new role/department are queued for deprovisioning.

3. **Leaver (Offboarding + Residue Detection):**
   - Triggering `LEAVER` revokes all active entitlements across connected systems.
   - `ResidueController` / `ResidueService` (`POST /api/v1/residue/scan`) detects any orphaned `ACTIVE` grants on `OFFBOARDED` or expired employees so administrators can remediate residual access.
