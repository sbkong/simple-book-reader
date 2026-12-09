#!/usr/bin/env python3
"""CRAP scores for any JVM language (Kotlin, Java) from a JaCoCo XML report.

CRAP = CC^2 * (1 - coverage)^3 + CC
  CC       = JaCoCo COMPLEXITY counter (missed + covered) for the method
  coverage = JaCoCo INSTRUCTION counter, covered / (missed + covered)

Usage:
  python3 crap_jacoco.py [report.xml] [--threshold 10] [--top 20]
                         [--changed] [--exclude REGEX]

Default report paths (first one found):
  build/reports/jacoco/test/jacocoTestReport.xml   (Gradle)
  target/site/jacoco/jacoco.xml                    (Maven)

Exit 0 when every method is at or under the threshold, 2 when one is over,
1 when no report is found.
"""
import argparse
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

DEFAULT_REPORTS = [
    "build/reports/jacoco/test/jacocoTestReport.xml",
    "target/site/jacoco/jacoco.xml",
]
# Compiler-generated or not worth scoring: static init, default-arg bridges.
DEFAULT_EXCLUDE = r"^<clinit>$|\$default$"
# Source files a tool writes for us, which nobody here can simplify or test into shape.
# Room generates one *_Impl.kt per database and DAO. Decided by the owner on 2026-12-09.
GENERATED_SOURCES = r"_Impl\.kt$"


def counter(element, kind):
    for c in element.findall("counter"):
        if c.get("type") == kind:
            return int(c.get("missed")), int(c.get("covered"))
    return 0, 0


def crap(cc, coverage):
    return cc * cc * (1 - coverage) ** 3 + cc


def changed_files():
    try:
        out = subprocess.run(
            ["git", "diff", "--name-only", "HEAD"],
            capture_output=True, text=True, check=True,
        ).stdout
        untracked = subprocess.run(
            ["git", "ls-files", "--others", "--exclude-standard"],
            capture_output=True, text=True, check=True,
        ).stdout
    except (OSError, subprocess.CalledProcessError):
        return None
    return {Path(p).name for p in (out + untracked).split() if p.endswith((".kt", ".java"))}


def scores(report, exclude, only_files):
    root = ET.parse(report).getroot()
    generated = re.compile(GENERATED_SOURCES)
    for package in root.iter("package"):
        for cls in package.findall("class"):
            source = cls.get("sourcefilename") or ""
            if only_files is not None and source not in only_files:
                continue
            if generated.search(source):
                continue
            class_name = cls.get("name").replace("/", ".")
            for method in cls.findall("method"):
                name = method.get("name")
                if exclude.search(name):
                    continue
                cc_missed, cc_covered = counter(method, "COMPLEXITY")
                cc = cc_missed + cc_covered
                missed, covered = counter(method, "INSTRUCTION")
                total = missed + covered
                coverage = covered / total if total else 0.0
                yield {
                    "name": f"{class_name}.{name}",
                    "source": f"{source}:{method.get('line', '?')}",
                    "cc": cc,
                    "coverage": coverage,
                    "crap": crap(cc, coverage),
                }


def main(argv=None):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("report", nargs="?")
    parser.add_argument("--threshold", type=float, default=10.0)
    parser.add_argument("--top", type=int, default=20)
    parser.add_argument("--changed", action="store_true",
                        help="only classes whose .kt/.java file changed vs HEAD")
    parser.add_argument("--exclude", default=DEFAULT_EXCLUDE,
                        help="regex of method names to skip")
    args = parser.parse_args(argv)

    report = args.report or next((p for p in DEFAULT_REPORTS if Path(p).exists()), None)
    if not report or not Path(report).exists():
        print("No JaCoCo XML report found. Run: ./gradlew test jacocoTestReport", file=sys.stderr)
        return 1

    only = changed_files() if args.changed else None
    rows = sorted(scores(report, re.compile(args.exclude), only),
                  key=lambda r: r["crap"], reverse=True)
    over = [r for r in rows if r["crap"] > args.threshold]

    print(f"{'CRAP':>7} {'CC':>4} {'COV':>5}  METHOD  (SOURCE)")
    for r in rows[: args.top]:
        flag = "!" if r["crap"] > args.threshold else " "
        print(f"{r['crap']:7.1f} {r['cc']:4d} {r['coverage']:5.0%}{flag} {r['name']}  ({r['source']})")
    print(f"\n{len(rows)} methods, {len(over)} over CRAP {args.threshold:g}")
    return 2 if over else 0


if __name__ == "__main__":
    sys.exit(main())
