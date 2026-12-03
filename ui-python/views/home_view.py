"""
Screen 1 — Plain Home Page: App title, single search bar, Profile button, responsive tool grid,
and subtle offline/zero-history footer.
"""
from __future__ import annotations

from typing import Any, Dict, List

from PySide6.QtCore import Qt, Signal
from PySide6.QtGui import QMouseEvent
from PySide6.QtWidgets import (
    QFrame,
    QGridLayout,
    QHBoxLayout,
    QLabel,
    QLineEdit,
    QPushButton,
    QScrollArea,
    QVBoxLayout,
    QWidget,
)


class _ToolCard(QFrame):
    """Plain clickable flat card showing tool Title and 1-line description."""

    clicked = Signal(dict)

    def __init__(self, operation: Dict[str, Any], parent: QWidget | None = None) -> None:
        super().__init__(parent)
        self._operation = operation
        self.setObjectName("ToolCard")
        self.setCursor(Qt.CursorShape.PointingHandCursor)
        self.setMinimumHeight(92)

        layout = QVBoxLayout(self)
        layout.setContentsMargins(16, 14, 16, 14)
        layout.setSpacing(6)

        title = QLabel(str(operation.get("title", "")))
        title.setObjectName("CardTitle")
        title.setWordWrap(True)

        summary = QLabel(str(operation.get("shortSummary", "")))
        summary.setObjectName("CardSummary")
        summary.setWordWrap(True)

        layout.addWidget(title)
        layout.addWidget(summary)
        layout.addStretch(1)

    def mouseReleaseEvent(self, event: QMouseEvent) -> None:
        if event.button() == Qt.MouseButton.LeftButton:
            self.clicked.emit(self._operation)
        super().mouseReleaseEvent(event)


class HomeView(QWidget):
    """Plain Home Page displaying all operations enabled for the active profile."""

    operation_selected = Signal(dict)
    open_profile_requested = Signal()

    def __init__(self, parent: QWidget | None = None) -> None:
        super().__init__(parent)
        self._all_operations: List[Dict[str, Any]] = []
        self._active_profile = "PRO"

        root = QVBoxLayout(self)
        root.setContentsMargins(28, 22, 28, 16)
        root.setSpacing(18)

        # Top Bar: App title + clean search bar + subtle Profile button
        top_bar = QHBoxLayout()
        top_bar.setSpacing(14)

        app_title = QLabel("Convert It")
        app_title.setObjectName("AppBrand")

        self._search_input = QLineEdit()
        self._search_input.setPlaceholderText("Search tools, e.g. PDF, ZIP, CSV...")
        self._search_input.setClearButtonEnabled(True)
        self._search_input.setMinimumHeight(38)
        self._search_input.textChanged.connect(self._render_grid)

        self._profile_btn = QPushButton("Profile")
        self._profile_btn.setObjectName("SecondaryButton")
        self._profile_btn.setMinimumHeight(38)
        self._profile_btn.clicked.connect(self.open_profile_requested.emit)

        top_bar.addWidget(app_title)
        top_bar.addWidget(self._search_input, 1)
        top_bar.addWidget(self._profile_btn)
        root.addLayout(top_bar)

        # Scrollable responsive tool grid
        self._scroll = QScrollArea()
        self._scroll.setWidgetResizable(True)
        self._scroll.setFrameShape(QFrame.Shape.NoFrame)

        self._grid_host = QWidget()
        self._grid_layout = QGridLayout(self._grid_host)
        self._grid_layout.setContentsMargins(2, 2, 2, 2)
        self._grid_layout.setSpacing(14)
        self._grid_layout.setAlignment(Qt.AlignmentFlag.AlignTop)
        self._scroll.setWidget(self._grid_host)
        root.addWidget(self._scroll, 1)

        # Subtle 1-line footer
        self._footer_lbl = QLabel("100% Offline  ·  Zero History")
        self._footer_lbl.setObjectName("FooterLabel")
        self._footer_lbl.setAlignment(Qt.AlignmentFlag.AlignCenter)
        root.addWidget(self._footer_lbl)

    def set_operations(self, operations: List[Dict[str, Any]], active_profile: str) -> None:
        self._all_operations = list(operations)
        self._active_profile = active_profile
        self._profile_btn.setText(f"Profile: {active_profile.title()}")
        self._render_grid()

    def resizeEvent(self, event) -> None:  # type: ignore[override]
        super().resizeEvent(event)
        self._render_grid()

    def _render_grid(self) -> None:
        while self._grid_layout.count():
            item = self._grid_layout.takeAt(0)
            w = item.widget()
            if w is not None:
                w.setParent(None)
                w.deleteLater()

        query = self._search_input.text().strip().lower()
        filtered: List[Dict[str, Any]] = []
        for op in self._all_operations:
            if not query:
                filtered.append(op)
                continue
            haystack = " ".join(
                [
                    str(op.get("title", "")),
                    str(op.get("shortSummary", "")),
                    str(op.get("operationId", "")),
                    " ".join(str(k) for k in op.get("keywords", [])),
                ]
            ).lower()
            if query in haystack:
                filtered.append(op)

        if not filtered:
            empty = QLabel("No tools match your search.")
            empty.setObjectName("PageSubtitle")
            empty.setAlignment(Qt.AlignmentFlag.AlignCenter)
            self._grid_layout.addWidget(empty, 0, 0)
            return

        avail_w = max(600, self.width() - 80)
        cols = max(1, min(3, avail_w // 300))

        for idx, op in enumerate(filtered):
            card = _ToolCard(op)
            card.clicked.connect(self.operation_selected.emit)
            self._grid_layout.addWidget(card, idx // cols, idx % cols)
