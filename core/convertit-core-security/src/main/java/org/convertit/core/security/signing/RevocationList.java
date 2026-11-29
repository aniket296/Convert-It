package org.convertit.core.security.signing;

import java.util.Objects;
import java.util.Set;

/**
 * Signed module and signing-key revocation list enforced before loading or installing any
 * {@code .citmod} package ({@code Doc 8 Section 4.2}, {@code REQ-MOD-002}).
 *
 * @param sequenceNumber       monotonically increasing sequence number preventing replay/downgrade attacks
 * @param revokedSigningKeyIds operational signing key IDs that have been revoked
 * @param revokedModuleCoords  specific {@code "<moduleId>@<version>"} releases revoked due to security flaws
 */
public record RevocationList(
        long sequenceNumber,
        Set<String> revokedSigningKeyIds,
        Set<String> revokedModuleCoords
) {
    public RevocationList {
        if (sequenceNumber < 0) {
            throw new IllegalArgumentException("sequenceNumber must be >= 0");
        }
        revokedSigningKeyIds = revokedSigningKeyIds == null ? Set.of() : Set.copyOf(revokedSigningKeyIds);
        revokedModuleCoords = revokedModuleCoords == null ? Set.of() : Set.copyOf(revokedModuleCoords);
    }

    public static RevocationList empty() {
        return new RevocationList(1L, Set.of(), Set.of());
    }

    public boolean isKeyRevoked(String keyId) {
        Objects.requireNonNull(keyId, "keyId must not be null");
        return revokedSigningKeyIds.contains(keyId);
    }

    public boolean isModuleVersionRevoked(String moduleId, String version) {
        Objects.requireNonNull(moduleId, "moduleId must not be null");
        Objects.requireNonNull(version, "version must not be null");
        return revokedModuleCoords.contains(moduleId + "@" + version);
    }
}
