package org.convertit.modules.basic.data;

import org.convertit.modules.basic.engines.BasicSharedEngines;
import org.convertit.modules.basic.office.OfficeSheetModuleProvider;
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
import org.convertit.sdk.api.options.EnumChoiceOption;
import org.convertit.sdk.api.options.OptionVisibility;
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
import java.util.Set;

/**
 * Official Domain Module 5: {@code org.convertit.mod.data.tabular} (Tabular & Text Data Transformer,
 * {@code REQ-DOM-004}, {@code REQ-PRV-006}, {@code Phase Impl-6.5}).
 *
 * <p>Transforms between {@code CSV}, {@code TSV}, {@code JSON}, {@code JSONL}, and AI-ready {@code Markdown}
 * tables with deterministic line-ending and UTF-8 encoding normalization.
 */
public final class DataTabularModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.data.tabular";

    private final BasicSharedEngines.OfficeDocumentEngine parser = new BasicSharedEngines.DefaultOfficeDocumentEngine();

    public DataTabularModuleProvider() {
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
        return List.of(
                new FormatDescriptor("fmt.data.csv", "CSV / TSV Tabular Data", "DATA",
                        Set.of("csv", "tsv"), Set.of("text/csv", "text/tab-separated-values"), List.of(), false),
                new FormatDescriptor("fmt.data.json", "JSON / JSONL Document", "DATA",
                        Set.of("json", "jsonl"), Set.of("application/json"), List.of(), false)
        );
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.data.tabular_transform",
                MODULE_ID,
                "Transform Tabular Data (CSV / TSV <-> JSON / JSONL / Markdown)",
                "Convert and normalize tabular datasets into JSON, JSON Lines, CSV, or Markdown.",
                "cat.data",
                "subcat.data.tabular",
                List.of("csv", "tsv", "json", "jsonl", "markdown", "table", "transform", "ai-ready"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.data.csv", "fmt.data.json", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.data.csv", "fmt.data.markdown", SupportLevel.FULL, "")
                ),
                List.of(new EnumChoiceOption("targetFormat", "Target Format", "Choose output representation", "JSON",
                        List.of(
                                new EnumChoiceOption.ChoiceItem("JSON", "JSON Array (.json)", "Pretty JSON array"),
                                new EnumChoiceOption.ChoiceItem("JSONL", "JSON Lines (.jsonl)", "One JSON object per line"),
                                new EnumChoiceOption.ChoiceItem("MARKDOWN", "Markdown Table (.md)", "Markdown table")
                        ), OptionVisibility.ESSENTIAL, Optional.empty()))
        );

        return List.of(new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return desc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                for (InputSource in : context.inputs()) {
                    if (in.sizeBytes() == 0) {
                        return ValidationReport.invalid(new ItemDiagnostic(
                                in.logicalFileName(), ErrorCategory.CORRUPTED_STRUCTURE,
                                "ERR_EMPTY_TABULAR_FILE", "Tabular data file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String target = context.options().getString("targetFormat", "JSON");
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        List<List<String>> rows;
                        try (InputStream in = input.openReadStream()) {
                            rows = parser.parseSpreadsheetRowsStreaming(in);
                        }
                        String outText;
                        String ext;
                        String outFmt;
                        if ("MARKDOWN".equalsIgnoreCase(target)) {
                            outText = OfficeSheetModuleProvider.renderMarkdownTable(rows);
                            ext = ".md";
                            outFmt = "fmt.data.markdown";
                        } else if ("JSONL".equalsIgnoreCase(target)) {
                            outText = renderJsonLines(rows);
                            ext = ".jsonl";
                            outFmt = "fmt.data.json";
                        } else {
                            outText = OfficeSheetModuleProvider.renderJsonRows(rows);
                            ext = ".json";
                            outFmt = "fmt.data.json";
                        }
                        byte[] bytes = outText.getBytes(StandardCharsets.UTF_8);
                        try (StagedArtifact art = context.outputSink().createArtifact("tabular-" + (++count) + ext, outFmt);
                             OutputStream out = art.openOutputStream()) {
                            out.write(bytes);
                            totalBytes += bytes.length;
                        }
                    }
                    return new OperationResult.Success(
                            count, totalBytes, Duration.ofNanos(System.nanoTime() - t0), Map.of()
                    );
                } catch (OperationCancelledException oce) {
                    throw oce;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_TABULAR_TRANSFORM", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    private static String renderJsonLines(List<List<String>> rows) {
        if (rows.size() <= 1) return "";
        List<String> headers = rows.get(0);
        StringBuilder sb = new StringBuilder();
        for (int i = 1; i < rows.size(); i++) {
            List<String> r = rows.get(i);
            sb.append("{");
            for (int c = 0; c < headers.size(); c++) {
                if (c > 0) sb.append(", ");
                String val = c < r.size() ? r.get(c) : "";
                sb.append("\"").append(headers.get(c)).append("\": \"").append(val.replace("\"", "\\\"")).append("\"");
            }
            sb.append("}\n");
        }
        return sb.toString();
    }

    @Override
    public void onDeactivate() {
    }
}
