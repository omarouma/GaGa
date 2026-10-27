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

    def test_old_registry_is_not_advanced_without_a_new_signed_binary(self):
        import json
        manifest = json.loads(
            (ROOT / "hosting/public/app-updates/android.json").read_text()
        )
        # This PR is a prerequisite, not a release operation. In particular,
        # no new 2.8.20 link should go live before the approved key is restored.
        self.assertEqual(manifest["latestVersionName"], "2.8.14")
        self.assertEqual(manifest["latestVersionCode"], 69)


if __name__ == "__main__":
    unittest.main()
