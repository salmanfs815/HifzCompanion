#!/usr/bin/env python3
"""Shows build and test failures of the listening trial as annotations on the run."""
import glob
import re
import subprocess
import sys


def annotate(title, text):
    text = text.strip()[:4000].replace("%", "%25").replace("\r", "").replace("\n", "%0A")
    print(f"::error title={title}::{text}")


if sys.argv[1] == "--instrument":
    raw = open(sys.argv[2], encoding="utf-8", errors="replace").read()
    print(raw[-20000:])
    result = subprocess.run([sys.executable, ".github/scripts/instrument_report.py", sys.argv[2], "report.xml"], capture_output=True, text=True)
    if result.returncode:
        for name, stack in re.findall(r"^::error::(\S+) failed\n(.*?)(?=^::error|^\d+ instrumented)", result.stdout, re.S | re.M):
            annotate(name, stack)
        annotate("Instrumented tests", result.stdout[-1500:] + raw[-1500:])
    else:
        print(f"::notice title=Tests::{result.stdout.strip()}")
    sys.exit(result.returncode)

log = open(sys.argv[1], encoding="utf-8", errors="replace").read()
errors = [l for l in log.splitlines() if l.startswith("e: ") or "error:" in l.lower()]
wrong = re.search(r"\* What went wrong:(.*?)\* Try:", log, re.S)
annotate("Build", "\n".join(errors[:30]) + "\n" + (wrong.group(1) if wrong else log[-2000:]))
for report in glob.glob(f"{sys.argv[2]}/build/test-results/**/*.xml", recursive=True):
    for name, stack in re.findall(r'<testcase name="([^"]*)"[^>]*>\s*<failure message="[^"]*"[^>]*>(.*?)</failure>', open(report, encoding="utf-8").read(), re.S):
        annotate(name, stack[:1500])
for report in glob.glob(f"{sys.argv[2]}/build/reports/lint-results-debug.txt"):
    annotate("Lint", open(report, encoding="utf-8").read())
