"""Listet die Ergebnisse der Gerätetests und schlägt fehl, wenn weniger Tests liefen als erwartet."""

import sys
import xml.etree.ElementTree as ElementTree
from pathlib import Path

expected = int(sys.argv[1])
passed = 0
failed = 0
reports = [path for module in ("app", "e2e") for path in Path(module, "build/outputs/androidTest-results").rglob("TEST-*.xml")]
for report in sorted(reports):
    for case in ElementTree.parse(report).getroot().iter("testcase"):
        broken = any(case.find(tag) is not None for tag in ("failure", "error", "skipped"))
        failed += broken
        passed += not broken
        print(f"{'FEHLT ' if broken else 'OK    '} {case.get('classname')}.{case.get('name')} ({case.get('time')} s)")
print(f"{passed} bestanden, {failed} nicht bestanden, mindestens {expected} erwartet")
sys.exit(0 if failed == 0 and passed >= expected else 1)
