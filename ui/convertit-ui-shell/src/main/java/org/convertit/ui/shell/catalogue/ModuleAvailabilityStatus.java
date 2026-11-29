package org.convertit.ui.shell.catalogue;

/**
 * Module availability badge displayed on every operation card in the Operation Catalogue
 * ({@code REQ-GUI-002}, {@code FR-COR-02}).
 */
public enum ModuleAvailabilityStatus {
    /** Module is installed, verified, and enabled for immediate offline execution. */
    INSTALLED_READY("Installed", true),

    /** Module is installed on disk but currently disabled by the user in Module Manager. */
    INSTALLED_DISABLED("Disabled (Enable in Module Manager)", false),

    /** Module is installed and active, and an approved update is available in the local cache/catalogue. */
    UPDATE_AVAILABLE("Installed (Update Available)", true),

    /** Module is not installed yet; clicking opens the In-App Module Manager to install it. */
    AVAILABLE_IN_CATALOGUE("Not Installed (Click to Install via Module Manager)", false);

    private final String badgeText;
    private final boolean immediatelyExecutable;

    ModuleAvailabilityStatus(String badgeText, boolean immediatelyExecutable) {
        this.badgeText = badgeText;
        this.immediatelyExecutable = immediatelyExecutable;
    }

    public String badgeText() {
        return badgeText;
    }

    public boolean isImmediatelyExecutable() {
        return immediatelyExecutable;
    }
}
