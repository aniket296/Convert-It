package org.convertit.modules.pro.pdf;

import org.convertit.modules.pro.engines.ProSharedEngines;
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

/**
 * Official PRO Domain Module 8: {@code org.convertit.mod.ocr.tesseract}
 * (Offline Classical OCR Toolkit, {@code REQ-DOM-005}, {@code REQ-PRV-005}, {@code Phase Impl-7.2}).
 *
 * <p>Executes 100% offline classical Tesseract OCR recognition (zero generative AI/LLM models)
 * to convert scanned documents/images into clean Markdown or plain text.
 */
public final class OcrTesseractModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.ocr.tesseract";

    private ProSharedEngines.ClassicalOcrEngine ocrEngine = new ProSharedEngines.DefaultClassicalOcrEngine();

    public OcrTesseractModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
        context.findOptionalEngine(ProSharedEngines.ClassicalOcrEngine.class).ifPresent(e -> this.ocrEngine = e);
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of();
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.ocr.recognize_text",
                MODULE_ID,
                "Offline Classical OCR (Scanned Image/PDF to Markdown / Text)",
                "Recognize text from scanned pages using the offline classical Tesseract OCR engine.",
                "cat.pdf",
                "subcat.pdf.ocr",
                List.of("ocr", "tesseract", "scan", "recognize", "text", "markdown"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.image.png", "fmt.data.markdown", SupportLevel.LIMITED,
                                "Recognition accuracy depends on scan DPI (>= 300 DPI recommended) and installed traineddata language pack."),
                        new FormatSupportEntry("fmt.pdf", "fmt.data.markdown", SupportLevel.LIMITED,
                                "Classical offline Tesseract OCR; handwriting recognition is unsupported.")
                ),
                List.of(new EnumChoiceOption("languagePack", "OCR Language Pack",
                        "Installed local Tesseract traineddata language", "eng",
                        List.of(new EnumChoiceOption.ChoiceItem("eng", "English (eng.traineddata)", "Bundled offline pack")),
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
                                "ERR_EMPTY_OCR_FILE", "Input file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String lang = context.options().getString("languagePack", "eng");
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        byte[] raw;
                        try (InputStream in = input.openReadStream()) {
                            raw = in.readAllBytes();
                        }
                        String text = ocrEngine.performDeterministicOcr(raw, lang);
                        byte[] outBytes = ("# OCR Output (" + input.logicalFileName() + ")\n\n" + text).getBytes(StandardCharsets.UTF_8);
                        try (StagedArtifact art = context.outputSink().createArtifact("ocr-" + (++count) + ".md", "fmt.data.markdown");
                             OutputStream out = art.openOutputStream()) {
                            out.write(outBytes);
                            totalBytes += outBytes.length;
                        }
                    }
                    return new OperationResult.Success(
                            count, totalBytes, Duration.ofNanos(System.nanoTime() - t0), Map.of("ocrLanguage", lang)
                    );
                } catch (OperationCancelledException oce) {
                    throw oce;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_OCR_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    @Override
    public void onDeactivate() {
    }
}
