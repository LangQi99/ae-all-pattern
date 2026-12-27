#!/usr/bin/env python3
"""Check the documentation: relative links, index completeness and README versions.

Run from anywhere: python tools/check_docs.py
Exits with 1 and one line per problem when something is wrong.
"""

import re
import sys
from pathlib import Path
from urllib.parse import unquote

ROOT = Path(__file__).resolve().parent.parent
INDEX = ROOT / "docs" / "index.md"
FENCE = re.compile(r"^(```|~~~).*?^\1", re.MULTILINE | re.DOTALL)
CODE_SPAN = re.compile(r"`[^`\n]*`")
LINK = re.compile(r"\]\(<?([^)\s>]+)>?(?:\s+\"[^\"]*\")?\)")
README_VERSION = re.compile(r"^\| (?:AE All Pattern|AE 全样板) \| ([^|]+?) \|", re.MULTILINE)


def documents():
    """README, changelog and every page below docs/."""
    yield from sorted(ROOT.glob("*.md"))
    yield from sorted((ROOT / "docs").rglob("*.md"))


def local_targets(page):
    """Pairs of (link text target, resolved path) for the relative links of a page."""
    text = CODE_SPAN.sub("", FENCE.sub("", page.read_text(encoding="utf-8")))
    for target in LINK.findall(text):
        path = unquote(target.split("#", 1)[0])
        if path and "://" not in target and not target.startswith("mailto:"):
            yield target, (page.parent / path).resolve()


def check_links():
    for page in documents():
        for target, path in local_targets(page):
            if not path.exists():
                yield f"{page.relative_to(ROOT).as_posix()}: broken link {target}"


def check_index():
    listed = {path for _, path in local_targets(INDEX)}
    for page in sorted((ROOT / "docs").rglob("*.md")):
        if page != INDEX and page.resolve() not in listed:
            yield f"{page.relative_to(ROOT).as_posix()}: not listed in docs/index.md"


def check_versions():
    properties = (ROOT / "gradle.properties").read_text(encoding="utf-8")
    version = re.search(r"^mod_version=(.+)$", properties, re.MULTILINE).group(1).strip()
    found = README_VERSION.findall((ROOT / "README.md").read_text(encoding="utf-8"))
    if len(found) != 2:
        yield f"README.md: expected an English and a Chinese version row, found {len(found)}"
    for value in found:
        if value != version:
            yield f"README.md: version {value} does not match mod_version {version}"


def main():
    sys.stdout.reconfigure(encoding="utf-8")
    problems = [*check_links(), *check_index(), *check_versions()]
    for problem in problems:
        print(problem)
    if not problems:
        print("Documentation check passed")
    return 1 if problems else 0


if __name__ == "__main__":
    sys.exit(main())
