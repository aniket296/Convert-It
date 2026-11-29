package org.convertit.sdk.api.options;

/**
 * Progressive disclosure tier for configurable operation options ({@code REQ-GUI-006}).
 */
public enum OptionVisibility {
    /** Displayed by default in Stage 4 (Configure Options) for rapid everyday use. */
    ESSENTIAL,

    /** Placed inside the collapsible "Advanced Settings" accordion. */
    ADVANCED
}
