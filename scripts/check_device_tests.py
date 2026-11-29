#!/usr/bin/env python3
"""Require each device's connected test report to contain individual test results."""

import sys
import xml.etree.ElementTree as ET
from pathlib import Path


def main(report_dir):
    reports = sorted(Path(report_dir).glob("TEST-*.xml"))
    if not reports:
        print(f"No device test reports found in {report_dir}", file=sys.stderr)
        return 1
    for report in reports:
        cases = ET.parse(report).findall(".//testcase")
        if not cases:
            print(f"{report}: no test cases reported. Check the emulator and runner logs.", file=sys.stderr)
            return 1
        skipped = sum(case.find("skipped") is not None for case in cases)
        print(f"{report.name}: {len(cases)} tests reported, {skipped} skipped.")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1]))
