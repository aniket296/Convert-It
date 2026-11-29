package org.convertit.modules.pro.office;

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
import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Official PRO Domain Module 10: {@code org.convertit.mod.data.structured}
 * (Structured Data & Deterministic AI-Ready Corpus Exporter: {@code XML}, {@code YAML}, {@code TOML},
 * {@code JSONL}, {@code Markdown}, {@code REQ-DOM-004}, {@code REQ-PRV-006}, {@code Phase Impl-7.3}).
 *
 * <p>Exports heterogeneous documents into deterministic AI-ready {@code JSONL} and {@code Markdown}
 * corpora locally (zero AI models, zero network calls) and blocks XML XXE/entity-expansion bombs.
 */
public final class DataStructuredModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.data.structured";

    public DataStructuredModuleProvider() {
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
                new FormatDescriptor("fmt.data.xml", "XML Document", "DATA",
                        Set.of("xml"), Set.of("application/xml"), List.of(), false),
                new FormatDescriptor("fmt.data.yaml", "YAML Document", "DATA",
                        Set.of("yaml", "yml"), Set.of("application/yaml"), List.of(), false),
                new FormatDescriptor("fmt.data.toml", "TOML Configuration", "DATA",
                        Set.of("toml"), Set.of("application/toml"), List.of(), false)
        );
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.data.ai_ready_corpus_export",
                MODULE_ID,
                "Generate Deterministic AI-Ready Corpus (JSONL / Markdown / YAML / XML)",
                "Convert structured XML, YAML, TOML, or text documents into clean AI-ready JSONL records locally.",
                "cat.data",
                "subcat.data.structured",
                List.of("xml", "yaml", "toml", "json", "jsonl", "markdown", "ai-ready", "corpus"),
                InputMultiplicity.MULTI_FILE_AGGREGATE,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.data.xml", "fmt.data.json", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.data.yaml", "fmt.data.json", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.data.toml", "fmt.data.json", SupportLevel.FULL, "")
                ),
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
                                "ERR_EMPTY_STRUCTURED_DATA", "Input file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    StringBuilder jsonlCorpus = new StringBuilder();
                    int idx = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        String content;
                        try (InputStream in = input.openReadStream()) {
                            content = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                        }
                        if (content.contains("<!DOCTYPE") || content.contains("<!ENTITY")) {
                            throw new SecurityGuardrailException(
                                    "ERR_XXE_ENTITY_EXPANSION_BLOCKED",
                                    "Blocked XML DOCTYPE / ENTITY declaration in structured data input (REQ-SAF-006)."
                            );
                        }
                        String escaped = content.replace("\\", "\\\\")
                                .replace("\"", "\\\"")
                                .replace("\r", "")
                                .replace("\n", "\\n");
                        jsonlCorpus.append("{\"docIndex\": ").append(++idx)
                                .append(", \"fileName\": \"").append(input.logicalFileName())
                                .append("\", \"formatId\": \"").append(input.detectedFormatId())
                                .append("\", \"cleanText\": \"").append(escaped).append("\"}\n");
                    }
                    byte[] outBytes = jsonlCorpus.toString().getBytes(StandardCharsets.UTF_8);
                    try (StagedArtifact art = context.outputSink().createArtifact("ai-ready-corpus.jsonl", "fmt.data.json");
                         OutputStream out = art.openOutputStream()) {
                        out.write(outBytes);
                    }
                    return new OperationResult.Success(
                            idx, outBytes.length, Duration.ofNanos(System.nanoTime() - t0),
                            Map.of("aiModelsUsed", "NONE_DETERMINISTIC_EXPORT")
                    );
                } catch (OperationCancelledException | SecurityGuardrailException e) {
                    throw e;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_STRUCTURED_EXPORT", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    @Override
    public void onDeactivate() {
    }
}
