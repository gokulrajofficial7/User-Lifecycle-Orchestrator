# Employee Access Request Workflow

Employees authenticate into the role-isolated **Employee Self-Service Portal** (`/employee/*`) to discover catalog resources, request new access, track pending approvals, and manage their own grants.

## Self-Service Flow

1. **Catalog Discovery:**
   - Employees view available enterprise systems and entitlements on `/employee/request-access` (`GET /api/v1/employee/catalog`).
2. **Submit Request:**
   - Submitting a request (`POST /api/v1/employee/access-requests`) creates a `PENDING` `ApprovalRequest` scoped to the employee's manager and `HR_ADMIN`, plus an in-app notification.
3. **Withdraw Pending Request:**
   - While an `ApprovalRequest` is still `PENDING`, the employee can withdraw it (`POST /api/v1/employee/access-requests/{id}/withdraw`) before any provisioning occurs.
4. **Manager / HR_ADMIN Decision:**
   - Authorized `MANAGER` (direct reports only) or `HR_ADMIN` approves or rejects the request (`POST /api/v1/approvals/{id}/approve` or `/reject`).
   - Approval creates an `AccessGrant` and enqueues a `ProvisioningTask` in the transactional outbox.
5. **Decline Unprovisioned Approved Access:**
   - If an approved grant has not yet been provisioned, the employee can decline it before connector execution completes.
6. **Request Removal of Active Access:**
   - For an `ACTIVE` grant, the employee can request removal (`POST /api/v1/employee/grants/{id}/request-removal`), routing a removal approval workflow handled by `GrantRemovalApprovalHandler`.
