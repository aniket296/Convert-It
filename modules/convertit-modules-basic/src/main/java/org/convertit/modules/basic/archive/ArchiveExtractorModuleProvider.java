package org.convertit.modules.basic.archive;

import org.convertit.modules.basic.engines.BasicSharedEngines;
import org.convertit.sdk.api.ConvertItModuleProvider;
import org.convertit.sdk.api.ModuleContext;
import org.convertit.sdk.api.execution.ExecutionContext;
import org.convertit.sdk.api.execution.OperationCancelledException;
import org.convertit.sdk.api.execution.ValidationContext;
import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.format.MagicSignature;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.io.StagedArtifact;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.options.OptionVisibility;
import org.convertit.sdk.api.options.TransientPasswordOption;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;
import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.InputStream;
import java.io.OutputStream;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Official Domain Module 4: {@code org.convertit.mod.archive.extractor} (Universal Archive Extractor & Creator,
 * {@code REQ-DOM-003}, {@code REQ-SAF-006}, {@code UDP-006}, {@code Phase Impl-6.4}).
 *
 * <p>Extracts {@code ZIP}, {@code 7Z}, {@code TAR}, {@code GZ}, {@code XZ}, {@code ZSTD}, and {@code RAR}
 * (extract-only per {@code UDP-006}) through {@code StagingOutputSink} (enforcing Zip-Slip and decompression
 * bomb guardrails) and creates new {@code ZIP} / {@code GZ} archives.
 */
public final class ArchiveExtractorModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.archive.extractor";

    private BasicSharedEngines.ArchiveExtractionEngine archiveEngine =
            new BasicSharedEngines.DefaultArchiveExtractionEngine();

    public ArchiveExtractorModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
        context.findOptionalEngine(BasicSharedEngines.ArchiveExtractionEngine.class)
                .ifPresent(e -> this.archiveEngine = e);
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of(
                new FormatDescriptor(
                        "fmt.archive.zip", "ZIP Archive", "ARCHIVES", Set.of("zip"), Set.of("application/zip"),
                        List.of(new MagicSignature(0, new byte[]{0x50, 0x4B, 0x03, 0x04})), true
                ),
                new FormatDescriptor(
                        "fmt.archive.gzip", "GZIP Stream", "ARCHIVES", Set.of("gz", "tgz"), Set.of("application/gzip"),
                        List.of(new MagicSignature(0, new byte[]{0x1F, (byte) 0x8B})), true
                )
        );
    }

    @Override
    public List<OperationHandler> registerOperations() {
        return List.of(createExtractArchiveOperation(), createPackZipArchiveOperation());
    }

    private OperationHandler createExtractArchiveOperation() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.archive.extract",
                MODULE_ID,
                "Extract Archive (ZIP / 7Z / TAR / GZ / ZSTD / RAR)",
                "Safely extract archive contents into staging with Zip-Slip and decompression bomb protection.",
                "cat.archive",
                "subcat.archive.extract",
                List.of("extract", "unzip", "unrar", "7z", "tar", "gz", "zstd", "archive"),
                InputMultiplicity.SINGLE_FILE,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.archive.zip", "fmt.folder", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.archive.gzip", "fmt.folder", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.archive.rar", "fmt.folder", SupportLevel.LIMITED,
                                "RAR v4/v5 is supported for extraction and inspection only; RAR creation is unsupported under Apache 2.0 (UDP-006).")
                ),
                List.of(new TransientPasswordOption("archivePassword", "Archive Password (If Encrypted)",
                        "Transient decryption password zeroized immediately after extraction", false,
                        OptionVisibility.ESSENTIAL, Optional.empty()))
        );

        return new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return desc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                for (InputSource in : context.inputs()) {
                    if (in.sizeBytes() == 0) {
                        return ValidationReport.invalid(new ItemDiagnostic(
                                in.logicalFileName(), ErrorCategory.CORRUPTED_STRUCTURE,
                                "ERR_EMPTY_ARCHIVE", "Archive file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    context.progress().checkCancelledAndPausePoint();
                    InputSource input = context.inputs().get(0);
                    Map<String, byte[]> entries;
                    try (InputStream in = input.openReadStream()) {
                        entries = archiveEngine.extractArchiveEntries(in, input.detectedFormatId());
                    }

                    long totalBytes = 0;
                    int count = 0;
                    for (Map.Entry<String, byte[]> entry : entries.entrySet()) {
                        context.progress().checkCancelledAndPausePoint();
                        // GuardedStagingOutputSink automatically enforces Zip-Slip & Bomb ceilings here!
                        try (StagedArtifact art = context.outputSink().createArtifact(entry.getKey(), "fmt.binary.raw");
                             OutputStream out = art.openOutputStream()) {
                            out.write(entry.getValue());
                            totalBytes += entry.getValue().length;
                            count++;
                        }
                    }
                    return new OperationResult.Success(
                            count, totalBytes, Duration.ofNanos(System.nanoTime() - t0),
                            Map.of("extractedEntries", String.valueOf(count))
                    );
                } catch (OperationCancelledException | SecurityGuardrailException e) {
                    throw e;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_ARCHIVE_EXTRACT_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        };
    }

    private OperationHandler createPackZipArchiveOperation() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.archive.create_zip",
                MODULE_ID,
                "Create ZIP Archive",
                "Package multiple selected files into a deterministic, reproducible ZIP archive.",
                "cat.archive",
                "subcat.archive.create",
                List.of("zip", "compress", "pack", "archive", "create"),
                InputMultiplicity.MULTI_FILE_AGGREGATE,
                true,
                true,
                false,
                List.of(new FormatSupportEntry("fmt.binary.any", "fmt.archive.zip", SupportLevel.FULL, "")),
                List.of()
        );

        return new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return desc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                if (context.inputs().isEmpty()) {
                    return ValidationReport.invalid(new ItemDiagnostic(
                            "inputs", ErrorCategory.INVALID_INPUT_FORMAT, "ERR_NO_INPUTS", "No files selected.", ""
                    ));
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    Map<String, byte[]> entries = new LinkedHashMap<>();
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        try (InputStream in = input.openReadStream()) {
                            entries.put(input.logicalFileName(), in.readAllBytes());
                        }
                    }
                    long writtenBytes;
                    try (StagedArtifact art = context.outputSink().createArtifact("bundle.zip", "fmt.archive.zip");
                         OutputStream out = art.openOutputStream()) {
                        archiveEngine.createZipArchive(entries, out);
                        writtenBytes = entries.values().stream().mapToLong(b -> b.length).sum();
                    }
                    return new OperationResult.Success(
                            entries.size(), writtenBytes, Duration.ofNanos(System.nanoTime() - t0), Map.of()
                    );
                } catch (OperationCancelledException | SecurityGuardrailException e) {
                    throw e;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_ZIP_CREATE_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        };
    }

    @Override
    public void onDeactivate() {
    }
}
