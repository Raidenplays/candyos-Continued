#!/usr/bin/env python3
# Copyright (C) 2027 The CandyOS Project. Licensed under the Apache License, Version 2.0.
"""Write a CandyOS build's changelog (Markdown) for its GitHub release, which the
Updater shows under "Changelog".

Usage: candyos-changelog.py <build-number> <device> [previous-commit] [this-commit]

1. docs/changelog.md, the section "## Build <N>" if there is one: the written,
   user-facing changelog.
2. Otherwise the commits since the previous published build (GitHub compare API;
   the build checkout is shallow), without merges and build-only fixes.
"""
import json
import os
import re
import subprocess
import sys

here = os.path.dirname(os.path.abspath(__file__))
num, device = sys.argv[1], sys.argv[2]
prev = sys.argv[3] if len(sys.argv) > 3 else ""
cur = sys.argv[4] if len(sys.argv) > 4 else ""
repo = os.environ.get("CANDYOS_REPO", "Raidenplays/candyos-Continued")

out = ["## CandyOS build %s" % num, ""]

written = ""
try:
    text = open(os.path.join(here, "..", "docs", "changelog.md"), encoding="utf-8").read()
    m = re.search(r"^## Build %s\b.*?\n(.*?)(?=^## |\Z)" % re.escape(num), text, re.S | re.M)
    if m:
        written = m.group(1).strip()
except OSError:
    pass

if written:
    out.append(written)
elif prev and cur and prev != cur:
    try:
        data = json.loads(subprocess.run(
            ["gh", "api", "repos/%s/compare/%s...%s" % (repo, prev, cur)],
            check=True, capture_output=True, text=True).stdout)
        subjects = []
        for c in data.get("commits", []):
            if len(c.get("parents", [])) > 1:
                continue
            s = c["commit"]["message"].splitlines()[0].strip()
            if re.search(r"\b(fix build|build #?\d+|run #?\d+)\b", s, re.I):
                continue
            if s and s not in subjects:
                subjects.append(s)
        out += ["- " + s for s in subjects[-60:]] or ["- Small fixes"]
    except (subprocess.CalledProcessError, ValueError, KeyError):
        out.append("- See the commits on GitHub for this build's changes.")
else:
    out.append("- First build in this update channel.")

out += ["", "## Installing",
        "- On a phone running CandyOS: Settings > System updates.",
        "- First install: flash dtbo.img and recovery.img from this page, then sideload "
        "the zip in CandyOS Recovery (docs/install-webusb.md)."]
print("\n".join(out))
