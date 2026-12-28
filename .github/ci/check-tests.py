"""Reject a missing, empty, skipped-only or failed JVM test report."""
from pathlib import Path
from xml.etree import ElementTree

base = Path("native/android/app/build/test-results/testDebugUnitTest")
reports = [ElementTree.parse(f).getroot() for f in base.glob("TEST-*.xml")]
totals = {k: sum(int(s.get(k, 0)) for s in reports)
          for k in ("tests", "skipped", "errors", "failures")}
print("JVM reports", len(reports), totals)
if totals["tests"] <= totals["skipped"] or totals["failures"] or totals["errors"]:
    raise SystemExit("Missing or unsuccessful JVM tests")
