package org.convertit.ui.shell.theme;

/**
 * Configurable application visual themes including High-Contrast accessibility support
 * ({@code REQ-GUI-007}, {@code NFR-USA-01}, {@code UDP-001}).
 */
public enum AppTheme {
    DARK_PRIMER("Primer Dark", true, false, "#0D1117", "#E6EDF3", "#2F81F7"),
    LIGHT_PRIMER("Primer Light", false, false, "#FFFFFF", "#1F2328", "#0969DA"),
    NORD_DARK("Nord Dark", true, false, "#2E3440", "#ECEFF4", "#88C0D0"),
    HIGH_CONTRAST_DARK("High Contrast (WCAG AAA)", true, true, "#000000", "#FFFFFF", "#FFD700");

    private final String displayName;
    private final boolean dark;
    private final boolean highContrast;
    private final String backgroundHex;
    private final String foregroundHex;
    private final String accentHex;

    AppTheme(
            String displayName,
            boolean dark,
            boolean highContrast,
            String backgroundHex,
            String foregroundHex,
            String accentHex
    ) {
        this.displayName = displayName;
        this.dark = dark;
        this.highContrast = highContrast;
        this.backgroundHex = backgroundHex;
        this.foregroundHex = foregroundHex;
        this.accentHex = accentHex;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isDark() {
        return dark;
    }

    public boolean isHighContrast() {
        return highContrast;
    }

    public String backgroundHex() {
        return backgroundHex;
    }

    public String foregroundHex() {
        return foregroundHex;
    }

    public String accentHex() {
        return accentHex;
    }
}
