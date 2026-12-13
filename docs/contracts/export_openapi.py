"""Export or verify AetherBMS FastAPI OpenAPI specification without live DB or MQTT."""

from __future__ import annotations

import argparse
import json
import os
import sys
from pathlib import Path

ROOT_DIR = Path(__file__).resolve().parents[2]
BACKEND_DIR = ROOT_DIR / "backend"
DEFAULT_OUT = Path(__file__).with_name("openapi.json")

if str(BACKEND_DIR) not in sys.path:
    sys.path.insert(0, str(BACKEND_DIR))

os.environ.setdefault("MQTT_ENABLED", "false")
os.environ.setdefault("DATABASE_URL", "sqlite+aiosqlite:///:memory:")


def generate_openapi_spec() -> str:
    """Instantiate FastAPI application and serialize deterministic OpenAPI JSON."""
    from app.core.config import get_settings
    from app.main import create_app

    get_settings.cache_clear()
    app = create_app()
    schema = app.openapi()
    return json.dumps(schema, indent=2, sort_keys=True) + "\n"


def main() -> int:
    parser = argparse.ArgumentParser(description="Export or validate docs/contracts/openapi.json")
    parser.add_argument("--out", type=Path, default=DEFAULT_OUT)
    parser.add_argument(
        "--check",
        action="store_true",
        help="Fail with exit code 1 if openapi.json differs from FastAPI app schema.",
    )
    args = parser.parse_args()

    rendered = generate_openapi_spec()
    if args.check:
        if not args.out.exists():
            print(f"ERROR: {args.out} does not exist. Run without --check to generate.", file=sys.stderr)
            return 1
        existing = args.out.read_text(encoding="utf-8")
        if existing != rendered:
            print(
                f"ERROR: {args.out} is out of date with FastAPI app routes/schemas. "
                f"Regenerate with: python docs/contracts/export_openapi.py",
                file=sys.stderr,
            )
            return 1
        print(f"OK: {args.out} matches FastAPI OpenAPI schema.")
        return 0

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(rendered, encoding="utf-8")
    print(f"Wrote OpenAPI schema to {args.out}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
