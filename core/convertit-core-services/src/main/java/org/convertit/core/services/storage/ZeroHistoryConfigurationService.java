package org.convertit.core.services.storage;

import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * Manages application configuration, workflow templates ({@code .citflow}), schema backups,
 * atomic data directory relocation ({@code REQ-OPS-002}), and mechanical enforcement of the
 * Zero-History Storage Mandate ({@code REQ-PRV-008}, {@code Doc 7}).
 */
public final class ZeroHistoryConfigurationService {

    // Detects forbidden Windows paths, UNC paths, file URIs, or password keys inside persisted config/workflow payloads
    private static final Pattern FORBIDDEN_PATH_OR_HISTORY_KEY = Pattern.compile(
            "(?i)(\"recentFiles\"|\"operationHistory\"|\"lastInputPath\"|\"lastOutputPath\"|\"mruList\""
                    + "|\"password\"|\"pdfPassword\"|\"archivePassword\"|[a-z]:\\\\\\\\|\\\\\\\\[a-z0-9_.-]+\\\\\\\\|file:///)"
    );

    private StorageLocationsConfig activeLocations;

    /** Initializes the configuration service with the specified storage roots. */
    public ZeroHistoryConfigurationService(StorageLocationsConfig initialLocations) throws IOException {
        this.activeLocations = Objects.requireNonNull(initialLocations, "initialLocations must not be null");
        ensureDirectoriesExist(this.activeLocations);
    }

    public StorageLocationsConfig activeLocations() {
        return activeLocations;
    }

    /**
     * Validates that a JSON settings or {@code .citflow} workflow payload contains zero user file paths,
     * zero MRU/history fields, and zero transient passwords ({@code REQ-PRV-008}, {@code REQ-SAF-010}, {@code REQ-DOM-010}).
     *
     * @param jsonPayload serialized JSON content to inspect prior to disk persistence
     * @throws SecurityGuardrailException if any history field, filesystem path, or password key is detected
     */
    public static void assertZeroHistoryAndSecretsInPayload(String jsonPayload) {
        Objects.requireNonNull(jsonPayload, "jsonPayload must not be null");
        var matcher = FORBIDDEN_PATH_OR_HISTORY_KEY.matcher(jsonPayload);
        if (matcher.find()) {
            throw new SecurityGuardrailException(
                    "ERR_ZERO_HISTORY_VIOLATION",
                    "Persisted configuration or workflow template violated REQ-PRV-008 / REQ-SAF-010 by attempting "
                            + "to store forbidden history/path/secret token: " + matcher.group()
            );
        }
    }

    /**
     * Persists a validated {@code settings.json} payload with pre-write schema backup
     * ({@code Doc 7 Section 3.2 & 6.2}).
     */
    public Path saveGlobalSettingsJson(String settingsJson) throws IOException {
        assertZeroHistoryAndSecretsInPayload(settingsJson);
        Path settingsFile = activeLocations.configRootPath().resolve("settings.json");
        if (Files.exists(settingsFile)) {
            Path backupDir = activeLocations.configRootPath().resolve("backups");
            Files.createDirectories(backupDir);
            Files.copy(settingsFile, backupDir.resolve("settings.v1.bak"), StandardCopyOption.REPLACE_EXISTING);
        }
        writeAtomically(settingsFile, settingsJson);
        return settingsFile;
    }

    /**
     * Saves a reusable {@code .citflow} workflow template after verifying it contains only operation nodes,
     * DAG edges, and abstract options—never input/output paths or passwords ({@code REQ-DOM-010}, {@code Doc 7 Section 4}).
     */
    public Path saveWorkflowTemplate(String workflowId, String citflowJson) throws IOException {
        Objects.requireNonNull(workflowId, "workflowId must not be null");
        if (!workflowId.matches("^[a-zA-Z0-9_-]{1,64}$")) {
            throw new IllegalArgumentException("Invalid workflowId: " + workflowId);
        }
        assertZeroHistoryAndSecretsInPayload(citflowJson);
        Path workflowsDir = activeLocations.configRootPath().resolve("workflows");
        Files.createDirectories(workflowsDir);
        Path targetFile = workflowsDir.resolve(workflowId + ".citflow");
        writeAtomically(targetFile, citflowJson);
        return targetFile;
    }

    /**
     * Saves per-module default option overrides while rejecting any password or file path values
     * ({@code Doc 7 Section 3.3}).
     */
    public Path saveModuleDefaultSettings(String moduleId, Map<String, Object> optionOverrides) throws IOException {
        Objects.requireNonNull(moduleId, "moduleId must not be null");
        Objects.requireNonNull(optionOverrides, "optionOverrides must not be null");

        StringBuilder json = new StringBuilder("{\n  \"schemaVersion\": 1,\n  \"moduleId\": \"")
                .append(moduleId).append("\",\n  \"options\": {\n");
        int idx = 0;
        for (Map.Entry<String, Object> entry : optionOverrides.entrySet()) {
            if (idx++ > 0) json.append(",\n");
            json.append("    \"").append(entry.getKey()).append("\": ");
            Object val = entry.getValue();
            if (val instanceof Number || val instanceof Boolean) {
                json.append(val);
            } else {
                json.append("\"").append(val).append("\"");
            }
        }
        json.append("\n  }\n}\n");

        String payload = json.toString();
        assertZeroHistoryAndSecretsInPayload(payload);

        Path modSettingsDir = activeLocations.configRootPath().resolve("module-settings");
        Files.createDirectories(modSettingsDir);
        Path target = modSettingsDir.resolve(moduleId + ".json");
        writeAtomically(target, payload);
        return target;
    }

    /**
     * Atomically relocates {@code <data_root>} (module store and verified package cache) to a new directory
     * using the transactional Copy-Verify-Switch protocol ({@code Doc 7 Section 6.1}, {@code REQ-OPS-002}).
     *
     * @param newDataRoot target directory for module store and package cache
     * @return updated {@link StorageLocationsConfig}
     */
    public StorageLocationsConfig relocateDataRootAtomically(Path newDataRoot) throws IOException {
        Objects.requireNonNull(newDataRoot, "newDataRoot must not be null");
        Path normalizedNew = newDataRoot.toAbsolutePath().normalize();
        Path currentDataRoot = activeLocations.dataRootPath().toAbsolutePath().normalize();
        if (normalizedNew.equals(currentDataRoot)) {
            return activeLocations;
        }

        Files.createDirectories(normalizedNew);

        // Step 1 & 2: Copy all files and verify identical SHA-256 digest of every copied file
        if (Files.exists(currentDataRoot)) {
            List<Path> sourceFiles;
            try (Stream<Path> walk = Files.walk(currentDataRoot)) {
                sourceFiles = walk.filter(Files::isRegularFile).toList();
            }
            for (Path srcFile : sourceFiles) {
                Path rel = currentDataRoot.relativize(srcFile);
                Path dstFile = normalizedNew.resolve(rel);
                Files.createDirectories(dstFile.getParent());
                Files.copy(srcFile, dstFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);

                String srcHash = sha256Hex(srcFile);
                String dstHash = sha256Hex(dstFile);
                if (!srcHash.equals(dstHash)) {
                    throw new IOException("SHA-256 mismatch during data root relocation for " + rel);
                }
            }
        }

        // Step 3: Atomically update storage-locations.json pointer
        StorageLocationsConfig updated = new StorageLocationsConfig(
                activeLocations.schemaVersion(),
                activeLocations.configRootPath(),
                normalizedNew,
                activeLocations.scratchRootPath()
        );
        ensureDirectoriesExist(updated);
        writePointerFile(updated);

        // Step 4: Clean up old data root only after pointer switch is committed
        if (Files.exists(currentDataRoot) && !normalizedNew.startsWith(currentDataRoot)) {
            deleteRecursively(currentDataRoot);
        }
        this.activeLocations = updated;
        return updated;
    }

    private void writePointerFile(StorageLocationsConfig cfg) throws IOException {
        String json = "{\n"
                + "  \"schemaVersion\": " + cfg.schemaVersion() + ",\n"
                + "  \"configRoot\": \"" + cfg.configRootPath().getFileName() + "\",\n"
                + "  \"relocated\": true\n"
                + "}\n";
        writeAtomically(cfg.configRootPath().resolve("storage-locations.json"), json);
    }

    private static void ensureDirectoriesExist(StorageLocationsConfig cfg) throws IOException {
        Files.createDirectories(cfg.configRootPath());
        Files.createDirectories(cfg.configRootPath().resolve("module-settings"));
        Files.createDirectories(cfg.configRootPath().resolve("workflows"));
        Files.createDirectories(cfg.configRootPath().resolve("backups"));
        Files.createDirectories(cfg.dataRootPath().resolve("state"));
        Files.createDirectories(cfg.dataRootPath().resolve("modules"));
        Files.createDirectories(cfg.dataRootPath().resolve("engines"));
        Files.createDirectories(cfg.dataRootPath().resolve("cache").resolve("packages"));
        Files.createDirectories(cfg.scratchRootPath());
    }

    private static void writeAtomically(Path targetFile, String utf8Content) throws IOException {
        Files.createDirectories(targetFile.getParent());
        Path tempSibling = targetFile.resolveSibling(targetFile.getFileName().toString() + ".tmp");
        Files.writeString(
                tempSibling,
                utf8Content,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING,
                StandardOpenOption.WRITE
        );
        Files.move(tempSibling, targetFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
    }

    public static String sha256Hex(Path file) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(file, StandardOpenOption.READ)) {
                byte[] buf = new byte[8192];
                int r;
                while ((r = in.read(buf)) != -1) {
                    md.update(buf, 0, r);
                }
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static void deleteRecursively(Path root) throws IOException {
        if (root == null || !Files.exists(root)) {
            return;
        }
        Files.walkFileTree(root, new java.nio.file.SimpleFileVisitor<>() {
            @Override
            public java.nio.file.FileVisitResult visitFile(Path file, java.nio.file.attribute.BasicFileAttributes attrs) {
                try {
                    Files.deleteIfExists(file);
                } catch (IOException ignored) {
                }
                return java.nio.file.FileVisitResult.CONTINUE;
            }

            @Override
            public java.nio.file.FileVisitResult visitFileFailed(Path file, IOException exc) {
                return java.nio.file.FileVisitResult.CONTINUE;
            }

            @Override
            public java.nio.file.FileVisitResult postVisitDirectory(Path dir, IOException exc) {
                try {
                    Files.deleteIfExists(dir);
                } catch (IOException ignored) {
                }
                return java.nio.file.FileVisitResult.CONTINUE;
            }
        });
    }
}
