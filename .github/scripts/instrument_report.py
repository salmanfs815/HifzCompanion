#!/usr/bin/env python3
"""Turns `am instrument -r` output into a JUnit XML report and GitHub error lines.

Exits with 1 if any test failed or errored, the run crashed, or no tests ran.
"""
import sys
from xml.sax.saxutils import escape, quoteattr

raw, report = sys.argv[1], sys.argv[2]
lines = open(raw, encoding="utf-8", errors="replace").read().splitlines()

results, current, key = [], {}, None
crashed = None
for line in lines:
    if line.startswith("INSTRUMENTATION_STATUS: "):
        k, _, v = line[len("INSTRUMENTATION_STATUS: "):].partition("=")
        current[k], key = v, k
    elif line.startswith("INSTRUMENTATION_STATUS_CODE: "):
        code = int(line.split(":", 1)[1])
        if code != 1:  # 1 = started
            results.append({**current, "code": code})
        current, key = {}, None
    elif line.startswith("INSTRUMENTATION_RESULT: shortMsg=") or line.startswith("INSTRUMENTATION_FAILED"):
        crashed = line
    elif line.startswith("INSTRUMENTATION_"):
        key = None
    elif key is not None:
        current[key] += "\n" + line

# Codes: 0 ok, -1 error, -2 failure, -3 ignored, -4 assumption failure.
failed = [r for r in results if r["code"] in (-1, -2)]
with open(report, "w", encoding="utf-8") as out:
    out.write(f'<testsuite name="instrumented" tests="{len(results)}" failures="{len(failed)}">\n')
    for r in results:
        name = quoteattr(r.get("test", "?"))
        cls = quoteattr(r.get("class", "?"))
        out.write(f"  <testcase classname={cls} name={name}>")
        if r["code"] in (-1, -2):
            out.write(f"<failure>{escape(r.get('stack', ''))}</failure>")
        elif r["code"] in (-3, -4):
            out.write("<skipped/>")
        out.write("</testcase>\n")
    out.write("</testsuite>\n")

for r in failed:
    print(f"::error::{r.get('class')}.{r.get('test')} failed")
    print(r.get("stack", "")[:20000])
print(f"{len(results)} instrumented tests, {len(failed)} failed")
if crashed:
    print(f"::error::The test run crashed: {crashed}")
if failed or crashed or not results:
    sys.exit(1)
