package org.convertit.packaging.installer;

import org.convertit.core.security.signing.Ed25519PackageVerifier;
import org.convertit.core.services.storage.StorageLocationsConfig;
import org.convertit.core.services.storage.ZeroHistoryConfigurationService;
import org.convertit.packaging.installer.bootstrapper.FourProfileInstallerBootstrapper;
import org.convertit.packaging.installer.explorer.WindowsExplorerIntegrationService;
import org.convertit.packaging.installer.uninstall.CleanUninstallerService;
import org.convertit.packaging.resolver.manager.InAppModuleManagerService;
import org.convertit.packaging.resolver.transaction.AtomicPackageTransactionEngine;
import org.convertit.sdk.api.manifest.InstallOrigin;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.manifest.ReleaseChannel;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Self-contained offline verification runner for {@code Phase Impl-5}
 * (4-Profile Bootstrapper, Shared Dependency DAG Resolver, Disk-Space & Cache Gate,
 * Atomic Transaction & Crash-Rollback Recovery, In-App Module Manager Profile Preservation,
 * Windows Explorer Handoff, and Default-Data-Preserving Uninstaller).
 */
public final class PhaseImpl5SelfCheckRunner {

    public static void main(String[] args) throws Exception {
        Path tempRoot = Files.createTempDirectory("convertit-impl5-verify-");
        try {
            verifyFourProfilesChannelRulesAndDiskSpaceGate();
            verifyInAppModuleManagerProfileSwitchPreservesManualModules();
            verifyAtomicTransactionRollbackAndCrashRecovery(tempRoot.resolve("tx"));
            verifyWindowsExplorerHandoffAndDataPreservingUninstall(tempRoot.resolve("uninst"));
            System.out.println("PHASE_IMPL_5_VERIFICATION_PASSED: All 4 Installer, DAG Resolver, Rollback & Module Manager suites succeeded.");
        } finally {
            ZeroHistoryConfigurationService.deleteRecursively(tempRoot);
        }
    }

    private static void verifyFourProfilesChannelRulesAndDiskSpaceGate() {
        FourProfileInstallerBootstrapper bootstrapper = new FourProfileInstallerBootstrapper();

        // 1. OS & Architecture Gate (REQ-FND-001, REQ-FND-007)
        check(!bootstrapper.verifyHostEnvironment(19045, "win-x86").compatible(),
                "32-bit win-x86 must be rejected at pre-flight");
        check(!bootstrapper.verifyHostEnvironment(10240, "win-x64").compatible(),
                "Early Windows 10 Build 10240 (< 17763) must be rejected");
        check(bootstrapper.verifyHostEnvironment(22631, "win-x64").compatible(),
                "Windows 11 23H2 win-x64 must be compatible");
        check(bootstrapper.verifyHostEnvironment(26100, "win-arm64").compatible(),
                "Windows 11 24H2 win-arm64 must be compatible");

        // 2. Profile 1: BASIC -> 6 Stable Modules + 4 Shared Engines (Doc 6 Section 5)
        var basicPlan = bootstrapper.planPresetProfileInstall(
                InstallationProfile.BASIC,
                FourProfileInstallerBootstrapper.InstallScope.PER_USER_NO_UAC,
                "win-x64",
                Set.of(),
                5L * 1024 * 1024 * 1024
        );
        check(basicPlan.canProceedWithInstallation(), "BASIC plan should succeed with 5 GB free");
        check(basicPlan.dependencyResolution().orderedModulesToInstall().size() == 6,
                "BASIC profile expected 6 modules, got: " + basicPlan.dependencyResolution().orderedModulesToInstall().size());
        check(basicPlan.dependencyResolution().orderedEnginesToInstall().size() == 4,
                "BASIC profile expected 4 shared engines, got: " + basicPlan.dependencyResolution().orderedEnginesToInstall().size());

        // 3. Profile 2: PRO -> 16 Stable Modules + 7 Shared Engines
        var proPlan = bootstrapper.planPresetProfileInstall(
                InstallationProfile.PRO,
                FourProfileInstallerBootstrapper.InstallScope.PER_USER_NO_UAC,
                "win-x64",
                Set.of(),
                5L * 1024 * 1024 * 1024
        );
        check(proPlan.dependencyResolution().orderedModulesToInstall().size() == 16,
                "PRO profile expected 16 modules, got: " + proPlan.dependencyResolution().orderedModulesToInstall().size());
        check(proPlan.dependencyResolution().orderedEnginesToInstall().size() == 7,
                "PRO profile expected 7 shared engines, got: " + proPlan.dependencyResolution().orderedEnginesToInstall().size());

        // 4. Profile 3: MASTER -> 24 Stable Modules + 8 Shared Engines (ZERO Beta modules per REQ-INS-002)
        var masterPlan = bootstrapper.planPresetProfileInstall(
                InstallationProfile.MASTER,
                FourProfileInstallerBootstrapper.InstallScope.SYSTEM_WIDE_ADMIN,
                "win-x64",
                Set.of(),
                5L * 1024 * 1024 * 1024
        );
        check(masterPlan.dependencyResolution().orderedModulesToInstall().size() == 24,
                "MASTER profile expected 24 Stable modules, got: " + masterPlan.dependencyResolution().orderedModulesToInstall().size());
        check(masterPlan.dependencyResolution().orderedEnginesToInstall().size() == 8,
                "MASTER profile expected all 8 shared engines");
        boolean anyBetaInMaster = masterPlan.dependencyResolution().orderedModulesToInstall().stream()
                .anyMatch(u -> u.manifest().channel() != ReleaseChannel.STABLE);
        check(!anyBetaInMaster, "REQ-INS-002 VIOLATION: MASTER profile selected a non-STABLE module!");

        // 5. Profile 4: CUSTOMIZED -> Selecting mod.office.sheet auto-selects required mod.data.tabular & engine.office
        var customPlan = bootstrapper.planCustomizedProfileInstall(
                Map.of("org.convertit.mod.office.sheet", InstallOrigin.USER_MANUAL),
                false,
                FourProfileInstallerBootstrapper.InstallScope.PER_USER_NO_UAC,
                "win-x64",
                Set.of("org.convertit.engine.office"), // Verified local cache hit!
                5L * 1024 * 1024 * 1024
        );
        check(customPlan.canProceedWithInstallation(), "Customized plan should be valid");
        check(customPlan.dependencyResolution().orderedModulesToInstall().size() == 2,
                "Expected mod.office.sheet + auto-selected mod.data.tabular");
        check(customPlan.diskSpaceReport().cachedPackagesReusedCount() == 1L,
                "Expected 1 cached package reused without re-download (REQ-INS-004)");

        // 6. Insufficient Disk Space Gate -> MUST block installation (REQ-INS-004)
        var lowDiskPlan = bootstrapper.planPresetProfileInstall(
                InstallationProfile.MASTER,
                FourProfileInstallerBootstrapper.InstallScope.PER_USER_NO_UAC,
                "win-x64",
                Set.of(),
                50L * 1024 * 1024 // Only 50 MB available (below 100 MB floor + package requirement)
        );
        check(!lowDiskPlan.canProceedWithInstallation(), "Low disk space MUST block installation");
        check(lowDiskPlan.diskSpaceReport().deficitBytes() > 0L, "Expected positive byte deficit");
    }

    private static void verifyInAppModuleManagerProfileSwitchPreservesManualModules() {
        FourProfileInstallerBootstrapper bootstrapper = new FourProfileInstallerBootstrapper();
        InAppModuleManagerService modMgr = new InAppModuleManagerService(
                bootstrapper.resolver(), "win-x64", InstallationProfile.BASIC
        );

        // 1. Start with BASIC installation (6 modules + 4 engines = 10 items)
        modMgr.applyInitialProfileInstallation(InstallationProfile.BASIC);
        check(modMgr.installedModules().containsKey("org.convertit.mod.pdf.core"), "PDF Core should be installed");
        check(!modMgr.installedModules().containsKey("org.convertit.mod.sci.specialist"), "Sci module not in BASIC");

        // 2. User manually installs MASTER module 'org.convertit.mod.sci.specialist' via In-App Module Manager
        modMgr.installModuleManually("org.convertit.mod.sci.specialist", false);
        check(modMgr.findInstalled("org.convertit.mod.sci.specialist").orElseThrow().installOrigin() == InstallOrigin.USER_MANUAL,
                "Expected USER_MANUAL origin tag");

        // 3. User upgrades profile to MASTER, then downgrades profile from MASTER down to PRO (with remove extra=true)
        modMgr.switchProfile(InstallationProfile.MASTER, false);
        InAppModuleManagerService.ProfileSwitchPlan downgradePlan =
                modMgr.switchProfile(InstallationProfile.PRO, true);

        // MANDATORY (REQ-INS-005): Manually installed 'org.convertit.mod.sci.specialist' MUST be preserved!
        check(downgradePlan.manualModulesPreserved().contains("org.convertit.mod.sci.specialist"),
                "REQ-INS-005 VIOLATION: Profile downgrade failed to preserve USER_MANUAL module!");
        check(modMgr.installedModules().containsKey("org.convertit.mod.sci.specialist"),
                "USER_MANUAL module was deleted during profile switch!");

        // 4. Reverse-Dependency Block: Attempting to remove 'org.convertit.mod.data.tabular' while 'mod.office.sheet' is installed MUST fail
        expectThrows(IllegalStateException.class, () -> modMgr.removeModule("org.convertit.mod.data.tabular"));

        // 5. Granular Update Approval (REQ-OPS-003): User approves pdf.core update but leaves core update unchecked
        List<InAppModuleManagerService.PendingUpdateOffer> offers = List.of(
                new InAppModuleManagerService.PendingUpdateOffer("convertit-core", true, "1.0.0", "1.1.0", ReleaseChannel.STABLE, 15_000_000L),
                new InAppModuleManagerService.PendingUpdateOffer("org.convertit.mod.pdf.core", false, "1.0.0", "1.0.1", ReleaseChannel.STABLE, 2_200_000L)
        );
        List<String> applied = modMgr.applyUserApprovedUpdates(offers, Set.of("org.convertit.mod.pdf.core"));
        check(applied.equals(List.of("org.convertit.mod.pdf.core@1.0.1")), "Only user-approved update should apply");
        check("1.0.1".equals(modMgr.findInstalled("org.convertit.mod.pdf.core").orElseThrow().version()),
                "Approved module version not updated");
    }

    private static void verifyAtomicTransactionRollbackAndCrashRecovery(Path dir) throws Exception {
        Files.createDirectories(dir);
        KeyPair keyPair = Ed25519PackageVerifier.generateEd25519KeyPair();
        String keyId = "ModSign-2026";
        Ed25519PackageVerifier verifier = new Ed25519PackageVerifier(keyId, keyPair.getPublic());

        FourProfileInstallerBootstrapper bootstrapper = new FourProfileInstallerBootstrapper();
        ModuleManifest v1Manifest = bootstrapper.resolver().catalogueById().get("org.convertit.mod.pdf.core");

        Path pkgV1 = dir.resolve("mod-pdf-core-1.0.0.citmod");
        Ed25519PackageVerifier.createSignedCitmodArchive(
                pkgV1, v1Manifest, Map.of("lib/mod.jar", "V1_JAR_BYTES".getBytes(StandardCharsets.UTF_8)),
                keyId, keyPair.getPrivate()
        );

        Path dataRoot = dir.resolve("DataRoot");
        AtomicPackageTransactionEngine txEngine = new AtomicPackageTransactionEngine(dataRoot, verifier);

        // 1. Clean commit of v1.0.0
        var phase = txEngine.executeInstallTransaction(
                List.of(new AtomicPackageTransactionEngine.PackageInstallRequest("org.convertit.mod.pdf.core", "1.0.0", pkgV1)),
                null
        );
        check(phase == AtomicPackageTransactionEngine.TransactionPhase.TX_COMMITTED, "Expected TX_COMMITTED");
        Path installedJar = dataRoot.resolve("modules").resolve("org.convertit.mod.pdf.core").resolve("lib").resolve("mod.jar");
        check("V1_JAR_BYTES".equals(Files.readString(installedJar, StandardCharsets.UTF_8)), "V1 JAR not unpacked");

        // 2. Simulate failure during TX_ATOMIC_COMMIT of v2 upgrade -> MUST roll back to v1 intact (REQ-INS-006)
        Path pkgV2 = dir.resolve("mod-pdf-core-2.0.0.citmod");
        Ed25519PackageVerifier.createSignedCitmodArchive(
                pkgV2, v1Manifest, Map.of("lib/mod.jar", "V2_UPGRADED_BYTES".getBytes(StandardCharsets.UTF_8)),
                keyId, keyPair.getPrivate()
        );

        expectThrows(IOException.class, () -> txEngine.executeInstallTransaction(
                List.of(new AtomicPackageTransactionEngine.PackageInstallRequest("org.convertit.mod.pdf.core", "1.0.0", pkgV2)),
                currentPhase -> {
                    if (currentPhase == AtomicPackageTransactionEngine.TransactionPhase.TX_ATOMIC_COMMIT) {
                        throw new IOException("Simulated power loss / cancellation mid-upgrade!");
                    }
                }
        ));

        // After rollback, V1_JAR_BYTES must still be intact!
        check("V1_JAR_BYTES".equals(Files.readString(installedJar, StandardCharsets.UTF_8)),
                "REQ-INS-006 ROLLBACK FAILED: Prior V1 module was not restored after mid-upgrade failure!");
    }

    private static void verifyWindowsExplorerHandoffAndDataPreservingUninstall(Path dir) throws Exception {
        Files.createDirectories(dir);
        WindowsExplorerIntegrationService explorer = new WindowsExplorerIntegrationService();

        var fileReq = explorer.parseExplorerCliArguments(
                List.of("--open-paths", "C:\\Docs\\a.pdf", "C:\\Docs\\b.pdf", "--operation", "op.pdf.merge")
        );
        check(fileReq.action() == WindowsExplorerIntegrationService.ExplorerHandoffAction.OPEN_WITH_SELECTED_FILES,
                "Expected OPEN_WITH_SELECTED_FILES");
        check(fileReq.selectedPaths().size() == 2, "Expected 2 handed-off paths");
        check("op.pdf.merge".equals(fileReq.preselectedOperationId().orElse("")), "Operation ID mismatch");

        var wfReq = explorer.parseExplorerCliArguments(List.of("D:\\Workflows\\batch.citflow"));
        check(wfReq.action() == WindowsExplorerIntegrationService.ExplorerHandoffAction.OPEN_WORKFLOW_TEMPLATE_CITFLOW,
                "Expected .citflow association handoff");

        Map<String, String> reg = explorer.buildHkcuRegistryEntries(Path.of("C:\\Program Files\\ConvertIt\\ConvertIt.exe"));
        check(reg.containsKey("HKCU\\Software\\Classes\\*\\shell\\ConvertIt\\(Default)"), "Missing context menu registry key");

        // Verify Clean Uninstaller preserves user settings and workflows by default (Section 4.8 & REQ-INS-006)
        Path installRoot = dir.resolve("ProgramFiles_ConvertIt");
        Files.createDirectories(installRoot);
        Files.writeString(installRoot.resolve("ConvertIt.exe"), "BINARY", StandardCharsets.UTF_8);

        StorageLocationsConfig locs = StorageLocationsConfig.defaultForBaseDir(
                dir.resolve("Roaming"), dir.resolve("Local")
        );
        ZeroHistoryConfigurationService cfgSvc = new ZeroHistoryConfigurationService(locs);
        Path savedWf = cfgSvc.saveWorkflowTemplate("my-template", "{\"schemaVersion\": 1, \"nodes\": []}");
        Files.createDirectories(locs.scratchRootPath());
        Files.writeString(locs.scratchRootPath().resolve("temp.tmp"), "SCRATCH", StandardCharsets.UTF_8);

        CleanUninstallerService uninstaller = new CleanUninstallerService();
        CleanUninstallerService.UninstallSummary summary =
                uninstaller.executeUninstall(installRoot, locs, false); // false = default preserve user data

        check(summary.binariesRemoved(), "Binaries should be removed on uninstall");
        check(summary.scratchRemoved(), "Scratch should be removed on uninstall");
        check(summary.userConfigAndWorkflowsPreserved(), "User config and workflows MUST be preserved by default!");
        check(Files.exists(savedWf), "Saved workflow template was lost during default uninstall!");
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Verification failed: " + message);
        }
    }

    private static void expectThrows(Class<? extends Throwable> expected, ThrowingAction action) {
        try {
            action.run();
        } catch (Throwable t) {
            if (expected.isInstance(t) || (t.getCause() != null && expected.isInstance(t.getCause()))) {
                return;
            }
            throw new AssertionError("Expected " + expected.getName() + " but caught " + t, t);
        }
        throw new AssertionError("Expected " + expected.getName() + " to be thrown, but nothing was thrown.");
    }
}
