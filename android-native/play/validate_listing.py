#!/usr/bin/env python3
"""Validate the Google Play store listing against Play's hard limits.

Play rejects a listing for reasons that are cheap to check locally: an app name
over 30 characters, a short description over 80, a full description over 4000,
or a "what's new" block over 500. It also rejects superlatives and unverifiable
claims, and GaGa has previously drifted into claiming "HD voice" and "live
location" that the build does not guarantee.

Run from the repository root:

    python3 android-native/play/validate_listing.py

Exits non-zero on any violation so it can gate a release.
"""
from __future__ import annotations

import json
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[2]
LISTING = ROOT / "android-native/play/listing.json"

# Play Console hard limits, in characters.
LIMITS = {
    "appName": 30,
    "shortDescription": 80,
    "fullDescription": 4000,
    "whatsNew": 500,
}

# Claims that are either rejected outright or are not true of the current build.
BANNED_PATTERNS = [
    (r"\b(best|#1|number one|world'?s (best|fastest|most))\b", "superlative claim"),
    (r"\b(end[- ]to[- ]end encrypt\w*|e2ee)\b", "E2EE is not implemented"),
    (r"\b(hd|high[- ]definition) (voice|video|call)", "HD quality is not guaranteed"),
    (r"\b(military[- ]grade|bank[- ]grade|unbreakable) encryption\b", "unsupported security claim"),
    (r"\b(free (money|transfers?)|send money|cash out)\b", "wallet is not a payment service"),
    (r"\b(guarantee\w*|100% (secure|private|reliable))\b", "absolute guarantee"),
]

REQUIRED = [
    "appName",
    "shortDescription",
    "fullDescription",
    "whatsNew",
    "versionName",
    "versionCode",
    "category",
    "contactEmail",
    "privacyPolicyUrl",
    "websiteUrl",
]


def fail(errors: list[str]) -> None:
    for e in errors:
        print(f"FAIL: {e}")
    sys.exit(1)


def main() -> None:
    if not LISTING.is_file():
        fail([f"missing {LISTING.relative_to(ROOT)}"])

    data = json.loads(LISTING.read_text())
    errors: list[str] = []

    for key in REQUIRED:
        if not data.get(key):
            errors.append(f"missing required field: {key}")

    for key, limit in LIMITS.items():
        value = data.get(key, "")
        if not isinstance(value, str):
            errors.append(f"{key} must be a string")
            continue
        if len(value) > limit:
            errors.append(f"{key} is {len(value)} chars, Play allows {limit}")
        if value != value.strip():
            errors.append(f"{key} has leading/trailing whitespace")

    blob = " ".join(
        str(data.get(k, "")) for k in ("appName", "shortDescription", "fullDescription", "whatsNew")
    )
    for pattern, reason in BANNED_PATTERNS:
        m = re.search(pattern, blob, re.IGNORECASE)
        if m:
            errors.append(f"banned phrase {m.group(0)!r}: {reason}")

    if data.get("versionCode") != 76:
        errors.append(
            f"versionCode is {data.get('versionCode')}, expected 76 (the 2.8.21 build)"
        )
    if data.get("versionName") != "2.8.21":
        errors.append(
            f"versionName is {data.get('versionName')!r}, expected '2.8.21'"
        )

    for url_key in ("privacyPolicyUrl", "websiteUrl"):
        url = data.get(url_key, "")
        if not url.startswith("https://"):
            errors.append(f"{url_key} must be https")

    if errors:
        fail(errors)

    print("Play listing OK")
    for key, limit in LIMITS.items():
        print(f"  {key}: {len(data[key])}/{limit} chars")
    print(f"  version: {data['versionName']} ({data['versionCode']})")


if __name__ == "__main__":
    main()
