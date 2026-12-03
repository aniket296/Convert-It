"""
Automated Offscreen PySide6 UI End-to-End Tests wired to the REAL Java 21 Headless Bridge.
Runs under QT_QPA_PLATFORM=offscreen with zero mocks except QFileDialog.getSaveFileName.
"""
from __future__ import annotations

import json
import os
import sys
import tempfile
import time
import unittest
from pathlib import Path
from unittest.mock import patch

os.environ.setdefault("QT_QPA_PLATFORM", "offscreen")

UI_PYTHON_ROOT = Path(__file__).resolve().parents[1]
if str(UI_PYTHON_ROOT) not in sys.path:
    sys.path.insert(0, str(UI_PYTHON_ROOT))

from PySide6.QtCore import Qt
from PySide6.QtTest import QTest
from PySide6.QtWidgets import QApplication, QFileDialog

from bridge.java_bridge import JavaBridgeClient
from main import ConvertItMainWindow
from views.home_view import _ToolCard


class TestPySide6UiEndToEnd(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.app = QApplication.instance() or QApplication(["convert-it-ui-e2e"])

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

        self.tmp_dir = tempfile.TemporaryDirectory(prefix="convertit-ui-e2e-")
        self.root = Path(self.tmp_dir.name)
        self.config_root = self.root / "config"
        self.scratch_root = self.root / "scratch"

        self.bridge = JavaBridgeClient(
            self.java_exe,
            self.module_path,
            extra_jvm_args=[
                f"-Dconvertit.config.root={self.config_root}",
                f"-Dconvertit.scratch.root={self.scratch_root}",
            ],
        )
        self.bridge.start()
        self.window = ConvertItMainWindow(self.bridge, self.app)
        self.window.show()
        self._process_events_for(150)

    def tearDown(self) -> None:
        try:
            if self.window.isVisible():
                self.window.close()
                self._process_events_for(150)
            self.bridge.shutdown()
        finally:
            self.tmp_dir.cleanup()

    def _process_events_for(self, ms: int) -> None:
        deadline = time.monotonic() + (ms / 1000.0)
        while time.monotonic() < deadline:
            self.app.processEvents()
            time.sleep(0.01)

    def _wait_until(self, predicate, timeout_sec: float = 10.0) -> bool:
        deadline = time.monotonic() + timeout_sec
        while time.monotonic() < deadline:
            self.app.processEvents()
            if predicate():
                return True
            time.sleep(0.02)
        return False

    def test_full_ui_e2e_profile_search_workbench_run_and_clean_close(self) -> None:
        # 1. First-Run Profile Setup: displays all 4 profiles, select MASTER, click Save & Continue
        self.assertIs(self.window._stack.currentWidget(), self.window._profile_view)
        self.assertEqual(set(self.window._profile_view._profile_radios.keys()), {"BASIC", "PRO", "MASTER", "CUSTOMIZED"})

        self.window._profile_view._profile_radios["MASTER"].setChecked(True)
        QTest.mouseClick(self.window._profile_view._save_btn, Qt.MouseButton.LeftButton)
        self._process_events_for(150)

        self.assertIs(self.window._stack.currentWidget(), self.window._home_view)

        # 2. Home Page Search & Navigation: all 28 MASTER cards render, typing "CSV" filters live
        all_cards = self.window._home_view.findChildren(_ToolCard)
        self.assertEqual(len(all_cards), 28)

        self.window._home_view._search_input.setText("CSV")
        self._process_events_for(120)
        filtered_cards = self.window._home_view.findChildren(_ToolCard)
        self.assertGreaterEqual(len(filtered_cards), 1)
        self.assertLess(len(filtered_cards), 28)

        tabular_card = next(
            (c for c in filtered_cards if c._operation.get("operationId") == "op.data.tabular_transform"),
            None,
        )
        self.assertIsNotNone(tabular_card, "Expected op.data.tabular_transform card when searching 'CSV'")
        QTest.mouseClick(tabular_card, Qt.MouseButton.LeftButton)
        self._process_events_for(120)
        self.assertIs(self.window._stack.currentWidget(), self.window._workbench_view)

        # 3A. Verify <- Back returns to HomeView, then re-open tabular transform
        QTest.mouseClick(self.window._workbench_view._back_btn, Qt.MouseButton.LeftButton)
        self._process_events_for(100)
        self.assertIs(self.window._stack.currentWidget(), self.window._home_view)

        tabular_card_again = next(
            c for c in self.window._home_view.findChildren(_ToolCard)
            if c._operation.get("operationId") == "op.data.tabular_transform"
        )
        QTest.mouseClick(tabular_card_again, Qt.MouseButton.LeftButton)
        self._process_events_for(120)
        self.assertIs(self.window._stack.currentWidget(), self.window._workbench_view)

        # 3B. Add real temp CSV file & verify ESSENTIAL visible and ADVANCED collapsed by default
        csv_in = self.root / "ui_canary_input.csv"
        csv_in.write_text("city,temp\nPune,28\nMumbai,31\n", encoding="utf-8")
        self.window._workbench_view._add_files([str(csv_in)])
        self._process_events_for(100)

        self.assertTrue(self.window._workbench_view._essential_card.isVisible())
        self.assertFalse(self.window._workbench_view._advanced_card.isVisible())
        self.assertTrue(self.window._workbench_view._run_btn.isEnabled())

        # 3C. Trigger Run, mock ONLY QFileDialog.getSaveFileName, verify real converted output & success banner
        out_json = self.root / "ui_converted_output.json"
        with patch.object(QFileDialog, "getSaveFileName", return_value=(str(out_json), "JSON (*.json)")):
            QTest.mouseClick(self.window._workbench_view._run_btn, Qt.MouseButton.LeftButton)
            done = self._wait_until(
                lambda: self.window._workbench_view._banner_frame.isVisible() and out_json.is_file(),
                timeout_sec=10.0,
            )
            self.assertTrue(done, "Timed out waiting for Workbench Run + commit_output to finish")

        self.assertTrue(out_json.is_file())
        parsed = json.loads(out_json.read_text(encoding="utf-8"))
        self.assertEqual(len(parsed), 2)
        self.assertEqual(parsed[0]["city"], "Pune")
        self.assertIn("Saved:", self.window._workbench_view._banner_lbl.text())

        # 4. Clean Window Close & Zero-History / Scratch Audit
        java_proc = self.bridge._process
        self.assertIsNotNone(java_proc)
        self.window.close()
        self._process_events_for(250)

        self.assertIsNotNone(java_proc.poll(), "Java bridge subprocess did not terminate on window close")
        self.assertEqual(java_proc.returncode, 0)
        self.assertEqual(list(self.scratch_root.rglob("job-*")), [])

        settings_file = self.config_root / "settings.json"
        self.assertTrue(settings_file.is_file())
        settings_text = settings_file.read_text(encoding="utf-8")
        self.assertNotIn("ui_canary_input.csv", settings_text)
        self.assertNotIn("ui_converted_output.json", settings_text)


if __name__ == "__main__":
    unittest.main(verbosity=2)
