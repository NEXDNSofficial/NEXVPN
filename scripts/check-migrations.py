#!/usr/bin/env python3
"""Apply the complete D1 migration chain to SQLite and verify upgrade preservation."""
from pathlib import Path
import sqlite3

root = Path(__file__).resolve().parents[1]
migration_dir = root / "migrations"
db = sqlite3.connect(":memory:")

migrations = sorted(migration_dir.glob("*.sql"))
if not migrations:
    raise SystemExit("No migrations found")

for migration in migrations:
    db.executescript(migration.read_text(encoding="utf-8"))
    if migration.name == "0009_config_plan_access.sql":
        db.execute(
            """INSERT INTO subscriptions
               (code_hash, plan, duration_months, created_at, code_ciphertext, bonus_months)
               VALUES (?, ?, ?, ?, ?, ?)""",
            ("migration-test-hash", "NEX_4G_PREMIUM", 3, 123, "encrypted-test-code", 2),
        )
        db.execute(
            """INSERT INTO managed_json_configs
               (id, account_slot, label, config, enabled, created_at, minimum_plan)
               VALUES (?, ?, ?, ?, ?, ?, ?)""",
            ("migration-test-json", 1, "test", "encrypted-json", 1, 456, "NEX_5G_ULTIMATE"),
        )

row = db.execute(
    """SELECT plan, duration_months, created_at, code_ciphertext, bonus_months
       FROM subscriptions WHERE code_hash = ?""",
    ("migration-test-hash",),
).fetchone()
assert row == ("NEX_4G_PREMIUM", 3, 123, "encrypted-test-code", 2), row

plan_sql = db.execute(
    "SELECT sql FROM sqlite_master WHERE type='table' AND name='subscriptions'"
).fetchone()[0]
assert "NEX_3G_FREE" in plan_sql, plan_sql

json_columns = {
    row[1] for row in db.execute("PRAGMA table_info(managed_json_configs)").fetchall()
}
assert "minimum_plan" not in json_columns, json_columns

json_row = db.execute(
    "SELECT config FROM managed_json_configs WHERE id = ?",
    ("migration-test-json",),
).fetchone()
assert json_row == ("encrypted-json",), json_row

print(f"PASS: {len(migrations)} migrations applied; existing subscription data preserved; JSON configs shared across plans.")
