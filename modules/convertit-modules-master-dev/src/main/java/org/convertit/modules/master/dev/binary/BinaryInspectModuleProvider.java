package org.convertit.modules.master.dev.binary;

import org.convertit.modules.master.dev.engines.StaticInspectionEngines;
import org.convertit.modules.master.dev.support.AbstractReportModuleProvider;
import org.convertit.modules.master.dev.support.ReportOperationHandler;
import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.format.MagicSignature;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.options.IntRangeOption;
import org.convertit.sdk.api.options.OptionVisibility;

import java.util.List;
import java.util.Optional;
import java.util.Set;

/** {@code org.convertit.mod.binary.inspect}: static executable inspector and streaming hex viewer ({@code REQ-DOM-006}). */
public final class BinaryInspectModuleProvider extends AbstractReportModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.binary.inspect";

    public BinaryInspectModuleProvider() {
        super(MODULE_ID, formats(), operations());
    }

    private static List<FormatDescriptor> formats() {
        return List.of(
                new FormatDescriptor("fmt.binary.pe", "Windows PE Executable", "BINARY", Set.of("exe", "dll", "sys"),
                        Set.of("application/vnd.microsoft.portable-executable"),
                        List.of(new MagicSignature(0, new byte[]{0x4D, 0x5A})), true),
                new FormatDescriptor("fmt.binary.elf", "ELF Executable", "BINARY", Set.of("elf", "so"),
                        Set.of("application/x-elf"),
                        List.of(new MagicSignature(0, new byte[]{0x7F, 0x45, 0x4C, 0x46})), true));
    }

    private static List<OperationHandler> operations() {
        StaticInspectionEngines.BinaryInspector inspector = new StaticInspectionEngines.BinaryInspector();
        StaticInspectionEngines.HexViewer hex = new StaticInspectionEngines.HexViewer();

        OperationDescriptor inspectDesc = new OperationDescriptor(
                "op.binary.inspect_static", MODULE_ID, "Inspect Executable (PE / ELF / Java Class)",
                "Static header, section, entropy and string analysis. The file is never executed.",
                "cat.dev", "subcat.dev.binary", List.of("pe", "exe", "dll", "elf", "class", "entropy", "strings"),
                InputMultiplicity.MULTI_FILE_BATCH, true, true, false,
                List.of(new FormatSupportEntry("fmt.binary.pe", "fmt.data.markdown", SupportLevel.READ_ONLY,
                        "Static analysis only; patching, decompilation and execution of binaries are unsupported.")),
                List.of());

        OperationDescriptor hexDesc = new OperationDescriptor(
                "op.binary.hex_view", MODULE_ID, "Hex View (Seekable, Large-File Safe)",
                "Dump a bounded window of any file using seekable reads, without loading the whole file.",
                "cat.dev", "subcat.dev.binary", List.of("hex", "dump", "bytes", "viewer"),
                InputMultiplicity.SINGLE_FILE, true, true, false,
                List.of(new FormatSupportEntry("fmt.binary.any", "fmt.data.markdown", SupportLevel.READ_ONLY,
                        "Read-only byte window; editing is unsupported.")),
                List.of(new IntRangeOption("startOffset", "Start Offset (bytes)", "Byte offset to begin the dump",
                                0, 0, Integer.MAX_VALUE, 16, "B", OptionVisibility.ESSENTIAL, Optional.empty()),
                        new IntRangeOption("windowLength", "Window Length (bytes)", "Bytes to display (max 65536)",
                                256, 16, 65536, 16, "B", OptionVisibility.ESSENTIAL, Optional.empty())));

        return List.of(
                new ReportOperationHandler(inspectDesc, "-binary-report.md", (ctx, in) -> inspector.inspect(in)),
                new ReportOperationHandler(hexDesc, "-hexview.md", (ctx, in) -> hex.dump(in,
                        ctx.options().getInt("startOffset", 0), ctx.options().getInt("windowLength", 256))));
    }
}
