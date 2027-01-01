#!/usr/bin/env python3
# Copyright (C) 2027 The CandyOS Project. Licensed under the Apache License, Version 2.0.
"""Fail when a privileged CandyOS app asks for a signature|privileged permission that
no privapp-permissions allowlist grants it.

LineageOS sets ro.control_privapp_permissions=enforce, so such an app stops the phone
from booting: PackageManager refuses to start and system_server dies before it can log
anything (FP4 builds #22 and #28, CM11's clock and SCHEDULE_EXACT_ALARM).

Usage: candyos-check-privapp.py <lineage-tree> [apps-dir]
"""
import glob
import os
import re
import sys

tree = sys.argv[1]
apps_dir = sys.argv[2] if len(sys.argv) > 2 else os.path.join(
    os.path.dirname(os.path.abspath(__file__)), "..", "apps")

PERM = re.compile(r'<permission\s[^>]*?android:name="([^"]+)"[^>]*?>', re.S)

def read(path):
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            return f.read()
    except OSError:
        return ""

# protection level of every platform / LineageOS permission
prot = {}
manifests = [os.path.join(tree, "frameworks/base/core/res/AndroidManifest.xml")]
manifests += glob.glob(os.path.join(tree, "lineage-sdk/**/AndroidManifest.xml"), recursive=True)
for m in manifests:
    for hit in PERM.finditer(read(m)):
        lvl = re.search(r'protectionLevel="([^"]+)"', hit.group(0))
        prot[hit.group(1)] = lvl.group(1) if lvl else "normal"
if not prot:
    sys.exit("candyos-check-privapp: no framework manifest under %s" % tree)

# every allowlist the build could install
allow_files = glob.glob(os.path.join(tree, "frameworks/base/data/etc/*.xml"))
allow_files += glob.glob(os.path.join(tree, "packages/apps/*/*.xml"))
allow_files += glob.glob(os.path.join(tree, "packages/apps/*/*/*.xml"))
allow_files += glob.glob(os.path.join(tree, "vendor/lineage/**/*.xml"), recursive=True)
allow_files += glob.glob(os.path.join(apps_dir, "**/*.xml"), recursive=True)
allowed = {}
for f in allow_files:
    s = read(f)
    if "privapp-permissions" not in s:
        continue
    for pkg, body in re.findall(r'<privapp-permissions\s+package="([^"]+)"\s*>(.*?)</privapp-permissions>',
                                s, re.S):
        allowed.setdefault(pkg, set()).update(re.findall(r'<permission\s+name="([^"]+)"', body))

bad = 0
for bp in sorted(glob.glob(os.path.join(apps_dir, "*/Android.bp"))):
    if not re.search(r"privileged:\s*true", read(bp)):
        continue
    app = os.path.dirname(bp)
    man = read(os.path.join(app, "AndroidManifest.xml"))
    pkg = re.search(r'package="([^"]+)"', man)
    if not pkg:
        continue
    pkg = pkg.group(1)
    # an overrideable package name (e.g. the Updater's rename) keeps the manifest name here
    ren = re.search(r'--rename-manifest-package[",\s]+([\w.]+)', read(bp))
    names = {pkg, ren.group(1)} if ren else {pkg}
    wanted = set(re.findall(r'<uses-permission[^>]*android:name="([^"]+)"', man))
    have = set().union(*(allowed.get(n, set()) for n in names))
    for p in sorted(wanted):
        if "privileged" in prot.get(p, "") and p not in have:
            print("candyos-check-privapp: %s (%s) asks for %s (%s) but no privapp-permissions "
                  "allowlist grants it; the phone would not boot"
                  % (os.path.basename(app), pkg, p, prot[p]))
            bad += 1
if bad:
    sys.exit(1)
print("candyos-check-privapp: every privileged app's privileged permissions are allowlisted")
