# Entity-Relationship Diagram — Enterprise User Lifecycle Orchestrator

```mermaid
erDiagram
    users ||--o{ employees : "manages (manager_id)"
    users ||--o{ approval_requests : "requests (requested_by_user_id)"
    users ||--o{ approval_requests : "approves (approver_user_id)"
    employees ||--o{ approval_requests : "subject of"
    employees ||--o{ provisioning_tasks : "target of"
    approval_requests ||--o{ provisioning_tasks : "triggers"
    employees ||--o{ access_grants : "holds"
    policies ||--o{ access_grants : "governs"
    employees ||--o{ residue_findings : "associated with"

    users {
        bigint id PK
        varchar name
        varchar email UK
        varchar password_hash
        varchar role
        boolean active
        datetime created_at
        datetime updated_at
    }

    employees {
        bigint id PK
        varchar employee_code UK
        varchar full_name
        varchar email UK
        varchar department
        varchar job_title
        varchar employment_type
        bigint manager_id FK
        varchar status
        date start_date
        date end_date
        datetime created_at
        datetime updated_at
    }

    policies {
        bigint id PK
        varchar name UK
        text description
        varchar department
        varchar job_title
        varchar employment_type
        varchar target_system
        varchar entitlement_key
        boolean requires_approval
        boolean auto_revoke_on_exit
        boolean active
        int priority
        datetime created_at
        datetime updated_at
    }

    approval_requests {
        bigint id PK
        bigint employee_id FK
        bigint requested_by_user_id FK
        bigint approver_user_id FK
        varchar lifecycle_action
        varchar status
        varchar token_hash UK
        datetime token_expires_at
        text decision_reason
        datetime decided_at
        datetime created_at
        datetime updated_at
    }

    provisioning_tasks {
        bigint id PK
        bigint employee_id FK
        bigint approval_request_id FK
        varchar target_system
        varchar operation
        varchar entitlement_key
        varchar status
        int attempt_count
        int max_attempts
        varchar error_code
        varchar error_message
        datetime executed_at
        datetime created_at
        datetime updated_at
    }

    access_grants {
        bigint id PK
        bigint employee_id FK
        bigint policy_id FK
        varchar target_system
        varchar entitlement_key
        varchar external_account_id
        varchar status
        datetime granted_at
        datetime revoked_at
        datetime created_at
        datetime updated_at
    }

    audit_logs {
        bigint seq PK
        varchar actor
        varchar action
        varchar entity_type
        varchar entity_id
        longtext payload_json
        varchar prev_hash
        varchar hash
        datetime created_at
    }

    integration_configs {
        bigint id PK
        varchar system_name UK
        boolean enabled
        varchar base_url
        text config_json
        datetime last_health_check_at
        varchar health_status
        datetime created_at
        datetime updated_at
    }

    residue_findings {
        bigint id PK
        bigint employee_id FK
        varchar target_system
        varchar external_account_id
        varchar entitlement_key
        varchar severity
        varchar status
        datetime detected_at
        datetime resolved_at
        datetime created_at
        datetime updated_at
    }

    license_pools {
        bigint id PK
        varchar target_system
        varchar sku_name
        int total_seats
        int used_seats
        bigint monthly_cost_cents
        varchar currency
        datetime created_at
        datetime updated_at
    }
```
