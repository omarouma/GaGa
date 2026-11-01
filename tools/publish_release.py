#!/usr/bin/env python3
"""Publish a GaGa Android release atomically across every first-party surface.

Historically the version number had to be edited by hand in five places
(app-updates/android.json, four firebase.json redirects, index.html,
download.html, and the SHA256SUMS file). Forgetting one produced exactly the
kind of drift that makes the in-app updater offer a build the website does not
serve. This script makes the release registry the single source of truth and
rewrites every consumer from it.

Usage
-----
  # 1. Inspect what would change (default: dry run, writes nothing)
  python3 tools/publish_release.py \
      --apk ../release-2.8.21/GaGa-2.8.21-release.apk \
      --version-name 2.8.21 --version-code 76 \
      --storage-base https://<project>.supabase.co/storage/v1/object/public/gaga-app-releases/2.8.21 \
      --release-notes "Group calls, group roles and invite links."

  # 2. Apply
  python3 tools/publish_release.py ... --apply

The APK is hashed locally, so the published sha256/sizeBytes always describe the
exact bytes that were uploaded. Optionally pass --apksigner to assert that the
APK is signed with an allowed certificate before anything is rewritten.
"""

from __future__ import annotations

import argparse
import datetime as _dt
import hashlib
import json
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
PUBLIC = os.path.join(ROOT, "hosting", "public")
FEED = os.path.join(PUBLIC, "app-updates", "android.json")
FIREBASE = os.path.join(ROOT, "firebase.json")
INDEX = os.path.join(PUBLIC, "index.html")
DOWNLOAD = os.path.join(PUBLIC, "download.html")


def sha256_of(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def human_mb(n: int) -> str:
    """Decimal megabytes, matching the Play Store listing convention."""
    return f"{n / 1_000_000:.1f} MB"


def apk_cert_sha256(apk: str, apksigner: str) -> str | None:
    """Return the signing certificate SHA-256 (uppercase, colon separated)."""
    try:
        out = subprocess.run(
            [apksigner, "verify", "--print-certs", apk],
            capture_output=True, text=True, check=True,
        ).stdout
    except (OSError, subprocess.CalledProcessError) as exc:
        print(f"  ! apksigner failed: {exc}", file=sys.stderr)
        return None
    m = re.search(r"SHA-256 digest:\s*([0-9a-fA-F:]+)", out)
    return m.group(1).upper() if m else None


def rewrite_feed(apk: str, name: str, code: int, storage_base: str,
                 notes: str, published_at: str, minimum: int) -> tuple[str, str]:
    base = storage_base.rstrip("/")
    apk_name = os.path.basename(apk)
    feed = {
        "schemaVersion": 1,
        "packageName": "gagachat.app",
        "latestVersionCode": code,
        "latestVersionName": name,
        "minimumSupportedVersionCode": minimum,
        "publishedAt": published_at,
        "releaseNotes": notes,
        "channels": {
            "apk": {
                "versionCode": code,
                "url": f"{base}/{apk_name}",
                "sha256": sha256_of(apk),
                "sizeBytes": os.path.getsize(apk),
            },
            "play": {
                "versionCode": 0,
                "url": "https://play.google.com/store/apps/details?id=gagachat.app",
            },
        },
    }
    return json.dumps(feed, indent=2) + "\n", feed["channels"]["apk"]["sha256"]


def rewrite_firebase(text: str, storage_base: str, apk_name: str) -> str:
    """Point every versioned redirect at the new storage folder."""
    folder = storage_base.rstrip("/").rsplit("/", 1)[-1]
    text = re.sub(r"(gaga-app-releases/)[^/\"']+(/[^\"']*?\.apk)",
                  rf"\g<1>{folder}\g<2>", text)
    text = re.sub(r"(gaga-app-releases/)[^/\"']+(/SHA256SUMS\.txt)",
                  rf"\g<1>{folder}\g<2>", text)
    text = re.sub(r"(gaga-app-releases/[^/\"']+/)[^/\"']+\.apk",
                  rf"\g<1>{apk_name}", text)
    return text


def rewrite_index(text: str, name: str, code: int) -> str:
    # Preserve whatever spacing the JSON-LD block uses (pretty or compact).
    text = re.sub(r'("softwareVersion"\s*:\s*)"[^"]*"', rf'\g<1>"{name}"', text)
    text = re.sub(r"Version\s+\d+(?:\.\d+)+\s*\(build\s+\d+\)",
                  f"Version {name} (build {code})", text)
    return text


def rewrite_download(text: str, name: str, code: int, notes: str,
                     sha: str, size: int, apk_name: str) -> str:
    text = re.sub(r"Version\s+\d+(?:\.\d+)+\s*\(build\s+\d+\)",
                  f"Version {name} (build {code})", text)
    text = re.sub(r"<span><b>\d+(?:\.\d+)?\s*MB</b></span>",
                  f"<span><b>{human_mb(size)}</b></span>", text)
    if notes:
        text = re.sub(
            r'(<p style="margin:14px 0 6px;font-size:\.86rem;color:var\(--muted\)">\s*)(.*?)(<br\s*/?>)',
            lambda m: m.group(1) + notes + m.group(3),
            text, flags=re.S,
        )
    text = re.sub(r"(sha256sum\s+)\S+", rf"\g<1>{apk_name}", text)
    text = re.sub(r"(#\s*)[0-9a-f]{64}", rf"\g<1>{sha}", text)
    return text


def main() -> int:
    p = argparse.ArgumentParser(description=__doc__,
                                formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("--apk", required=True, help="Path to the signed release APK")
    p.add_argument("--version-name", required=True)
    p.add_argument("--version-code", required=True, type=int)
    p.add_argument("--storage-base", required=True,
                   help="Supabase public folder URL that will hold this build")
    p.add_argument("--release-notes", default="")
    p.add_argument("--minimum-supported", type=int, default=0)
    p.add_argument("--published-at", default=None)
    p.add_argument("--apksigner", default=os.environ.get("APKSIGNER"))
    p.add_argument("--allow-cert", action="append", default=[],
                   help="Allowed signing cert SHA-256 (repeatable)")
    p.add_argument("--apply", action="store_true", help="Write changes (default: dry run)")
    args = p.parse_args()

    if not os.path.isfile(args.apk):
        print(f"error: APK not found: {args.apk}", file=sys.stderr)
        return 2

    published_at = args.published_at or _dt.datetime.now(_dt.timezone.utc).isoformat()
    apk_name = os.path.basename(args.apk)
    size = os.path.getsize(args.apk)
    sha = sha256_of(args.apk)

    print(f"APK        : {args.apk}")
    print(f"version    : {args.version_name} (build {args.version_code})")
    print(f"size       : {size} bytes ({human_mb(size)})")
    print(f"sha256     : {sha}")
    print(f"storage    : {args.storage_base.rstrip('/')}/{apk_name}")

    if args.apksigner and args.allow_cert:
        cert = apk_cert_sha256(args.apk, args.apksigner)
        print(f"cert sha256: {cert}")
        allowed = {c.upper() for c in args.allow_cert}
        if cert is None:
            print("error: could not read signing certificate", file=sys.stderr)
            return 3
        if cert not in allowed:
            print("error: APK is signed with an unexpected certificate.", file=sys.stderr)
            print("       expected one of:", ", ".join(sorted(allowed)), file=sys.stderr)
            return 3
        print("cert       : OK (matches an allowed fingerprint)")

    feed_text, _ = rewrite_feed(args.apk, args.version_name, args.version_code,
                                args.storage_base, args.release_notes,
                                published_at, args.minimum_supported)

    edits: list[tuple[str, str, str]] = []
    for path, fn in (
        (FEED, lambda t: feed_text),
        (FIREBASE, lambda t: rewrite_firebase(t, args.storage_base, apk_name)),
        (INDEX, lambda t: rewrite_index(t, args.version_name, args.version_code)),
        (DOWNLOAD, lambda t: rewrite_download(t, args.version_name, args.version_code,
                                              args.release_notes or "", sha, size, apk_name)),
    ):
        with open(path, "r", encoding="utf-8") as fh:
            old = fh.read()
        new = fn(old)
        edits.append((path, old, new))
        print(f"{'updated' if new != old else 'unchanged'}: {os.path.relpath(path, ROOT)}")

    if not args.apply:
        print("\n(dry run - nothing written. Re-run with --apply to publish.)")
        return 0

    for path, old, new in edits:
        if new != old:
            tmp = path + ".tmp"
            with open(tmp, "w", encoding="utf-8") as fh:
                fh.write(new)
            os.replace(tmp, path)

    print("\nDone. Next steps:")
    print(f"  1. Upload {apk_name} to the storage folder above.")
    print("  2. Upload the matching SHA256SUMS.txt.")
    print("  3. firebase deploy --only hosting")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
