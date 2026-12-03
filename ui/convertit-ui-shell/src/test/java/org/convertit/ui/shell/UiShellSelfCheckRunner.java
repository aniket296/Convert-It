package org.convertit.ui.shell;

import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;
import org.convertit.sdk.api.security.TransientSecret;
import org.convertit.ui.shell.catalogue.CatalogueOperationItem;
import org.convertit.ui.shell.catalogue.OperationCatalogueService;
import org.convertit.ui.shell.diagnostics.SanitizedDiagnosticsExporter;
import org.convertit.ui.shell.options.DeclarativeOptionFormModel;
import org.convertit.ui.shell.pipeline.EightStagePipelineController;
import org.convertit.ui.shell.pipeline.OutputCollisionChoice;
import org.convertit.ui.shell.pipeline.PipelineStage;
import org.convertit.ui.shell.pipeline.StagedPreviewSummary;
import org.convertit.ui.shell.theme.AppTheme;
import org.convertit.ui.shell.theme.ThemeAndAccessibilityManager;
import org.convertit.ui.shell.window.MultiWindowWorkspaceManager;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

/**
 * Self-contained offline verification runner for {@code convertit-ui-shell} ({@code Phase Impl-2}).
 */
public final class UiShellSelfCheckRunner {

    public static void main(String[] args) throws Exception {
        verifyCatalogueSearchAndInstalledFiltering();
        verifyMultiWindowThemeAndOnboarding();
        verifyEightStagePipelineAndCollisionSafety();
        verifyContextualHelpAndSanitizedDiagnostics();
        System.out.println("PHASE_IMPL_2_VERIFICATION_PASSED: All 4 UI Shell & 8-Stage Pipeline suites succeeded.");
    }

    private static void verifyCatalogueSearchAndInstalledFiltering() {
        OperationCatalogueService catalogue = new OperationCatalogueService();
        catalogue.seedDefaultCatalogueMetadata();

        long startNanos = System.nanoTime();
        List<CatalogueOperationItem> pdfOps = catalogue.search("pdf", null, null, true);
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;

        check(elapsedMs < 50L, "Catalogue search took >= 50ms: " + elapsedMs);
        check(pdfOps.size() == 3, "Expected 3 installed PDF-related operations, found: " + pdfOps.size());
        check(catalogue.search("dicom", null, null, false).size() == 1, "Expected 1 uninstalled DICOM op");
        check(catalogue.search("dicom", null, null, true).isEmpty(), "Uninstalled op should hide when installedOnly=true");
    }

    private static void verifyMultiWindowThemeAndOnboarding() {
        try (ConvertItShellLauncher shell = new ConvertItShellLauncher()) {
            ThemeAndAccessibilityManager themeMgr = shell.themeManager();
            themeMgr.setActiveTheme(AppTheme.HIGH_CONTRAST_DARK);
            themeMgr.setFontScalePercent(150);
            themeMgr.skipOrCompleteOnboarding();
            check(themeMgr.isOnboardingDismissed(), "Onboarding should be dismissed");
            check(themeMgr.toJavaFxRootStyleCss().contains("#000000"), "High contrast background missing");
            check(themeMgr.toJavaFxRootStyleCss().contains("21px"), "150% font scale missing");

            var winA = shell.windowManager().openNewWindow("Window A");
            var winB = shell.windowManager().openNewWindow("Window B");
            CatalogueOperationItem mergeOp = shell.catalogueService().findById("op.pdf.merge").orElseThrow();
            winA.pipelineController().selectOperation(mergeOp);

            check(winA.pipelineController().currentStage() == PipelineStage.STAGE_2_SELECT_OPERATION, "WinA stage mismatch");
            check(winB.pipelineController().currentStage() == PipelineStage.STAGE_1_OPEN_CATALOGUE, "WinB stage polluted");

            shell.windowManager().closeWindow(winA.windowId());
            check(shell.windowManager().activeWindows().size() == 1, "Expected 1 active window after close");
        }
    }

    private static void verifyEightStagePipelineAndCollisionSafety() throws Exception {
        OperationCatalogueService catalogue = new OperationCatalogueService();
        catalogue.seedDefaultCatalogueMetadata();
        CatalogueOperationItem redactOp = catalogue.findById("op.pdf.true_redact_sanitize").orElseThrow();
        CatalogueOperationItem uninstalledOp = catalogue.findById("op.sci.dicom_anonymize_and_inspect").orElseThrow();

        try (EightStagePipelineController pipeline = new EightStagePipelineController()) {
            expectThrows(IllegalStateException.class, () -> pipeline.selectOperation(uninstalledOp));

            pipeline.selectOperation(redactOp);
            check(pipeline.currentStage() == PipelineStage.STAGE_2_SELECT_OPERATION, "Expected Stage 2");

            pipeline.addInputs(List.of(dummyInput("contract.pdf")));
            check(pipeline.currentStage() == PipelineStage.STAGE_3_SELECT_INPUTS, "Expected Stage 3");

            DeclarativeOptionFormModel form = pipeline.beginConfigureOptions();
            check(pipeline.currentStage() == PipelineStage.STAGE_4_CONFIGURE_OPTIONS, "Expected Stage 4");
            check(form.essentialOptions().size() == 2, "Expected 2 essential options");
            check(form.advancedOptions().size() == 1, "Expected 1 advanced option");

            expectThrows(IllegalArgumentException.class,
                    () -> form.setOptionValue("pdfUnlockPassword", "plainStringLeak"));

            char[] rawPwd = "SecretPassword123".toCharArray();
            form.setTransientPassword("pdfUnlockPassword", rawPwd);
            TransientSecret activeSecret = form.consumeSecret("pdfUnlockPassword").orElseThrow();
            check(!activeSecret.isDestroyed(), "Secret should be active before execution");

            // Stage 5: Irreversible redaction must fail validation until explicitly confirmed (REQ-SAF-004)
            ValidationReport unconfirmed = pipeline.runPreFlightValidation(inputs -> ValidationReport.ok());
            check(!unconfirmed.valid(), "Unconfirmed destructive op should fail pre-flight");

            pipeline.confirmIrreversibleAction(true);
            ValidationReport confirmed = pipeline.runPreFlightValidation(inputs -> ValidationReport.ok());
            check(confirmed.valid(), "Confirmed destructive op should pass pre-flight");

            // Stage 6 -> Stage 7
            StagedPreviewSummary preview = pipeline.executeToStaging(opts -> new StagedPreviewSummary(
                    List.of("contract-redacted.pdf"),
                    new OperationResult.Success(1, 4096L, Duration.ofMillis(85), Map.of("redactions", "3")),
                    "Redacted 3 occurrences.",
                    Map.of("PageCount", "4")
            ));
            check(pipeline.currentStage() == PipelineStage.STAGE_7_PREVIEW_STAGED, "Expected Stage 7");
            check(activeSecret.isDestroyed(), "Secret MUST be zeroized immediately after Stage 6 (REQ-SAF-010)");
            check(preview.stagedArtifactNames().size() == 1, "Expected 1 staged artifact");

            // Stage 8: Collision check
            Path tempDir = Files.createTempDirectory("convertit-ui-test-");
            try {
                Path existingFile = tempDir.resolve("contract-redacted.pdf");
                Files.writeString(existingFile, "ORIGINAL", StandardCharsets.UTF_8);

                Path safePath = pipeline.resolveAndCommitOutput(
                        existingFile, OutputCollisionChoice.SAFE_AUTO_RENAME, false
                );
                check(safePath.getFileName().toString().equals("contract-redacted (1).pdf"),
                        "Collision auto-rename failed: " + safePath);
                check(pipeline.currentStage() == PipelineStage.STAGE_8_SAVE_OUTPUT, "Expected Stage 8");
            } finally {
                Files.walk(tempDir)
                        .sorted((a, b) -> b.compareTo(a))
                        .forEach(p -> { try { Files.deleteIfExists(p); } catch (Exception ignored) {} });
            }
        }
    }

    private static void verifyContextualHelpAndSanitizedDiagnostics() {
        try (ConvertItShellLauncher shell = new ConvertItShellLauncher()) {
            CatalogueOperationItem docxOp = shell.catalogueService().findById("op.office.word_convert").orElseThrow();
            String helpMd = shell.helpService().renderOperationHelpMarkdown(docxOp);
            check(helpMd.contains("Supported with Limitations"), "Help missing support level badge");
            check(helpMd.contains("REQ-SAF-008"), "Help missing non-antivirus disclosure");

            SanitizedDiagnosticsExporter diag = shell.diagnosticsExporter();
            diag.recordEvent("PDF_ENGINE", "ERR_PDF_XREF",
                    "Failed reading C:\\Users\\Aniket\\Secret\\TaxReturn2026.pdf and \\\\nas\\private\\keys.txt");
            String report = diag.buildPreviewableReport(List.of("org.convertit.mod.pdf.core"));
            check(!report.contains("TaxReturn2026.pdf"), "Diagnostic report leaked Windows filename!");
            check(!report.contains("keys.txt"), "Diagnostic report leaked UNC filename!");
            check(report.contains("[REDACTED_PATH]"), "Diagnostic report missing redaction marker");
        }
    }

    private static InputSource dummyInput(String name) {
        return new InputSource() {
            @Override public String itemId() { return "item-1"; }
            @Override public String logicalFileName() { return name; }
            @Override public long sizeBytes() { return 1024L; }
            @Override public String detectedFormatId() { return "fmt.pdf"; }
            @Override public InputStream openReadStream() { return new ByteArrayInputStream(new byte[0]); }
            @Override public SeekableByteChannel openSeekableChannel() { throw new UnsupportedOperationException(); }
        };
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Verification failed: " + message);
        }
    }

    private static void expectThrows(Class<? extends Throwable> expected, Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            if (expected.isInstance(t)) {
                return;
            }
            throw new AssertionError("Expected " + expected.getName() + " but caught " + t, t);
        }
        throw new AssertionError("Expected " + expected.getName() + " to be thrown, but nothing was thrown.");
    }
}
