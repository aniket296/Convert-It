package org.convertit.sdk.api.manifest;

/**
 * Module and Shared Engine release channels ({@code REQ-INS-002}, {@code Doc 5 Section 9}).
 */
public enum ReleaseChannel {
    /** Eligible for Basic, Pro, and Master profiles by default. */
    STABLE(true),

    /** Never installed silently by default; requires explicit user opt-in in Customized or Module Manager. */
    BETA(false),

    /** Experimental early-stage modules; hidden by default and requires explicit opt-in. */
    DEV_PREVIEW(false);

    private final boolean eligibleForDefaultProfiles;

    ReleaseChannel(boolean eligibleForDefaultProfiles) {
        this.eligibleForDefaultProfiles = eligibleForDefaultProfiles;
    }

    /** Returns {@code true} only for {@link #STABLE} ({@code REQ-INS-002}). */
    public boolean isEligibleForDefaultProfiles() {
        return eligibleForDefaultProfiles;
    }
}
