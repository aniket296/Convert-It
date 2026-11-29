package org.convertit.modules.master.dev.support;

import org.convertit.sdk.api.execution.ExecutionContext;
import org.convertit.sdk.api.execution.OperationCancelledException;
import org.convertit.sdk.api.execution.ValidationContext;
import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.io.StagedArtifact;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;
import org.convertit.sdk.api.security.SecurityGuardrailException;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Generic read-only inspection operation: runs a {@link ReportGenerator} over each input and stages a
 * Markdown report. Unparseable inputs yield item-level diagnostics ({@code PartialSuccess}/{@code Failure})
 * rather than crashes ({@code REQ-SAF-009}).
 */
public final class ReportOperationHandler implements OperationHandler {

    /** Produces a Markdown report for one input without ever executing it. */
    @FunctionalInterface
    public interface ReportGenerator {
        String generate(ExecutionContext context, InputSource input) throws Exception;
    }

    private final OperationDescriptor descriptor;
    private final String reportSuffix;
    private final ReportGenerator generator;

    public ReportOperationHandler(OperationDescriptor descriptor, String reportSuffix, ReportGenerator generator) {
        this.descriptor = Objects.requireNonNull(descriptor, "descriptor must not be null");
        this.reportSuffix = Objects.requireNonNull(reportSuffix, "reportSuffix must not be null");
        this.generator = Objects.requireNonNull(generator, "generator must not be null");
    }

    @Override
    public OperationDescriptor descriptor() {
        return descriptor;
    }

    @Override
    public ValidationReport validate(ValidationContext context) {
        if (context.inputs().isEmpty()) {
            return ValidationReport.invalid(new ItemDiagnostic(
                    "inputs", ErrorCategory.INVALID_INPUT_FORMAT, "ERR_NO_INPUTS", "No input files selected.", ""));
        }
        for (InputSource in : context.inputs()) {
            if (in.sizeBytes() == 0) {
                return ValidationReport.invalid(new ItemDiagnostic(
                        in.logicalFileName(), ErrorCategory.CORRUPTED_STRUCTURE, "ERR_EMPTY_INPUT",
                        "Input file is 0 bytes.", "Select a non-empty file."));
            }
        }
        return ValidationReport.ok();
    }

    @Override
    public OperationResult execute(ExecutionContext context) {
        long t0 = System.nanoTime();
        long totalBytes = 0;
        int ok = 0;
        List<ItemDiagnostic> diagnostics = new ArrayList<>();
        try {
            int idx = 0;
            for (InputSource input : context.inputs()) {
                context.progress().checkCancelledAndPausePoint();
                context.progress().reportProgress(idx++, context.inputs().size(), input.logicalFileName());
                String report;
                try {
                    report = generator.generate(context, input);
                } catch (OperationCancelledException | SecurityGuardrailException e) {
                    throw e;
                } catch (Exception e) {
                    diagnostics.add(new ItemDiagnostic(
                            input.logicalFileName(), ErrorCategory.INVALID_INPUT_FORMAT, "ERR_INSPECTION_FAILED",
                            String.valueOf(e.getMessage()), "Verify the file is a valid, uncorrupted instance of the expected format."));
                    continue;
                }
                byte[] bytes = report.getBytes(StandardCharsets.UTF_8);
                try (StagedArtifact art = context.outputSink().createArtifact(
                        input.logicalFileName() + reportSuffix, "fmt.data.markdown");
                     OutputStream out = art.openOutputStream()) {
                    out.write(bytes);
                }
                totalBytes += bytes.length;
                ok++;
            }
        } catch (OperationCancelledException | SecurityGuardrailException e) {
            throw e;
        } catch (Exception e) {
            return new OperationResult.Failure(
                    ErrorCategory.CORRUPTED_STRUCTURE, "ERR_INSPECTION_FAILED",
                    String.valueOf(e.getMessage()), "", List.of());
        }
        Duration elapsed = Duration.ofNanos(System.nanoTime() - t0);
        if (ok == 0) {
            ItemDiagnostic first = diagnostics.get(0);
            return new OperationResult.Failure(
                    first.category(), first.errorCode(), first.userMessage(), first.remediationHint(), diagnostics);
        }
        if (!diagnostics.isEmpty()) {
            return new OperationResult.PartialSuccess(
                    ok, diagnostics.size(), totalBytes, elapsed, diagnostics, Map.of("executedInspectedFiles", "false"));
        }
        return new OperationResult.Success(ok, totalBytes, elapsed, Map.of("executedInspectedFiles", "false"));
    }
}
