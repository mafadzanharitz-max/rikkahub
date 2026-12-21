#!/usr/bin/env python3
"""Fail the CI job if a removed legacy identity reappears in the working tree."""
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
FORBIDDEN = b"ja" + b"cob"
SKIP_DIRS = {
    ".git", ".gradle", ".idea", ".native-build", ".venv", "venv",
    "__pycache__", "node_modules", "build",
}
matches = []
for path in ROOT.rglob("*"):
    try:
        relative = path.relative_to(ROOT)
    except ValueError:
        continue
    if any(part in SKIP_DIRS for part in relative.parts):
        continue
    if path.is_symlink() or not path.is_file():
        continue
    try:
        content = path.read_bytes()
    except OSError as error:
        print(f"Cannot inspect {relative}: {error}", file=sys.stderr)
        sys.exit(2)
    if FORBIDDEN in str(relative).encode("utf-8").lower() or FORBIDDEN in content.lower():
        matches.append(str(relative))
if matches:
    print("Forbidden legacy identity found:")
    for match in sorted(set(matches)):
        print(f" - {match}")
    sys.exit(1)
print("Repository identity scan passed: no forbidden legacy identity in the working tree.")
