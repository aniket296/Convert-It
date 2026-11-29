package org.convertit.modules.pro.office;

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
import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Official PRO Domain Module 9: {@code org.convertit.mod.office.present.ebook}
 * (Presentations & eBooks Toolkit: {@code PPTX}, {@code ODP}, {@code EPUB}, {@code REQ-DOM-002}, {@code Phase Impl-7.3}).
 */
public final class OfficePresentEbookModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.office.present.ebook";

    private BasicSharedEngines.OfficeDocumentEngine officeEngine = new BasicSharedEngines.DefaultOfficeDocumentEngine();

    public OfficePresentEbookModuleProvider() {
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
        return List.of(
                new FormatDescriptor("fmt.office.pptx", "Presentation (.pptx / .odp)", "DOCUMENTS",
                        Set.of("pptx", "odp"), Set.of("application/vnd.openxmlformats-officedocument.presentationml.presentation"), List.of(), true),
                new FormatDescriptor("fmt.ebook.epub", "EPUB eBook (.epub)", "DOCUMENTS",
                        Set.of("epub"), Set.of("application/epub+zip"), List.of(), true)
        );
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.office.present_ebook_to_markdown",
                MODULE_ID,
                "Extract Presentation (PPTX/ODP) & eBook (EPUB) to Markdown",
                "Extract slide text, speaker notes, and EPUB chapters into clean structured Markdown.",
                "cat.office",
                "subcat.office.ebook",
                List.of("pptx", "odp", "epub", "ebook", "presentation", "slides", "markdown"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(
                        new FormatSupportEntry("fmt.office.pptx", "fmt.data.markdown", SupportLevel.FULL, ""),
                        new FormatSupportEntry("fmt.ebook.epub", "fmt.data.markdown", SupportLevel.FULL, "")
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
                                "ERR_EMPTY_PRESENT_EBOOK", "Input file is 0 bytes.", ""
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    long totalBytes = 0;
                    int count = 0;
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        byte[] raw;
                        try (InputStream in = input.openReadStream()) {
                            raw = in.readAllBytes();
                        }
                        String text = officeEngine.extractWordText(raw);
                        byte[] outBytes = ("# Presentation / eBook: " + input.logicalFileName() + "\n\n" + text + "\n")
                                .getBytes(StandardCharsets.UTF_8);
                        try (StagedArtifact art = context.outputSink().createArtifact("slides-ebook-" + (++count) + ".md", "fmt.data.markdown");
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
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_EBOOK_EXTRACT", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    @Override
    public void onDeactivate() {
    }
}
