#!/usr/bin/env python3
"""Reject hardcoded connection strings and machine paths in runtime inputs."""

from pathlib import Path
import re
import subprocess
import sys

CONNECTION = re.compile(r"(?:jdbc:postgresql|redis)://(?!placeholder\.invalid)", re.IGNORECASE)
COMPOSE_POSTGRES = "jdbc:postgresql://postgres:5432/${STRATA_POSTGRES_DB:-strata}"
ABSOLUTE_PATH = re.compile(r"/(?:Users|home|opt)/[A-Za-z0-9._-]+/")
SKIP = {".env.example", "scripts/check_hardcoded_config.py"}
errors = []
files = subprocess.check_output(["git", "ls-files", "-co", "--exclude-standard"], text=True).splitlines()
for name in files:
    path = Path(name)
    if name in SKIP or not path.is_file() or path.stat().st_size > 1_000_000:
        continue
    if not (name.startswith(("platform/", "scripts/", "db/")) or path.suffix in {".yml", ".yaml"} or path.name == "Dockerfile"):
        continue
    try:
        lines = path.read_text(encoding="utf-8").splitlines()
    except UnicodeDecodeError:
        continue
    for number, line in enumerate(lines, 1):
        # Compose service DNS is container-local, not a machine-specific endpoint.
        candidate = (
            line.replace(COMPOSE_POSTGRES, "jdbc:postgresql://placeholder.invalid/")
            if name == "docker-compose.yml"
            else line
        )
        if CONNECTION.search(candidate) or ABSOLUTE_PATH.search(line):
            errors.append(f"{name}:{number}: hardcoded connection string or machine path")
if errors:
    print("\n".join(errors), file=sys.stderr)
    sys.exit(1)
print("Hardcoded configuration scan passed")
