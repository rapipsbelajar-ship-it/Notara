"""Unit tests for the artifact and release gate, using synthetic files only."""
import hashlib
import tempfile
import unittest
from pathlib import Path

from verify_candidate import verify_artifact, verify_required_jobs

SHA = "a" * 40


class GateTests(unittest.TestCase):
    def setUp(self):
        self.directory = tempfile.TemporaryDirectory()
        self.addCleanup(self.directory.cleanup)
        self.path = Path(self.directory.name)
        content = b"synthetic APK bytes"
        (self.path / "Notara.apk").write_bytes(content)
        (self.path / "SHA256SUMS").write_text(f"{hashlib.sha256(content).hexdigest()}  Notara.apk\n")
        (self.path / "COMMIT").write_text(SHA + "\n")

    def test_exact_artifact(self):
        self.assertEqual(verify_artifact(self.path, SHA), hashlib.sha256(b"synthetic APK bytes").hexdigest())

    def test_wrong_bytes_rejected(self):
        (self.path / "Notara.apk").write_bytes(b"other APK")
        with self.assertRaises(ValueError):
            verify_artifact(self.path, SHA)

    def test_wrong_commit_rejected(self):
        with self.assertRaises(ValueError):
            verify_artifact(self.path, "b" * 40)

    def test_missing_or_other_manifest_rejected(self):
        (self.path / "SHA256SUMS").write_text("0" * 64 + "  another.apk\n")
        with self.assertRaises(ValueError):
            verify_artifact(self.path, SHA)
        (self.path / "SHA256SUMS").unlink()
        with self.assertRaises(OSError):
            verify_artifact(self.path, SHA)

    def test_all_jobs_must_succeed(self):
        verify_required_jobs("success", "success", "success")
        for failure in ("skipped", "failure", "cancelled", ""):
            for i in range(3):
                results = ["success"] * 3
                results[i] = failure
                with self.subTest(results=results), self.assertRaises(ValueError):
                    verify_required_jobs(*results)


if __name__ == "__main__":
    unittest.main()
