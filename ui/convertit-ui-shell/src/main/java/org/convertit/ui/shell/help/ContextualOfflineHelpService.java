package org.convertit.ui.shell.help;

import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.ui.shell.catalogue.CatalogueOperationItem;

import java.util.Objects;

/**
 * Generates 100% offline contextual help, format support level badges, and limitation disclosures
 * for the Contextual Help Drawer ({@code REQ-GUI-008}, {@code REQ-PRV-001}, {@code REQ-SAF-008}).
 */
public final class ContextualOfflineHelpService {

    /** Creates an offline contextual help generator. */
    public ContextualOfflineHelpService() {
    }

    /**
     * Renders offline Markdown documentation for the given operation, including its support level matrix,
     * non-antivirus safety disclosure ({@code REQ-SAF-008}), and zero-history privacy guarantee.
     */
    public String renderOperationHelpMarkdown(CatalogueOperationItem item) {
        Objects.requireNonNull(item, "item must not be null");
        OperationDescriptor d = item.descriptor();
        StringBuilder md = new StringBuilder(1024);

        md.append("# ").append(d.title()).append("\n\n");
        md.append("**Operation ID:** `").append(d.operationId()).append("`  \n");
        md.append("**Module:** ").append(item.moduleDisplayName())
                .append(" (`").append(d.moduleId()).append("`)  \n");
        md.append("**Availability:** ").append(item.availabilityStatus().badgeText()).append("  \n");
        md.append("**Release Channel:** `").append(item.channel()).append("`\n\n");

        md.append("## Overview\n");
        md.append(d.shortSummary()).append("\n\n");

        md.append("## Supported Formats & Honest Limitation Matrix\n");
        for (FormatSupportEntry entry : d.supportedFormats()) {
            md.append("- **`").append(entry.inputFormatId()).append("` -> `")
                    .append(entry.outputFormatId()).append("`**: **")
                    .append(entry.supportLevel().badgeLabel()).append("** (`")
                    .append(entry.supportLevel().name()).append("`)");
            if (!entry.limitationDisclosure().isEmpty()) {
                md.append(" — *").append(entry.limitationDisclosure()).append("*");
            }
            md.append("\n");
        }

        md.append("\n## File Safety & Offline Privacy Guarantees\n");
        md.append("- **100% Offline Processing:** No file contents or metadata leave your machine.\n");
        md.append("- **Source File Preservation:** Original files are opened strictly read-only.\n");
        md.append("- **Zero Operation History:** No filenames or passwords are saved after this session.\n");
        md.append("- **Structural Inspection Notice:** Convert It validates file structure and format safety limits ")
                .append("only; it is not an antivirus scanner and does not claim malware detection (REQ-SAF-008).\n");

        return md.toString();
    }
}
