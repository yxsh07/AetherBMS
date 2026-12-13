"""Initial AetherBMS schema with TimescaleDB hypertable and 5-minute continuous aggregate."""

from __future__ import annotations

from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql

revision = "0001_initial_schema"
down_revision = None
branch_labels = None
depends_on = None


def _json_type() -> sa.JSON:
    return sa.JSON().with_variant(postgresql.JSONB(), "postgresql")


def upgrade() -> None:
    bind = op.get_bind()
    is_pg = bind.dialect.name == "postgresql"

    if is_pg:
        op.execute("CREATE EXTENSION IF NOT EXISTS timescaledb;")

    op.create_table(
        "users",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("email", sa.String(255), nullable=False, unique=True),
        sa.Column("full_name", sa.String(128), nullable=False),
        sa.Column("password_hash", sa.String(255), nullable=False),
        sa.Column("pin_hash", sa.String(255), nullable=False),
        sa.Column("role", sa.String(32), nullable=False),
        sa.Column("site_scope", sa.String(64), nullable=False),
        sa.Column("is_active", sa.Boolean(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_users_email", "users", ["email"])

    op.create_table(
        "sites",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("name", sa.String(255), nullable=False),
        sa.Column("floor_label", sa.String(128), nullable=False),
        sa.Column("timezone", sa.String(64), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )

    op.create_table(
        "spaces",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("site_id", sa.String(64), sa.ForeignKey("sites.id", ondelete="CASCADE"), nullable=False),
        sa.Column("boptest_zone_id", sa.String(64), nullable=False),
        sa.Column("code", sa.String(64), nullable=False),
        sa.Column("name", sa.String(128), nullable=False),
        sa.Column("clinical_class", sa.String(64), nullable=False),
        sa.Column("ashrae_standard", sa.String(255), nullable=False),
        sa.Column("temp_min", sa.Double(), nullable=False),
        sa.Column("temp_max", sa.Double(), nullable=False),
        sa.Column("rh_min", sa.Double(), nullable=False),
        sa.Column("rh_max", sa.Double(), nullable=False),
        sa.Column("min_ach", sa.Double(), nullable=False),
        sa.Column("target_pressure_pa", sa.Double(), nullable=False),
    )
    op.create_index("ix_spaces_site_id", "spaces", ["site_id"])

    op.create_table(
        "equipment",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("site_id", sa.String(64), sa.ForeignKey("sites.id", ondelete="CASCADE"), nullable=False),
        sa.Column("space_id", sa.String(64), sa.ForeignKey("spaces.id", ondelete="SET NULL"), nullable=True),
        sa.Column("name", sa.String(128), nullable=False),
        sa.Column("brick_class", sa.String(128), nullable=False),
        sa.Column("haystack_tags", _json_type(), nullable=False),
        sa.Column("floor_x", sa.Double(), nullable=False),
        sa.Column("floor_y", sa.Double(), nullable=False),
        sa.Column("qr_code", sa.String(128), nullable=False, unique=True),
        sa.Column("status", sa.String(32), nullable=False),
        sa.Column("rated_cop", sa.Double(), nullable=False),
    )
    op.create_index("ix_equipment_site_id", "equipment", ["site_id"])
    op.create_index("ix_equipment_space_id", "equipment", ["space_id"])

    op.create_table(
        "equipment_edges",
        sa.Column("id", sa.Integer(), primary_key=True, autoincrement=True),
        sa.Column("parent_equip_id", sa.String(64), sa.ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False),
        sa.Column("child_equip_id", sa.String(64), sa.ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False),
        sa.Column("relation", sa.String(32), nullable=False),
        sa.UniqueConstraint("parent_equip_id", "child_equip_id", "relation", name="uq_equipment_edge"),
    )
    op.create_index("ix_equipment_edges_parent", "equipment_edges", ["parent_equip_id"])
    op.create_index("ix_equipment_edges_child", "equipment_edges", ["child_equip_id"])

    op.create_table(
        "points",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("equip_id", sa.String(64), sa.ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False),
        sa.Column("label", sa.String(128), nullable=False),
        sa.Column("source_tag", sa.String(128), nullable=False, unique=True),
        sa.Column("unit", sa.String(32), nullable=False),
        sa.Column("min_val", sa.Double(), nullable=False),
        sa.Column("max_val", sa.Double(), nullable=False),
        sa.Column("step_val", sa.Double(), nullable=False),
        sa.Column("is_writable", sa.Boolean(), nullable=False),
        sa.Column("priority_array", _json_type(), nullable=False),
        sa.Column("relinquish_default", sa.Double(), nullable=False),
        sa.Column("active_priority", sa.Integer(), nullable=False),
        sa.Column("p8_expires_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("cur_val", sa.Double(), nullable=False),
        sa.Column("cur_status", sa.String(32), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_points_equip_id", "points", ["equip_id"])
    op.create_index("ix_points_p8_expires_at", "points", ["p8_expires_at"])

    op.create_table(
        "alarms",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("equip_id", sa.String(64), sa.ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False),
        sa.Column("point_id", sa.String(64), sa.ForeignKey("points.id", ondelete="SET NULL"), nullable=True),
        sa.Column("priority", sa.String(8), nullable=False),
        sa.Column("title", sa.String(255), nullable=False),
        sa.Column("subsystem", sa.String(128), nullable=False),
        sa.Column("measured_value", sa.String(64), nullable=False),
        sa.Column("limit_value", sa.String(64), nullable=False),
        sa.Column("root_cause_alarm_id", sa.String(64), sa.ForeignKey("alarms.id", ondelete="SET NULL"), nullable=True),
        sa.Column("suppressed", sa.Boolean(), nullable=False),
        sa.Column("is_acknowledged", sa.Boolean(), nullable=False),
        sa.Column("acknowledged_by", sa.String(128), nullable=True),
        sa.Column("acknowledged_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("is_active", sa.Boolean(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("resolved_at", sa.DateTime(timezone=True), nullable=True),
    )
    op.create_index("ix_alarms_equip_id", "alarms", ["equip_id"])
    op.create_index("ix_alarms_root_cause", "alarms", ["root_cause_alarm_id"])

    op.create_table(
        "work_orders",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("asset_id", sa.String(64), sa.ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False),
        sa.Column("linked_alarm_id", sa.String(64), sa.ForeignKey("alarms.id", ondelete="SET NULL"), nullable=True),
        sa.Column("title", sa.String(255), nullable=False),
        sa.Column("description", sa.Text(), nullable=False),
        sa.Column("severity", sa.String(32), nullable=False),
        sa.Column("assignee", sa.String(128), nullable=False),
        sa.Column("status", sa.String(32), nullable=False),
        sa.Column("created_by_role", sa.String(64), nullable=False),
        sa.Column("photo_attachment_ref", sa.String(255), nullable=True),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
        sa.Column("updated_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_work_orders_asset_id", "work_orders", ["asset_id"])

    op.create_table(
        "pm_logs",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("checklist_id", sa.String(64), nullable=False),
        sa.Column("asset_id", sa.String(64), sa.ForeignKey("equipment.id", ondelete="CASCADE"), nullable=False),
        sa.Column("chws_temp_c", sa.Double(), nullable=False),
        sa.Column("chwr_temp_c", sa.Double(), nullable=False),
        sa.Column("approach_temp_c", sa.Double(), nullable=False),
        sa.Column("filter_delta_p_pa", sa.Integer(), nullable=False),
        sa.Column("checks", _json_type(), nullable=False),
        sa.Column("signed_by_role", sa.String(64), nullable=False),
        sa.Column("signed_by_user_id", sa.String(64), sa.ForeignKey("users.id", ondelete="SET NULL"), nullable=True),
        sa.Column("signed_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_pm_logs_asset_id", "pm_logs", ["asset_id"])

    op.create_table(
        "attendance_logs",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("user_id", sa.String(64), sa.ForeignKey("users.id", ondelete="SET NULL"), nullable=True),
        sa.Column("operator_role", sa.String(64), nullable=False),
        sa.Column("action", sa.String(32), nullable=False),
        sa.Column("geofence_label", sa.String(255), nullable=False),
        sa.Column("gps_accuracy_m", sa.Integer(), nullable=False),
        sa.Column("recorded_at", sa.DateTime(timezone=True), nullable=False),
    )

    op.create_table(
        "audit_logs",
        sa.Column("id", sa.String(64), primary_key=True),
        sa.Column("actor_user_id", sa.String(64), nullable=True),
        sa.Column("actor_email", sa.String(255), nullable=False),
        sa.Column("actor_role", sa.String(64), nullable=False),
        sa.Column("asset_id", sa.String(64), nullable=False),
        sa.Column("point_id", sa.String(64), nullable=True),
        sa.Column("action", sa.String(64), nullable=False),
        sa.Column("priority_level", sa.Integer(), nullable=True),
        sa.Column("previous_value", sa.Double(), nullable=True),
        sa.Column("new_value", sa.Double(), nullable=True),
        sa.Column("expires_at", sa.DateTime(timezone=True), nullable=True),
        sa.Column("reason", sa.Text(), nullable=False),
        sa.Column("created_at", sa.DateTime(timezone=True), nullable=False),
    )
    op.create_index("ix_audit_logs_asset_id", "audit_logs", ["asset_id"])
    op.create_index("ix_audit_logs_point_id", "audit_logs", ["point_id"])
    op.create_index("ix_audit_logs_created_at", "audit_logs", ["created_at"])

    inspector = sa.inspect(bind)
    if not inspector.has_table("telemetry"):
        op.create_table(
            "telemetry",
            sa.Column("time", sa.DateTime(timezone=True), primary_key=True),
            sa.Column("point_id", sa.String(64), primary_key=True),
            sa.Column("value", sa.Double(), nullable=False),
            sa.Column("quality", sa.String(32), nullable=False),
        )
        op.create_index("ix_telemetry_point_time", "telemetry", ["point_id", "time"])

    if is_pg:
        op.execute("SELECT create_hypertable('telemetry', 'time', if_not_exists => TRUE);")
        op.execute(
            """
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
            """
        )
        op.execute(
            """
            SELECT add_continuous_aggregate_policy(
                'telemetry_5m',
                start_offset => INTERVAL '7 days',
                end_offset   => INTERVAL '5 minutes',
                schedule_interval => INTERVAL '5 minutes',
                if_not_exists => TRUE
            );
            """
        )


def downgrade() -> None:
    bind = op.get_bind()
    if bind.dialect.name == "postgresql":
        op.execute("DROP MATERIALIZED VIEW IF EXISTS telemetry_5m;")
    op.drop_table("telemetry")
    op.drop_table("audit_logs")
    op.drop_table("attendance_logs")
    op.drop_table("pm_logs")
    op.drop_table("work_orders")
    op.drop_table("alarms")
    op.drop_table("points")
    op.drop_table("equipment_edges")
    op.drop_table("equipment")
    op.drop_table("spaces")
    op.drop_table("sites")
    op.drop_table("users")
