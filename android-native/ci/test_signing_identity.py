"""Regression tests for the GaGa release identity gate.

These tests run without an Android SDK. They lock in the invariants that the
2.8.22 and 2.8.24 builds violated: one production identity, registered with
Firebase, and never a throwaway certificate.
"""
from __future__ import annotations

import json
import unittest
from pathlib import Path

import verify_apk_identity as gate

ROOT = Path(__file__).resolve().parents[1]


class RegistryTests(unittest.TestCase):
    def setUp(self) -> None:
        self.registry = gate.load_json(gate.DEFAULT_REGISTRY)

    def test_registry_is_valid(self) -> None:
        lines = gate.validate_registry(self.registry)
        self.assertTrue(any("registry OK" in line for line in lines))

    def test_active_identity_matches_both_pin_files(self) -> None:
        identity = gate.active_identity(self.registry)
        for pin_path in (gate.RELEASE_PIN, gate.DIRECT_PIN):
            pin = gate.load_json(pin_path)
            self.assertEqual(gate._norm(pin["sha256"]), gate._norm(identity["sha256"]), pin_path.name)
            self.assertEqual(gate._norm(pin["sha1"]), gate._norm(identity["sha1"]), pin_path.name)

    def test_active_signing_sha1_is_registered_with_firebase(self) -> None:
        identity = gate.active_identity(self.registry)
        self.assertIn(gate._norm(identity["sha1"]), gate.firebase_oauth_sha1s())

    def test_throwaway_certificates_are_never_active(self) -> None:
        active = gate._norm(gate.active_identity(self.registry)["sha256"])
        rejected = {gate._norm(c["sha256"]) for c in self.registry["rejected_candidates"]}
        self.assertNotIn(active, rejected)
        # The two known bad builds must stay documented.
        self.assertIn(
            "1fcdeb9fc47a0642a794232f78e84696936b3ebac472046d57f480d284fa60a3", rejected
        )
        self.assertIn(
            "4f23340f7a22cb6c26e4efda653fa57c1af2d976b6f830d1927848c4c2806230", rejected
        )

    def test_phantom_pin_is_gone(self) -> None:
        pin = gate.load_json(gate.RELEASE_PIN)
        self.assertNotEqual(gate._norm(pin["sha256"]), "a51b9841779b2bcfd655a46904ca7735355414f2b0842d690981bf68d62020e9")

    def test_unverified_active_channel_is_rejected(self) -> None:
        broken = json.loads(json.dumps(self.registry))
        broken["channels"]["production"]["status"] = "pending"
        with self.assertRaises(gate.IdentityError):
            gate.active_identity(broken)

    def test_unregistered_sha1_is_rejected(self) -> None:
        broken = json.loads(json.dumps(self.registry))
        broken["channels"]["production"]["sha1"] = "0" * 40
        with self.assertRaises(gate.IdentityError):
            gate.validate_registry(broken)

    def test_mismatched_pin_file_is_rejected(self) -> None:
        broken = json.loads(json.dumps(self.registry))
        original = gate.RELEASE_PIN.read_text(encoding="utf-8")
        try:
            gate.RELEASE_PIN.write_text(
                json.dumps({"package": "gagachat.app", "sha256": "1" * 64}),
                encoding="utf-8",
            )
            with self.assertRaises(gate.IdentityError):
                gate.validate_registry(broken)
        finally:
            gate.RELEASE_PIN.write_text(original, encoding="utf-8")


class ParserTests(unittest.TestCase):
    def test_normalisation(self) -> None:
        self.assertEqual(gate._norm("DD:6B:6F:16"), "dd6b6f16")

    def test_identity_error_is_runtime_error(self) -> None:
        self.assertTrue(issubclass(gate.IdentityError, RuntimeError))


if __name__ == "__main__":
    unittest.main()
