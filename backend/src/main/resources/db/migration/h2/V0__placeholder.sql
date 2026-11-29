-- H2 placeholder migration for local profile
-- Actual MySQL migrations are in db/migration/
-- This file exists so H2 Flyway doesn't fail with no migrations
CREATE TABLE IF NOT EXISTS flyway_placeholder (
    id INT PRIMARY KEY
);
