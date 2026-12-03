"""
First-run & Settings 4-Profile Selector View (Basic, Pro, Master, Customized + Light/Dark theme).
"""
from __future__ import annotations

from typing import Any, Dict, List

from PySide6.QtCore import Qt, Signal
from PySide6.QtWidgets import (
    QButtonGroup,
    QCheckBox,
    QComboBox,
    QFrame,
    QGridLayout,
    QHBoxLayout,
    QLabel,
    QPushButton,
    QRadioButton,
    QScrollArea,
    QVBoxLayout,
    QWidget,
)


class ProfileSetupView(QWidget):
    """Plain 4-profile selector shown on first run or from the top-right Profile button."""

    profile_saved = Signal(str, list, bool, str)  # profileId, selectedModules, allowBeta, theme
    cancelled = Signal()

    def __init__(self, parent: QWidget | None = None) -> None:
        super().__init__(parent)
        self._profile_radios: Dict[str, QRadioButton] = {}
        self._module_checks: Dict[str, QCheckBox] = {}
        self._all_modules: List[Dict[str, Any]] = []
        self._is_first_run = True

        outer = QVBoxLayout(self)
        outer.setContentsMargins(40, 32, 40, 28)
        outer.setSpacing(18)

        # Header
        header_row = QHBoxLayout()
        title_box = QVBoxLayout()
        title_box.setSpacing(4)
        self._title_lbl = QLabel("Choose Your Convert It Profile")
        self._title_lbl.setObjectName("PageTitle")
        self._subtitle_lbl = QLabel(
            "Select which toolkit modules are active. You can change this anytime. Everything runs 100% offline."
        )
        self._subtitle_lbl.setObjectName("PageSubtitle")
        title_box.addWidget(self._title_lbl)
        title_box.addWidget(self._subtitle_lbl)
        header_row.addLayout(title_box, 1)

        # Light / Dark theme selector
        theme_row = QHBoxLayout()
        theme_row.setSpacing(8)
        theme_lbl = QLabel("Theme:")
        theme_lbl.setObjectName("FieldLabel")
        self._theme_combo = QComboBox()
        self._theme_combo.addItem("Light", "LIGHT")
        self._theme_combo.addItem("Dark", "DARK")
        self._theme_combo.setFixedWidth(110)
        theme_row.addWidget(theme_lbl)
        theme_row.addWidget(self._theme_combo)
        header_row.addLayout(theme_row)
        outer.addLayout(header_row)

        # 4 Profile Cards (2x2 grid)
        self._profile_group = QButtonGroup(self)
        self._cards_grid = QGridLayout()
        self._cards_grid.setSpacing(12)
        outer.addLayout(self._cards_grid)

        # Customized module picker (only visible when CUSTOMIZED is selected)
        self._custom_container = QFrame()
        self._custom_container.setObjectName("SectionCard")
        custom_layout = QVBoxLayout(self._custom_container)
        custom_layout.setContentsMargins(16, 14, 16, 14)
        custom_layout.setSpacing(8)

        custom_hdr = QHBoxLayout()
        custom_title = QLabel("Select Individual Modules")
        custom_title.setObjectName("SectionTitle")
        self._beta_check = QCheckBox("Allow Beta modules (opt-in)")
        self._beta_check.toggled.connect(self._on_beta_toggled)
        custom_hdr.addWidget(custom_title)
        custom_hdr.addStretch(1)
        custom_hdr.addWidget(self._beta_check)
        custom_layout.addLayout(custom_hdr)

        self._mod_scroll = QScrollArea()
        self._mod_scroll.setWidgetResizable(True)
        self._mod_scroll.setFrameShape(QFrame.Shape.NoFrame)
        self._mod_list_widget = QWidget()
        self._mod_list_layout = QVBoxLayout(self._mod_list_widget)
        self._mod_list_layout.setContentsMargins(2, 2, 2, 2)
        self._mod_list_layout.setSpacing(6)
        self._mod_scroll.setWidget(self._mod_list_widget)
        custom_layout.addWidget(self._mod_scroll, 1)

        self._custom_container.setVisible(False)
        outer.addWidget(self._custom_container, 1)

        self._error_lbl = QLabel("")
        self._error_lbl.setObjectName("ErrorBanner")
        self._error_lbl.setVisible(False)
        outer.addWidget(self._error_lbl)

        # Bottom action buttons
        btn_row = QHBoxLayout()
        btn_row.addStretch(1)
        self._cancel_btn = QPushButton("Cancel")
        self._cancel_btn.setObjectName("SecondaryButton")
        self._cancel_btn.clicked.connect(self.cancelled.emit)
        self._save_btn = QPushButton("Save & Continue")
        self._save_btn.setObjectName("PrimaryButton")
        self._save_btn.clicked.connect(self._on_save_clicked)
        btn_row.addWidget(self._cancel_btn)
        btn_row.addWidget(self._save_btn)
        outer.addLayout(btn_row)

    def load_profiles(self, data: Dict[str, Any], is_first_run: bool) -> None:
        self._is_first_run = is_first_run
        self._cancel_btn.setVisible(not is_first_run)
        self._error_lbl.setVisible(False)

        active_profile = str(data.get("activeProfile", "PRO"))
        theme = str(data.get("theme", "LIGHT"))
        allow_beta = bool(data.get("allowBeta", False))
        self._beta_check.setChecked(allow_beta)

        idx = self._theme_combo.findData(theme)
        if idx >= 0:
            self._theme_combo.setCurrentIndex(idx)

        # Clear prior cards
        while self._cards_grid.count():
            item = self._cards_grid.takeAt(0)
            w = item.widget()
            if w is not None:
                w.setParent(None)
                w.deleteLater()
        self._profile_radios.clear()

        profiles = data.get("profiles", [])
        for i, prof in enumerate(profiles):
            pid = str(prof.get("id", ""))
            name = str(prof.get("name", pid))
            desc = str(prof.get("description", ""))
            mod_count = int(prof.get("moduleCount", 0))

            card = QFrame()
            card.setObjectName("ToolCard")
            card_layout = QVBoxLayout(card)
            card_layout.setContentsMargins(16, 14, 16, 14)
            card_layout.setSpacing(6)

            rb = QRadioButton(f"{name}  ({mod_count} modules)")
            rb.setObjectName("ProfileRadio")
            rb.toggled.connect(self._on_profile_changed)
            self._profile_group.addButton(rb)
            self._profile_radios[pid] = rb

            desc_lbl = QLabel(desc)
            desc_lbl.setWordWrap(True)
            desc_lbl.setObjectName("CardSummary")

            card_layout.addWidget(rb)
            card_layout.addWidget(desc_lbl)
            self._cards_grid.addWidget(card, i // 2, i % 2)

            if pid == active_profile:
                rb.setChecked(True)

        # Populate Customized checkboxes
        while self._mod_list_layout.count():
            item = self._mod_list_layout.takeAt(0)
            w = item.widget()
            if w is not None:
                w.setParent(None)
                w.deleteLater()
        self._module_checks.clear()
        self._all_modules = list(data.get("allModules", []))

        for mod in self._all_modules:
            mod_id = str(mod.get("moduleId", ""))
            display = str(mod.get("displayName", mod_id))
            channel = str(mod.get("channel", "STABLE"))
            enabled = bool(mod.get("enabled", False))
            label = f"{display}  [Beta]" if channel != "STABLE" else display
            cb = QCheckBox(label)
            cb.setChecked(enabled)
            if channel != "STABLE" and not allow_beta:
                cb.setEnabled(False)
                cb.setChecked(False)
            self._module_checks[mod_id] = cb
            self._mod_list_layout.addWidget(cb)
        self._mod_list_layout.addStretch(1)

        self._on_profile_changed()

    def show_error(self, message: str) -> None:
        self._error_lbl.setText(message)
        self._error_lbl.setVisible(True)

    def _selected_profile_id(self) -> str:
        for pid, rb in self._profile_radios.items():
            if rb.isChecked():
                return pid
        return "PRO"

    def _on_profile_changed(self) -> None:
        is_custom = self._selected_profile_id() == "CUSTOMIZED"
        self._custom_container.setVisible(is_custom)

    def _on_beta_toggled(self, checked: bool) -> None:
        for mod in self._all_modules:
            if str(mod.get("channel", "STABLE")) != "STABLE":
                cb = self._module_checks.get(str(mod.get("moduleId", "")))
                if cb is not None:
                    cb.setEnabled(checked)
                    if not checked:
                        cb.setChecked(False)

    def _on_save_clicked(self) -> None:
        self._error_lbl.setVisible(False)
        pid = self._selected_profile_id()
        selected_mods: List[str] = []
        if pid == "CUSTOMIZED":
            selected_mods = [mid for mid, cb in self._module_checks.items() if cb.isChecked()]
            if not selected_mods:
                self.show_error("Please select at least one module for the Customized profile.")
                return
        theme = str(self._theme_combo.currentData() or "LIGHT")
        self.profile_saved.emit(pid, selected_mods, self._beta_check.isChecked(), theme)
