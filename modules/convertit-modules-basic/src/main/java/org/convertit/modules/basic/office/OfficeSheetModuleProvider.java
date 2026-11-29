package org.convertit.modules.basic.office;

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
 * Official Domain Module 3: {@code org.convertit.mod.office.sheet} (Spreadsheet Toolkit,
 * {@code REQ-DOM-002}, {@code Phase Impl-6.3}).
 *
 * <p>Streams spreadsheet rows ({@code XLSX}, {@code ODS}, {@code CSV}, {@code TSV}) into
 * {@code JSON}, {@code Markdown} tables, or normalized {@code CSV}.
 */
public final class OfficeSheetModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.office.sheet";

    private BasicSharedEngines.OfficeDocumentEngine officeEngine = new BasicSharedEngines.DefaultOfficeDocumentEngine();

    public OfficeSheetModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
        context.findOptionalEngine(BasicSharedEngines.OfficeDocumentEngine.class).ifPresent(e -> this.officeEngine = e);
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of(new FormatDescriptor(
                "fmt.office.xlsx",
                "Spreadsheet Document (.xlsx / .ods)",
                "DOCUMENTS",
                Set.of("xlsx", "ods"),
                Set.of("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
                List.of(),
                true
        ));
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.office.sheet_convert",
                MODULE_ID,
                "Convert Spreadsheet (XLSX/ODS) to JSON / Markdown / CSV",
                "Stream spreadsheet rows into structured JSON arrays, Markdown tables, or CSV.",
                "cat.office",
                "subcat.office.sheet",
                List.of("excel", "xlsx", "ods", "spreadsheet", "csv", "json", "markdown"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.office.xlsx", "fmt.data.json", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.office.xlsx", "fmt.data.markdown", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.office.xlsx", "fmt.data.csv", SupportLevel.FULL, "")
                ),
                List.of(new EnumChoiceOption("outputFormat", "Output Format", "Select output format", "JSON",
                        List.of(
                                new EnumChoiceOption.ChoiceItem("JSON", "JSON Array (.json)", "Structured JSON objects"),
                                new EnumChoiceOption.ChoiceItem("MARKDOWN", "Markdown Table (.md)", "GitHub-flavored Markdown table"),
                                new EnumChoiceOption.ChoiceItem("CSV", "Normalized CSV (.csv)", "RFC 4180 CSV")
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
                                "ERR_EMPTY_SHEET", "Spreadsheet file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String fmt = context.options().getString("outputFormat", "JSON");
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        List<List<String>> rows;
                        try (InputStream in = input.openReadStream()) {
                            rows = officeEngine.parseSpreadsheetRowsStreaming(in);
                        }
                        String rendered;
                        String ext;
                        String outFmtId;
                        if ("MARKDOWN".equalsIgnoreCase(fmt)) {
                            rendered = renderMarkdownTable(rows);
                            ext = ".md";
                            outFmtId = "fmt.data.markdown";
                        } else if ("CSV".equalsIgnoreCase(fmt)) {
                            rendered = renderCsv(rows);
                            ext = ".csv";
                            outFmtId = "fmt.data.csv";
                        } else {
                            rendered = renderJsonRows(rows);
                            ext = ".json";
                            outFmtId = "fmt.data.json";
                        }
                        byte[] bytes = rendered.getBytes(StandardCharsets.UTF_8);
                        try (StagedArtifact art = context.outputSink().createArtifact("sheet-" + (++count) + ext, outFmtId);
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
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_SHEET_CONVERT", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    public static String renderMarkdownTable(List<List<String>> rows) {
        if (rows.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        List<String> header = rows.get(0);
        sb.append("| ").append(String.join(" | ", header)).append(" |\n");
        sb.append("|").append(" --- |".repeat(Math.max(1, header.size()))).append("\n");
        for (int i = 1; i < rows.size(); i++) {
            sb.append("| ").append(String.join(" | ", rows.get(i))).append(" |\n");
        }
        return sb.toString();
    }

    public static String renderCsv(List<List<String>> rows) {
        StringBuilder sb = new StringBuilder();
        for (List<String> row : rows) {
            sb.append(String.join(",", row)).append("\n");
        }
        return sb.toString();
    }

    public static String renderJsonRows(List<List<String>> rows) {
        if (rows.isEmpty()) return "[]\n";
        List<String> headers = rows.get(0);
        StringBuilder sb = new StringBuilder("[\n");
        for (int i = 1; i < rows.size(); i++) {
            if (i > 1) sb.append(",\n");
            List<String> r = rows.get(i);
            sb.append("  {");
            for (int c = 0; c < headers.size(); c++) {
                if (c > 0) sb.append(", ");
                String val = c < r.size() ? r.get(c) : "";
                sb.append("\"").append(headers.get(c)).append("\": \"").append(val.replace("\"", "\\\"")).append("\"");
            }
            sb.append("}");
        }
        sb.append("\n]\n");
        return sb.toString();
    }

    @Override
    public void onDeactivate() {
    }
}
