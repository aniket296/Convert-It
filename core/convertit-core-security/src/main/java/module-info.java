/**
 * Cryptographic Package & Catalogue Verification module for Convert It ({@code Phase Impl-4.1}).
 *
 * <p>Enforces Ed25519 signature verification ({@code REQ-MOD-002}), per-entry SHA-256 checksum
 * validation inside {@code .citmod} archives ({@code REQ-MOD-001}), key rotation, and module/key
 * revocation list enforcement ({@code Doc 8 Section 4}).
 */
module org.convertit.core.security {
    requires transitive org.convertit.sdk.api;

    exports org.convertit.core.security.signing;
}
