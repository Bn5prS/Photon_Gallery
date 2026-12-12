#!/usr/bin/env python3
"""Replace inline fully-qualified Kotlin names with imports.

One-time cleanup helper. It rewrites references such as
`androidx.compose.material3.AlertDialog` into `AlertDialog` plus an import.
Comment lines, string literals and existing imports are left alone. Ambiguous
simple names are skipped and must be cleaned up by hand.

Usage:
    python3 tools/inline_fqn.py --dry-run
    python3 tools/inline_fqn.py
"""

from __future__ import annotations

import argparse
import collections
import os
import re
import sys

ROOTS = ("app/src/main/java", "app/src/test/java")
FQN = re.compile(
    r"(?<![\w.])((?:com\.inferno\.gallery|androidx|kotlinx|java|javax)"
    r"(?:\.[A-Za-z_][A-Za-z0-9_]*)+)"
)
IMPORT = re.compile(r"^import\s+([A-Za-z0-9_.]+)(?:\s+as\s+(\w+))?\s*$")
DECLARATION = re.compile(
    r"\b(?:class|object|interface|typealias|enum\s+class)\s+([A-Za-z0-9_]+)"
)


def kotlin_files() -> list[str]:
    files: list[str] = []
    for root in ROOTS:
        for directory, _, names in os.walk(root):
            for name in names:
                if name.endswith(".kt"):
                    files.append(os.path.join(directory, name))
    return sorted(files)


def mask_strings(line: str) -> str:
    masked = list(line)
    quote = None
    escaped = False
    for index, char in enumerate(line):
        if quote:
            masked[index] = " "
            if escaped:
                escaped = False
            elif char == "\\":
                escaped = True
            elif char == quote:
                masked[index] = " "
                quote = None
        elif char in "\"'":
            quote = char
            masked[index] = " "
    return "".join(masked)


def import_target(fqn: str) -> tuple[str, str]:
    segments = fqn.split(".")
    for index in range(1, len(segments)):
        if segments[index][:1].isupper():
            path = ".".join(segments[: index + 1])
            suffix = segments[index + 1 :]
            replacement = segments[index] + ("." + ".".join(suffix) if suffix else "")
            return path, replacement
    return fqn, segments[-1]


def process(path: str, dry_run: bool) -> tuple[int, list[str]]:
    source = open(path, encoding="utf-8").read()
    lines = source.split("\n")
    package_match = next(
        (line for line in lines if line.startswith("package ")), ""
    )
    package = package_match.removeprefix("package ").strip()

    imports: dict[str, str] = {}
    for index, line in enumerate(lines):
        match = IMPORT.match(line)
        if match:
            imports[match.group(2) or match.group(1).rsplit(".", 1)[-1]] = match.group(1)

    declared = set(DECLARATION.findall(source))
    added: dict[str, str] = {}
    skipped: list[str] = []
    changes = 0

    for line_index, raw in enumerate(lines):
        stripped = raw.lstrip()
        if (
            not raw.strip()
            or stripped.startswith("//")
            or stripped.startswith("*")
            or stripped.startswith("/*")
            or stripped.startswith("import ")
            or stripped.startswith("package ")
            or raw.strip() == "}"
        ):
            continue

        masked = mask_strings(raw)
        matches = list(FQN.finditer(masked))
        if not matches:
            continue

        new_line = raw
        for match in reversed(matches):
            fqn = match.group(1)
            target, replacement = import_target(fqn)
            simple = replacement.split(".")[0]

            if simple in declared:
                skipped.append(f"{path}:{line_index + 1} {fqn} (declared in file)")
                continue
            existing = imports.get(simple)
            if existing is not None and existing != target:
                skipped.append(
                    f"{path}:{line_index + 1} {fqn} (already imports {existing})"
                )
                continue
            if simple in added and added[simple] != target:
                skipped.append(
                    f"{path}:{line_index + 1} {fqn} (conflicts with {added[simple]})"
                )
                continue

            if target.rsplit(".", 1)[0] != package:
                added[simple] = target
            start, end = match.span(1)
            new_line = new_line[:start] + replacement + new_line[end:]
            changes += 1
        lines[line_index] = new_line

    if not changes:
        return 0, skipped

    new_imports = [
        f"import {target}"
        for simple, target in sorted(added.items())
        if simple not in imports
    ]
    if new_imports:
        last_import = max(
            (index for index, line in enumerate(lines) if line.startswith("import ")),
            default=None,
        )
        if last_import is not None:
            lines[last_import + 1 : last_import + 1] = new_imports
        else:
            package_index = next(
                index for index, line in enumerate(lines) if line.startswith("package ")
            )
            lines[package_index + 1 : package_index + 1] = [""] + new_imports
    if not dry_run:
        open(path, "w", encoding="utf-8").write("\n".join(lines))
    return changes, skipped


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--dry-run", action="store_true")
    args = parser.parse_args()

    total = 0
    all_skipped: list[str] = []
    for path in kotlin_files():
        changes, skipped = process(path, args.dry_run)
        total += changes
        all_skipped.extend(skipped)

    print(f"Replaced {total} fully-qualified references.")
    if all_skipped:
        print(f"Skipped {len(all_skipped)} ambiguous references:")
        for line in all_skipped[:80]:
            print("  " + line)
        if len(all_skipped) > 80:
            print(f"  ... and {len(all_skipped) - 80} more")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
