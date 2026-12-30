import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location("signing_policy", Path(__file__).resolve().parents[1] / "scripts" / "signing-policy.py")
policy = importlib.util.module_from_spec(spec)
spec.loader.exec_module(policy)

class SigningPolicyTest(unittest.TestCase):
    def setUp(self):
        self.cert = "ab" * 32
        self.report = "Signer #1 certificate DN: test\nSigner #1 certificate SHA-256 digest: " + self.cert + "\n"
        self.config = dict.fromkeys(policy.KEYS, "configured")
        self.config["OPENEMU_CERT_SHA256"] = self.cert

    def test_development(self):
        self.assertEqual(policy.preflight({}), "development")
        self.assertEqual(policy.verify("development", "", self.report), self.cert)

    def test_persistent(self):
        self.assertEqual(policy.preflight(self.config), "persistent")
        self.assertEqual(policy.verify("persistent", self.cert, self.report), self.cert)

    def test_partial(self):
        for key in policy.KEYS:
            config = self.config.copy()
            del config[key]
            with self.assertRaises(ValueError):
                policy.preflight(config)

    def test_missing_pin(self):
        config = self.config.copy()
        del config["OPENEMU_CERT_SHA256"]
        with self.assertRaises(ValueError):
            policy.preflight(config)

    def test_fail_closed(self):
        for config in ({"REQUIRE_PERSISTENT_SIGNING": "true"}, {"OPENEMU_CERT_SHA256": self.cert}):
            with self.assertRaises(ValueError):
                policy.preflight(config)
        with self.assertRaises(ValueError):
            policy.verify("development", self.cert, self.report)

    def test_mismatch_and_multiple(self):
        with self.assertRaises(ValueError):
            policy.verify("persistent", "cd" * 32, self.report)
        with self.assertRaises(ValueError):
            policy.certificate(self.report + self.report.replace("#1", "#2"))
        with self.assertRaises(ValueError):
            policy.certificate("no signer")

    def test_fingerprint_format(self):
        self.assertEqual(policy.fingerprint(":".join(["AB"] * 32)), self.cert)
        with self.assertRaises(ValueError):
            policy.fingerprint("bad")
        config = self.config.copy()
        config["OPENEMU_CERT_SHA256"] = "bad"
        with self.assertRaises(ValueError):
            policy.preflight(config)

if __name__ == "__main__":
    unittest.main()
