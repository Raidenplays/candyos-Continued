#!/usr/bin/env python3
"""Print the Updater entry for a CandyOS build as JSON.

Usage: candyos-ota-entry.py <flashable.zip> <build.prop> <download-url>

The entry is LineageOS 24's Updater API (v2) format - one element of the
list it fetches from lineage.updater.uri:

    {"datetime": ..., "type": ..., "version": ...,
     "files": [{"filename", "sha256", "size", "url", "os_sdk_level",
                "os_patch_level", "ota_property_files"}]}

datetime must equal the build's ro.build.date.utc (the Updater offers only
builds newer than the one installed), type must equal ro.lineage.releasetype,
and os_sdk_level must be set or the Updater treats the build as older than
the installed Android. ota_property_files (from the package's own OTA
metadata) lets A/B devices such as the FP4 stream the update instead of
downloading it first.
"""
import hashlib
import json
import os
import sys
import zipfile


def read_props(path):
    props = {}
    with open(path, encoding="utf-8", errors="replace") as f:
        for line in f:
            line = line.strip()
            if line and not line.startswith("#") and "=" in line:
                key, value = line.split("=", 1)
                props[key] = value
    return props


def read_metadata(zip_path):
    """key=value lines of the package's META-INF/com/android/metadata."""
    with zipfile.ZipFile(zip_path) as z:
        try:
            text = z.read("META-INF/com/android/metadata").decode()
        except KeyError:
            return {}
    meta = {}
    for line in text.splitlines():
        if "=" in line:
            key, value = line.split("=", 1)
            meta[key] = value
    return meta


def sha256(path):
    digest = hashlib.sha256()
    with open(path, "rb") as f:
        for block in iter(lambda: f.read(1 << 20), b""):
            digest.update(block)
    return digest.hexdigest()


def main():
    if len(sys.argv) != 4:
        sys.exit(__doc__)
    zip_path, prop_path, url = sys.argv[1:]
    props = read_props(prop_path)
    # Lineage's own properties (ro.lineage.build.version, releasetype) live
    # in another partition's build.prop on the FP4 (system_ext or product),
    # beside system/; fill in from those.
    out = os.path.dirname(os.path.dirname(os.path.abspath(prop_path)))
    for part in ("system_ext", "product", "vendor"):
        extra = os.path.join(out, part, "etc", "build.prop")
        if not os.path.exists(extra):
            extra = os.path.join(out, part, "build.prop")
        if os.path.exists(extra):
            for key, value in read_props(extra).items():
                props.setdefault(key, value)
    meta = read_metadata(zip_path)

    datetime = int(props.get("ro.build.date.utc") or meta.get("post-timestamp") or 0)
    if not datetime:
        sys.exit("candyos-ota-entry: no ro.build.date.utc in " + prop_path)
    sdk = int(props.get("ro.build.version.sdk") or meta.get("post-sdk-level") or 0)
    if not sdk:
        sys.exit("candyos-ota-entry: no ro.build.version.sdk in " + prop_path)

    entry = {
        "datetime": datetime,
        "type": props.get("ro.lineage.releasetype", "UNOFFICIAL").lower(),
        "version": props.get("ro.lineage.build.version", ""),
        "files": [{
            "filename": os.path.basename(zip_path),
            "sha256": sha256(zip_path),
            "size": os.path.getsize(zip_path),
            "url": url,
            "os_sdk_level": sdk,
            "os_patch_level": props.get("ro.build.version.security_patch")
                              or meta.get("post-security-patch-level"),
        }],
    }
    if meta.get("ota-property-files"):
        entry["files"][0]["ota_property_files"] = meta["ota-property-files"]
    print(json.dumps(entry, indent=2))


if __name__ == "__main__":
    main()
