"""
Automated End-to-End Python <-> Java 21 Headless Bridge Integration Tests.
Spawns the real Java 21 headless NDJSON bridge via subprocess.Popen (zero network/HTTP).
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
    """Minimal synchronous NDJSON test client for the real Java 21 headless bridge."""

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
        finally:
            self.tmp_dir.cleanup()

    def test_01_ping_and_profiles_switching(self) -> None:
        ping = self.bridge.request("ping")
        self.assertTrue(ping["ok"])
        self.assertEqual(ping["version"], "1.0.0")
        self.assertTrue(ping["firstRun"])

        prof_resp = self.bridge.request("get_profiles")
        self.assertTrue(prof_resp["ok"])
        profile_ids = [p["id"] for p in prof_resp["profiles"]]
        self.assertEqual(profile_ids, ["BASIC", "PRO", "MASTER", "CUSTOMIZED"])

        # BASIC profile
        basic = self.bridge.request("set_profile", {"profile": "BASIC", "theme": "LIGHT"})
        self.assertTrue(basic["ok"])
        basic_ops = self.bridge.request("list_operations")["operations"]
        self.assertEqual(len(basic_ops), 9)

        # PRO profile
        pro = self.bridge.request("set_profile", {"profile": "PRO", "theme": "DARK"})
        self.assertTrue(pro["ok"])
        pro_ops = self.bridge.request("list_operations")["operations"]
        self.assertEqual(len(pro_ops), 19)

        # MASTER profile
        master = self.bridge.request("set_profile", {"profile": "MASTER"})
        self.assertTrue(master["ok"])
        master_ops = self.bridge.request("list_operations")["operations"]
        self.assertEqual(len(master_ops), 28)

        # CUSTOMIZED profile (single module)
        custom = self.bridge.request(
            "set_profile",
            {"profile": "CUSTOMIZED", "selectedModules": ["org.convertit.mod.crypto.hash"]},
        )
        self.assertTrue(custom["ok"])
        custom_ops = self.bridge.request("list_operations")["operations"]
        self.assertEqual(len(custom_ops), 1)
        self.assertEqual(custom_ops[0]["operationId"], "op.crypto.hash_manifest")
        self.assertTrue(len(custom_ops[0]["options"]) >= 1)

    def test_02_run_three_real_operations_and_commit_output(self) -> None:
        self.bridge.request("set_profile", {"profile": "BASIC"})

        # Operation 1: op.data.tabular_transform (CSV -> JSON)
        csv_in = self.root / "sample.csv"
        csv_in.write_text("name,score\nAlice,95\nBob,88\n", encoding="utf-8")
        out_json = self.root / "out" / "converted.json"

        job1 = "job-csv-1"
        ack1 = self.bridge.request(
            "run_job",
            {
                "jobId": job1,
                "operationId": "op.data.tabular_transform",
                "inputPaths": [str(csv_in)],
                "options": {"targetFormat": "JSON"},
                "confirmed": True,
            },
        )
        self.assertTrue(ack1["ok"])
        prog1, done1 = self.bridge.wait_for_job_terminal(job1)
        self.assertEqual(done1["event"], "completed")
        self.assertGreaterEqual(len(prog1), 1)
        self.assertEqual(done1["stagedCount"], 1)

        commit1 = self.bridge.request(
            "commit_output",
            {"jobId": job1, "targetPath": str(out_json), "isDirectory": False},
        )
        self.assertTrue(commit1["ok"])
        self.assertTrue(out_json.is_file())
        parsed_json = json.loads(out_json.read_text(encoding="utf-8"))
        self.assertEqual(len(parsed_json), 2)
        self.assertEqual(parsed_json[0]["name"], "Alice")

        # Operation 2: op.crypto.hash_manifest
        txt_in = self.root / "hello.txt"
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
        prog2, done2 = self.bridge.wait_for_job_terminal(job2)
        self.assertEqual(done2["event"], "completed")
        self.assertGreaterEqual(len(prog2), 1)
        commit2 = self.bridge.request(
            "commit_output",
            {"jobId": job2, "targetPath": str(out_hash), "isDirectory": False},
        )
        self.assertTrue(commit2["ok"])
        self.assertTrue(out_hash.is_file())
        self.assertIn("hello.txt", out_hash.read_text(encoding="utf-8"))

        # Operation 3: op.archive.create_zip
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
        prog3, done3 = self.bridge.wait_for_job_terminal(job3)
        self.assertEqual(done3["event"], "completed")
        self.assertGreaterEqual(len(prog3), 1)
        commit3 = self.bridge.request(
            "commit_output",
            {"jobId": job3, "targetPath": str(out_zip), "isDirectory": False},
        )
        self.assertTrue(commit3["ok"])
        self.assertTrue(out_zip.is_file())
        with zipfile.ZipFile(out_zip, "r") as zf:
            names = set(zf.namelist())
            self.assertIn("sample.csv", names)
            self.assertIn("hello.txt", names)

        # Verify all per-job scratch directories were cleaned up after commit
        job_dirs = list(self.scratch_root.rglob("job-*"))
        self.assertEqual(job_dirs, [], f"Leftover job scratch dirs found: {job_dirs}")

    def test_03_discard_job_cleans_scratch_without_writing_output(self) -> None:
        self.bridge.request("set_profile", {"profile": "BASIC"})
        txt_in = self.root / "discard_me.txt"
        txt_in.write_text("temporary input", encoding="utf-8")

        job_id = "job-discard-1"
        self.bridge.request(
            "run_job",
            {
                "jobId": job_id,
                "operationId": "op.crypto.hash_manifest",
                "inputPaths": [str(txt_in)],
                "options": {"algorithm": "SHA-256"},
                "confirmed": True,
            },
        )
        _, done = self.bridge.wait_for_job_terminal(job_id)
        self.assertEqual(done["event"], "completed")

        discard_resp = self.bridge.request("discard_job", {"jobId": job_id})
        self.assertTrue(discard_resp["ok"])

        job_dirs = list(self.scratch_root.rglob("job-*"))
        self.assertEqual(job_dirs, [], f"Scratch dir not cleaned after discard_job: {job_dirs}")


if __name__ == "__main__":
    unittest.main(verbosity=2)
