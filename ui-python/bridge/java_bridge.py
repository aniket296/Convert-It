"""
Air-gapped NDJSON stdin/stdout subprocess bridge between PySide6 frontend and Java 21 backend.
Zero network sockets, zero HTTP, zero persistent history.
"""
from __future__ import annotations

import json
import os
import subprocess
import sys
import threading
import uuid
from typing import Any, Callable, Dict, Optional

from PySide6.QtCore import QObject, QThread, Signal


class _StdoutReaderThread(QThread):
    """Reads NDJSON lines from the Java headless bridge stdout without blocking the Qt UI thread."""

    message_received = Signal(dict)
    bridge_closed = Signal(int)

    def __init__(
        self,
        process: subprocess.Popen[str],
        sync_interceptor: Callable[[Dict[str, Any]], bool],
    ) -> None:
        super().__init__()
        self._process = process
        self._sync_interceptor = sync_interceptor

    def run(self) -> None:
        assert self._process.stdout is not None
        try:
            for raw_line in self._process.stdout:
                line = raw_line.strip()
                if not line:
                    continue
                try:
                    msg = json.loads(line)
                    if isinstance(msg, dict):
                        if not self._sync_interceptor(msg):
                            self.message_received.emit(msg)
                except json.JSONDecodeError:
                    # Ignore any stray non-JSON output on stdout
                    continue
        finally:
            code = self._process.wait() if self._process.poll() is None else (self._process.returncode or 0)
            self.bridge_closed.emit(code)


class JavaBridgeClient(QObject):
    """Manages the headless Java 21 child process and routes NDJSON request/response & job events."""

    job_progress = Signal(str, int, str)               # jobId, percent, message
    job_completed = Signal(str, int, str, str)         # jobId, stagedCount, suggestedFileName, summary
    job_failed = Signal(str, str, str)                 # jobId, error, hint
    bridge_exited = Signal(int)

    def __init__(self, java_exe: str, module_path: str, extra_jvm_args: Optional[list[str]] = None) -> None:
        super().__init__()
        self._java_exe = java_exe
        self._module_path = module_path
        self._extra_jvm_args = extra_jvm_args or []
        self._process: Optional[subprocess.Popen[str]] = None
        self._reader: Optional[_StdoutReaderThread] = None
        self._write_lock = threading.Lock()
        self._pending_callbacks: Dict[str, Callable[[Dict[str, Any]], None]] = {}
        self._sync_events: Dict[str, threading.Event] = {}
        self._sync_results: Dict[str, Dict[str, Any]] = {}

    def start(self) -> None:
        if self._process is not None:
            return
        cmd = [
            self._java_exe,
            "-Xmx1024m",
            "-Dfile.encoding=UTF-8",
            *self._extra_jvm_args,
            "--module-path",
            self._module_path,
            "-m",
            "org.convertit.ui.shell/org.convertit.ui.shell.ConvertItShellLauncher",
            "--headless-bridge",
        ]
        creationflags = 0
        if sys.platform == "win32":
            creationflags = getattr(subprocess, "CREATE_NO_WINDOW", 0x08000000)

        env = os.environ.copy()
        env["CLASSPATH"] = ""

        self._process = subprocess.Popen(
            cmd,
            stdin=subprocess.PIPE,
            stdout=subprocess.PIPE,
            stderr=subprocess.DEVNULL,
            text=True,
            encoding="utf-8",
            bufsize=1,
            env=env,
            creationflags=creationflags,
        )
        self._reader = _StdoutReaderThread(self._process, self._intercept_sync_response)
        self._reader.message_received.connect(self._on_message)
        self._reader.bridge_closed.connect(self.bridge_exited.emit)
        self._reader.start()

    def _intercept_sync_response(self, msg: Dict[str, Any]) -> bool:
        """Resolves send_sync() callers directly on the reader thread so Qt main-thread calls never deadlock."""
        req_id = msg.get("id")
        if isinstance(req_id, str) and req_id in self._sync_events:
            self._sync_results[req_id] = msg
            self._sync_events.pop(req_id).set()
            return True
        return False

    def send_request(
        self,
        cmd: str,
        payload: Optional[Dict[str, Any]] = None,
        on_response: Optional[Callable[[Dict[str, Any]], None]] = None,
    ) -> str:
        if self._process is None or self._process.stdin is None:
            raise RuntimeError("Java headless bridge is not running.")
        req_id = str(uuid.uuid4())
        body: Dict[str, Any] = {"id": req_id, "cmd": cmd}
        if payload:
            body.update(payload)
        if on_response is not None:
            self._pending_callbacks[req_id] = on_response
        line = json.dumps(body, ensure_ascii=False)
        with self._write_lock:
            self._process.stdin.write(line + "\n")
            self._process.stdin.flush()
        return req_id

    def send_sync(self, cmd: str, payload: Optional[Dict[str, Any]] = None, timeout: float = 15.0) -> Dict[str, Any]:
        evt = threading.Event()
        req_id = str(uuid.uuid4())
        self._sync_events[req_id] = evt

        if self._process is None or self._process.stdin is None:
            raise RuntimeError("Java headless bridge is not running.")
        body: Dict[str, Any] = {"id": req_id, "cmd": cmd}
        if payload:
            body.update(payload)
        line = json.dumps(body, ensure_ascii=False)
        with self._write_lock:
            self._process.stdin.write(line + "\n")
            self._process.stdin.flush()

        if not evt.wait(timeout):
            self._sync_events.pop(req_id, None)
            raise TimeoutError(f"Timed out waiting for Java bridge response to '{cmd}'.")
        return self._sync_results.pop(req_id, {"ok": False, "error": "Empty response"})

    def shutdown(self) -> None:
        if self._process is None:
            return
        try:
            if self._process.poll() is None and self._process.stdin is not None:
                with self._write_lock:
                    self._process.stdin.write(json.dumps({"cmd": "shutdown"}) + "\n")
                    self._process.stdin.flush()
                self._process.wait(timeout=3.0)
        except Exception:
            try:
                self._process.terminate()
                self._process.wait(timeout=2.0)
            except Exception:
                self._process.kill()
        finally:
            if self._reader is not None:
                self._reader.wait(1500)
            self._process = None

    def _on_message(self, msg: Dict[str, Any]) -> None:
        event_type = msg.get("event")
        if event_type == "progress":
            self.job_progress.emit(
                str(msg.get("jobId", "")),
                int(msg.get("percent", 0)),
                str(msg.get("message", "")),
            )
            return
        if event_type == "completed":
            self.job_completed.emit(
                str(msg.get("jobId", "")),
                int(msg.get("stagedCount", 0)),
                str(msg.get("suggestedFileName", "output.dat")),
                str(msg.get("summary", "")),
            )
            return
        if event_type == "failed":
            self.job_failed.emit(
                str(msg.get("jobId", "")),
                str(msg.get("error", "Operation failed.")),
                str(msg.get("hint", "")),
            )
            return

        req_id = msg.get("id")
        if isinstance(req_id, str):
            if req_id in self._sync_events:
                self._sync_results[req_id] = msg
                self._sync_events.pop(req_id).set()
                return
            cb = self._pending_callbacks.pop(req_id, None)
            if cb is not None:
                cb(msg)
