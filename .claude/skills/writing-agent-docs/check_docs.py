#!/usr/bin/env python3
"""Check the repo's agent docs. Run from the repo root. Exit code 1 on any finding."""
import glob
import os
import re
import sys

ROOT = os.getcwd()
findings = []


def anchors(path):
    out = set()
    in_code = False
    for line in open(path, encoding="utf-8"):
        if line.startswith("```"):
            in_code = not in_code
        m = None if in_code else re.match(r"#+\s+(.*)", line)
        if m:
            text = re.sub(r"[^\w\- ]", "", m.group(1).strip().lower())
            out.add(text.replace(" ", "-"))
    return out


md_files = [f for f in glob.glob("**/*.md", recursive=True) + glob.glob(".claude/**/*.md", recursive=True)
            if not f.startswith(".git/")]
for f in sorted(set(md_files)):
    text = open(f, encoding="utf-8").read()
    for m in re.finditer(r"\]\(([^)\s]+)\)", text):
        url = m.group(1)
        if url.startswith(("http://", "https://", "mailto:")):
            continue
        path, _, anchor = url.partition("#")
        target = os.path.normpath(os.path.join(os.path.dirname(f), path)) if path else f
        if not os.path.exists(target):
            findings.append(f"{f}: broken link {url}")
        elif anchor and target.endswith(".md") and anchor not in anchors(target):
            findings.append(f"{f}: missing anchor {url}")
    for m in re.finditer(r"`(docs/[^`<*]+)`", text):
        p = m.group(1).rstrip("/")
        if "benchmarks" not in p and not os.path.exists(p):
            findings.append(f"{f}: path does not exist {p}")

for f in sorted(glob.glob("docs/**/*.md", recursive=True)):
    text = open(f, encoding="utf-8").read()
    head = text.split("\n## ", 1)[0]
    for label in ("**Read when:**", "**Covers:**", "**Not here:**"):
        if label not in head:
            findings.append(f"{f}: header line {label} missing")
    if re.search(r"\.claude/|\bskills?\b", text, re.I):
        findings.append(f"{f}: mentions skills; docs never say where skills live")
    if re.search(r"^\*[A-Z][a-z]{2} \d{1,2}, \d{4}\*$", text, re.M):
        findings.append(f"{f}: date line; docs carry no dates")
    if f != "docs/plan.md" and re.search(r"^#+ .*open questions", text, re.I | re.M):
        findings.append(f"{f}: open questions belong in docs/plan.md")

for line in findings:
    print(line)
print(f"{len(findings)} findings")
sys.exit(1 if findings else 0)
