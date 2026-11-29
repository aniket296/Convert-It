package org.convertit.packaging.installer.uninstall;

import org.convertit.core.services.storage.StorageLocationsConfig;
import org.convertit.core.services.storage.ZeroHistoryConfigurationService;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;

/**
 * Clean Uninstallation Service enforcing default preservation of user settings and saved
 * {@code .citflow} workflow templates ({@code REQ-INS-006}, {@code Section 4.8}, {@code Doc 7 Section 6.3},
 * {@code Doc 9 Section 6.1}).
 *
 * <p>Uninstallation Contract:
 * <ul>
 *   <li>Always deletes {@code <install_root>} (application binaries and {@code jlink} runtime).</li>
 *   <li>Always deletes {@code <scratch_root>} (any temporary files).</li>
 *   <li><strong>Preserves {@code <config_root>} ({@code settings.json}, {@code module-settings\}, and
 *       {@code workflows\*.citflow}) by default</strong> unless the user explicitly checks
 *       {@code alsoRemoveUserDataAndWorkflows == true}.</li>
 * </ul>
 */
public final class CleanUninstallerService {

    public record UninstallSummary(
            boolean binariesRemoved,
            boolean scratchRemoved,
            boolean userConfigAndWorkflowsPreserved
    ) {}

    /** Creates a clean uninstaller service. */
    public CleanUninstallerService() {
    }

    /**
     * Executes application uninstallation.
     *
     * @param installRoot                    application binary directory ({@code <install_root>})
     * @param storageLocations               user storage locations configuration
     * @param alsoRemoveUserDataAndWorkflows {@code false} by default ({@code Section 4.8}: preserve user data on uninstall)
     */
    public UninstallSummary executeUninstall(
            Path installRoot,
            StorageLocationsConfig storageLocations,
            boolean alsoRemoveUserDataAndWorkflows
    ) throws IOException {
        Objects.requireNonNull(installRoot, "installRoot must not be null");
        Objects.requireNonNull(storageLocations, "storageLocations must not be null");

        ZeroHistoryConfigurationService.deleteRecursively(installRoot);
        ZeroHistoryConfigurationService.deleteRecursively(storageLocations.scratchRootPath());

        if (alsoRemoveUserDataAndWorkflows) {
            ZeroHistoryConfigurationService.deleteRecursively(storageLocations.dataRootPath());
            ZeroHistoryConfigurationService.deleteRecursively(storageLocations.configRootPath());
        }

        boolean configPreserved = Files.exists(storageLocations.configRootPath());
        return new UninstallSummary(
                !Files.exists(installRoot),
                !Files.exists(storageLocations.scratchRootPath()),
                configPreserved
        );
    }
}
