package org.convertit.sdk.api.format;

/**
 * Six-tier format and operation support classification enforced across the UI,
 * documentation, pre-flight validator, and Module SDK ({@code REQ-OPS-004}, Design Rule 7.A).
 */
public enum SupportLevel {
    /** Complete read, write, validation, and structural transformation coverage for standard files. */
    FULL("Fully Supported", true),

    /**
     * Core content is accurately processed, but specific advanced/proprietary features
     * are flattened or omitted with a mandatory limitation disclosure.
     */
    LIMITED("Supported with Limitations", true),

    /**
     * Structure, metadata, headers, tables, or previews can be inspected and exported to
     * structured reports, but the native format cannot be modified or written back.
     */
    READ_ONLY("Read-Only Inspection", true),

    /**
     * Best-effort carving, salvage, or stream extraction from damaged, truncated, or
     * partially corrupted container formats. Always emits an item-level recovery report.
     */
    PARTIAL_RECOVERY("Partial Extraction / Recovery", true),

    /**
     * Available only in Beta or Developer Preview modules. Never installed by default
     * in Basic, Pro, or Master profiles ({@code REQ-INS-002}).
     */
    EXPERIMENTAL("Experimental", true),

    /**
     * Explicitly recognized by magic bytes or extension so the application can provide a clear,
     * honest explanation rather than a generic failure.
     */
    UNSUPPORTED("Unsupported", false);

    private final String badgeLabel;
    private final boolean executable;

    SupportLevel(String badgeLabel, boolean executable) {
        this.badgeLabel = badgeLabel;
        this.executable = executable;
    }

    /** Returns the user-facing badge text displayed in the Operation Catalogue. */
    public String badgeLabel() {
        return badgeLabel;
    }

    /** Returns {@code true} if operations with this support level can be executed. */
    public boolean isExecutable() {
        return executable;
    }

    /** Returns {@code true} if a non-blank limitation disclosure is mandatory ({@code supportLevel != FULL}). */
    public boolean requiresLimitationDisclosure() {
        return this != FULL;
    }
}
