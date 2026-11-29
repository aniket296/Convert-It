package org.convertit.packaging.resolver.disk;

import org.convertit.packaging.resolver.dag.ModuleDependencyResolver;
import org.convertit.sdk.api.manifest.ModuleManifest;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Per-volume Disk-Space Pre-Flight Calculator and Verified Cache Evaluator
 * ({@code REQ-INS-004}, {@code Doc 5 Section 6}).
 *
 * <p>Implements the authoritative formula from {@code Doc 5 Section 6}:
 * <pre>
 * RequiredBytes(V) = ((Sum(NewDownloadsCompressed) + Sum(ToUnpackBytes) + Max(StagingPeakBytes)) * 1.15) + 100 MB Reserve
 * </pre>
 * Blocks installation whenever {@code availableFreeBytes < requiredBytesWithSafetyMargin}.
 */
public final class DiskSpaceAndCacheCalculator {

    public static final long OS_RESERVE_FLOOR_BYTES = 100L * 1024 * 1024; // 100 MB minimum OS reserve
    public static final double SAFETY_MARGIN_MULTIPLIER = 1.15;          // +15% safety margin

    public record DiskSpacePreFlightReport(
            boolean sufficientSpace,
            long totalUnpackedBytesRequired,
            long newDownloadBytesRequired,
            long cachedPackagesReusedCount,
            long peakStagingBytes,
            long requiredBytesWithSafetyMargin,
            long availableFreeBytes,
            long deficitBytes
    ) {}

    /** Creates a disk space and verified package cache calculator. */
    public DiskSpaceAndCacheCalculator() {
    }

    /**
     * Evaluates disk space requirements for the resolved engines and modules, deducting download
     * space for any package already verified in the local package cache ({@code REQ-INS-004}).
     *
     * @param enginesToInstall     resolved shared engines to unpack
     * @param modulesToInstall     resolved domain modules to unpack
     * @param verifiedCachedIds    set of {@code moduleId}s already present & Ed25519-verified in {@code <cache>/packages/}
     * @param alreadyInstalledIds  set of {@code moduleId}s already unpacked in {@code <data_root>/modules|engines/}
     * @param availableVolumeBytes free bytes available on the target disk volume
     */
    public DiskSpacePreFlightReport evaluate(
            List<ModuleDependencyResolver.ResolvedInstallUnit> enginesToInstall,
            List<ModuleDependencyResolver.ResolvedInstallUnit> modulesToInstall,
            Set<String> verifiedCachedIds,
            Set<String> alreadyInstalledIds,
            long availableVolumeBytes
    ) {
        Objects.requireNonNull(enginesToInstall, "enginesToInstall must not be null");
        Objects.requireNonNull(modulesToInstall, "modulesToInstall must not be null");
        verifiedCachedIds = verifiedCachedIds == null ? Set.of() : verifiedCachedIds;
        alreadyInstalledIds = alreadyInstalledIds == null ? Set.of() : alreadyInstalledIds;

        long unpackBytes = 0L;
        long downloadBytes = 0L;
        long peakSinglePackageBytes = 0L;
        long cacheReusedCount = 0L;

        List<ModuleDependencyResolver.ResolvedInstallUnit> combined = new java.util.ArrayList<>(enginesToInstall);
        combined.addAll(modulesToInstall);

        for (ModuleDependencyResolver.ResolvedInstallUnit unit : combined) {
            ModuleManifest m = unit.manifest();
            if (alreadyInstalledIds.contains(m.moduleId())) {
                continue;
            }
            long pkgUnpacked = m.installSizeBytes();
            unpackBytes += pkgUnpacked;
            if (pkgUnpacked > peakSinglePackageBytes) {
                peakSinglePackageBytes = pkgUnpacked;
            }
            if (verifiedCachedIds.contains(m.moduleId())) {
                cacheReusedCount++;
            } else {
                // Estimate compressed .citmod archive download size (~65% of unpacked footprint)
                downloadBytes += Math.max(4096L, (long) (pkgUnpacked * 0.65));
            }
        }

        long rawWorkingTotal = downloadBytes + unpackBytes + peakSinglePackageBytes;
        long requiredWithMargin = Math.round(rawWorkingTotal * SAFETY_MARGIN_MULTIPLIER) + OS_RESERVE_FLOOR_BYTES;
        boolean sufficient = availableVolumeBytes >= requiredWithMargin;
        long deficit = sufficient ? 0L : (requiredWithMargin - availableVolumeBytes);

        return new DiskSpacePreFlightReport(
                sufficient,
                unpackBytes,
                downloadBytes,
                cacheReusedCount,
                peakSinglePackageBytes,
                requiredWithMargin,
                availableVolumeBytes,
                deficit
        );
    }
}
