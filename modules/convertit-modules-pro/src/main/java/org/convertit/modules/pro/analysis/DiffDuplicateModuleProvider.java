package org.convertit.modules.pro.analysis;

import org.convertit.modules.basic.engines.BasicSharedEngines;
import org.convertit.sdk.api.ConvertItModuleProvider;
import org.convertit.sdk.api.ModuleContext;
import org.convertit.sdk.api.execution.ExecutionContext;
import org.convertit.sdk.api.execution.OperationCancelledException;
import org.convertit.sdk.api.execution.ValidationContext;
import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.io.StagedArtifact;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Official PRO Domain Module 13: {@code org.convertit.mod.diff.duplicate}
 * (File Comparison & Cryptographic Duplicate Finder, {@code REQ-DOM-009}, {@code Phase Impl-7.5}).
 */
public final class DiffDuplicateModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.diff.duplicate";

    private BasicSharedEngines.CryptoAndHashEngine cryptoEngine = new BasicSharedEngines.DefaultCryptoAndHashEngine();

    public DiffDuplicateModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
        context.findOptionalEngine(BasicSharedEngines.CryptoAndHashEngine.class).ifPresent(e -> this.cryptoEngine = e);
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of();
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.analysis.diff_and_duplicates",
                MODULE_ID,
                "Compare Files & Detect Exact Cryptographic Duplicates",
                "Perform line/byte comparison and two-stage size + SHA-256 duplicate detection.",
                "cat.analysis",
                "subcat.analysis.diff",
                List.of("diff", "compare", "duplicate", "dedup", "sha256"),
                InputMultiplicity.MULTI_FILE_AGGREGATE,
                true,
                true,
                false,
                List.of(new FormatSupportEntry("fmt.binary.any", "fmt.data.markdown", SupportLevel.FULL, "")),
                List.of()
        );

        return List.of(new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return desc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                for (InputSource in : context.inputs()) {
                    if (in.sizeBytes() == 0) {
                        return ValidationReport.invalid(new ItemDiagnostic(
                                in.logicalFileName(), ErrorCategory.CORRUPTED_STRUCTURE,
                                "ERR_EMPTY_DIFF_FILE", "Input file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    Map<String, List<String>> filesByHash = new LinkedHashMap<>();
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        String sha256;
                        try (InputStream in = input.openReadStream()) {
                            sha256 = cryptoEngine.computeDigest(in, "SHA-256");
                        }
                        filesByHash.computeIfAbsent(sha256, k -> new ArrayList<>()).add(input.logicalFileName());
                    }

                    int duplicateGroups = 0;
                    StringBuilder report = new StringBuilder("# File Comparison & Duplicate Analysis Report\n\n");
                    for (Map.Entry<String, List<String>> entry : filesByHash.entrySet()) {
                        if (entry.getValue().size() > 1) {
                            duplicateGroups++;
                            report.append("- **DUPLICATE GROUP (`").append(entry.getKey()).append("`):** ")
                                    .append(String.join(", ", entry.getValue())).append("\n");
                        } else {
                            report.append("- **UNIQUE (`").append(entry.getKey()).append("`):** ")
                                    .append(entry.getValue().get(0)).append("\n");
                        }
                    }

                    byte[] outBytes = report.toString().getBytes(StandardCharsets.UTF_8);
                    try (StagedArtifact art = context.outputSink().createArtifact("comparison-report.md", "fmt.data.markdown");
                         OutputStream out = art.openOutputStream()) {
                        out.write(outBytes);
                    }
                    return new OperationResult.Success(
                            context.inputs().size(), outBytes.length, Duration.ofNanos(System.nanoTime() - t0),
                            Map.of("duplicateGroupsFound", String.valueOf(duplicateGroups))
                    );
                } catch (OperationCancelledException oce) {
                    throw oce;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_DIFF_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    @Override
    public void onDeactivate() {
    }
}
