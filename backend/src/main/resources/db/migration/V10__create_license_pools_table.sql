CREATE TABLE license_pools (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    target_system VARCHAR(50) NOT NULL,
    sku_name VARCHAR(150) NOT NULL,
    total_seats INT NOT NULL DEFAULT 0,
    used_seats INT NOT NULL DEFAULT 0,
    monthly_cost_cents BIGINT NOT NULL DEFAULT 0,
    currency VARCHAR(3) NOT NULL DEFAULT 'USD',
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    CONSTRAINT uq_license_system_sku UNIQUE (target_system, sku_name)
);
