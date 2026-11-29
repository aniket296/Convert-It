package org.convertit.ui.shell.theme;

import java.util.Objects;

/**
 * Manages user-configurable theme, font scaling ({@code 100% - 200%}), keyboard navigation focus ring,
 * and 1-click skippable onboarding state ({@code REQ-GUI-006}, {@code REQ-GUI-007}, {@code NFR-USA-01}).
 */
public final class ThemeAndAccessibilityManager {

    private AppTheme activeTheme = AppTheme.DARK_PRIMER;
    private int fontScalePercent = 100;
    private boolean alwaysShowKeyboardFocusRings = true;
    private boolean onboardingDismissed = false;

    /** Creates a new theme and accessibility manager with Primer Dark and 100% font scale defaults. */
    public ThemeAndAccessibilityManager() {
    }

    public AppTheme activeTheme() {
        return activeTheme;
    }

    public void setActiveTheme(AppTheme theme) {
        this.activeTheme = Objects.requireNonNull(theme, "theme must not be null");
    }

    public int fontScalePercent() {
        return fontScalePercent;
    }

    /**
     * Updates UI font scale between {@code 100%} and {@code 200%} ({@code REQ-GUI-007}).
     */
    public void setFontScalePercent(int scalePercent) {
        if (scalePercent < 100 || scalePercent > 200) {
            throw new IllegalArgumentException("fontScalePercent must be between 100 and 200, got: " + scalePercent);
        }
        this.fontScalePercent = scalePercent;
    }

    public boolean isAlwaysShowKeyboardFocusRings() {
        return alwaysShowKeyboardFocusRings;
    }

    public void setAlwaysShowKeyboardFocusRings(boolean show) {
        this.alwaysShowKeyboardFocusRings = show;
    }

    /** Returns {@code true} if the minimal onboarding overlay has been completed or skipped ({@code REQ-GUI-006}). */
    public boolean isOnboardingDismissed() {
        return onboardingDismissed;
    }

    /** Skips or completes the onboarding tour in a single click ({@code REQ-GUI-006}). */
    public void skipOrCompleteOnboarding() {
        this.onboardingDismissed = true;
    }

    /**
     * Generates the root CSS stylesheet variables for JavaFX scene rendering based on the active theme
     * and font scaling percentage.
     */
    public String toJavaFxRootStyleCss() {
        int baseFontPx = Math.round(14.0f * (fontScalePercent / 100.0f));
        return String.format(
                "-fx-base: %s; -fx-background: %s; -fx-text-background-color: %s; -fx-accent: %s; -fx-font-size: %dpx;",
                activeTheme.backgroundHex(),
                activeTheme.backgroundHex(),
                activeTheme.foregroundHex(),
                activeTheme.accentHex(),
                baseFontPx
        );
    }
}
