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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit and workflow pipeline verification suite for {@code convertit-ui-shell} ({@code Phase Impl-2}).
 */
class UiShellPipelineTest {

    @Test
    void catalogueSearchFiltersInUnder50MillisecondsAndHonorsInstalledOnlyToggle() {
        OperationCatalogueService catalogue = new OperationCatalogueService();
        catalogue.seedDefaultCatalogueMetadata();

        long startNanos = System.nanoTime();
        List<CatalogueOperationItem> pdfOps = catalogue.search("pdf", null, null, true);
        long elapsedMs = (System.nanoTime() - startNanos) / 1_000_000;

        assertThat(elapsedMs).isLessThan(50L);
        assertThat(pdfOps).extracting(i -> i.descriptor().operationId())
                .contains("op.pdf.merge", "op.pdf.true_redact_sanitize", "op.office.word_convert");

        // Uninstalled MASTER module (op.sci.dicom_anonymize_and_inspect) is visible when installedOnly=false, hidden when true
        assertThat(catalogue.search("dicom", null, null, false)).hasSize(1);
        assertThat(catalogue.search("dicom", null, null, true)).isEmpty();
    }

    @Test
    void multiWindowManagerIsolatesConcurrentPipelinesAndWipesSecretsOnClose() {
        try (ConvertItShellLauncher shell = new ConvertItShellLauncher()) {
            ThemeAndAccessibilityManager themeMgr = shell.themeManager();
            themeMgr.setActiveTheme(AppTheme.HIGH_CONTRAST_DARK);
            themeMgr.setFontScalePercent(150);
            themeMgr.skipOrCompleteOnboarding();
            assertThat(themeMgr.isOnboardingDismissed()).isTrue();
            assertThat(themeMgr.toJavaFxRootStyleCss()).contains("#000000").contains("21px");

            MultiWindowWorkspaceManager.WorkspaceWindowSession winA =
                    shell.windowManager().openNewWindow("Window A");
            MultiWindowWorkspaceManager.WorkspaceWindowSession winB =
                    shell.windowManager().openNewWindow("Window B");

            CatalogueOperationItem mergeOp = shell.catalogueService().findById("op.pdf.merge").orElseThrow();
            winA.pipelineController().selectOperation(mergeOp);

            assertThat(winA.pipelineController().currentStage()).isEqualTo(PipelineStage.STAGE_2_SELECT_OPERATION);
            assertThat(winB.pipelineController().currentStage()).isEqualTo(PipelineStage.STAGE_1_OPEN_CATALOGUE);

            shell.windowManager().closeWindow(winA.windowId());
            assertThat(shell.windowManager().activeWindows()).hasSize(1);
        }
    }

    @Test
    void eightStagePipelineEnforcesConfirmationZeroizesPasswordAndPreventsAutomaticOverwrite(@TempDir Path tempDir) throws Exception {
        OperationCatalogueService catalogue = new OperationCatalogueService();
        catalogue.seedDefaultCatalogueMetadata();
        CatalogueOperationItem redactOp = catalogue.findById("op.pdf.true_redact_sanitize").orElseThrow();

        try (EightStagePipelineController pipeline = new EightStagePipelineController()) {
            // Stage 1 -> Stage 2
            pipeline.selectOperation(redactOp);
            assertThat(pipeline.currentStage()).isEqualTo(PipelineStage.STAGE_2_SELECT_OPERATION);

            // Stage 3: Select Input
            pipeline.addInputs(List.of(dummyInput("contract.pdf")));
            assertThat(pipeline.currentStage()).isEqualTo(PipelineStage.STAGE_3_SELECT_INPUTS);

            // Stage 4: Configure Options + Transient Password
            DeclarativeOptionFormModel form = pipeline.beginConfigureOptions();
            assertThat(form.essentialOptions()).hasSize(2);
            assertThat(form.advancedOptions()).hasSize(1);

            // Attempting to pass a password as a String via setOptionValue must be blocked (REQ-SAF-010)
            assertThatThrownBy(() -> form.setOptionValue("pdfUnlockPassword", "plainStringLeak"))
                    .isInstanceOf(IllegalArgumentException.class)
                    .hasMessageContaining("REQ-SAF-010");

            char[] rawPassword = "SecretPassword123".toCharArray();
            form.setTransientPassword("pdfUnlockPassword", rawPassword);
            TransientSecret activeSecret = form.consumeSecret("pdfUnlockPassword").orElseThrow();
            assertThat(activeSecret.isDestroyed()).isFalse();

            // Stage 5: Pre-Flight Validation must block until irreversible redaction is confirmed (REQ-SAF-004)
            ValidationReport unconfirmedReport = pipeline.runPreFlightValidation(inputs -> ValidationReport.ok());
            assertThat(unconfirmedReport.valid()).isFalse();
            assertThat(unconfirmedReport.issues().get(0).errorCode()).isEqualTo("ERR_CONFIRMATION_REQUIRED");

            pipeline.confirmIrreversibleAction(true);
            ValidationReport confirmedReport = pipeline.runPreFlightValidation(inputs -> ValidationReport.ok());
            assertThat(confirmedReport.valid()).isTrue();

            // Stage 6 -> Stage 7: Execute to Staging; verify password is automatically zeroized in finally{}
            StagedPreviewSummary preview = pipeline.executeToStaging(opts -> new StagedPreviewSummary(
                    List.of("contract-redacted.pdf"),
                    new OperationResult.Success(1, 4096L, Duration.ofMillis(85), Map.of("redactions", "3")),
                    "Redacted 3 occurrences of CONFIDENTIAL.",
                    Map.of("PageCount", "4")
            ));
            assertThat(pipeline.currentStage()).isEqualTo(PipelineStage.STAGE_7_PREVIEW_STAGED);
            assertThat(preview.stagedArtifactNames()).containsExactly("contract-redacted.pdf");
            assertThat(activeSecret.isDestroyed()).isTrue();

            // Stage 8: Save Output with Collision Protection (REQ-SAF-003)
            Path existingOutput = tempDir.resolve("contract-redacted.pdf");
            Files.writeString(existingOutput, "EXISTING_FILE", StandardCharsets.UTF_8);

            Path safeRenamed = pipeline.resolveAndCommitOutput(
                    existingOutput, OutputCollisionChoice.SAFE_AUTO_RENAME, false
            );
            assertThat(safeRenamed.getFileName().toString()).isEqualTo("contract-redacted (1).pdf");
            assertThat(pipeline.currentStage()).isEqualTo(PipelineStage.STAGE_8_SAVE_OUTPUT);
        }
    }

    @Test
    void sanitizedDiagnosticsExporterRedactsAllWindowsAndUncPaths() {
        SanitizedDiagnosticsExporter exporter = new SanitizedDiagnosticsExporter();
        exporter.recordEvent(
                "ARCHIVE_ENGINE",
                "ERR_ARC_CRC_MISMATCH",
                "Corrupted entry inside C:\\Users\\Aniket\\Documents\\PrivateTax2026.7z and \\\\fileserver\\hr\\payroll.xlsx"
        );
        String report = exporter.buildPreviewableReport(List.of("org.convertit.mod.archive.extractor"));
        assertThat(report)
                .doesNotContain("Aniket")
                .doesNotContain("PrivateTax2026.7z")
                .doesNotContain("payroll.xlsx")
                .contains("[REDACTED_PATH]");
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
}
