"""
Convert It v1.0.0 — Plain PySide6 Desktop Frontend Entry Point.
Communicates with the headless Java 21 backend strictly via NDJSON over stdin/stdout.
"""
from __future__ import annotations

import argparse
import sys
from typing import Any, Dict, List

from PySide6.QtCore import Qt
from PySide6.QtGui import QCloseEvent
from PySide6.QtWidgets import QApplication, QMainWindow, QMessageBox, QStackedWidget

from bridge.java_bridge import JavaBridgeClient
from views.home_view import HomeView
from views.profile_setup_view import ProfileSetupView
from views.workbench_view import WorkbenchView


def build_stylesheet(theme: str) -> str:
    dark = theme.upper() == "DARK"
    bg = "#111827" if dark else "#F8FAFC"
    surface = "#1F2937" if dark else "#FFFFFF"
    hover = "#263244" if dark else "#F1F5F9"
    border = "#374151" if dark else "#E2E8F0"
    text = "#F9FAFB" if dark else "#0F172A"
    muted = "#9CA3AF" if dark else "#475569"
    accent = "#2563EB"
    accent_hover = "#1D4ED8"
    err_bg = "#3F1D24" if dark else "#FEF2F2"
    err_fg = "#FCA5A5" if dark else "#991B1B"
    ok_bg = "#14332A" if dark else "#ECFDF5"
    ok_fg = "#6EE7B7" if dark else "#065F46"

    return f"""
    QMainWindow, QWidget {{
        background-color: {bg};
        color: {text};
        font-family: "Segoe UI", sans-serif;
        font-size: 13px;
    }}
    QLabel#AppBrand {{
        font-size: 20px;
        font-weight: 700;
        color: {text};
    }}
    QLabel#PageTitle {{
        font-size: 19px;
        font-weight: 700;
        color: {text};
    }}
    QLabel#PageSubtitle, QLabel#CardSummary, QLabel#FooterLabel {{
        font-size: 12px;
        color: {muted};
    }}
    QLabel#SectionTitle, QLabel#CardTitle, QLabel#DropZoneTitle {{
        font-size: 14px;
        font-weight: 600;
        color: {text};
    }}
    QFrame#ToolCard, QFrame#SectionCard {{
        background-color: {surface};
        border: 1px solid {border};
        border-radius: 8px;
    }}
    QFrame#ToolCard:hover {{
        background-color: {hover};
        border: 1px solid {accent};
    }}
    QFrame#DropZone {{
        background-color: {surface};
        border: 2px dashed {border};
        border-radius: 10px;
    }}
    QFrame#DropZone:hover {{
        border-color: {accent};
        background-color: {hover};
    }}
    QLineEdit, QComboBox, QSpinBox, QDoubleSpinBox {{
        background-color: {surface};
        color: {text};
        border: 1px solid {border};
        border-radius: 6px;
        padding: 6px 10px;
    }}
    QLineEdit:focus, QComboBox:focus, QSpinBox:focus, QDoubleSpinBox:focus {{
        border: 1px solid {accent};
    }}
    QPushButton#PrimaryButton {{
        background-color: {accent};
        color: #FFFFFF;
        border: none;
        border-radius: 6px;
        padding: 8px 18px;
        font-weight: 600;
    }}
    QPushButton#PrimaryButton:hover {{
        background-color: {accent_hover};
    }}
    QPushButton#PrimaryButton:disabled {{
        background-color: {border};
        color: {muted};
    }}
    QPushButton#SecondaryButton {{
        background-color: {surface};
        color: {text};
        border: 1px solid {border};
        border-radius: 6px;
        padding: 7px 14px;
    }}
    QPushButton#SecondaryButton:hover {{
        background-color: {hover};
        border-color: {accent};
    }}
    QPushButton#LinkButton {{
        background: transparent;
        color: {accent};
        border: none;
        padding: 4px 2px;
        font-weight: 600;
    }}
    QProgressBar {{
        border: 1px solid {border};
        border-radius: 6px;
        background-color: {surface};
        text-align: center;
    }}
    QProgressBar::chunk {{
        background-color: {accent};
        border-radius: 5px;
    }}
    QFrame#StatusBanner {{
        background-color: {ok_bg};
        border: 1px solid {border};
        border-radius: 8px;
    }}
    QFrame#StatusBanner QLabel {{
        background: transparent;
        color: {ok_fg};
        font-weight: 500;
    }}
    QFrame#StatusBanner[error="true"] {{
        background-color: {err_bg};
    }}
    QFrame#StatusBanner[error="true"] QLabel {{
        color: {err_fg};
    }}
    QLabel#ErrorBanner {{
        color: {err_fg};
        background-color: {err_bg};
        border-radius: 6px;
        padding: 8px 12px;
    }}
    QRadioButton#ProfileRadio {{
        font-weight: 600;
        font-size: 14px;
        background: transparent;
    }}
    QCheckBox {{
        background: transparent;
    }}
    """


class ConvertItMainWindow(QMainWindow):
    """Main desktop window coordinating Profile Setup, Home Page, and Workbench Page."""

    def __init__(self, bridge: JavaBridgeClient, app: QApplication) -> None:
        super().__init__()
        self._bridge = bridge
        self._app = app

        self.setWindowTitle("Convert It")
        self.resize(1040, 720)
        self.setMinimumSize(820, 580)

        self._stack = QStackedWidget()
        self.setCentralWidget(self._stack)

        self._profile_view = ProfileSetupView()
        self._home_view = HomeView()
        self._workbench_view = WorkbenchView()

        self._stack.addWidget(self._profile_view)   # index 0
        self._stack.addWidget(self._home_view)      # index 1
        self._stack.addWidget(self._workbench_view) # index 2

        # Wire view signals
        self._profile_view.profile_saved.connect(self._on_profile_saved)
        self._profile_view.cancelled.connect(lambda: self._stack.setCurrentWidget(self._home_view))

        self._home_view.open_profile_requested.connect(self._open_profile_settings)
        self._home_view.operation_selected.connect(self._open_workbench)

        self._workbench_view.back_requested.connect(lambda: self._stack.setCurrentWidget(self._home_view))
        self._workbench_view.run_requested.connect(self._on_run_job)
        self._workbench_view.cancel_requested.connect(self._on_cancel_job)
        self._workbench_view.commit_requested.connect(self._on_commit_output)
        self._workbench_view.discard_requested.connect(self._on_discard_job)

        # Wire bridge async events
        self._bridge.job_progress.connect(self._workbench_view.on_job_progress)
        self._bridge.job_completed.connect(self._workbench_view.on_job_completed)
        self._bridge.job_failed.connect(self._workbench_view.on_job_failed)

        self._bootstrap()

    def _bootstrap(self) -> None:
        ping = self._bridge.send_sync("ping")
        if not ping.get("ok"):
            QMessageBox.critical(self, "Startup Error", f"Backend failed to respond: {ping}")
            return
        self._apply_theme(str(ping.get("theme", "LIGHT")))

        if bool(ping.get("firstRun", True)):
            profiles_resp = self._bridge.send_sync("get_profiles")
            self._profile_view.load_profiles(profiles_resp, is_first_run=True)
            self._stack.setCurrentWidget(self._profile_view)
        else:
            self._reload_operations()
            self._stack.setCurrentWidget(self._home_view)

    def _apply_theme(self, theme: str) -> None:
        self._app.setStyleSheet(build_stylesheet(theme))

    def _open_profile_settings(self) -> None:
        resp = self._bridge.send_sync("get_profiles")
        self._profile_view.load_profiles(resp, is_first_run=False)
        self._stack.setCurrentWidget(self._profile_view)

    def _on_profile_saved(self, profile_id: str, selected_modules: List[str], allow_beta: bool, theme: str) -> None:
        resp = self._bridge.send_sync(
            "set_profile",
            {
                "profile": profile_id,
                "selectedModules": selected_modules,
                "allowBeta": allow_beta,
                "theme": theme,
            },
        )
        if not resp.get("ok"):
            self._profile_view.show_error(str(resp.get("error", "Failed to save profile.")))
            return
        self._apply_theme(str(resp.get("theme", theme)))
        self._reload_operations()
        self._stack.setCurrentWidget(self._home_view)

    def _reload_operations(self) -> None:
        resp = self._bridge.send_sync("list_operations")
        ops = resp.get("operations", [])
        active_profile = str(resp.get("activeProfile", "PRO"))
        self._home_view.set_operations(ops, active_profile)

    def _open_workbench(self, operation: Dict[str, Any]) -> None:
        self._workbench_view.load_operation(operation)
        self._stack.setCurrentWidget(self._workbench_view)

    def _on_run_job(
        self, job_id: str, op_id: str, input_paths: List[str], options: Dict[str, Any], confirmed: bool
    ) -> None:
        def _on_ack(resp: Dict[str, Any]) -> None:
            if not resp.get("ok"):
                self._workbench_view.on_job_failed(job_id, str(resp.get("error", "Request rejected.")), "")

        self._bridge.send_request(
            "run_job",
            {
                "jobId": job_id,
                "operationId": op_id,
                "inputPaths": input_paths,
                "options": options,
                "confirmed": confirmed,
            },
            on_response=_on_ack,
        )

    def _on_cancel_job(self, job_id: str) -> None:
        self._bridge.send_request("cancel_job", {"jobId": job_id})

    def _on_commit_output(self, job_id: str, target_path: str, is_directory: bool) -> None:
        def _on_resp(resp: Dict[str, Any]) -> None:
            if resp.get("ok"):
                self._workbench_view.on_commit_succeeded(
                    job_id,
                    list(resp.get("committedPaths", [])),
                    str(resp.get("outputDir", "")),
                )
            else:
                self._workbench_view.on_job_failed(job_id, str(resp.get("error", "Failed to save output.")), "")

        self._bridge.send_request(
            "commit_output",
            {"jobId": job_id, "targetPath": target_path, "isDirectory": is_directory},
            on_response=_on_resp,
        )

    def _on_discard_job(self, job_id: str) -> None:
        self._bridge.send_request("discard_job", {"jobId": job_id})

    def closeEvent(self, event: QCloseEvent) -> None:
        self._bridge.shutdown()
        super().closeEvent(event)


def parse_args(argv: List[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description="Convert It v1.0.0 PySide6 Desktop Frontend")
    parser.add_argument("--java-exe", required=True, help="Path to Java 21+ executable")
    parser.add_argument("--module-path", required=True, help="JPMS module path for Convert It backend")
    return parser.parse_args(argv)


def main(argv: List[str] | None = None) -> int:
    args = parse_args(sys.argv[1:] if argv is None else argv)
    app = QApplication(sys.argv)
    app.setApplicationName("Convert It")

    bridge = JavaBridgeClient(args.java_exe, args.module_path)
    bridge.start()
    app.aboutToQuit.connect(bridge.shutdown)

    window = ConvertItMainWindow(bridge, app)
    window.show()
    return app.exec()


if __name__ == "__main__":
    raise SystemExit(main())
