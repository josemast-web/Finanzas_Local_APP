#!/usr/bin/env python3
"""Fail closed when a release APK declares network permissions."""
from __future__ import annotations

import argparse
from pathlib import Path
import re
import subprocess
import sys

FORBIDDEN = {"android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE"}


def inspect_permissions(text: str) -> set[str]:
    if not re.search(r"^package:\s", text, flags=re.MULTILINE):
        raise ValueError("UNRECOGNIZED_AAPT2_OUTPUT")
    permissions: set[str] = set()
    for line in text.splitlines():
        stripped = line.strip()
        if stripped.startswith(("uses-permission", "permission:")):
            match = re.fullmatch(
                r"(?:uses-permission(?:-sdk-(?:[0-9]+|m))?|permission):\s+name=['\"]([^'\"]+)['\"](?:\s+.*)?",
                stripped,
            )
            # aapt2 prints declared <permission> elements as "permission: <name>" (no name= attribute).
            declared = re.fullmatch(r"permission:\s+([A-Za-z_][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+)", stripped)
            if match:
                permissions.add(match.group(1))
            elif declared:
                permissions.add(declared.group(1))
            else:
                raise ValueError("UNPARSED_PERMISSION_LINE")
    return permissions



def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--aapt2", type=Path, required=True)
    parser.add_argument("--apk", type=Path, required=True)
    args = parser.parse_args()
    if not args.aapt2.is_file() or not args.apk.is_file():
        print("ERROR: AAPT2 and APK must be existing files.", file=sys.stderr)
        return 2
    try:
        result = subprocess.run(
            [str(args.aapt2.resolve()), "dump", "permissions", str(args.apk.resolve())],
            check=True, capture_output=True, text=True, timeout=60,
        )
        permissions = inspect_permissions(result.stdout)
        if FORBIDDEN.intersection(permissions):
            print("ERROR: Forbidden network permission found.", file=sys.stderr)
            return 1
        print("PASS: No forbidden network permission in the inspected APK.")
        return 0
    except (OSError, ValueError, subprocess.SubprocessError):
        print("ERROR: APK inspection failed. Release is blocked.", file=sys.stderr)
        return 1


if __name__ == "__main__":
    raise SystemExit(main())
