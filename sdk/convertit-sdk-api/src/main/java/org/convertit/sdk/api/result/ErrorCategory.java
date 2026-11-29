package org.convertit.sdk.api.result;

/**
 * Deterministic failure classification for operation diagnostics ({@code Doc 4 Section 7.2}).
 */
public enum ErrorCategory {
    /** Input file magic bytes do not match declared extension or header is invalid. */
    INVALID_INPUT_FORMAT,

    /** Encrypted container, PDF, or database requires a password or the supplied password was rejected. */
    PASSWORD_REQUIRED_OR_WRONG,

    /** Damaged stream, truncated archive, broken XRef table, or CRC mismatch. */
    CORRUPTED_STRUCTURE,

    /** File uses a feature outside the declared {@code SupportLevel} (e.g. DRM or dynamic XFA). */
    UNSUPPORTED_FEATURE,

    /** Zip-Slip traversal, symlink escape, decompression bomb ratio, or XXE guardrail tripped. */
    SECURITY_GUARDRAIL_TRIPPED,

    /** Scratch volume out of disk space or worker memory cap exceeded. */
    RESOURCE_LIMIT_EXCEEDED,

    /** Isolated helper process crashed, missed heartbeats, or timed out. */
    WORKER_PROCESS_FAULT,

    /** Operation was cleanly cancelled by the user. */
    USER_CANCELLED
}
