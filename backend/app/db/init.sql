-- AetherBMS PostgreSQL 16 + TimescaleDB Initialization Script
-- Single application database for relational entities and time-series telemetry.

CREATE EXTENSION IF NOT EXISTS timescaledb;

CREATE TABLE IF NOT EXISTS telemetry (
    time TIMESTAMPTZ NOT NULL,
    point_id TEXT NOT NULL,
    value DOUBLE PRECISION NOT NULL,
    quality TEXT NOT NULL DEFAULT 'ok',
    PRIMARY KEY (time, point_id)
);

SELECT create_hypertable('telemetry', 'time', if_not_exists => TRUE);

CREATE INDEX IF NOT EXISTS ix_telemetry_point_time
    ON telemetry (point_id, time DESC);

CREATE MATERIALIZED VIEW IF NOT EXISTS telemetry_5m
WITH (timescaledb.continuous) AS
SELECT
    time_bucket('5 minutes', time) AS bucket,
    point_id,
    AVG(value) AS avg_value,
    MIN(value) AS min_value,
    MAX(value) AS max_value,
    LAST(value, time) AS last_value
FROM telemetry
GROUP BY bucket, point_id
WITH NO DATA;

SELECT add_continuous_aggregate_policy(
    'telemetry_5m',
    start_offset => INTERVAL '7 days',
    end_offset => INTERVAL '5 minutes',
    schedule_interval => INTERVAL '5 minutes',
    if_not_exists => TRUE
);
