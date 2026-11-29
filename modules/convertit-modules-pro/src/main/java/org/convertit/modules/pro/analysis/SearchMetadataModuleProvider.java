package org.convertit.modules.pro.analysis;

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
import org.convertit.sdk.api.options.OptionVisibility;
import org.convertit.sdk.api.options.StringPatternOption;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Official PRO Domain Module 15: {@code org.convertit.mod.search.metadata}
 * (Ephemeral In-Session Content Search & Metadata Anomaly Analyzer, {@code REQ-DOM-009},
 * {@code REQ-PRV-008}, {@code REQ-PRV-009}, {@code Doc 00 Section 4}, {@code Phase Impl-7.5}).
 *
 * <p>Privacy Contract: Builds an ephemeral in-memory index strictly for the duration of the active
 * job/session and purges 100% of indexed terms on job completion and {@link #onDeactivate()}.
 * Never monitors folders in the background and never persists a search database to disk.
 */
public final class SearchMetadataModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.search.metadata";

    private final Map<String, String> ephemeralInMemoryIndex = new ConcurrentHashMap<>();

    public SearchMetadataModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of();
    }

    public int ephemeralIndexEntryCount() {
        return ephemeralInMemoryIndex.size();
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.analysis.ephemeral_search_metadata",
                MODULE_ID,
                "Ephemeral Session Content Search & Metadata Analyzer",
                "Search selected files and analyze metadata anomalies in RAM with zero persistent index.",
                "cat.analysis",
                "subcat.analysis.search",
                List.of("search", "index", "metadata", "analyze", "ephemeral"),
                InputMultiplicity.MULTI_FILE_AGGREGATE,
                true,
                true,
                false,
                List.of(new FormatSupportEntry("fmt.binary.any", "fmt.data.markdown", SupportLevel.FULL, "")),
                List.of(new StringPatternOption("searchQuery", "Keyword to Search",
                        "Case-insensitive search term across selected files", "Convert", ".*", 128,
                        OptionVisibility.ESSENTIAL, Optional.empty()))
        );

        return List.of(new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return desc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                for (InputSource in : context.inputs()) {
                    if (in.sizeBytes() == 0) {
                        return ValidationReport.invalid(new ItemDiagnostic(
                                in.logicalFileName(), ErrorCategory.CORRUPTED_STRUCTURE,
                                "ERR_EMPTY_SEARCH_INPUT", "Input file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String query = context.options().getString("searchQuery", "").toLowerCase();
                    StringBuilder report = new StringBuilder("# Ephemeral Session Search & Metadata Report\n\n");
                    int matches = 0;

                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        String text;
                        try (InputStream in = input.openReadStream()) {
                            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        }
                        ephemeralInMemoryIndex.put(input.itemId(), text);
                        boolean matched = query.isEmpty() || text.toLowerCase().contains(query);
                        if (matched) {
                            matches++;
                        }
                        report.append("- **").append(input.logicalFileName()).append("** (`")
                                .append(input.detectedFormatId()).append("`, ").append(input.sizeBytes())
                                .append(" bytes) — Match: `").append(matched).append("`\n");
                    }

                    byte[] outBytes = report.toString().getBytes(StandardCharsets.UTF_8);
                    try (StagedArtifact art = context.outputSink().createArtifact("ephemeral-search-report.md", "fmt.data.markdown");
                         OutputStream out = art.openOutputStream()) {
                        out.write(outBytes);
                    }
                    return new OperationResult.Success(
                            context.inputs().size(), outBytes.length, Duration.ofNanos(System.nanoTime() - t0),
                            Map.of("matchingFiles", String.valueOf(matches), "persistentIndexCreated", "false")
                    );
                } catch (OperationCancelledException oce) {
                    throw oce;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_SEARCH_FAILED", e.getMessage(), "", List.of()
                    );
                } finally {
                    // MANDATORY (REQ-PRV-008): Always purge ephemeral search index immediately after job
                    ephemeralInMemoryIndex.clear();
                }
            }
        });
    }

    @Override
    public void onDeactivate() {
        ephemeralInMemoryIndex.clear();
    }
}
