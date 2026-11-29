package org.convertit.sdk.api.manifest;

/**
 * Tracks how a module or shared engine was installed so profile switches never silently remove
 * manually installed user modules ({@code REQ-INS-005}, {@code Doc 5 Section 8.2}).
 */
public enum InstallOrigin {
    /** Installed automatically as part of selecting the Basic, Pro, or Master profile. */
    PROFILE_AUTOMATIC,

    /** Explicitly chosen and installed by the user via Customized install or In-App Module Manager. */
    USER_MANUAL,

    /** Installed automatically to satisfy a required dependency of another installed module. */
    DEPENDENCY_AUTOMATIC
}
