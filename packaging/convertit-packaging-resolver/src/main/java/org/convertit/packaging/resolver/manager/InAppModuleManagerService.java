package org.convertit.packaging.resolver.manager;

import org.convertit.packaging.resolver.dag.ModuleDependencyResolver;
import org.convertit.sdk.api.manifest.InstallOrigin;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.manifest.ReleaseChannel;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * In-App Module Manager, Profile Transition & Granular Update Approval Service
 * ({@code REQ-INS-005}, {@code REQ-OPS-003}, {@code Doc 5 Section 8}).
 *
 * <p>Key Enforced Invariants:
 * <ul>
 *   <li>Tracks every installed module's {@link InstallOrigin} ({@code PROFILE_AUTOMATIC}, {@code USER_MANUAL},
 *       or {@code DEPENDENCY_AUTOMATIC}).</li>
 *   <li><strong>Profile Change Preservation ({@code REQ-INS-005}):</strong> Switching from a higher profile
 *       (e.g. {@code MASTER}) to a lower profile (e.g. {@code PRO} or {@code BASIC}) NEVER silently removes
 *       any module with {@code installOrigin == USER_MANUAL}.</li>
 *   <li><strong>Reverse-Dependency Protection:</strong> Blocks uninstalling a module or shared engine if active
 *       installed dependents still require it.</li>
 *   <li><strong>Granular User-Approved Updates ({@code REQ-OPS-003}):</strong> Core and individual module updates
 *       are never forced silently; users approve updates independently.</li>
 * </ul>
 */
public final class InAppModuleManagerService {

    public record InstalledModuleEntry(
            String moduleId,
            String version,
            ReleaseChannel channel,
            InstallOrigin installOrigin,
            boolean enabled
    ) {}

    public record ProfileSwitchPlan(
            InstallationProfile previousProfile,
            InstallationProfile targetProfile,
            List<String> modulesToInstall,
            List<String> manualModulesPreserved,
            List<String> profileModulesCandidateForRemoval
    ) {}

    public record PendingUpdateOffer(
            String targetId,
            boolean isCoreApplicationUpdate,
            String currentVersion,
            String availableVersion,
            ReleaseChannel channel,
            long downloadSizeBytes
    ) {}

    private final ModuleDependencyResolver dependencyResolver;
    private final String hostArchitecture;
    private InstallationProfile activeProfile;
    private final Map<String, InstalledModuleEntry> installedModules = new LinkedHashMap<>();

    public InAppModuleManagerService(
            ModuleDependencyResolver dependencyResolver,
            String hostArchitecture,
            InstallationProfile initialProfile
    ) {
        this.dependencyResolver = Objects.requireNonNull(dependencyResolver, "dependencyResolver must not be null");
        this.hostArchitecture = Objects.requireNonNull(hostArchitecture, "hostArchitecture must not be null");
        this.activeProfile = Objects.requireNonNull(initialProfile, "initialProfile must not be null");
    }

    public InstallationProfile activeProfile() {
        return activeProfile;
    }

    public Map<String, InstalledModuleEntry> installedModules() {
        return Map.copyOf(installedModules);
    }

    /** Records an initial profile installation from the Bootstrapper. */
    public void applyInitialProfileInstallation(InstallationProfile profile) {
        ModuleDependencyResolver.ResolutionResult resolved =
                dependencyResolver.resolveForPresetProfile(profile, hostArchitecture);
        if (!resolved.valid()) {
            throw new IllegalStateException("Profile resolution failed: " + resolved.conflictErrors());
        }
        this.activeProfile = profile;
        for (var eng : resolved.orderedEnginesToInstall()) {
            recordInstall(eng.manifest(), eng.origin());
        }
        for (var mod : resolved.orderedModulesToInstall()) {
            recordInstall(mod.manifest(), mod.origin());
        }
    }

    /**
     * Manually installs an optional module selected by the user in the In-App Module Manager
     * (tagged with {@link InstallOrigin#USER_MANUAL}) along with any required dependencies
     * (tagged with {@link InstallOrigin#DEPENDENCY_AUTOMATIC}).
     */
    public void installModuleManually(String moduleId, boolean optInBetaOrDevPreview) {
        Objects.requireNonNull(moduleId, "moduleId must not be null");
        Map<String, InstallOrigin> req = Map.of(moduleId, InstallOrigin.USER_MANUAL);
        ModuleDependencyResolver.ResolutionResult res =
                dependencyResolver.resolveCustomSelection(req, hostArchitecture, optInBetaOrDevPreview);
        if (!res.valid()) {
            throw new IllegalArgumentException("Cannot install module '" + moduleId + "': " + res.conflictErrors());
        }
        for (var eng : res.orderedEnginesToInstall()) {
            if (!installedModules.containsKey(eng.manifest().moduleId())) {
                recordInstall(eng.manifest(), InstallOrigin.DEPENDENCY_AUTOMATIC);
            }
        }
        for (var mod : res.orderedModulesToInstall()) {
            InstallOrigin origin = mod.manifest().moduleId().equals(moduleId)
                    ? InstallOrigin.USER_MANUAL
                    : InstallOrigin.DEPENDENCY_AUTOMATIC;
            InstalledModuleEntry existing = installedModules.get(mod.manifest().moduleId());
            if (existing == null || origin == InstallOrigin.USER_MANUAL) {
                recordInstall(mod.manifest(), origin);
            }
        }
    }

    /**
     * Computes and applies a profile transition (e.g. {@code BASIC -> PRO}, or {@code MASTER -> PRO}),
     * strictly preserving all {@link InstallOrigin#USER_MANUAL} modules ({@code REQ-INS-005}).
     *
     * @param targetProfile              new profile selected by the user
     * @param confirmRemoveExtraProfileModules if {@code true}, removes {@code PROFILE_AUTOMATIC} modules not in {@code targetProfile};
     *                                   never removes {@code USER_MANUAL} modules
     */
    public ProfileSwitchPlan switchProfile(
            InstallationProfile targetProfile,
            boolean confirmRemoveExtraProfileModules
    ) {
        Objects.requireNonNull(targetProfile, "targetProfile must not be null");
        InstallationProfile previous = this.activeProfile;

        ModuleDependencyResolver.ResolutionResult targetRes =
                dependencyResolver.resolveForPresetProfile(targetProfile, hostArchitecture);
        if (!targetRes.valid()) {
            throw new IllegalStateException("Target profile resolution failed: " + targetRes.conflictErrors());
        }

        Set<String> targetModuleIds = new java.util.LinkedHashSet<>();
        targetRes.orderedEnginesToInstall().forEach(u -> targetModuleIds.add(u.manifest().moduleId()));
        targetRes.orderedModulesToInstall().forEach(u -> targetModuleIds.add(u.manifest().moduleId()));

        List<String> newlyAdded = new ArrayList<>();
        for (var eng : targetRes.orderedEnginesToInstall()) {
            if (!installedModules.containsKey(eng.manifest().moduleId())) {
                recordInstall(eng.manifest(), eng.origin());
                newlyAdded.add(eng.manifest().moduleId());
            }
        }
        for (var mod : targetRes.orderedModulesToInstall()) {
            if (!installedModules.containsKey(mod.manifest().moduleId())) {
                recordInstall(mod.manifest(), mod.origin());
                newlyAdded.add(mod.manifest().moduleId());
            }
        }

        List<String> manualPreserved = new ArrayList<>();
        List<String> extraProfileCandidates = new ArrayList<>();

        for (InstalledModuleEntry entry : List.copyOf(installedModules.values())) {
            if (!targetModuleIds.contains(entry.moduleId())) {
                if (entry.installOrigin() == InstallOrigin.USER_MANUAL) {
                    // MANDATORY (REQ-INS-005): Never silently remove manually installed modules!
                    manualPreserved.add(entry.moduleId());
                } else if (entry.installOrigin() == InstallOrigin.PROFILE_AUTOMATIC) {
                    extraProfileCandidates.add(entry.moduleId());
                    if (confirmRemoveExtraProfileModules) {
                        List<String> blocking = dependencyResolver.findBlockingReverseDependents(
                                entry.moduleId(), installedModules.keySet()
                        );
                        if (blocking.isEmpty()) {
                            installedModules.remove(entry.moduleId());
                        }
                    }
                }
            }
        }

        this.activeProfile = targetProfile;
        return new ProfileSwitchPlan(
                previous,
                targetProfile,
                List.copyOf(newlyAdded),
                List.copyOf(manualPreserved),
                List.copyOf(extraProfileCandidates)
        );
    }

    /** Enables or disables an installed module without deleting its package files. */
    public void setModuleEnabled(String moduleId, boolean enabled) {
        InstalledModuleEntry existing = installedModules.get(moduleId);
        if (existing == null) {
            throw new IllegalArgumentException("Module is not installed: " + moduleId);
        }
        installedModules.put(moduleId, new InstalledModuleEntry(
                existing.moduleId(), existing.version(), existing.channel(), existing.installOrigin(), enabled
        ));
    }

    /**
     * Removes an optional module after verifying that zero active installed modules depend on it
     * ({@code REQ-INS-005}, {@code Doc 5 Section 8.3}).
     */
    public void removeModule(String moduleId) {
        Objects.requireNonNull(moduleId, "moduleId must not be null");
        if (!installedModules.containsKey(moduleId)) {
            throw new IllegalArgumentException("Module is not installed: " + moduleId);
        }
        List<String> blockingDependents =
                dependencyResolver.findBlockingReverseDependents(moduleId, installedModules.keySet());
        if (!blockingDependents.isEmpty()) {
            throw new IllegalStateException(
                    "ERR_REVERSE_DEPENDENCY_BLOCK: Cannot remove '" + moduleId
                            + "' because it is required by active installed modules: " + blockingDependents
            );
        }
        installedModules.remove(moduleId);
    }

    /**
     * Applies only the specific subset of updates explicitly checked and approved by the user
     * ({@code REQ-OPS-003}: Core and module updates can be selected separately).
     */
    public List<String> applyUserApprovedUpdates(
            List<PendingUpdateOffer> availableOffers,
            Set<String> userApprovedTargetIds
    ) {
        Objects.requireNonNull(availableOffers, "availableOffers must not be null");
        Objects.requireNonNull(userApprovedTargetIds, "userApprovedTargetIds must not be null");

        List<String> applied = new ArrayList<>();
        for (PendingUpdateOffer offer : availableOffers) {
            if (!userApprovedTargetIds.contains(offer.targetId())) {
                continue; // Unapproved updates are never applied silently
            }
            if (!offer.isCoreApplicationUpdate()) {
                InstalledModuleEntry current = installedModules.get(offer.targetId());
                if (current != null) {
                    installedModules.put(offer.targetId(), new InstalledModuleEntry(
                            current.moduleId(),
                            offer.availableVersion(),
                            offer.channel(),
                            current.installOrigin(),
                            current.enabled()
                    ));
                }
            }
            applied.add(offer.targetId() + "@" + offer.availableVersion());
        }
        return List.copyOf(applied);
    }

    public Optional<InstalledModuleEntry> findInstalled(String moduleId) {
        return Optional.ofNullable(installedModules.get(moduleId));
    }

    private void recordInstall(ModuleManifest m, InstallOrigin origin) {
        installedModules.put(m.moduleId(), new InstalledModuleEntry(
                m.moduleId(), m.version(), m.channel(), origin, true
        ));
    }
}
