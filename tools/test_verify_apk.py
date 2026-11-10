#!/usr/bin/env python3
"""Test the APK gate with synthetic tool output, not a real APK."""
from __future__ import annotations

from contextlib import redirect_stdout, redirect_stderr
import io
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import verify_apk


class ApkGateTests(unittest.TestCase):
    def test_reads_permission_names(self):
        text = "package: app.finanzas\nuses-permission: name='android.permission.READ_SMS'\n"
        self.assertEqual({"android.permission.READ_SMS"}, verify_apk.inspect_permissions(text))

    def test_reads_sdk_permission(self):
        text = "package: app.finanzas\nuses-permission-sdk-23: name='android.permission.INTERNET'\n"
        self.assertIn("android.permission.INTERNET", verify_apk.inspect_permissions(text))

    def test_reads_declared_permission_without_name_attribute(self):
        # Real aapt2 output for a library-declared <permission> (observed 2026-10-29).
        text = (
            "package: app.finanzas\n"
            "permission: app.finanzas.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION\n"
            "uses-permission: name='app.finanzas.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION'\n"
        )
        self.assertEqual(
            {"app.finanzas.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"}, verify_apk.inspect_permissions(text)
        )

    def test_declared_permission_with_spaces_fails(self):
        with self.assertRaises(ValueError):
            verify_apk.inspect_permissions("package: app.finanzas\npermission: two words\n")

    def test_empty_output_fails(self):
        with self.assertRaises(ValueError):
            verify_apk.inspect_permissions("")

    def test_unknown_permission_syntax_fails(self):
        with self.assertRaises(ValueError):
            verify_apk.inspect_permissions("package: app.finanzas\nuses-permission-custom: name='X'\n")

    def test_missing_permission_name_fails(self):
        with self.assertRaises(ValueError):
            verify_apk.inspect_permissions("package: app.finanzas\nuses-permission: invalid\n")

    def run_cli(self, output: str = "", tool_error: bool = False) -> int:
        with tempfile.TemporaryDirectory() as directory:
            tool = Path(directory) / "aapt2"
            apk = Path(directory) / "release.apk"
            tool.touch(); apk.touch()
            argv = ["verify_apk.py", "--aapt2", str(tool), "--apk", str(apk)]
            result = subprocess.CompletedProcess([], 0, stdout=output, stderr="")
            side_effect = subprocess.CalledProcessError(1, ["synthetic"]) if tool_error else None
            with patch("sys.argv", argv), patch("subprocess.run", return_value=result, side_effect=side_effect):
                with redirect_stdout(io.StringIO()), redirect_stderr(io.StringIO()):
                    return verify_apk.main()

    def test_cli_accepts_no_network(self):
        self.assertEqual(0, self.run_cli("package: app.finanzas\nuses-permission: name='android.permission.READ_SMS'\n"))

    def test_cli_rejects_internet(self):
        self.assertEqual(1, self.run_cli("package: app.finanzas\nuses-permission: name='android.permission.INTERNET'\n"))

    def test_cli_rejects_network_state(self):
        self.assertEqual(1, self.run_cli("package: app.finanzas\nuses-permission: name='android.permission.ACCESS_NETWORK_STATE'\n"))

    def test_cli_fails_on_tool_error(self):
        self.assertEqual(1, self.run_cli(tool_error=True))

    def test_cli_fails_on_unrecognized_output(self):
        self.assertEqual(1, self.run_cli("unexpected text"))

    def test_cli_fails_on_missing_paths(self):
        with tempfile.TemporaryDirectory() as directory:
            argv = ["verify_apk.py", "--aapt2", directory + "/missing", "--apk", directory + "/missing.apk"]
            with patch("sys.argv", argv), redirect_stderr(io.StringIO()):
                self.assertEqual(2, verify_apk.main())


if __name__ == "__main__":
    unittest.main(verbosity=2)
