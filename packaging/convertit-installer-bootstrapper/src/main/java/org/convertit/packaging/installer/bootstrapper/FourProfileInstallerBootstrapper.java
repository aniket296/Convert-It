package org.convertit.packaging.installer.bootstrapper;

import org.convertit.packaging.resolver.dag.ModuleDependencyResolver;
import org.convertit.packaging.resolver.disk.DiskSpaceAndCacheCalculator;
import org.convertit.sdk.api.manifest.InstallOrigin;
import org.convertit.sdk.api.manifest.InstallationProfile;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Four-Profile Native Windows Installer Bootstrapper Engine ({@code ConvertItSetup.exe})
 * ({@code REQ-FND-001}, {@code REQ-FND-006}, {@code REQ-FND-007}, {@code REQ-INS-001} – {@code REQ-INS-004},
 * {@code Doc 5 Section 2 & 3}, {@code Doc 9 Section 2 & 3}).
 */
public final class FourProfileInstallerBootstrapper {

    public enum InstallScope {
        /** Standard user installation under {@code %LOCALAPPDATA%\Programs\ConvertIt} (Zero UAC elevation required). */
        PER_USER_NO_UAC,

        /** System-wide installation under {@code C:\Program Files\ConvertIt} (Requires UAC Administrator elevation). */
        SYSTEM_WIDE_ADMIN
    }

    public record EnvironmentPreFlightResult(
            boolean compatible,
            String detectedWindowsBuild,
            String detectedArchitecture,
            String blockingErrorReason
    ) {}

    public record BootstrapperPlan(
            InstallationProfile selectedProfile,
            InstallScope installScope,
            ModuleDependencyResolver.ResolutionResult dependencyResolution,
            DiskSpaceAndCacheCalculator.DiskSpacePreFlightReport diskSpaceReport,
            List<String> jlinkRuntimeModules
    ) {
        public boolean canProceedWithInstallation() {
            return dependencyResolution.valid() && diskSpaceReport.sufficientSpace();
        }
    }

    /** Authoritative minimal Java 21 + JavaFX 21 {@code jlink} runtime module list ({@code Doc 9 Section 3.1}). */
    public static final List<String> JLINK_MINIMAL_RUNTIME_MODULES = List.of(
            "java.base",
            "java.logging",
            "java.xml",
            "java.sql",
            "java.desktop",
            "java.naming",
            "java.management",
            "jdk.crypto.ec",
            "jdk.charsets",
            "jdk.zipfs",
            "javafx.base",
            "javafx.graphics",
            "javafx.controls"
    );

    private final ModuleDependencyResolver resolver;
    private final DiskSpaceAndCacheCalculator diskCalculator;

    public FourProfileInstallerBootstrapper() {
        this.resolver = new ModuleDependencyResolver();
        OfficialCatalogueSeeder.populateOfficialCatalogue(this.resolver);
        this.diskCalculator = new DiskSpaceAndCacheCalculator();
    }

    public ModuleDependencyResolver resolver() {
        return resolver;
    }

    /**
     * Evaluates Windows build version and CPU architecture ({@code REQ-FND-001}, {@code REQ-FND-007},
     * {@code Doc 9 Section 2}).
     *
     * <p>Blocks 32-bit x86 ({@code win-x86}) and Windows builds older than Windows 10 1809/22H2 (`Build < 17763`).
     */
    public EnvironmentPreFlightResult verifyHostEnvironment(int windowsBuildNumber, String cpuArchIdentifier) {
        Objects.requireNonNull(cpuArchIdentifier, "cpuArchIdentifier must not be null");
        if ("win-x86".equalsIgnoreCase(cpuArchIdentifier) || "x86".equalsIgnoreCase(cpuArchIdentifier)) {
            return new EnvironmentPreFlightResult(
                    false,
                    String.valueOf(windowsBuildNumber),
                    "win-x86",
                    "ERR_ARCH_32BIT_UNSUPPORTED: 32-bit Windows (x86) is formally unsupported on Java 21 LTS (REQ-FND-007)."
            );
        }
        if (!"win-x64".equalsIgnoreCase(cpuArchIdentifier) && !"win-arm64".equalsIgnoreCase(cpuArchIdentifier)) {
            return new EnvironmentPreFlightResult(
                    false,
                    String.valueOf(windowsBuildNumber),
                    cpuArchIdentifier,
                    "ERR_ARCH_UNKNOWN: Unsupported architecture '" + cpuArchIdentifier + "'."
            );
        }
        if (windowsBuildNumber < 17763) {
            return new EnvironmentPreFlightResult(
                    false,
                    String.valueOf(windowsBuildNumber),
                    cpuArchIdentifier,
                    "ERR_WIN_BUILD_TOO_OLD: Convert It requires Windows 10 (Build 17763 / 19045+) or Windows 11 (Build 22000+)."
            );
        }
        return new EnvironmentPreFlightResult(
                true,
                String.valueOf(windowsBuildNumber),
                cpuArchIdentifier.toLowerCase(),
                ""
        );
    }

    /**
     * Builds a validated installation plan for one of the preset profiles ({@code BASIC}, {@code PRO}, {@code MASTER}).
     */
    public BootstrapperPlan planPresetProfileInstall(
            InstallationProfile profile,
            InstallScope scope,
            String hostArchitecture,
            Set<String> verifiedCachedPackageIds,
            long availableDiskBytes
    ) {
        ModuleDependencyResolver.ResolutionResult res =
                resolver.resolveForPresetProfile(profile, hostArchitecture);
        DiskSpaceAndCacheCalculator.DiskSpacePreFlightReport diskReport = diskCalculator.evaluate(
                res.orderedEnginesToInstall(),
                res.orderedModulesToInstall(),
                verifiedCachedPackageIds,
                Set.of(),
                availableDiskBytes
        );
        return new BootstrapperPlan(profile, scope, res, diskReport, JLINK_MINIMAL_RUNTIME_MODULES);
    }

    /**
     * Builds a validated installation plan for the 4th profile ({@link InstallationProfile#CUSTOMIZED}).
     */
    public BootstrapperPlan planCustomizedProfileInstall(
            Map<String, InstallOrigin> userSelectedModules,
            boolean userOptInBetaOrDevPreview,
            InstallScope scope,
            String hostArchitecture,
            Set<String> verifiedCachedPackageIds,
            long availableDiskBytes
    ) {
        ModuleDependencyResolver.ResolutionResult res = resolver.resolveCustomSelection(
                userSelectedModules, hostArchitecture, userOptInBetaOrDevPreview
        );
        DiskSpaceAndCacheCalculator.DiskSpacePreFlightReport diskReport = diskCalculator.evaluate(
                res.orderedEnginesToInstall(),
                res.orderedModulesToInstall(),
                verifiedCachedPackageIds,
                Set.of(),
                availableDiskBytes
        );
        return new BootstrapperPlan(
                InstallationProfile.CUSTOMIZED, scope, res, diskReport, JLINK_MINIMAL_RUNTIME_MODULES
        );
    }
}
