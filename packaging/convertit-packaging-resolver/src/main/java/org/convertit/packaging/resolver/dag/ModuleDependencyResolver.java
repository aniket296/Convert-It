package org.convertit.packaging.resolver.dag;

import org.convertit.sdk.api.manifest.InstallOrigin;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.manifest.ReleaseChannel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Deterministic Module & Shared Engine Dependency DAG Resolver shared between the Native Installer
 * ({@code ConvertItSetup.exe}) and the In-App Module Manager ({@code REQ-INS-001}, {@code REQ-INS-002},
 * {@code REQ-INS-003}, {@code REQ-INS-005}, {@code Doc 5 Section 4}).
 *
 * <p>Enforces:
 * <ul>
 *   <li><strong>Conservative Profile Channel Filtering ({@code REQ-INS-002}):</strong> {@code BASIC}, {@code PRO},
 *       and {@code MASTER} profiles select only {@link ReleaseChannel#STABLE} modules compatible with the host
 *       Windows architecture ({@code win-x64} or {@code win-arm64}). {@code BETA} and {@code DEV_PREVIEW}
 *       modules are never silently selected.</li>
 *   <li><strong>Transitive Required Closure & Shared Engine Deduplication ({@code REQ-INS-003}):</strong>
 *       Expands {@code requiredModules} and {@code requiredEngines}, tagging auto-added dependencies with
 *       {@link InstallOrigin#DEPENDENCY_AUTOMATIC} and deduplicating shared engines so each compatible engine
 *       is installed exactly once.</li>
 *   <li><strong>Mutual Conflict Detection:</strong> Halts prior to installation if any two selected modules
 *       declare each other in {@code conflictingModules}.</li>
 *   <li><strong>Reverse-Dependency Safe Removal ({@code REQ-INS-005}):</strong> Blocks removal of a module if
 *       other installed modules still depend on it.</li>
 * </ul>
 */
public final class ModuleDependencyResolver {

    /** Single resolved item (Domain Module or Shared Engine) with its installation origin tag. */
    public record ResolvedInstallUnit(
            ModuleManifest manifest,
            InstallOrigin origin,
            String autoSelectedReason
    ) {}

    /** Complete dependency resolution closure or conflict diagnostic report. */
    public record ResolutionResult(
            boolean valid,
            List<ResolvedInstallUnit> orderedEnginesToInstall,
            List<ResolvedInstallUnit> orderedModulesToInstall,
            List<ModuleManifest> optionalRecommendations,
            List<String> conflictErrors
    ) {}

    private final Map<String, ModuleManifest> catalogueById = new LinkedHashMap<>();

    /** Creates an empty dependency resolver. */
    public ModuleDependencyResolver() {
    }

    /** Registers an official module or shared engine manifest from the verified catalogue. */
    public void registerCatalogueManifest(ModuleManifest manifest) {
        Objects.requireNonNull(manifest, "manifest must not be null");
        catalogueById.put(manifest.moduleId(), manifest);
    }

    public Map<String, ModuleManifest> catalogueById() {
        return Map.copyOf(catalogueById);
    }

    /**
     * Resolves the default module selection for one of the three preset profiles ({@code BASIC}, {@code PRO}, {@code MASTER})
     * on the given host Windows architecture ({@code "win-x64"} or {@code "win-arm64"}).
     *
     * <p>Strictly enforces {@code REQ-INS-002}: never selects {@code BETA} or {@code DEV_PREVIEW} modules.
     */
    public ResolutionResult resolveForPresetProfile(InstallationProfile profile, String hostArchitecture) {
        Objects.requireNonNull(profile, "profile must not be null");
        Objects.requireNonNull(hostArchitecture, "hostArchitecture must not be null");
        if (profile == InstallationProfile.CUSTOMIZED) {
            throw new IllegalArgumentException("Use resolveCustomSelection() for CUSTOMIZED profile");
        }

        Map<String, InstallOrigin> requested = new LinkedHashMap<>();
        for (ModuleManifest m : catalogueById.values()) {
            if (m.kind() == ModuleManifest.ModuleKind.DOMAIN_MODULE
                    && m.channel() == ReleaseChannel.STABLE
                    && m.profiles().contains(profile)
                    && m.supportedArchitectures().contains(hostArchitecture)) {
                requested.put(m.moduleId(), InstallOrigin.PROFILE_AUTOMATIC);
            }
        }
        return resolveCustomSelection(requested, hostArchitecture, false);
    }

    /**
     * Resolves an explicit set of requested module IDs (from Customized Installer or In-App Module Manager),
     * computing the transitive required closure, deduplicating shared engines, and checking for conflicts.
     *
     * @param requestedModulesWithOrigins map of {@code moduleId -> InstallOrigin} ({@code PROFILE_AUTOMATIC} or {@code USER_MANUAL})
     * @param hostArchitecture            host Windows architecture ({@code "win-x64"} or {@code "win-arm64"})
     * @param allowNonStableChannels      {@code true} only when the user explicitly opted into Beta/Dev-Preview in Customized/Module Manager
     */
    public ResolutionResult resolveCustomSelection(
            Map<String, InstallOrigin> requestedModulesWithOrigins,
            String hostArchitecture,
            boolean allowNonStableChannels
    ) {
        Objects.requireNonNull(requestedModulesWithOrigins, "requestedModulesWithOrigins must not be null");
        Objects.requireNonNull(hostArchitecture, "hostArchitecture must not be null");

        List<String> errors = new ArrayList<>();
        Map<String, ResolvedInstallUnit> resolvedModules = new LinkedHashMap<>();
        Map<String, ResolvedInstallUnit> resolvedEngines = new LinkedHashMap<>();
        Set<String> optionalIds = new LinkedHashSet<>();

        Deque<String> queue = new ArrayDeque<>();
        for (Map.Entry<String, InstallOrigin> req : requestedModulesWithOrigins.entrySet()) {
            String modId = req.getKey();
            ModuleManifest m = catalogueById.get(modId);
            if (m == null) {
                errors.add("ERR_UNKNOWN_MODULE: Module '" + modId + "' not found in verified catalogue.");
                continue;
            }
            if (!m.supportedArchitectures().contains(hostArchitecture)) {
                errors.add("ERR_ARCH_UNSUPPORTED: Module '" + modId + "' does not support architecture " + hostArchitecture);
                continue;
            }
            if (!allowNonStableChannels && m.channel() != ReleaseChannel.STABLE) {
                errors.add("ERR_CHANNEL_OPT_IN_REQUIRED: Module '" + modId + "' is in channel "
                        + m.channel() + " and requires explicit user opt-in (REQ-INS-002).");
                continue;
            }
            resolvedModules.put(modId, new ResolvedInstallUnit(m, req.getValue(), "Selected by profile/user"));
            queue.add(modId);
        }

        // Expand transitive required modules and shared engines (DAG closure)
        while (!queue.isEmpty()) {
            String currentId = queue.removeFirst();
            ModuleManifest current = catalogueById.get(currentId);
            if (current == null) continue;

            // Optional recommendations (never auto-selected, surfaced to user per REQ-INS-003)
            for (ModuleManifest.DependencyRef optRef : current.optionalModules()) {
                if (!resolvedModules.containsKey(optRef.targetId()) && !resolvedEngines.containsKey(optRef.targetId())) {
                    optionalIds.add(optRef.targetId());
                }
            }

            // Required shared engines (deduplicated: installed once per compatible engineId)
            for (ModuleManifest.DependencyRef engRef : current.requiredEngines()) {
                String engId = engRef.targetId();
                ModuleManifest engManifest = catalogueById.get(engId);
                if (engManifest == null) {
                    errors.add("ERR_MISSING_ENGINE: Required shared engine '" + engId
                            + "' (needed by " + currentId + ") is missing from catalogue.");
                    continue;
                }
                if (!engManifest.supportedArchitectures().contains(hostArchitecture)) {
                    errors.add("ERR_ENGINE_ARCH_UNSUPPORTED: Shared engine '" + engId
                            + "' does not support host architecture " + hostArchitecture);
                    continue;
                }
                resolvedEngines.putIfAbsent(
                        engId,
                        new ResolvedInstallUnit(
                                engManifest,
                                InstallOrigin.DEPENDENCY_AUTOMATIC,
                                "Automatically selected because it is required by " + current.displayName()
                        )
                );
            }

            // Required domain modules
            for (ModuleManifest.DependencyRef modRef : current.requiredModules()) {
                String depModId = modRef.targetId();
                ModuleManifest depManifest = catalogueById.get(depModId);
                if (depManifest == null) {
                    errors.add("ERR_MISSING_DEPENDENCY: Required module '" + depModId
                            + "' (needed by " + currentId + ") is missing from catalogue.");
                    continue;
                }
                if (!resolvedModules.containsKey(depModId)) {
                    resolvedModules.put(
                            depModId,
                            new ResolvedInstallUnit(
                                    depManifest,
                                    InstallOrigin.DEPENDENCY_AUTOMATIC,
                                    "Automatically selected because it is required by " + current.displayName()
                            )
                    );
                    queue.addLast(depModId);
                }
            }
        }

        // Check mutual conflicts across resolved closure
        for (ResolvedInstallUnit unitA : resolvedModules.values()) {
            for (String conflictId : unitA.manifest().conflictingModules()) {
                if (resolvedModules.containsKey(conflictId)) {
                    errors.add("ERR_MODULE_CONFLICT: Module '" + unitA.manifest().moduleId()
                            + "' conflicts with selected module '" + conflictId + "'.");
                }
            }
        }

        List<ModuleManifest> optionalManifests = optionalIds.stream()
                .filter(id -> !resolvedModules.containsKey(id) && !resolvedEngines.containsKey(id))
                .map(catalogueById::get)
                .filter(Objects::nonNull)
                .toList();

        return new ResolutionResult(
                errors.isEmpty(),
                List.copyOf(resolvedEngines.values()),
                List.copyOf(resolvedModules.values()),
                optionalManifests,
                List.copyOf(errors)
        );
    }

    /**
     * Checks whether {@code moduleIdToRemove} can be safely removed without breaking any other
     * currently installed module ({@code REQ-INS-005}, {@code Doc 5 Section 8.3}).
     *
     * @param moduleIdToRemove      target module ID to uninstall
     * @param activeInstalledIds    set of currently installed module IDs
     * @return list of active dependent module IDs that require {@code moduleIdToRemove} (empty if safe to remove)
     */
    public List<String> findBlockingReverseDependents(String moduleIdToRemove, Set<String> activeInstalledIds) {
        Objects.requireNonNull(moduleIdToRemove, "moduleIdToRemove must not be null");
        Objects.requireNonNull(activeInstalledIds, "activeInstalledIds must not be null");

        List<String> dependents = new ArrayList<>();
        for (String installedId : activeInstalledIds) {
            if (installedId.equals(moduleIdToRemove)) continue;
            ModuleManifest m = catalogueById.get(installedId);
            if (m == null) continue;
            boolean depends = m.requiredModules().stream().anyMatch(r -> r.targetId().equals(moduleIdToRemove))
                    || m.requiredEngines().stream().anyMatch(r -> r.targetId().equals(moduleIdToRemove));
            if (depends) {
                dependents.add(installedId);
            }
        }
        return List.copyOf(dependents);
    }
}
