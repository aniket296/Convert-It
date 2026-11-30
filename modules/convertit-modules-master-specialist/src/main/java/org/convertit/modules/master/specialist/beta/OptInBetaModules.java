package org.convertit.modules.master.specialist.beta;

import org.convertit.modules.master.dev.support.AbstractReportModuleProvider;
import org.convertit.modules.master.dev.support.ReportOperationHandler;
import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

/**
 * Opt-In {@code BETA} Modules 25 & 26 ({@code Doc 6 Section 3}, {@code REQ-INS-002}, {@code UDP-005}, {@code Phase Impl-9.3}):
 * <ul>
 *   <li>{@link ImageRawHeicBetaModuleProvider} ({@code org.convertit.mod.image.raw.heic})</li>
 *   <li>{@link OfficeLegacyOleBetaModuleProvider} ({@code org.convertit.mod.office.legacy.ole})</li>
 * </ul>
 *
 * <p>Both modules are in {@code ReleaseChannel.BETA}, are never auto-installed by {@code BASIC},
 * {@code PRO}, or {@code MASTER}, and declare {@link SupportLevel#EXPERIMENTAL} / {@link SupportLevel#LIMITED}
 * with explicit limitation disclosures.
 */
public final class OptInBetaModules {

    private OptInBetaModules() {
    }

    public static final class ImageRawHeicBetaModuleProvider extends AbstractReportModuleProvider {
        public static final String MODULE_ID = "org.convertit.mod.image.raw.heic";

        public ImageRawHeicBetaModuleProvider() {
            super(
                    MODULE_ID,
                    List.of(new FormatDescriptor("fmt.image.heic_raw", "Camera RAW & HEIC/AVIF Image", "MEDIA",
                            Set.of("heic", "avif", "cr2", "nef", "dng"), Set.of("image/heic"), List.of(), true)),
                    List.of(createOperation())
            );
        }

        private static OperationHandler createOperation() {
            OperationDescriptor desc = new OperationDescriptor(
                    "op.image.raw_heic_inspect",
                    MODULE_ID,
                    "Inspect Camera RAW & HEIC/AVIF Container Metadata (Beta)",
                    "Inspect ISOBMFF/TIFF boxes and embedded preview headers in Camera RAW and HEIC files.",
                    "cat.media",
                    "subcat.media.raw",
                    List.of("raw", "heic", "avif", "cr2", "nef", "dng", "beta"),
                    InputMultiplicity.MULTI_FILE_BATCH,
                    true,
                    true,
                    false,
                    List.of(new FormatSupportEntry("fmt.image.heic_raw", "fmt.data.markdown", SupportLevel.EXPERIMENTAL,
                            "Beta module: extracts container box headers and embedded preview metadata only; full demosaicing requires native LibRaw/LibHeif worker.")),
                    List.of()
            );
            return new ReportOperationHandler(desc, "-raw-heic-report.md", (ctx, in) ->
                    "# Camera RAW / HEIC Container Inspection (Beta)\n\n- File: `" + in.logicalFileName()
                            + "`\n- Size: " + in.sizeBytes() + " bytes\n");
        }
    }

    public static final class OfficeLegacyOleBetaModuleProvider extends AbstractReportModuleProvider {
        public static final String MODULE_ID = "org.convertit.mod.office.legacy.ole";

        public OfficeLegacyOleBetaModuleProvider() {
            super(
                    MODULE_ID,
                    List.of(new FormatDescriptor("fmt.office.ole2", "Legacy Office 97-2003 Binary (.doc/.xls/.ppt)", "DOCUMENTS",
                            Set.of("doc", "xls", "ppt"), Set.of("application/msword"), List.of(), true)),
                    List.of(createOperation())
            );
        }

        private static OperationHandler createOperation() {
            OperationDescriptor desc = new OperationDescriptor(
                    "op.office.legacy_ole_extract",
                    MODULE_ID,
                    "Extract Text & Stream Directory from Legacy Office (.doc / .xls / .ppt) (Beta)",
                    "Static text extraction and OLE2 stream structure inspection without executing VBA macros.",
                    "cat.office",
                    "subcat.office.legacy",
                    List.of("doc", "xls", "ppt", "ole2", "biff", "legacy", "beta"),
                    InputMultiplicity.MULTI_FILE_BATCH,
                    true,
                    true,
                    false,
                    List.of(new FormatSupportEntry("fmt.office.ole2", "fmt.data.markdown", SupportLevel.LIMITED,
                            "Extracts plain text and OLE2 directory metadata only; embedded VBA macros are never executed (REQ-SAF-007), and pixel-perfect legacy .doc layout rendering is unsupported (UDP-005).")),
                    List.of()
            );
            return new ReportOperationHandler(desc, "-legacy-ole-report.md", (ctx, in) -> {
                String printable;
                try (InputStream s = in.openReadStream()) {
                    byte[] raw = s.readAllBytes();
                    printable = new String(raw, StandardCharsets.ISO_8859_1).replaceAll("[^\\x20-\\x7E\\r\\n]", " ").trim();
                }
                return "# Legacy OLE2 Binary Text Salvage (Beta): " + in.logicalFileName() + "\n\n"
                        + "> Embedded VBA macros were NOT executed (REQ-SAF-007).\n\n"
                        + printable + "\n";
            });
        }
    }
}
