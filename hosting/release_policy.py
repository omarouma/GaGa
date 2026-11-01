"""Validate immutable GaGa artifacts without granting trust to arbitrary URLs."""
import re
from urllib.parse import urlparse

REPOSITORY = "omarouma/GaGa"
RELEASE_HOST = "fcjgbbmfqdkucfpqjxae.supabase.co"

# Hosts that serve the artifact to an anonymous visitor. The GitHub repository
# is PRIVATE, so `github.com/<repo>/releases/download/...` returns 404 for
# anyone who is not signed in. GitHub Releases remain a useful internal archive
# (and `validate_artifact_url` still accepts them), but the *public* download
# manifest must never point there or every user would get a broken link.
PUBLIC_RELEASE_HOSTS = frozenset({RELEASE_HOST})


def validate_public_artifact_url(url, version, extension):
    """Like validate_artifact_url, but only for anonymously reachable hosts."""
    validate_artifact_url(url, version, extension)
    if urlparse(url).hostname not in PUBLIC_RELEASE_HOSTS:
        raise ValueError(
            "Public download URL must be served from a host reachable without "
            "authentication (GitHub Releases are private for this repository)"
        )
    return url


def validate_artifact_url(url, version, extension):
    if not isinstance(version, str) or not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+", version):
        raise ValueError("Invalid release version")
    if extension not in ("apk", "aab"):
        raise ValueError("Invalid artifact type")
    parsed = urlparse(url)
    tag = "android" if extension == "apk" else "bundle"
    filename = f"GaGa-{version}-release.{extension}"
    allowed = {
        ("github.com", f"/{REPOSITORY}/releases/download/{tag}-{version}/{filename}"),
        (RELEASE_HOST, f"/storage/v1/object/public/gaga-app-releases/{version}/{filename}"),
    }
    if (parsed.scheme != "https" or parsed.netloc != parsed.hostname
            or parsed.query or parsed.fragment
            or (parsed.hostname, parsed.path) not in allowed):
        raise ValueError("Artifact URL is not an approved immutable release path")
    return url


def validate_manifest(manifest):
    if manifest.get("packageName") != "gagachat.app":
        raise ValueError("Android package mismatch")
    version, code = manifest["latestVersionName"], manifest["latestVersionCode"]
    if type(code) is not int or code <= 0:
        raise ValueError("Invalid Android version code")
    apk = manifest["channels"]["apk"]
    if apk.get("versionCode") != code:
        raise ValueError("APK channel version mismatch")
    for extension, artifact in [("apk", apk), ("aab", manifest.get("artifacts", {}).get("aab"))]:
        if artifact is None:
            continue
        validate_public_artifact_url(artifact["url"], version, extension)
        if not re.fullmatch(r"[0-9a-f]{64}", artifact.get("sha256", "")):
            raise ValueError("Invalid artifact checksum")
        if type(artifact.get("sizeBytes")) is not int or artifact["sizeBytes"] <= 0:
            raise ValueError("Invalid artifact size")
    return manifest
