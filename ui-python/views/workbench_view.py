"""
Screen 2 — Focused Single-Tool Workbench:
Drag-and-drop zone, dynamic options (Essential visible + Advanced collapsed),
single Run button, progress + Cancel, and immediate native Save As flow (zero preview pane).
"""
from __future__ import annotations

import os
import sys
import uuid
from pathlib import Path
from typing import Any, Dict, List, Optional

from PySide6.QtCore import Qt, Signal
from PySide6.QtGui import QDragEnterEvent, QDropEvent, QMouseEvent
from PySide6.QtWidgets import (
    QCheckBox,
    QComboBox,
    QDoubleSpinBox,
    QFileDialog,
    QFormLayout,
    QFrame,
    QHBoxLayout,
    QLabel,
    QLineEdit,
    QPushButton,
    QProgressBar,
    QScrollArea,
    QSpinBox,
    QVBoxLayout,
    QWidget,
)


class _DropZone(QFrame):
    """Native OS drag-and-drop area + click-to-browse file picker."""

    files_added = Signal(list)

    def __init__(self, parent: QWidget | None = None) -> None:
        super().__init__(parent)
        self.setObjectName("DropZone")
        self.setAcceptDrops(True)
        self.setCursor(Qt.CursorShape.PointingHandCursor)
        self.setMinimumHeight(112)

        layout = QVBoxLayout(self)
        layout.setAlignment(Qt.AlignmentFlag.AlignCenter)
        layout.setSpacing(4)

        lbl = QLabel("Drop files here or click to browse")
        lbl.setObjectName("DropZoneTitle")
        lbl.setAlignment(Qt.AlignmentFlag.AlignCenter)

        hint = QLabel("Files are read locally in read-only mode. Original files are never modified.")
        hint.setObjectName("CardSummary")
        hint.setAlignment(Qt.AlignmentFlag.AlignCenter)

        layout.addWidget(lbl)
        layout.addWidget(hint)

    def dragEnterEvent(self, event: QDragEnterEvent) -> None:
        if event.mimeData().hasUrls():
            event.acceptProposedAction()
        else:
            event.ignore()

    def dropEvent(self, event: QDropEvent) -> None:
        paths: List[str] = []
        for url in event.mimeData().urls():
            local = url.toLocalFile()
            if local and os.path.isfile(local):
                paths.append(local)
        if paths:
            self.files_added.emit(paths)

    def mouseReleaseEvent(self, event: QMouseEvent) -> None:
        if event.button() == Qt.MouseButton.LeftButton:
            selected, _ = QFileDialog.getOpenFileNames(self, "Select Input File(s)")
            if selected:
                self.files_added.emit(selected)
        super().mouseReleaseEvent(event)


class WorkbenchView(QWidget):
    """Focused single-tool workbench without preview pane or history clutter."""

    back_requested = Signal()
    run_requested = Signal(str, str, list, dict, bool)       # jobId, opId, inputPaths, options, confirmed
    cancel_requested = Signal(str)                           # jobId
    commit_requested = Signal(str, str, bool)                # jobId, targetPath, isDirectory
    discard_requested = Signal(str)                          # jobId

    def __init__(self, parent: QWidget | None = None) -> None:
        super().__init__(parent)
        self._operation: Dict[str, Any] = {}
        self._input_paths: List[str] = []
        self._option_widgets: Dict[str, tuple[str, QWidget]] = {}
        self._password_widgets: List[QLineEdit] = []
        self._active_job_id: Optional[str] = None
        self._last_output_dir: Optional[str] = None

        outer = QVBoxLayout(self)
        outer.setContentsMargins(28, 22, 28, 20)
        outer.setSpacing(16)

        # Header: <- Back + Title & 1-line summary
        hdr = QHBoxLayout()
        hdr.setSpacing(14)
        self._back_btn = QPushButton("← Back")
        self._back_btn.setObjectName("SecondaryButton")
        self._back_btn.setFixedHeight(36)
        self._back_btn.clicked.connect(self._on_back)

        title_box = QVBoxLayout()
        title_box.setSpacing(2)
        self._title_lbl = QLabel("")
        self._title_lbl.setObjectName("PageTitle")
        self._summary_lbl = QLabel("")
        self._summary_lbl.setObjectName("PageSubtitle")
        self._summary_lbl.setWordWrap(True)
        title_box.addWidget(self._title_lbl)
        title_box.addWidget(self._summary_lbl)

        hdr.addWidget(self._back_btn, 0, Qt.AlignmentFlag.AlignTop)
        hdr.addLayout(title_box, 1)
        outer.addLayout(hdr)

        # Scrollable main form body
        scroll = QScrollArea()
        scroll.setWidgetResizable(True)
        scroll.setFrameShape(QFrame.Shape.NoFrame)
        body = QWidget()
        body_layout = QVBoxLayout(body)
        body_layout.setContentsMargins(2, 2, 2, 2)
        body_layout.setSpacing(16)

        # Drag-and-drop zone
        self._drop_zone = _DropZone()
        self._drop_zone.files_added.connect(self._add_files)
        body_layout.addWidget(self._drop_zone)

        # Selected files list
        self._files_container = QFrame()
        self._files_container.setObjectName("SectionCard")
        self._files_layout = QVBoxLayout(self._files_container)
        self._files_layout.setContentsMargins(14, 10, 14, 10)
        self._files_layout.setSpacing(6)
        self._files_container.setVisible(False)
        body_layout.addWidget(self._files_container)

        # Essential Options section
        self._essential_card = QFrame()
        self._essential_card.setObjectName("SectionCard")
        self._essential_form = QFormLayout(self._essential_card)
        self._essential_form.setContentsMargins(16, 14, 16, 14)
        self._essential_form.setSpacing(10)
        self._essential_card.setVisible(False)
        body_layout.addWidget(self._essential_card)

        # Collapsible Advanced Options section (hidden if no advanced options)
        self._advanced_toggle = QPushButton("Advanced Options ▸")
        self._advanced_toggle.setObjectName("LinkButton")
        self._advanced_toggle.setCheckable(True)
        self._advanced_toggle.toggled.connect(self._on_advanced_toggled)
        self._advanced_toggle.setVisible(False)
        body_layout.addWidget(self._advanced_toggle, 0, Qt.AlignmentFlag.AlignLeft)

        self._advanced_card = QFrame()
        self._advanced_card.setObjectName("SectionCard")
        self._advanced_form = QFormLayout(self._advanced_card)
        self._advanced_form.setContentsMargins(16, 14, 16, 14)
        self._advanced_form.setSpacing(10)
        self._advanced_card.setVisible(False)
        body_layout.addWidget(self._advanced_card)

        # Required confirmation checkbox (shown only when requiresConfirmation == true)
        self._confirm_check = QCheckBox(
            "I confirm this operation will permanently transform or redact content in the new output file."
        )
        self._confirm_check.setVisible(False)
        self._confirm_check.toggled.connect(self._sync_run_enabled)
        body_layout.addWidget(self._confirm_check)

        body_layout.addStretch(1)
        scroll.setWidget(body)
        outer.addWidget(scroll, 1)

        # Progress bar & status banner
        self._progress_row = QHBoxLayout()
        self._progress_bar = QProgressBar()
        self._progress_bar.setRange(0, 100)
        self._progress_bar.setFixedHeight(22)
        self._cancel_job_btn = QPushButton("Cancel")
        self._cancel_job_btn.setObjectName("SecondaryButton")
        self._cancel_job_btn.clicked.connect(self._on_cancel_job)
        self._progress_row.addWidget(self._progress_bar, 1)
        self._progress_row.addWidget(self._cancel_job_btn)
        self._progress_host = QWidget()
        self._progress_host.setLayout(self._progress_row)
        self._progress_host.setVisible(False)
        outer.addWidget(self._progress_host)

        # Status / Success / Error banner + Open Folder button
        self._banner_frame = QFrame()
        self._banner_frame.setObjectName("StatusBanner")
        banner_layout = QHBoxLayout(self._banner_frame)
        banner_layout.setContentsMargins(14, 10, 14, 10)
        self._banner_lbl = QLabel("")
        self._banner_lbl.setWordWrap(True)
        self._open_folder_btn = QPushButton("Open Folder")
        self._open_folder_btn.setObjectName("SecondaryButton")
        self._open_folder_btn.clicked.connect(self._on_open_folder)
        self._open_folder_btn.setVisible(False)
        banner_layout.addWidget(self._banner_lbl, 1)
        banner_layout.addWidget(self._open_folder_btn)
        self._banner_frame.setVisible(False)
        outer.addWidget(self._banner_frame)

        # Bottom primary Run button
        action_row = QHBoxLayout()
        action_row.addStretch(1)
        self._run_btn = QPushButton("Run")
        self._run_btn.setObjectName("PrimaryButton")
        self._run_btn.setMinimumSize(150, 40)
        self._run_btn.clicked.connect(self._on_run_clicked)
        action_row.addWidget(self._run_btn)
        outer.addLayout(action_row)

    def load_operation(self, operation: Dict[str, Any]) -> None:
        self._operation = operation
        self._input_paths.clear()
        self._active_job_id = None
        self._last_output_dir = None

        self._title_lbl.setText(str(operation.get("title", "")))
        self._summary_lbl.setText(str(operation.get("shortSummary", "")))

        self._banner_frame.setVisible(False)
        self._open_folder_btn.setVisible(False)
        self._progress_host.setVisible(False)

        self._rebuild_files_list()
        self._rebuild_options(operation.get("options", []))

        req_confirm = bool(operation.get("requiresConfirmation", False))
        self._confirm_check.setChecked(False)
        self._confirm_check.setVisible(req_confirm)

        self._sync_run_enabled()

    def on_job_progress(self, job_id: str, percent: int, message: str) -> None:
        if job_id != self._active_job_id:
            return
        self._progress_bar.setValue(max(0, min(100, percent)))
        self._progress_bar.setFormat(f"{percent}% — {message}")

    def on_job_completed(self, job_id: str, staged_count: int, suggested_name: str, summary: str) -> None:
        if job_id != self._active_job_id:
            return
        self._progress_host.setVisible(False)

        if staged_count <= 1:
            target, _ = QFileDialog.getSaveFileName(self, "Save Output As", suggested_name)
            if target:
                self.commit_requested.emit(job_id, target, False)
            else:
                self.discard_requested.emit(job_id)
                self._active_job_id = None
                self._show_banner("Save cancelled. Temporary staging files were cleaned up.", is_error=False)
                self._sync_run_enabled()
        else:
            folder = QFileDialog.getExistingDirectory(self, f"Select Output Folder ({staged_count} files)")
            if folder:
                self.commit_requested.emit(job_id, folder, True)
            else:
                self.discard_requested.emit(job_id)
                self._active_job_id = None
                self._show_banner("Save cancelled. Temporary staging files were cleaned up.", is_error=False)
                self._sync_run_enabled()

    def on_commit_succeeded(self, job_id: str, committed_paths: List[str], output_dir: str) -> None:
        self._active_job_id = None
        self._last_output_dir = output_dir
        count = len(committed_paths)
        msg = f"Saved {count} file(s) cleanly."
        if count == 1:
            msg = f"Saved: {Path(committed_paths[0]).name}"
        self._show_banner(msg, is_error=False, show_open_folder=bool(output_dir))
        self._sync_run_enabled()

    def on_job_failed(self, job_id: str, error: str, hint: str) -> None:
        if self._active_job_id is not None and job_id != self._active_job_id:
            return
        self._active_job_id = None
        self._progress_host.setVisible(False)
        full = f"{error} {hint}".strip()
        self._show_banner(full, is_error=True)
        self._sync_run_enabled()

    def _add_files(self, paths: List[str]) -> None:
        single_only = str(self._operation.get("multiplicity", "")) == "SINGLE_FILE"
        if single_only and paths:
            self._input_paths = [paths[0]]
        else:
            for p in paths:
                if p not in self._input_paths:
                    self._input_paths.append(p)
        self._rebuild_files_list()
        self._sync_run_enabled()

    def _remove_file(self, path: str) -> None:
        if path in self._input_paths:
            self._input_paths.remove(path)
        self._rebuild_files_list()
        self._sync_run_enabled()

    def _rebuild_files_list(self) -> None:
        while self._files_layout.count():
            item = self._files_layout.takeAt(0)
            w = item.widget()
            if w is not None:
                w.setParent(None)
                w.deleteLater()

        if not self._input_paths:
            self._files_container.setVisible(False)
            return

        self._files_container.setVisible(True)
        for p in self._input_paths:
            row = QWidget()
            row_layout = QHBoxLayout(row)
            row_layout.setContentsMargins(0, 0, 0, 0)
            lbl = QLabel(Path(p).name)
            lbl.setToolTip(p)
            rm_btn = QPushButton("Remove")
            rm_btn.setObjectName("LinkButton")
            rm_btn.clicked.connect(lambda _checked=False, target=p: self._remove_file(target))
            row_layout.addWidget(lbl, 1)
            row_layout.addWidget(rm_btn)
            self._files_layout.addWidget(row)

    def _rebuild_options(self, options: List[Dict[str, Any]]) -> None:
        self._clear_form(self._essential_form)
        self._clear_form(self._advanced_form)
        self._option_widgets.clear()
        self._password_widgets.clear()

        has_essential = False
        has_advanced = False

        for opt in options:
            key = str(opt.get("key", ""))
            label = str(opt.get("label", key))
            help_text = str(opt.get("helpText", ""))
            opt_type = str(opt.get("type", "STRING"))
            visibility = str(opt.get("visibility", "ESSENTIAL"))

            widget = self._create_option_widget(opt)
            if help_text:
                widget.setToolTip(help_text)
            self._option_widgets[key] = (opt_type, widget)

            if visibility == "ADVANCED":
                self._advanced_form.addRow(label, widget)
                has_advanced = True
            else:
                self._essential_form.addRow(label, widget)
                has_essential = True

        self._essential_card.setVisible(has_essential)
        self._advanced_toggle.setChecked(False)
        self._advanced_toggle.setText("Advanced Options ▸")
        self._advanced_toggle.setVisible(has_advanced)
        self._advanced_card.setVisible(False)

    def _create_option_widget(self, opt: Dict[str, Any]) -> QWidget:
        opt_type = str(opt.get("type", "STRING"))
        default_val = opt.get("defaultValue")

        if opt_type == "BOOLEAN":
            cb = QCheckBox()
            cb.setChecked(bool(default_val))
            return cb
        if opt_type == "INT_RANGE":
            sb = QSpinBox()
            sb.setRange(int(opt.get("min", 0)), int(opt.get("max", 1000000)))
            sb.setSingleStep(int(opt.get("step", 1)))
            unit = str(opt.get("unit", ""))
            if unit:
                sb.setSuffix(f" {unit}")
            sb.setValue(int(default_val or 0))
            return sb
        if opt_type == "DOUBLE_RANGE":
            dsb = QDoubleSpinBox()
            dsb.setRange(float(opt.get("min", 0.0)), float(opt.get("max", 100000.0)))
            dsb.setSingleStep(float(opt.get("step", 0.1)))
            dsb.setValue(float(default_val or 0.0))
            return dsb
        if opt_type == "ENUM":
            combo = QComboBox()
            for ch in opt.get("choices", []):
                combo.addItem(str(ch.get("label", ch.get("value", ""))), str(ch.get("value", "")))
            idx = combo.findData(str(default_val or ""))
            if idx >= 0:
                combo.setCurrentIndex(idx)
            return combo
        if opt_type == "PASSWORD":
            pw = QLineEdit()
            pw.setEchoMode(QLineEdit.EchoMode.Password)
            pw.setPlaceholderText("Transient password (never saved)")
            self._password_widgets.append(pw)
            return pw

        le = QLineEdit()
        if default_val is not None:
            le.setText(str(default_val))
        return le

    def _collect_options(self) -> Dict[str, Any]:
        values: Dict[str, Any] = {}
        for key, (opt_type, widget) in self._option_widgets.items():
            if opt_type == "BOOLEAN" and isinstance(widget, QCheckBox):
                values[key] = widget.isChecked()
            elif opt_type == "INT_RANGE" and isinstance(widget, QSpinBox):
                values[key] = widget.value()
            elif opt_type == "DOUBLE_RANGE" and isinstance(widget, QDoubleSpinBox):
                values[key] = widget.value()
            elif opt_type == "ENUM" and isinstance(widget, QComboBox):
                values[key] = widget.currentData()
            elif isinstance(widget, QLineEdit):
                values[key] = widget.text()
        # Immediately clear transient password fields from UI memory after submission
        for pw in self._password_widgets:
            pw.clear()
        return values

    def _on_advanced_toggled(self, expanded: bool) -> None:
        self._advanced_toggle.setText("Advanced Options ▾" if expanded else "Advanced Options ▸")
        self._advanced_card.setVisible(expanded)

    def _on_run_clicked(self) -> None:
        if not self._input_paths or self._active_job_id is not None:
            return
        job_id = str(uuid.uuid4())
        self._active_job_id = job_id
        self._banner_frame.setVisible(False)
        self._open_folder_btn.setVisible(False)
        self._progress_bar.setValue(5)
        self._progress_bar.setFormat("Starting...")
        self._progress_host.setVisible(True)
        self._sync_run_enabled()

        options = self._collect_options()
        confirmed = self._confirm_check.isChecked() if self._confirm_check.isVisible() else True
        self.run_requested.emit(
            job_id,
            str(self._operation.get("operationId", "")),
            list(self._input_paths),
            options,
            confirmed,
        )

    def _on_cancel_job(self) -> None:
        if self._active_job_id:
            self.cancel_requested.emit(self._active_job_id)

    def _on_back(self) -> None:
        if self._active_job_id:
            self.cancel_requested.emit(self._active_job_id)
            self._active_job_id = None
        self._input_paths.clear()
        self.back_requested.emit()

    def _on_open_folder(self) -> None:
        if self._last_output_dir and os.path.isdir(self._last_output_dir):
            if sys.platform == "win32":
                os.startfile(self._last_output_dir)  # type: ignore[attr-defined]

    def _show_banner(self, text: str, is_error: bool, show_open_folder: bool = False) -> None:
        self._banner_frame.setProperty("error", is_error)
        self._banner_frame.style().unpolish(self._banner_frame)
        self._banner_frame.style().polish(self._banner_frame)
        self._banner_lbl.setText(text)
        self._open_folder_btn.setVisible(show_open_folder)
        self._banner_frame.setVisible(True)

    def _sync_run_enabled(self) -> None:
        busy = self._active_job_id is not None
        confirm_ok = (not self._confirm_check.isVisible()) or self._confirm_check.isChecked()
        self._run_btn.setEnabled((not busy) and bool(self._input_paths) and confirm_ok)
        self._back_btn.setEnabled(not busy)

    @staticmethod
    def _clear_form(form: QFormLayout) -> None:
        while form.rowCount() > 0:
            form.removeRow(0)
