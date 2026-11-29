package org.convertit.packaging.installer.explorer;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Windows Explorer Shell Integration & Single-Instance Argument Handoff Service
 * ({@code REQ-GUI-009}, {@code REQ-PRV-008}, {@code Doc 9 Section 5}).
 *
 * <p>Responsibilities:
 * <ul>
 *   <li>Parses CLI arguments passed from Windows Explorer Context Menu ({@code "Process with Convert It..."}),
 *       {@code Send To}, {@code Open With}, or double-clicked {@code .citflow} / {@code .citmod} files.</li>
 *   <li>Generates per-user ({@code HKCU\Software\Classes\...}) registry descriptors requiring zero UAC elevation.</li>
 *   <li><strong>Zero-History Compliance ({@code REQ-PRV-008}):</strong> Handed-off file paths are held strictly
 *       in ephemeral in-memory request records for the active workspace tab and never written to any persistent
 *       recent-files list or registry history key.</li>
 * </ul>
 */
public final class WindowsExplorerIntegrationService {

    public enum ExplorerHandoffAction {
        OPEN_WITH_SELECTED_FILES,
        OPEN_WORKFLOW_TEMPLATE_CITFLOW,
        IMPORT_MODULE_PACKAGE_CITMOD
    }

    public record ExplorerLaunchRequest(
            ExplorerHandoffAction action,
            List<Path> selectedPaths,
            Optional<String> preselectedOperationId
    ) {}

    /** Creates a Windows Explorer integration and CLI handoff parser. */
    public WindowsExplorerIntegrationService() {
    }

    /**
     * Parses command-line arguments passed by Windows Explorer shell verbs:
     * {@code ConvertIt.exe --open-paths "<p1>" "<p2>" [--operation <opId>]}.
     */
    public ExplorerLaunchRequest parseExplorerCliArguments(List<String> args) {
        Objects.requireNonNull(args, "args must not be null");
        List<Path> paths = new ArrayList<>();
        String opId = null;

        for (int i = 0; i < args.size(); i++) {
            String arg = args.get(i);
            if ("--open-paths".equals(arg)) {
                while (i + 1 < args.size() && !args.get(i + 1).startsWith("--")) {
                    paths.add(Path.of(args.get(++i)));
                }
            } else if ("--operation".equals(arg) && i + 1 < args.size()) {
                opId = args.get(++i);
            } else if (!arg.startsWith("--")) {
                paths.add(Path.of(arg));
            }
        }

        if (paths.size() == 1) {
            String fileName = paths.get(0).getFileName().toString().toLowerCase();
            if (fileName.endsWith(".citflow")) {
                return new ExplorerLaunchRequest(
                        ExplorerHandoffAction.OPEN_WORKFLOW_TEMPLATE_CITFLOW, List.copyOf(paths), Optional.ofNullable(opId)
                );
            }
            if (fileName.endsWith(".citmod")) {
                return new ExplorerLaunchRequest(
                        ExplorerHandoffAction.IMPORT_MODULE_PACKAGE_CITMOD, List.copyOf(paths), Optional.ofNullable(opId)
                );
            }
        }

        return new ExplorerLaunchRequest(
                ExplorerHandoffAction.OPEN_WITH_SELECTED_FILES, List.copyOf(paths), Optional.ofNullable(opId)
        );
    }

    /**
     * Generates the per-user ({@code HKCU}) Windows Registry key-value map for Explorer Context Menu,
     * {@code Open With}, and {@code .citflow}/{@code .citmod} file associations ({@code Doc 9 Section 5.2}).
     */
    public Map<String, String> buildHkcuRegistryEntries(Path convertItExePath) {
        Objects.requireNonNull(convertItExePath, "convertItExePath must not be null");
        String exeQuoted = "\"" + convertItExePath.toAbsolutePath().normalize() + "\"";
        return Map.of(
                "HKCU\\Software\\Classes\\*\\shell\\ConvertIt\\(Default)", "Process with Convert It...",
                "HKCU\\Software\\Classes\\*\\shell\\ConvertIt\\command\\(Default)", exeQuoted + " --open-paths \"%1\"",
                "HKCU\\Software\\Classes\\Directory\\shell\\ConvertIt\\(Default)", "Process Folder with Convert It...",
                "HKCU\\Software\\Classes\\Directory\\shell\\ConvertIt\\command\\(Default)", exeQuoted + " --open-paths \"%V\"",
                "HKCU\\Software\\Classes\\.citflow\\(Default)", "ConvertIt.Workflow.1",
                "HKCU\\Software\\Classes\\ConvertIt.Workflow.1\\shell\\open\\command\\(Default)", exeQuoted + " \"%1\"",
                "HKCU\\Software\\Classes\\.citmod\\(Default)", "ConvertIt.Module.1",
                "HKCU\\Software\\Classes\\ConvertIt.Module.1\\shell\\open\\command\\(Default)", exeQuoted + " \"%1\""
        );
    }
}
