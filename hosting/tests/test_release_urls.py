"""Guard future Firebase-hosted GaGa release links after the repository rename.

The already published 2.8.14 registry intentionally remains unchanged; this
test exercises only publication tooling for new, verified signed releases.
"""
import pathlib
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
NEW_REPOSITORY = "omarouma/GaGa"
OLD_REPOSITORY = "omarouma/app"


class FirebaseReleasePathsTest(unittest.TestCase):
    def test_future_release_publishers_use_current_repository(self):
        paths = [
            ROOT / "hosting/prepare_android_release.py",
            ROOT / "hosting/deploy_verified_release.py",
            ROOT / "hosting/release_upload.ts",
            ROOT / ".github/workflows/publish-signed-android.yml",
        ]
        for path in paths:
            with self.subTest(path=path.name):
                data = path.read_text()
                self.assertIn(NEW_REPOSITORY + "/releases/download", data)
                self.assertNotIn(OLD_REPOSITORY + "/releases/download", data)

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
        self.assertRegex(version, r"^\\d+\\.\\d+\\.\\d+$")
        self.assertEqual(channel["versionCode"], manifest["latestVersionCode"])
        self.assertIn(f"/android-{version}/GaGa-{version}-release.apk", channel["url"])
        self.assertTrue(re.fullmatch(r"[0-9a-f]{64}", channel["sha256"]))


if __name__ == "__main__":
    unittest.main()
