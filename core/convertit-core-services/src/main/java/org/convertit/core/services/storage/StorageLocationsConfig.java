package org.convertit.core.services.storage;

import java.nio.file.Path;
import java.util.Objects;

/**
 * Immutable representation of {@code %APPDATA%\ConvertIt\storage-locations.json}
 * ({@code Doc 7 Section 3.1}, {@code REQ-OPS-002}).
 */
public record StorageLocationsConfig(
        int schemaVersion,
        Path configRootPath,
        Path dataRootPath,
        Path scratchRootPath
) {
    public StorageLocationsConfig {
        if (schemaVersion <= 0) {
            throw new IllegalArgumentException("schemaVersion must be >= 1");
        }
        Objects.requireNonNull(configRootPath, "configRootPath must not be null");
        Objects.requireNonNull(dataRootPath, "dataRootPath must not be null");
        Objects.requireNonNull(scratchRootPath, "scratchRootPath must not be null");
    }

    /** Creates default Windows directory layout under a user profile root. */
    public static StorageLocationsConfig defaultForBaseDir(Path roamingAppData, Path localAppData) {
        Objects.requireNonNull(roamingAppData, "roamingAppData must not be null");
        Objects.requireNonNull(localAppData, "localAppData must not be null");
        return new StorageLocationsConfig(
                1,
                roamingAppData.resolve("ConvertIt"),
                localAppData.resolve("ConvertIt"),
                localAppData.resolve("ConvertIt").resolve("Scratch")
        );
    }
}
