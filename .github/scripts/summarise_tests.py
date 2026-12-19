#!/usr/bin/env python3
"""Count the unit test results from the JUnit XML files Gradle writes.

Usage: summarise_tests.py RESULTS_DIR OUT_FILE
Prints a short summary (counts and the names of failing tests, no failure text) and writes it to OUT_FILE.
Exits 1 when no result files were found or any test failed or errored.
"""
import glob
import os
import sys
import xml.etree.ElementTree as ET


def main() -> int:
    results_dir, out_path = sys.argv[1], sys.argv[2]
    files = sorted(glob.glob(os.path.join(results_dir, "*.xml")))
    tests = failures = errors = skipped = 0
    failing = []
    for path in files:
        root = ET.parse(path).getroot()
        suites = [root] if root.tag == "testsuite" else root.findall("testsuite")
        for suite in suites:
            tests += int(suite.get("tests", 0))
            failures += int(suite.get("failures", 0))
            errors += int(suite.get("errors", 0))
            skipped += int(suite.get("skipped", 0))
            for case in suite.findall("testcase"):
                for kind in ("failure", "error"):
                    if case.find(kind) is not None:
                        failing.append(f"{suite.get('name')}.{case.get('name')} ({kind})")

    lines = []
    if not files:
        lines.append("No unit test result files were found. The tests did not run.")
    else:
        passed = tests - failures - errors - skipped
        lines.append(f"Unit tests: {tests} run, {passed} passed, {failures + errors} failed, {skipped} skipped.")
        lines.append(f"Result files read: {len(files)}.")
        for name in failing:
            lines.append(f"FAILED: {name}")
    text = "\n".join(lines) + "\n"
    os.makedirs(os.path.dirname(os.path.abspath(out_path)), exist_ok=True)
    with open(out_path, "w", encoding="utf-8") as handle:
        handle.write(text)
    print(text, end="")
    return 0 if files and not failing else 1


if __name__ == "__main__":
    sys.exit(main())
