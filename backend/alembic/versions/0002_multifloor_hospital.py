"""Add floors hierarchy and multi-floor indexing to spaces, equipment, and points."""

from __future__ import annotations

from alembic import op
import sqlalchemy as sa
from sqlalchemy.dialects import postgresql

revision = "0002_multifloor_hospital"
down_revision = "0001_initial_schema"
branch_labels = None
depends_on = None


def _json_type() -> sa.JSON:
    return sa.JSON().with_variant(postgresql.JSONB(), "postgresql")


def upgrade() -> None:
    op.create_table(
        "floors",
        sa.Column("code", sa.String(16), primary_key=True),
        sa.Column("site_id", sa.String(64), sa.ForeignKey("sites.id", ondelete="CASCADE"), nullable=False),
        sa.Column("sort_order", sa.Integer(), nullable=False, server_default="1"),
        sa.Column("name", sa.String(128), nullable=False),
        sa.Column("floor_type", sa.String(32), nullable=False, server_default="clinical"),
        sa.Column("power_kw_point_id", sa.String(64), nullable=True),
        sa.Column("ikw_per_tr_point_id", sa.String(64), nullable=True),
        sa.Column("design_load_kw", sa.Double(), nullable=False, server_default="50.0"),
    )
    op.create_index("ix_floors_site_id", "floors", ["site_id"])

    op.add_column("spaces", sa.Column("floor_code", sa.String(16), nullable=False, server_default="1F"))
    op.add_column("spaces", sa.Column("metadata_json", _json_type(), nullable=False, server_default="{}"))
    op.create_index("ix_spaces_floor_code", "spaces", ["floor_code"])

    op.add_column("equipment", sa.Column("floor_code", sa.String(16), nullable=False, server_default="1F"))
    op.add_column("equipment", sa.Column("subsystem", sa.String(64), nullable=False, server_default="hvac"))
    op.add_column("equipment", sa.Column("metadata_json", _json_type(), nullable=False, server_default="{}"))
    op.create_index("ix_equipment_floor_code", "equipment", ["floor_code"])

    op.add_column("points", sa.Column("floor_code", sa.String(16), nullable=False, server_default="1F"))
    op.add_column("points", sa.Column("category", sa.String(64), nullable=False, server_default="telemetry"))
    op.create_index("ix_points_floor_code", "points", ["floor_code"])


def downgrade() -> None:
    op.drop_index("ix_points_floor_code", table_name="points")
    op.drop_column("points", "category")
    op.drop_column("points", "floor_code")

    op.drop_index("ix_equipment_floor_code", table_name="equipment")
    op.drop_column("equipment", "metadata_json")
    op.drop_column("equipment", "subsystem")
    op.drop_column("equipment", "floor_code")

    op.drop_index("ix_spaces_floor_code", table_name="spaces")
    op.drop_column("spaces", "metadata_json")
    op.drop_column("spaces", "floor_code")

    op.drop_index("ix_floors_site_id", table_name="floors")
    op.drop_table("floors")
