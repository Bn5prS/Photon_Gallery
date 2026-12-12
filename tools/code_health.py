#!/usr/bin/env python3
"""Report structural health metrics for the Photon Gallery codebase.

Usage:
    python3 tools/code_health.py            human readable report
    python3 tools/code_health.py --json     machine readable report

The script is dependency free and intentionally conservative. It measures
trends, it does not replace lint, tests or code review.
"""

from __future__ import annotations

import argparse
import collections
import hashlib
import json
import os
import re
import sys

SRC_ROOT = os.path.join("app", "src", "main", "java")
TEST_ROOT = os.path.join("app", "src", "test", "java")
RES_ROOT = os.path.join("app", "src", "main", "res")
DUP_WINDOW = 12

TRIVIAL_LINES = {
    "",
    "{",
    "}",
    "},",
    "})",
    ")",
    ") {",
    "};",
}


def kotlin_files() -> list[str]:
    files: list[str] = []
    for root in (SRC_ROOT, TEST_ROOT):
        for directory, _, names in os.walk(root):
            for name in names:
                if name.endswith(".kt"):
                    files.append(os.path.join(directory, name))
    return sorted(files)


def read(path: str) -> str:
    with open(path, encoding="utf-8", errors="ignore") as handle:
        return handle.read()


def normalize(line: str) -> str:
    return re.sub(r"\s+", " ", line.strip())


def duplicate_blocks(files: list[str]) -> tuple[int, dict[str, int]]:
    """Count windows of DUP_WINDOW normalized lines shared by two locations."""
    seen: dict[str, list[tuple[str, int]]] = collections.defaultdict(list)
    for path in files:
        lines = [normalize(line) for line in read(path).splitlines()]
        lines = [
            ""
            if line.startswith("import ") or line.startswith("package ")
            else line
            for line in lines
        ]
        for index in range(len(lines) - DUP_WINDOW + 1):
            window = lines[index : index + DUP_WINDOW]
            useful = [
                line
                for line in window
                if line and line not in TRIVIAL_LINES and not line.startswith("//")
            ]
            if len(useful) < DUP_WINDOW - 2:
                continue
            digest = hashlib.md5("\n".join(window).encode()).hexdigest()
            seen[digest].append((path, index + 1))

    duplicated = {digest: locations for digest, locations in seen.items() if len(locations) > 1}
    pairs: collections.Counter[tuple[str, str]] = collections.Counter()
    for locations in duplicated.values():
        involved = tuple(sorted({path for path, _ in locations}))
        if len(involved) > 1:
            pairs[involved] += 1

    top_pairs = {f"{a} | {b}": count for (a, b), count in pairs.most_common(10)}
    return len(duplicated), top_pairs


def inline_fqn(files: list[str]) -> dict[str, int]:
    patterns = {
        "com.inferno": re.compile(r"(?<![\w.])com\.inferno\.gallery\."),
        "androidx": re.compile(r"(?<![\w.])androidx\."),
        "kotlinx": re.compile(r"(?<![\w.])kotlinx\."),
        "java": re.compile(r"(?<![\w.])(?:java|javax)\."),
    }
    counts = {key: 0 for key in patterns}
    for path in files:
        for line in read(path).splitlines():
            stripped = line.lstrip()
            if (
                stripped.startswith("import ")
                or stripped.startswith("package ")
                or stripped.startswith("//")
                or stripped.startswith("*")
                or stripped.startswith("/*")
            ):
                continue
            for key, pattern in patterns.items():
                if pattern.search(line):
                    counts[key] += 1
    return counts


def import_health(files: list[str]) -> tuple[int, int]:
    unsorted_files = 0
    duplicate_lines = 0
    for path in files:
        imports = [
            line.strip()
            for line in read(path).splitlines()
            if line.startswith("import ")
        ]
        if imports != sorted(imports):
            unsorted_files += 1
        duplicate_lines += sum(
            count - 1 for count in collections.Counter(imports).values() if count > 1
        )
    return unsorted_files, duplicate_lines


def failure_health(files: list[str]) -> tuple[int, int]:
    empty_catch = re.compile(r"catch\s*\([^)]*\)\s*\{\s*\}")
    stack_trace = 0
    empty = 0
    for path in files:
        source = read(path)
        empty += len(empty_catch.findall(source))
        stack_trace += source.count("printStackTrace")
    return empty, stack_trace


def unused_private_declarations(files: list[str]) -> list[str]:
    sources = {path: read(path) for path in files}
    all_text = "\n".join(sources.values())
    declaration = re.compile(
        r"\s*(?:private|internal)\s+(?:suspend\s+)?(?:inline\s+)?"
        r"(?:val|var|fun|class|object|data class|enum class)\s+([A-Za-z0-9_]+)"
    )
    unused: list[str] = []
    for path, source in sources.items():
        for number, line in enumerate(source.splitlines(), 1):
            match = declaration.match(line)
            if not match:
                continue
            name = match.group(1)
            if len(re.findall(r"\b" + re.escape(name) + r"\b", all_text)) <= 1:
                unused.append(f"{path}:{number} {name}")
    return unused


def resource_health(files: list[str]) -> tuple[int, int]:
    corpus = "\n".join(read(path) for path in files)
    for directory, _, names in os.walk(RES_ROOT):
        if os.sep + "values" in directory:
            continue
        for name in names:
            if name.endswith(".xml"):
                corpus += read(os.path.join(directory, name))

    strings_xml = os.path.join(RES_ROOT, "values", "strings.xml")
    strings = set(re.findall(r'<string name="([^"]+)"', read(strings_xml)))
    unused_strings = {
        name
        for name in strings
        if f"R.string.{name}" not in corpus and f"@string/{name}" not in corpus
    }

    drawables: set[str] = set()
    for directory, _, names in os.walk(RES_ROOT):
        base = os.path.basename(directory)
        if base.startswith("drawable"):
            for name in names:
                drawables.add(name.split(".")[0])
    unused_drawables = {
        name
        for name in drawables
        if f"R.drawable.{name}" not in corpus and f"@drawable/{name}" not in corpus
    }
    return len(unused_strings), len(unused_drawables)


def compose_request_health(files: list[str]) -> tuple[int, int]:
    total = 0
    unremembered = 0
    for path in files:
        lines = read(path).splitlines()
        for index, line in enumerate(lines):
            if "ImageRequest.Builder" not in line:
                continue
            total += 1
            context = "\n".join(lines[max(0, index - 8) : index + 1])
            if "remember" not in context:
                unremembered += 1
    return total, unremembered


def line_health(files: list[str]) -> tuple[int, int, list[tuple[str, int]]]:
    total_lines = 0
    divider_comments = 0
    sizes: list[tuple[str, int]] = []
    for path in files:
        source = read(path)
        lines = source.count("\n") + 1
        total_lines += lines
        divider_comments += len(re.findall(r"//\s*[─═]", source))
        sizes.append((path, lines))
    sizes.sort(key=lambda item: item[1], reverse=True)
    return total_lines, divider_comments, [item for item in sizes if item[1] > 1500]


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--json", action="store_true", help="print JSON")
    args = parser.parse_args()

    if not os.path.isdir(SRC_ROOT):
        print(f"Run this script from the repository root ({SRC_ROOT} not found).", file=sys.stderr)
        return 2

    files = kotlin_files()
    total_lines, dividers, god_files = line_health(files)
    duplicate_count, duplicate_pairs = duplicate_blocks(files)
    fqn_counts = inline_fqn(files)
    unsorted_files, duplicate_imports = import_health(files)
    empty_catches, stack_traces = failure_health(files)
    unused_privates = unused_private_declarations(files)
    unused_strings, unused_drawables = resource_health(files)
    request_total, request_unremembered = compose_request_health(files)

    report = {
        "kotlin_files": len(files),
        "kotlin_lines": total_lines,
        "duplicate_blocks": duplicate_count,
        "duplicate_pairs": duplicate_pairs,
        "inline_fqn": fqn_counts,
        "inline_fqn_total": sum(fqn_counts.values()),
        "unsorted_import_files": unsorted_files,
        "duplicate_import_lines": duplicate_imports,
        "empty_catches": empty_catches,
        "print_stack_traces": stack_traces,
        "unused_private_declarations": unused_privates,
        "unused_strings": unused_strings,
        "unused_drawables": unused_drawables,
        "image_requests": request_total,
        "image_requests_unremembered": request_unremembered,
        "divider_comments": dividers,
        "files_over_1500_lines": [
            {"path": path, "lines": lines} for path, lines in god_files
        ],
    }

    if args.json:
        print(json.dumps(report, indent=2))
        return 0

    print(f"Kotlin files:                 {report['kotlin_files']}")
    print(f"Kotlin lines:                 {report['kotlin_lines']:,}")
    print(f"Duplicate {DUP_WINDOW}-line blocks:      {report['duplicate_blocks']}")
    print(f"Inline FQN references:        {report['inline_fqn_total']}")
    print(f"  by namespace:               {report['inline_fqn']}")
    print(f"Files with unsorted imports:  {report['unsorted_import_files']}")
    print(f"Duplicate import lines:       {report['duplicate_import_lines']}")
    print(f"Empty catches:                {report['empty_catches']}")
    print(f"printStackTrace calls:        {report['print_stack_traces']}")
    print(f"Unused private declarations:  {len(report['unused_private_declarations'])}")
    print(f"Unused string resources:      {report['unused_strings']}")
    print(f"Unused drawables:             {report['unused_drawables']}")
    print(f"ImageRequest.Builder uses:    {report['image_requests']}")
    print(f"  not wrapped in remember:    {report['image_requests_unremembered']}")
    print(f"Divider comments:             {report['divider_comments']}")
    print("Files over 1,500 lines:")
    for entry in report["files_over_1500_lines"]:
        print(f"  {entry['path']} ({entry['lines']:,})")
    print("Top duplicate pairs:")
    for pair, count in report["duplicate_pairs"].items():
        print(f"  {count:>3}  {pair}")

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
