package org.convertit.modules.basic.pdf;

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
import org.convertit.sdk.api.options.BooleanOption;
import org.convertit.sdk.api.options.EnumChoiceOption;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Official Domain Module 1: {@code org.convertit.mod.pdf.core} (PDF Core Toolkit, {@code REQ-DOM-001},
 * {@code Phase Impl-6.2}).
 *
 * <p>Provides offline PDF Merge, Split, Watermark, and Text/Markdown/HTML Extraction operations.
 */
public final class PdfCoreModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.pdf.core";

    private BasicSharedEngines.PdfDocumentEngine pdfEngine = new BasicSharedEngines.DefaultPdfDocumentEngine();

    public PdfCoreModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
        context.findOptionalEngine(BasicSharedEngines.PdfDocumentEngine.class)
                .ifPresent(e -> this.pdfEngine = e);
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of(new FormatDescriptor(
                "fmt.pdf",
                "Portable Document Format (PDF)",
                "DOCUMENTS",
                Set.of("pdf"),
                Set.of("application/pdf"),
                List.of(new MagicSignature(0, "%PDF-".getBytes(StandardCharsets.US_ASCII))),
                true
        ));
    }

    @Override
    public List<OperationHandler> registerOperations() {
        return List.of(
                createMergeAndWatermarkOperation(),
                createSplitOperation(),
                createExtractToStructuredTextOperation()
        );
    }

    @Override
    public void onDeactivate() {
    }

    private OperationHandler createMergeAndWatermarkOperation() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.pdf.merge",
                MODULE_ID,
                "Merge & Watermark PDF Documents",
                "Combine one or more PDF files in custom order with optional text watermark.",
                "cat.pdf",
                "subcat.pdf.organize",
                List.of("merge", "combine", "join", "watermark", "pdf"),
                InputMultiplicity.MULTI_FILE_AGGREGATE,
                true,
                true,
                false,
                List.of(new FormatSupportEntry("fmt.pdf", "fmt.pdf", SupportLevel.FULL, "")),
                List.of(
                        new StringPatternOption("watermarkText", "Optional Watermark Text",
                                "Watermark text stamped on merged pages", "", ".*", 128,
                                OptionVisibility.ESSENTIAL, Optional.empty()),
                        new BooleanOption("preserveBookmarks", "Preserve Outline Bookmarks",
                                "Keep source document outlines", true,
                                OptionVisibility.ADVANCED, Optional.empty())
                )
        );

        return new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return desc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                return validateNonEmptyPdfInputs(context.inputs());
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    List<byte[]> pdfDocs = new ArrayList<>();
                    int idx = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        context.progress().reportProgress(++idx, context.inputs().size(), input.logicalFileName());
                        try (InputStream in = input.openReadStream()) {
                            pdfDocs.add(in.readAllBytes());
                        }
                    }
                    context.progress().checkCancelledAndPausePoint();
                    String wm = context.options().getString("watermarkText", "");
                    byte[] mergedPdf = pdfEngine.mergePdfs(pdfDocs, wm);

                    try (StagedArtifact art = context.outputSink().createArtifact("merged-document.pdf", "fmt.pdf");
                         OutputStream out = art.openOutputStream()) {
                        out.write(mergedPdf);
                    }
                    Duration elapsed = Duration.ofNanos(System.nanoTime() - t0);
                    return new OperationResult.Success(
                            pdfDocs.size(), mergedPdf.length, elapsed,
                            Map.of("mergedPageCount", String.valueOf(pdfEngine.countPages(mergedPdf)))
                    );
                } catch (OperationCancelledException oce) {
                    throw oce;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_PDF_MERGE_FAILED", e.getMessage(),
                            "Verify all input files are valid PDF documents.", List.of()
                    );
                }
            }
        };
    }

    private OperationHandler createSplitOperation() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.pdf.split",
                MODULE_ID,
                "Split PDF into Individual Pages",
                "Split a multi-page PDF document into separate standalone PDF files.",
                "cat.pdf",
                "subcat.pdf.organize",
                List.of("split", "burst", "extract", "pages", "pdf"),
                InputMultiplicity.SINGLE_FILE,
                true,
                true,
                false,
                List.of(new FormatSupportEntry("fmt.pdf", "fmt.pdf", SupportLevel.FULL, "")),
                List.of()
        );

        return new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return desc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                return validateNonEmptyPdfInputs(context.inputs());
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    context.progress().checkCancelledAndPausePoint();
                    byte[] rawPdf;
                    try (InputStream in = context.inputs().get(0).openReadStream()) {
                        rawPdf = in.readAllBytes();
                    }
                    List<byte[]> pages = pdfEngine.splitPdfIntoSinglePages(rawPdf);
                    long totalBytes = 0;
                    for (int i = 0; i < pages.size(); i++) {
                        context.progress().checkCancelledAndPausePoint();
                        byte[] pageBytes = pages.get(i);
                        try (StagedArtifact art = context.outputSink().createArtifact("page-" + (i + 1) + ".pdf", "fmt.pdf");
                             OutputStream out = art.openOutputStream()) {
                            out.write(pageBytes);
                            totalBytes += pageBytes.length;
                        }
                    }
                    return new OperationResult.Success(
                            pages.size(), totalBytes, Duration.ofNanos(System.nanoTime() - t0),
                            Map.of("pagesExtracted", String.valueOf(pages.size()))
                    );
                } catch (OperationCancelledException oce) {
                    throw oce;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_PDF_SPLIT_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        };
    }

    private OperationHandler createExtractToStructuredTextOperation() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.pdf.to_markdown",
                MODULE_ID,
                "Convert PDF to AI-Ready Markdown / Text / HTML",
                "Deterministically extract PDF text streams into clean Markdown, TXT, or HTML.",
                "cat.pdf",
                "subcat.pdf.convert",
                List.of("pdf", "markdown", "text", "html", "extract", "ai-ready"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.pdf", "fmt.data.markdown", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.pdf", "fmt.data.txt", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.pdf", "fmt.data.html", SupportLevel.LIMITED,
                                "Extracts semantic text blocks; scanned image-only pages require the optional OCR module.")
                ),
                List.of(new EnumChoiceOption("outputFormat", "Output Format", "Choose structured text format", "MARKDOWN",
                        List.of(
                                new EnumChoiceOption.ChoiceItem("MARKDOWN", "Markdown (.md)", "AI-ready Markdown"),
                                new EnumChoiceOption.ChoiceItem("TXT", "Plain Text (.txt)", "UTF-8 text"),
                                new EnumChoiceOption.ChoiceItem("HTML", "Semantic HTML (.html)", "Clean HTML5")
                        ), OptionVisibility.ESSENTIAL, Optional.empty()))
        );

        return new OperationHandler() {
            @Override public OperationDescriptor descriptor() { return desc; }

            @Override
            public ValidationReport validate(ValidationContext context) {
                return validateNonEmptyPdfInputs(context.inputs());
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String fmt = context.options().getString("outputFormat", "MARKDOWN");
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        byte[] raw;
                        try (InputStream in = input.openReadStream()) {
                            raw = in.readAllBytes();
                        }
                        String extracted = pdfEngine.extractText(raw);
                        String outContent;
                        String ext;
                        String outFmtId;
                        if ("HTML".equalsIgnoreCase(fmt)) {
                            outContent = "<!DOCTYPE html><html><body><pre>" + extracted + "</pre></body></html>\n";
                            ext = ".html";
                            outFmtId = "fmt.data.html";
                        } else if ("TXT".equalsIgnoreCase(fmt)) {
                            outContent = extracted + "\n";
                            ext = ".txt";
                            outFmtId = "fmt.data.txt";
                        } else {
                            outContent = "# Extracted Document: " + input.logicalFileName() + "\n\n" + extracted + "\n";
                            ext = ".md";
                            outFmtId = "fmt.data.markdown";
                        }
                        byte[] outBytes = outContent.getBytes(StandardCharsets.UTF_8);
                        try (StagedArtifact art = context.outputSink().createArtifact("extracted-" + (++count) + ext, outFmtId);
                             OutputStream out = art.openOutputStream()) {
                            out.write(outBytes);
                            totalBytes += outBytes.length;
                        }
                    }
                    return new OperationResult.Success(
                            count, totalBytes, Duration.ofNanos(System.nanoTime() - t0), Map.of()
                    );
                } catch (OperationCancelledException oce) {
                    throw oce;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_PDF_TEXT_EXTRACT", e.getMessage(), "", List.of()
                    );
                }
            }
        };
    }

    private static ValidationReport validateNonEmptyPdfInputs(List<InputSource> inputs) {
        if (inputs == null || inputs.isEmpty()) {
            return ValidationReport.invalid(new ItemDiagnostic(
                    "inputs", ErrorCategory.INVALID_INPUT_FORMAT, "ERR_NO_INPUTS", "No PDF files selected.", ""
            ));
        }
        for (InputSource in : inputs) {
            if (in.sizeBytes() < 5) {
                return ValidationReport.invalid(new ItemDiagnostic(
                        in.logicalFileName(), ErrorCategory.CORRUPTED_STRUCTURE, "ERR_EMPTY_OR_TRUNCATED_PDF",
                        "Input PDF is empty or truncated (< 5 bytes).", "Select a valid PDF file."
                ));
            }
        }
        return ValidationReport.ok();
    }
}
