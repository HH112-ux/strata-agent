#!/usr/bin/env python3
"""Enforce English-only source comments and literals for the Java baseline."""

from pathlib import Path
import os
import re
import sys

ROOT = Path(os.environ.get("STRATA_ROOT", Path.cwd()))

HAN = re.compile(r"[\u3400-\u4dbf\u4e00-\u9fff]")
errors = []
for path in sorted(ROOT.glob("platform/**/src/**/*.java")):
    for number, line in enumerate(path.read_text(encoding="utf-8").splitlines(), 1):
        if HAN.search(line):
            errors.append(f"{path}:{number}: non-English source text")
if errors:
    print("\n".join(errors), file=sys.stderr)
    sys.exit(1)
print("Java source language check passed")
