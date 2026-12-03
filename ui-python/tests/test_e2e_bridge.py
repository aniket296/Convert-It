"""
Comprehensive End-to-End Python <-> Java 21 Headless Bridge Integration Tests.
Spawns the real compiled Java 21 headless NDJSON bridge via subprocess.Popen (zero mocks, zero network/HTTP).
"""
from __future__ import annotations

import json
import os
import subprocess
import sys
import tempfile
import unittest
import uuid
import zipfile
from pathlib import Path
from typing import Any, Dict, List


class HeadlessBridgeSession:
    """Synchronous NDJSON client for the real Java 21 headless bridge."""

    def __init__(self, java_exe: str, module_path: str, config_root: Path, scratch_root: Path) -> None:
        cmd = [
            java_exe,
            "-Xmx1024m",
            "-Dfile.encoding=UTF-8",
            f"-Dconvertit.config.root={config_root}",
            f"-Dconvertit.scratch.root={scratch_root}",
            "--module-path",
            module_path,
            "-m",
            "org.convertit.ui.shell/org.convertit.ui.shell.ConvertItShellLauncher",
            "--headless-bridge",
        ]
        env = os.environ.copy()
        env["CLASSPATH"] = ""
        creationflags = getattr(subprocess, "CREATE_NO_WINDOW", 0) if sys.platform == "win32" else 0
        self.stdout_history: List[str] = []
        self.proc = subprocess.Popen(
            cmd,
            stdin=subprocess.PIPE,
            stdout=subprocess.PIPE,
            stderr=subprocess.PIPE,
            text=True,
            encoding="utf-8",
            bufsize=1,
            env=env,
            creationflags=creationflags,
        )

    def send_raw_line(self, raw_line: str) -> Dict[str, Any]:
        assert self.proc.stdin is not None and self.proc.stdout is not None
        self.proc.stdin.write(raw_line + "\n")
        self.proc.stdin.flush()
        line = self.proc.stdout.readline()
        if not line:
            err = self.proc.stderr.read() if self.proc.stderr else ""
            raise RuntimeError(f"Java bridge crashed on raw line. stderr={err}")
        self.stdout_history.append(line)
        return json.loads(line)

    def request(self, cmd: str, payload: Dict[str, Any] | None = None) -> Dict[str, Any]:
        assert self.proc.stdin is not None and self.proc.stdout is not None
        req_id = str(uuid.uuid4())
        body: Dict[str, Any] = {"id": req_id, "cmd": cmd}
        if payload:
            body.update(payload)
        self.proc.stdin.write(json.dumps(body) + "\n")
        self.proc.stdin.flush()

        while True:
            line = self.proc.stdout.readline()
            if not line:
                err = self.proc.stderr.read() if self.proc.stderr else ""
                raise RuntimeError(f"Java bridge closed unexpectedly during '{cmd}'. stderr={err}")
            self.stdout_history.append(line)
            msg = json.loads(line)
            if msg.get("id") == req_id:
                return msg

    def wait_for_job_terminal(self, job_id: str) -> tuple[List[Dict[str, Any]], Dict[str, Any]]:
        assert self.proc.stdout is not None
        progress_events: List[Dict[str, Any]] = []
        while True:
            line = self.proc.stdout.readline()
            if not line:
                err = self.proc.stderr.read() if self.proc.stderr else ""
                raise RuntimeError(f"Java bridge closed unexpectedly waiting for job {job_id}. stderr={err}")
            self.stdout_history.append(line)
            msg = json.loads(line)
            if msg.get("jobId") != job_id:
                continue
            evt = msg.get("event")
            if evt == "progress":
                progress_events.append(msg)
            elif evt in ("completed", "failed"):
                return progress_events, msg

    def shutdown(self) -> int:
        try:
            if self.proc.poll() is None:
                resp = self.request("shutdown")
                assert resp.get("ok") is True
                return self.proc.wait(timeout=5.0)
            return self.proc.returncode or 0
        finally:
            for stream in (self.proc.stdin, self.proc.stdout, self.proc.stderr):
                if stream is not None:
                    try:
                        stream.close()
                    except Exception:
                        pass


class TestConvertItEndToEndBridge(unittest.TestCase):
    def setUp(self) -> None:
        self.java_exe = os.environ.get("CONVERTIT_JAVA_EXE", r"C:\Program Files\Java\jdk-24\bin\java.exe")
        self.module_path = os.environ.get("CONVERTIT_MODULE_PATH", "")
        if not self.module_path:
            repo_root = Path(__file__).resolve().parents[2]
            b = repo_root / "build" / "runtime-modules"
            mods = [
                "sdk", "core-sec", "core-svc", "worker", "sdk-test",
                "pkg-res", "pkg-inst", "mod-basic", "mod-pro",
                "mod-dev", "mod-spec", "ui",
            ]
            self.module_path = os.pathsep.join(str(b / m) for m in mods)

        self.tmp_dir = tempfile.TemporaryDirectory(prefix="convertit-e2e-")
        self.root = Path(self.tmp_dir.name)
        self.config_root = self.root / "config"
        self.scratch_root = self.root / "scratch"
        self.bridge = HeadlessBridgeSession(self.java_exe, self.module_path, self.config_root, self.scratch_root)

    def tearDown(self) -> None:
        try:
            exit_code = self.bridge.shutdown()
            self.assertEqual(exit_code, 0, "Java bridge did not exit cleanly with code 0")
            self.assertIsNotNone(self.bridge.proc.poll(), "Java child process still alive after shutdown")
        finally:
            self.tmp_dir.cleanup()

    def test_01_lifecycle_ping_and_malformed_json_resilience(self) -> None:
        ping = self.bridge.request("ping")
        self.assertTrue(ping["ok"])
        self.assertEqual(ping["version"], "1.0.0")
        self.assertTrue(ping["firstRun"])

        # Malformed JSON must return clean JSON error and keep bridge alive
        bad_resp = self.bridge.send_raw_line("{not valid json!!!")
        self.assertFalse(bad_resp["ok"])
        self.assertIn("error", bad_resp)

        # Bridge must remain alive and responsive after malformed input
        ping2 = self.bridge.request("ping")
        self.assertTrue(ping2["ok"])

    def test_02_four_profile_switching_and_operation_counts(self) -> None:
        prof_resp = self.bridge.request("get_profiles")
        self.assertTrue(prof_resp["ok"])
        self.assertEqual([p["id"] for p in prof_resp["profiles"]], ["BASIC", "PRO", "MASTER", "CUSTOMIZED"])

        # BASIC -> 9 ops
        self.assertTrue(self.bridge.request("set_profile", {"profile": "BASIC", "theme": "LIGHT"})["ok"])
        basic_ops = self.bridge.request("list_operations")["operations"]
        self.assertEqual(len(basic_ops), 9)

        # PRO -> 19 ops
        self.assertTrue(self.bridge.request("set_profile", {"profile": "PRO", "theme": "DARK"})["ok"])
        pro_ops = self.bridge.request("list_operations")["operations"]
        self.assertEqual(len(pro_ops), 19)

        # MASTER -> 28 ops
        self.assertTrue(self.bridge.request("set_profile", {"profile": "MASTER"})["ok"])
        master_ops = self.bridge.request("list_operations")["operations"]
        self.assertEqual(len(master_ops), 28)

        # CUSTOMIZED -> exact selected module(s)
        custom = self.bridge.request(
            "set_profile",
            {"profile": "CUSTOMIZED", "selectedModules": ["org.convertit.mod.crypto.hash"]},
        )
        self.assertTrue(custom["ok"])
        custom_ops = self.bridge.request("list_operations")["operations"]
        self.assertEqual(len(custom_ops), 1)
        self.assertEqual(custom_ops[0]["operationId"], "op.crypto.hash_manifest")

    def test_03_real_execution_data_hash_archive_create_and_extract(self) -> None:
        self.bridge.request("set_profile", {"profile": "BASIC"})

        # 1. Data Transform: CSV -> JSON
        csv_in = self.root / "canary_sales_2026.csv"
        csv_in.write_text("name,score\nAlice,95\nBob,88\n", encoding="utf-8")
        out_json = self.root / "out" / "converted.json"

        job1 = "job-csv-1"
        self.assertTrue(
            self.bridge.request(
                "run_job",
                {
                    "jobId": job1,
                    "operationId": "op.data.tabular_transform",
                    "inputPaths": [str(csv_in)],
                    "options": {"targetFormat": "JSON"},
                    "confirmed": True,
                },
            )["ok"]
        )
        prog1, done1 = self.bridge.wait_for_job_terminal(job1)
        self.assertEqual(done1["event"], "completed")
        self.assertGreaterEqual(len(prog1), 1)
        self.assertEqual(done1["stagedCount"], 1)
        self.assertTrue(
            self.bridge.request("commit_output", {"jobId": job1, "targetPath": str(out_json), "isDirectory": False})["ok"]
        )
        parsed = json.loads(out_json.read_text(encoding="utf-8"))
        self.assertEqual(len(parsed), 2)
        self.assertEqual(parsed[0]["name"], "Alice")

        # 2. Crypto Hash: SHA-256 manifest
        txt_in = self.root / "canary_notes.txt"
        txt_in.write_text("Convert It offline hash test", encoding="utf-8")
        out_hash = self.root / "out" / "checksums.txt"

        job2 = "job-hash-2"
        self.bridge.request(
            "run_job",
            {
                "jobId": job2,
                "operationId": "op.crypto.hash_manifest",
                "inputPaths": [str(txt_in)],
                "options": {"algorithm": "SHA-256"},
                "confirmed": True,
            },
        )
        _, done2 = self.bridge.wait_for_job_terminal(job2)
        self.assertEqual(done2["event"], "completed")
        self.assertTrue(
            self.bridge.request("commit_output", {"jobId": job2, "targetPath": str(out_hash), "isDirectory": False})["ok"]
        )
        self.assertIn("canary_notes.txt", out_hash.read_text(encoding="utf-8"))

        # 3. Archive Create ZIP -> Archive Extract to multi-file directory
        out_zip = self.root / "out" / "bundle.zip"
        job3 = "job-zip-3"
        self.bridge.request(
            "run_job",
            {
                "jobId": job3,
                "operationId": "op.archive.create_zip",
                "inputPaths": [str(csv_in), str(txt_in)],
                "options": {"archiveName": "bundle.zip"},
                "confirmed": True,
            },
        )
        _, done3 = self.bridge.wait_for_job_terminal(job3)
        self.assertEqual(done3["event"], "completed")
        self.assertTrue(
            self.bridge.request("commit_output", {"jobId": job3, "targetPath": str(out_zip), "isDirectory": False})["ok"]
        )
        with zipfile.ZipFile(out_zip, "r") as zf:
            self.assertEqual(set(zf.namelist()), {"canary_sales_2026.csv", "canary_notes.txt"})

        extract_dir = self.root / "extracted"
        job4 = "job-unzip-4"
        self.bridge.request(
            "run_job",
            {
                "jobId": job4,
                "operationId": "op.archive.extract",
                "inputPaths": [str(out_zip)],
                "options": {},
                "confirmed": True,
            },
        )
        _, done4 = self.bridge.wait_for_job_terminal(job4)
        self.assertEqual(done4["event"], "completed")
        self.assertEqual(done4["stagedCount"], 2)
        commit4 = self.bridge.request(
            "commit_output",
            {"jobId": job4, "targetPath": str(extract_dir), "isDirectory": True},
        )
        self.assertTrue(commit4["ok"])
        self.assertEqual(len(commit4["committedPaths"]), 2)
        self.assertTrue((extract_dir / "canary_sales_2026.csv").is_file())
        self.assertTrue((extract_dir / "canary_notes.txt").is_file())

    def test_04_vault_encrypt_transient_password_and_zero_leak_audit(self) -> None:
        self.bridge.request("set_profile", {"profile": "PRO"})
        secret_pwd = "CanaryUltraSecretPwd!2026"
        plain_in = self.root / "canary_secret_doc.txt"
        plain_in.write_text("Top secret offline payload", encoding="utf-8")
        out_vault = self.root / "out" / "encrypted.citvault"

        job_id = "job-vault-1"
        ack = self.bridge.request(
            "run_job",
            {
                "jobId": job_id,
                "operationId": "op.crypto.vault_encrypt",
                "inputPaths": [str(plain_in)],
                "options": {"password": secret_pwd},
                "confirmed": True,
            },
        )
        self.assertTrue(ack["ok"])
        _, done = self.bridge.wait_for_job_terminal(job_id)
        self.assertEqual(done["event"], "completed")

        commit = self.bridge.request(
            "commit_output",
            {"jobId": job_id, "targetPath": str(out_vault), "isDirectory": False},
        )
        self.assertTrue(commit["ok"])
        self.assertTrue(out_vault.is_file())
        self.assertGreater(out_vault.stat().st_size, 16)

        # Zero-leak assertion: password & canary filenames must NEVER appear on stdout or in config files
        all_stdout = "\n".join(self.bridge.stdout_history)
        self.assertNotIn(secret_pwd, all_stdout)
        for cfg_file in self.config_root.rglob("*"):
            if cfg_file.is_file():
                content = cfg_file.read_text(encoding="utf-8", errors="ignore")
                self.assertNotIn(secret_pwd, content)
                self.assertNotIn("canary_secret_doc.txt", content)

    def test_05_pdf_redaction_confirmation_guardrail(self) -> None:
        self.bridge.request("set_profile", {"profile": "PRO"})
        sample_pdf = self.root / "canary_contract.pdf"
        sample_pdf.write_bytes(
            b"%PDF-1.4\n1 0 obj\n<< /Type /Page >>\nstream\nBT (CONFIDENTIAL_TOKEN inside contract) Tj ET\nendstream\nendobj\n%%EOF\n"
        )

        # Must be rejected when confirmed=false
        rejected = self.bridge.request(
            "run_job",
            {
                "jobId": "job-redact-denied",
                "operationId": "op.pdf.true_redact_sanitize",
                "inputPaths": [str(sample_pdf)],
                "options": {"redactTerm": "CONFIDENTIAL_TOKEN"},
                "confirmed": False,
            },
        )
        self.assertFalse(rejected["ok"])
        self.assertEqual(rejected["code"], "ERR_CONFIRMATION_REQUIRED")

        # Must succeed when confirmed=true and permanently purge CONFIDENTIAL_TOKEN
        out_pdf = self.root / "out" / "redacted.pdf"
        job_ok = "job-redact-ok"
        ack = self.bridge.request(
            "run_job",
            {
                "jobId": job_ok,
                "operationId": "op.pdf.true_redact_sanitize",
                "inputPaths": [str(sample_pdf)],
                "options": {"redactTerm": "CONFIDENTIAL_TOKEN"},
                "confirmed": True,
            },
        )
        self.assertTrue(ack["ok"])
        _, done = self.bridge.wait_for_job_terminal(job_ok)
        self.assertEqual(done["event"], "completed")
        self.assertTrue(
            self.bridge.request("commit_output", {"jobId": job_ok, "targetPath": str(out_pdf), "isDirectory": False})["ok"]
        )
        redacted_bytes = out_pdf.read_bytes()
        self.assertNotIn(b"CONFIDENTIAL_TOKEN", redacted_bytes)
        self.assertIn(b"[REDACTED]", redacted_bytes)

    def test_06_cancel_discard_and_collision_auto_rename_safety(self) -> None:
        self.bridge.request("set_profile", {"profile": "BASIC"})
        txt_in = self.root / "input.txt"
        txt_in.write_text("collision & cancel test", encoding="utf-8")

        # 1. cancel_job cleans up scratch
        job_cancel = "job-cancel-1"
        self.bridge.request(
            "run_job",
            {
                "jobId": job_cancel,
                "operationId": "op.crypto.hash_manifest",
                "inputPaths": [str(txt_in)],
                "options": {"algorithm": "SHA-256"},
                "confirmed": True,
            },
        )
        cancel_resp = self.bridge.request("cancel_job", {"jobId": job_cancel})
        self.assertTrue(cancel_resp["ok"])
        # Drain terminal event if job completed right before cancel arrived, then discard if staged
        self.bridge.request("discard_job", {"jobId": job_cancel})
        self.assertEqual(list(self.scratch_root.rglob("job-*")), [])

        # 2. discard_job cleans up scratch without writing output
        job_discard = "job-discard-1"
        self.bridge.request(
            "run_job",
            {
                "jobId": job_discard,
                "operationId": "op.crypto.hash_manifest",
                "inputPaths": [str(txt_in)],
                "options": {"algorithm": "SHA-256"},
                "confirmed": True,
            },
        )
        _, done_disc = self.bridge.wait_for_job_terminal(job_discard)
        self.assertEqual(done_disc["event"], "completed")
        self.assertTrue(self.bridge.request("discard_job", {"jobId": job_discard})["ok"])
        self.assertEqual(list(self.scratch_root.rglob("job-*")), [])

        # 3. Collision Handling: existing target file MUST NOT be silently overwritten
        existing_file = self.root / "out" / "manifest.txt"
        existing_file.parent.mkdir(parents=True, exist_ok=True)
        existing_file.write_text("ORIGINAL_UNTOUCHED_CONTENT", encoding="utf-8")

        job_col = "job-collision-1"
        self.bridge.request(
            "run_job",
            {
                "jobId": job_col,
                "operationId": "op.crypto.hash_manifest",
                "inputPaths": [str(txt_in)],
                "options": {"algorithm": "SHA-256"},
                "confirmed": True,
            },
        )
        _, done_col = self.bridge.wait_for_job_terminal(job_col)
        self.assertEqual(done_col["event"], "completed")
        commit_col = self.bridge.request(
            "commit_output",
            {"jobId": job_col, "targetPath": str(existing_file), "isDirectory": False},
        )
        self.assertTrue(commit_col["ok"])
        committed_path = Path(commit_col["committedPaths"][0])
        self.assertNotEqual(committed_path, existing_file, "Collision overwrote existing file instead of auto-renaming!")
        self.assertEqual(committed_path.name, "manifest (1).txt")
        self.assertEqual(existing_file.read_text(encoding="utf-8"), "ORIGINAL_UNTOUCHED_CONTENT")
        self.assertTrue(committed_path.is_file())
        self.assertEqual(list(self.scratch_root.rglob("job-*")), [])


if __name__ == "__main__":
    unittest.main(verbosity=2)
