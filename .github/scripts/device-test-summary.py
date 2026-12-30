"""Listet die Ergebnisse der Gerätetests und schlägt fehl, wenn weniger Tests liefen als erwartet."""

import sys
import xml.etree.ElementTree as ElementTree
from pathlib import Path

MAX_LINES = 120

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
        for tag in ("failure", "error"):
            for problem in case.findall(tag):
                # Von der Aufrufkette zählen nur die Meldungen und die eigenen Stellen.
                lines = (problem.text or problem.get("message") or "").splitlines()
                own = [line for line in lines if not line.startswith("\tat ") or "app.oneos" in line]
                print("".join(f"         {line}\n" for line in own[:MAX_LINES]), end="")
print(f"{passed} bestanden, {failed} nicht bestanden, mindestens {expected} erwartet")
sys.exit(0 if failed == 0 and passed >= expected else 1)
