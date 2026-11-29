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
import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Official Domain Module 2: {@code org.convertit.mod.office.word} (Word & Rich Text Toolkit,
 * {@code REQ-DOM-002}, {@code Phase Impl-6.3}).
 *
 * <p>Converts Word ({@code DOCX}, {@code ODT}, {@code RTF}) to {@code PDF}, AI-Ready {@code Markdown},
 * {@code HTML}, or {@code TXT} with XXE/entity-expansion protection.
 */
public final class OfficeWordModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.office.word";

    private BasicSharedEngines.OfficeDocumentEngine officeEngine = new BasicSharedEngines.DefaultOfficeDocumentEngine();
    private BasicSharedEngines.PdfDocumentEngine pdfEngine = new BasicSharedEngines.DefaultPdfDocumentEngine();

    public OfficeWordModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
        context.findOptionalEngine(BasicSharedEngines.OfficeDocumentEngine.class).ifPresent(e -> this.officeEngine = e);
        context.findOptionalEngine(BasicSharedEngines.PdfDocumentEngine.class).ifPresent(e -> this.pdfEngine = e);
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of(new FormatDescriptor(
                "fmt.office.docx",
                "Word OOXML Document (.docx)",
                "DOCUMENTS",
                Set.of("docx", "odt", "rtf"),
                Set.of("application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
                List.of(),
                true
        ));
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.office.word_convert",
                MODULE_ID,
                "Convert Word (DOCX/ODT/RTF) to PDF / Markdown / HTML / TXT",
                "Convert Word documents offline to PDF or clean AI-ready Markdown/Text.",
                "cat.office",
                "subcat.office.word",
                List.of("word", "docx", "odt", "rtf", "pdf", "markdown", "convert"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.office.docx", "fmt.pdf", SupportLevel.LIMITED,
                                "Pure-Java layout renderer preserves text and paragraphs; complex 3D SmartArt renders flattened."),
                        new FormatSupportEntry("fmt.office.docx", "fmt.data.markdown", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.office.docx", "fmt.data.txt", SupportLevel.FULL, "")
                ),
                List.of(new EnumChoiceOption("targetFormat", "Target Format", "Choose output format", "MARKDOWN",
                        List.of(
                                new EnumChoiceOption.ChoiceItem("MARKDOWN", "AI-Ready Markdown (.md)", "Clean Markdown"),
                                new EnumChoiceOption.ChoiceItem("PDF", "PDF Document (.pdf)", "Portable Document Format"),
                                new EnumChoiceOption.ChoiceItem("TXT", "Plain Text (.txt)", "UTF-8 Text")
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
                                "ERR_EMPTY_WORD_DOC", "Word document is 0 bytes.", "Select a non-empty DOCX/ODT/RTF file."
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String targetFmt = context.options().getString("targetFormat", "MARKDOWN");
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        byte[] raw;
                        try (InputStream in = input.openReadStream()) {
                            raw = in.readAllBytes();
                        }
                        String text = officeEngine.extractWordText(raw);
                        byte[] outBytes;
                        String outName;
                        String outFmtId;
                        if ("PDF".equalsIgnoreCase(targetFmt)) {
                            outBytes = pdfEngine.buildValidPdfFromTextPages(List.of(text.split("\\r?\\n")), "");
                            outName = "word-converted-" + (++count) + ".pdf";
                            outFmtId = "fmt.pdf";
                        } else if ("TXT".equalsIgnoreCase(targetFmt)) {
                            outBytes = (text + "\n").getBytes(StandardCharsets.UTF_8);
                            outName = "word-converted-" + (++count) + ".txt";
                            outFmtId = "fmt.data.txt";
                        } else {
                            outBytes = ("# " + input.logicalFileName() + "\n\n" + text + "\n").getBytes(StandardCharsets.UTF_8);
                            outName = "word-converted-" + (++count) + ".md";
                            outFmtId = "fmt.data.markdown";
                        }
                        try (StagedArtifact art = context.outputSink().createArtifact(outName, outFmtId);
                             OutputStream out = art.openOutputStream()) {
                            out.write(outBytes);
                            totalBytes += outBytes.length;
                        }
                    }
                    return new OperationResult.Success(
                            count, totalBytes, Duration.ofNanos(System.nanoTime() - t0), Map.of()
                    );
                } catch (OperationCancelledException | SecurityGuardrailException e) {
                    throw e;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_WORD_CONVERT_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    @Override
    public void onDeactivate() {
    }
}
