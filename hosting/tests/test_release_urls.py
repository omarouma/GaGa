"""Guard approved versioned artifact locations and the live release registry."""
import pathlib
import sys
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
NEW_REPOSITORY = "omarouma/GaGa"
OLD_REPOSITORY = "omarouma/app"
sys.path.insert(0, str(ROOT / "hosting"))
from release_policy import (
    validate_manifest,
    validate_artifact_url,
    validate_public_artifact_url,
)


class FirebaseReleasePathsTest(unittest.TestCase):
    def test_future_release_publishers_use_current_repository(self):
        # Files that publish to the (private) GitHub Releases archive.
        paths = [
            ROOT / "hosting/prepare_android_release.py",
            ROOT / "hosting/release_upload.ts",
            ROOT / ".github/workflows/publish-signed-android.yml",
        ]
        for path in paths:
            with self.subTest(path=path.name):
                data = path.read_text()
                self.assertIn(NEW_REPOSITORY + "/releases/download", data)
                self.assertNotIn(OLD_REPOSITORY + "/releases/download", data)

    def test_hosting_deploy_uses_the_public_bucket_not_github(self):
        # The hosting deploy verifies the manifest, which must reference a host
        # reachable without authentication. GitHub Releases are private here.
        data = (ROOT / "hosting/deploy_verified_release.py").read_text()
        self.assertNotIn(NEW_REPOSITORY + "/releases/download", data)
        self.assertIn("validate_manifest", data)

    def test_only_a_verified_manifest_change_auto_runs_release_publisher(self):
        workflow = (ROOT / ".github/workflows/publish-signed-android.yml").read_text()
        self.assertIn("'hosting/public/app-updates/android.json'", workflow)
        # Editing the workflow must never accidentally re-publish the obsolete
        # previous manifest. A manual workflow dispatch remains available.
        self.assertNotIn("- '.github/workflows/publish-signed-android.yml'", workflow)
        self.assertIn("workflow_dispatch:", workflow)

    def test_update_registry_references_an_immutable_versioned_asset(self):
        import json
        import re
        manifest = json.loads(
            (ROOT / "hosting/public/app-updates/android.json").read_text()
        )
        version = manifest["latestVersionName"]
        channel = manifest["channels"]["apk"]
        self.assertRegex(version, r"^\d+\.\d+\.\d+$")
        self.assertEqual(channel["versionCode"], manifest["latestVersionCode"])
        validate_manifest(manifest)
        self.assertTrue(re.fullmatch(r"[0-9a-f]{64}", channel["sha256"]))

    def test_release_paths_cannot_redirect_to_another_project_or_version(self):
        version = "2.8.20"
        good = "https://fcjgbbmfqdkucfpqjxae.supabase.co/storage/v1/object/public/gaga-app-releases/2.8.20/GaGa-2.8.20-release.apk"
        self.assertEqual(validate_artifact_url(good, version, "apk"), good)
        for bad in [good.replace("2.8.20/", "2.8.19/"), good.replace("fcjgbbmfqdkucfpqjxae", "anotherproject"), good + "?redirect=https://example.com", good.replace("https://", "http://"), good.replace(".co/", ".co:443/"), good.replace("https://", "https://user@")]:
            with self.subTest(url=bad), self.assertRaises(ValueError):
                validate_artifact_url(bad, version, "apk")

    def test_apk_only_manifest_preserves_the_independent_play_channel(self):
        import copy
        import json
        manifest = json.loads((ROOT / "hosting/public/app-updates/android.json").read_text())
        apk_only = copy.deepcopy(manifest)
        apk_only.pop("artifacts", None)
        validate_manifest(apk_only)
        self.assertEqual(apk_only["channels"]["play"], manifest["channels"]["play"])

    def test_manifest_rejects_wrong_package_channel_or_integrity_data(self):
        import copy
        import json
        manifest = json.loads((ROOT / "hosting/public/app-updates/android.json").read_text())
        mutations = [lambda m: m.update(packageName="other.app"), lambda m: m["channels"]["apk"].update(versionCode=1), lambda m: m["channels"]["apk"].update(sha256="bad"), lambda m: m["channels"]["apk"].update(sizeBytes=0)]
        for mutate in mutations:
            broken = copy.deepcopy(manifest)
            mutate(broken)
            with self.assertRaises(ValueError):
                validate_manifest(broken)


class PublicDownloadHostTest(unittest.TestCase):
    """The repository is private, so GitHub Release links are not public."""

    VERSION = "2.8.20"
    GITHUB = (
        "https://github.com/omarouma/GaGa/releases/download/"
        "android-2.8.20/GaGa-2.8.20-release.apk"
    )
    SUPABASE = (
        "https://fcjgbbmfqdkucfpqjxae.supabase.co/storage/v1/object/public/"
        "gaga-app-releases/2.8.20/GaGa-2.8.20-release.apk"
    )

    def test_github_release_link_is_a_valid_archive_url(self):
        self.assertEqual(
            validate_artifact_url(self.GITHUB, self.VERSION, "apk"), self.GITHUB
        )

    def test_github_release_link_is_rejected_for_public_download(self):
        with self.assertRaises(ValueError):
            validate_public_artifact_url(self.GITHUB, self.VERSION, "apk")

    def test_supabase_link_is_accepted_for_public_download(self):
        self.assertEqual(
            validate_public_artifact_url(self.SUPABASE, self.VERSION, "apk"),
            self.SUPABASE,
        )

    def test_manifest_cannot_point_at_a_private_github_release(self):
        import copy
        import json

        manifest = json.loads(
            (ROOT / "hosting/public/app-updates/android.json").read_text()
        )
        broken = copy.deepcopy(manifest)
        broken["channels"]["apk"]["url"] = self.GITHUB
        with self.assertRaises(ValueError):
            validate_manifest(broken)


if __name__ == "__main__":
    unittest.main()
