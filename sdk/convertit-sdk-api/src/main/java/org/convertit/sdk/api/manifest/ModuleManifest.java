package org.convertit.sdk.api.manifest;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Strongly typed representation of {@code META-INF/module-manifest.json} inside every {@code .citmod} package
 * ({@code REQ-MOD-001}, {@code Doc 4 Section 2.2}).
 *
 * <p>Enforces the deterministic security and schema validation rules of {@code Doc 4 Section 2.3}
 * at construction time.
 */
public record ModuleManifest(
        String moduleId,
        ModuleKind kind,
        String displayName,
        String description,
        String version,
        ReleaseChannel channel,
        String license,
        String vendor,
        String coreApiVersionRange,
        Set<String> supportedArchitectures,
        Set<InstallationProfile> profiles,
        ExecutionMode executionMode,
        String entryPointClass,
        List<DependencyRef> requiredEngines,
        List<DependencyRef> requiredModules,
        List<DependencyRef> optionalModules,
        Set<String> conflictingModules,
        ModuleCapabilities capabilities,
        long installSizeBytes
) {
    public enum ModuleKind {
        DOMAIN_MODULE,
        SHARED_ENGINE
    }

    public record DependencyRef(String targetId, String versionRange) {
        public DependencyRef {
            Objects.requireNonNull(targetId, "targetId must not be null");
            if (!targetId.matches("^org\\.convertit\\.(mod|engine)\\.[a-z0-9]+(\\.[a-z0-9]+)*$")) {
                throw new IllegalArgumentException("Invalid dependency targetId: " + targetId);
            }
            Objects.requireNonNull(versionRange, "versionRange must not be null");
            if (versionRange.isBlank()) {
                throw new IllegalArgumentException("versionRange must not be blank");
            }
        }
    }

    public ModuleManifest {
        Objects.requireNonNull(moduleId, "moduleId must not be null");
        if (!moduleId.matches("^org\\.convertit\\.(mod|engine)\\.[a-z0-9]+(\\.[a-z0-9]+)*$")) {
            throw new IllegalArgumentException("Invalid moduleId pattern: " + moduleId);
        }
        Objects.requireNonNull(kind, "kind must not be null");
        if (kind == ModuleKind.DOMAIN_MODULE && !moduleId.startsWith("org.convertit.mod.")) {
            throw new IllegalArgumentException("DOMAIN_MODULE must start with 'org.convertit.mod.': " + moduleId);
        }
        if (kind == ModuleKind.SHARED_ENGINE && !moduleId.startsWith("org.convertit.engine.")) {
            throw new IllegalArgumentException("SHARED_ENGINE must start with 'org.convertit.engine.': " + moduleId);
        }
        Objects.requireNonNull(displayName, "displayName must not be null");
        if (displayName.isBlank()) throw new IllegalArgumentException("displayName must not be blank");
        Objects.requireNonNull(description, "description must not be null");
        Objects.requireNonNull(version, "version must not be null");
        if (!version.matches("^(0|[1-9]\\d*)\\.(0|[1-9]\\d*)\\.(0|[1-9]\\d*)(?:-([0-9A-Za-z-]+(?:\\.[0-9A-Za-z-]+)*))?$")) {
            throw new IllegalArgumentException("Invalid SemVer 2.0 version: " + version);
        }
        Objects.requireNonNull(channel, "channel must not be null");
        Objects.requireNonNull(license, "license must not be null");
        Objects.requireNonNull(vendor, "vendor must not be null");
        Objects.requireNonNull(coreApiVersionRange, "coreApiVersionRange must not be null");
        Objects.requireNonNull(supportedArchitectures, "supportedArchitectures must not be null");
        if (supportedArchitectures.isEmpty()) {
            throw new IllegalArgumentException("supportedArchitectures must not be empty");
        }
        if (supportedArchitectures.contains("win-x86")) {
            throw new IllegalArgumentException("32-bit Windows (win-x86) is formally unsupported on Java 21 LTS (REQ-FND-007)");
        }
        supportedArchitectures = Set.copyOf(supportedArchitectures);

        profiles = profiles == null ? Set.of() : Set.copyOf(profiles);
        if (!channel.isEligibleForDefaultProfiles()
                && (profiles.contains(InstallationProfile.BASIC)
                || profiles.contains(InstallationProfile.PRO)
                || profiles.contains(InstallationProfile.MASTER))) {
            throw new IllegalArgumentException(
                    "Channel " + channel + " modules cannot be assigned to default BASIC/PRO/MASTER profiles (REQ-INS-002)."
            );
        }

        Objects.requireNonNull(executionMode, "executionMode must not be null");
        Objects.requireNonNull(entryPointClass, "entryPointClass must not be null");
        if (entryPointClass.isBlank()) throw new IllegalArgumentException("entryPointClass must not be blank");

        requiredEngines = requiredEngines == null ? List.of() : List.copyOf(requiredEngines);
        requiredModules = requiredModules == null ? List.of() : List.copyOf(requiredModules);
        optionalModules = optionalModules == null ? List.of() : List.copyOf(optionalModules);
        conflictingModules = conflictingModules == null ? Set.of() : Set.copyOf(conflictingModules);
        if (conflictingModules.contains(moduleId)) {
            throw new IllegalArgumentException("Module cannot conflict with itself: " + moduleId);
        }

        Objects.requireNonNull(capabilities, "capabilities must not be null");
        // Doc 4 Section 2.3 Rule 3: Native or helper-spawning modules MUST use ISOLATED_PROCESS
        if (capabilities.requiresIsolatedProcess() && executionMode != ExecutionMode.ISOLATED_PROCESS) {
            throw new IllegalArgumentException(
                    "ERR_MANIFEST_SECURITY_VIOLATION: Module '" + moduleId
                            + "' declares allowNativeLibraries/spawnHelperProcess and MUST use ExecutionMode.ISOLATED_PROCESS"
            );
        }
        if (installSizeBytes <= 0) {
            throw new IllegalArgumentException("installSizeBytes must be > 0");
        }
    }
}
