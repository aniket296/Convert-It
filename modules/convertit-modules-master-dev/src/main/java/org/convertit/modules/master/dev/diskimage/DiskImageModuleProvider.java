package org.convertit.modules.master.dev.diskimage;

import org.convertit.modules.master.dev.engines.StaticInspectionEngines;
import org.convertit.modules.master.dev.support.AbstractReportModuleProvider;
import org.convertit.modules.master.dev.support.ReportOperationHandler;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;

import java.util.List;

/** {@code org.convertit.mod.archive.diskimage}: read-only ISO 9660 listing and CAB/WIM/VHD identification. */
public final class DiskImageModuleProvider extends AbstractReportModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.archive.diskimage";

    public DiskImageModuleProvider() {
        super(MODULE_ID, List.of(), operations());
    }

    private static List<OperationHandler> operations() {
        StaticInspectionEngines.DiskImageInspector inspector = new StaticInspectionEngines.DiskImageInspector();
        OperationDescriptor desc = new OperationDescriptor(
                "op.archive.inspect_disk_image", MODULE_ID, "Inspect Disk Image (ISO / CAB / WIM / VHD)",
                "List ISO 9660 root entries and identify CAB, WIM and VHD containers without mounting them.",
                "cat.archive", "subcat.archive.diskimage", List.of("iso", "cab", "wim", "vhd", "disk", "image"),
                InputMultiplicity.MULTI_FILE_BATCH, true, true, false,
                List.of(new FormatSupportEntry("fmt.diskimage.iso", "fmt.data.markdown", SupportLevel.READ_ONLY,
                        "ISO 9660 root-directory listing only; file extraction, UDF, MSI, DEB, RPM and VHDX contents are not yet implemented, "
                                + "and BitLocker-encrypted volumes are unsupported.")),
                List.of());
        return List.of(new ReportOperationHandler(desc, "-diskimage-report.md", (ctx, in) -> inspector.inspect(in)));
    }
}
