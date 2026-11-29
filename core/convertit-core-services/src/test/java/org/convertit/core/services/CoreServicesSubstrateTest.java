package org.convertit.core.services;

import org.convertit.core.services.detection.FormatDetectionService;
import org.convertit.core.services.orchestrator.AdaptiveResourceGovernor;
import org.convertit.core.services.orchestrator.JobOrchestratorService;
import org.convertit.core.services.security.TransientCredentialService;
import org.convertit.core.services.storage.StorageLocationsConfig;
import org.convertit.core.services.storage.ZeroHistoryConfigurationService;
import org.convertit.core.services.vfs.DecompressionBombPolicy;
import org.convertit.core.services.vfs.GuardedStagingOutputSink;
import org.convertit.core.services.vfs.ReadOnlyFileInputSource;
import org.convertit.core.services.vfs.StagingAndScratchService;
import org.convertit.sdk.api.execution.ExecutionContext;
import org.convertit.sdk.api.execution.ValidationContext;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.io.StagedArtifact;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;
import org.convertit.sdk.api.security.SecurityGuardrailException;
import org.convertit.sdk.api.security.TransientSecret;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit and integration test suite for {@code convertit-core-services} ({@code Phase Impl-3}).
 */
class CoreServicesSubstrateTest {

    @Test
    void zeroHistoryConfigServiceBlocksPathsMruAndPasswordsAndRelocatesDataRootAtomically(@TempDir Path tempDir) throws Exception {
        StorageLocationsConfig initial = StorageLocationsConfig.defaultForBaseDir(
                tempDir.resolve("Roaming"), tempDir.resolve("Local")
        );
        ZeroHistoryConfigurationService cfgService = new ZeroHistoryConfigurationService(initial);

        // Valid zero-history settings JSON succeeds
        String validSettings = "{\"schemaVersion\": 1, \"ui\": {\"theme\": \"DARK_PRIMER\"}}";
        Path savedSettings = cfgService.saveGlobalSettingsJson(validSettings);
        assertThat(Files.exists(savedSettings)).isTrue();

        // Attempting to persist recentFiles, file paths, or password keys must fail (REQ-PRV-008, REQ-SAF-010)
        assertThatThrownBy(() -> cfgService.saveGlobalSettingsJson(
                "{\"recentFiles\": [\"C:\\\\Users\\\\Aniket\\\\secret.pdf\"]}"
        )).isInstanceOf(SecurityGuardrailException.class)
                .hasMessageContaining("ERR_ZERO_HISTORY_VIOLATION");

        assertThatThrownBy(() -> cfgService.saveWorkflowTemplate(
                "bad-wf", "{\"lastInputPath\": \"D:\\\\docs\\\\tax.docx\"}"
        )).isInstanceOf(SecurityGuardrailException.class);

        // Atomic Data Root Relocation (REQ-OPS-002)
        Path samplePackage = initial.dataRootPath().resolve("cache").resolve("packages").resolve("mod-pdf-core-1.0.0.citmod");
        Files.writeString(samplePackage, "DUMMY_SIGNED_PACKAGE_PAYLOAD", StandardCharsets.UTF_8);

        Path relocatedDataRoot = tempDir.resolve("DriveD_Store");
        StorageLocationsConfig updated = cfgService.relocateDataRootAtomically(relocatedDataRoot);
        assertThat(updated.dataRootPath()).isEqualTo(relocatedDataRoot.toAbsolutePath().normalize());
        assertThat(Files.exists(relocatedDataRoot.resolve("cache").resolve("packages").resolve("mod-pdf-core-1.0.0.citmod"))).isTrue();
    }

    @Test
    void guardedStagingOutputSinkBlocksZipSlipReservedNamesAndDecompressionBombs(@TempDir Path tempDir) throws Exception {
        DecompressionBombPolicy strictPolicy = new DecompressionBombPolicy(
                5,          // Max 5:1 expansion ratio
                2048L,      // Max 2 KB per single artifact
                4096L,      // Max 4 KB per job
                3,          // Max 3 entries
                1024L       // 1 KB in-memory scratch cutoff
        );
        GuardedStagingOutputSink sink = new GuardedStagingOutputSink(
                tempDir.resolve("staged"), tempDir.resolve("tmp"), 512L, strictPolicy
        );

        // 1. Zip-Slip relative traversal blocked (REQ-SAF-006)
        assertThatThrownBy(() -> sink.createArtifact("../../evil.bat", "fmt.data.txt"))
                .isInstanceOf(SecurityGuardrailException.class)
                .hasMessageContaining("ERR_ZIP_SLIP_TRAVERSAL");

        // 2. Drive letter / NTFS Alternate Data Stream blocked
        assertThatThrownBy(() -> sink.createArtifact("C:\\Windows\\evil.dll", "fmt.binary.pe"))
                .isInstanceOf(SecurityGuardrailException.class);
        assertThatThrownBy(() -> sink.createArtifact("normal.txt:hidden.exe", "fmt.binary.pe"))
                .isInstanceOf(SecurityGuardrailException.class);

        // 3. Windows reserved device names blocked (CON, NUL, AUX, COM1, LPT1)
        assertThatThrownBy(() -> sink.createArtifact("sub/CON.txt", "fmt.data.txt"))
                .isInstanceOf(SecurityGuardrailException.class)
                .hasMessageContaining("ERR_WINDOWS_RESERVED_DEVICE_NAME");

        // 4. Single-entry size bomb blocked
        try (StagedArtifact art = sink.createArtifact("folder/output.txt", "fmt.data.txt");
             OutputStream out = art.openOutputStream()) {
            assertThatThrownBy(() -> out.write(new byte[3000]))
                    .isInstanceOf(SecurityGuardrailException.class)
                    .hasMessageContaining("ERR_BOMB_SINGLE_ENTRY_SIZE_EXCEEDED");
        }
    }

    @Test
    void formatDetectionAndJobOrchestratorPreserveInputsZeroizeSecretsAndCleanScratch(@TempDir Path tempDir) throws Exception {
        FormatDetectionService detector = new FormatDetectionService();
        Path fakeExtensionPdf = tempDir.resolve("disguised.txt");
        Files.writeString(fakeExtensionPdf, "%PDF-1.7\nHello PDF", StandardCharsets.US_ASCII);
        String originalSha = ZeroHistoryConfigurationService.sha256Hex(fakeExtensionPdf);

        // Must detect fmt.pdf by magic bytes even though extension is .txt (FR-COR-05)
        assertThat(detector.detectFormatId(fakeExtensionPdf)).isEqualTo("fmt.pdf");

        // Create a simulated stale orphan session directory to verify startup sweep (REQ-SAF-005)
        Path scratchRoot = tempDir.resolve("Scratch");
        Path orphanSession = scratchRoot.resolve("session-orphaned-crash-999");
        Files.createDirectories(orphanSession);
        Files.writeString(orphanSession.resolve("leaked.tmp"), "LEAK", StandardCharsets.UTF_8);

        try (StagingAndScratchService scratchService = new StagingAndScratchService(scratchRoot, DecompressionBombPolicy.defaults());
             TransientCredentialService credService = new TransientCredentialService();
             JobOrchestratorService orchestrator = new JobOrchestratorService(
                     scratchService, credService, AdaptiveResourceGovernor.withDefaults())) {

            // Orphaned session from simulated prior crash must be wiped immediately on startup
            assertThat(Files.exists(orphanSession)).isFalse();

            ReadOnlyFileInputSource input = new ReadOnlyFileInputSource("item-1", fakeExtensionPdf, "fmt.pdf");

            OperationHandler testHandler = new OperationHandler() {
                @Override
                public OperationDescriptor descriptor() {
                    return new OperationDescriptor(
                            "op.pdf.test_extract", "org.convertit.mod.pdf.core",
                            "Test Extract", "Extracts text", "cat.pdf", "subcat.pdf",
                            List.of("test"), InputMultiplicity.SINGLE_FILE, true, true, false,
                            List.of(new FormatSupportEntry("fmt.pdf", "fmt.data.markdown", SupportLevel.FULL, "")),
                            List.of()
                    );
                }

                @Override
                public ValidationReport validate(ValidationContext context) {
                    return ValidationReport.ok();
                }

                @Override
                public OperationResult execute(ExecutionContext context) {
                    try {
                        TransientSecret secret = context.consumeSecret("pdfPwd").orElseThrow();
                        assertThat(new String(secret.borrowChars())).isEqualTo("JobSecret#2026");

                        context.progress().reportProgress(1, 1, "Extracting page 1");
                        context.progress().checkCancelledAndPausePoint();

                        try (StagedArtifact art = context.outputSink().createArtifact("extracted.md", "fmt.data.markdown");
                             OutputStream out = art.openOutputStream()) {
                            out.write("# Extracted Markdown\n".getBytes(StandardCharsets.UTF_8));
                        }
                        return new OperationResult.Success(1, 21L, Duration.ofMillis(15), Map.of());
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                }
            };

            char[] pwdBuffer = "JobSecret#2026".toCharArray();
            JobOrchestratorService.JobHandle handle = orchestrator.submitJob(
                    testHandler, List.of(input), OptionValues.empty(), Map.of("pdfPwd", pwdBuffer)
            );

            try (JobOrchestratorService.CompletedJobSession completed = handle.future().get(5, TimeUnit.SECONDS)) {
                assertThat(completed.finalState()).isEqualTo(JobOrchestratorService.JobState.STAGED_READY);
                assertThat(completed.stagedArtifactPaths()).hasSize(1);

                // Secret must already be zeroized & purged from TransientCredentialService (REQ-SAF-010)
                assertThat(credService.activeJobSecretCount()).isZero();

                // Commit staged artifact with collision protection (REQ-SAF-003)
                Path targetOut = tempDir.resolve("Output").resolve("extracted.md");
                Files.createDirectories(targetOut.getParent());
                Files.writeString(targetOut, "PRE_EXISTING", StandardCharsets.UTF_8);

                Path finalSaved = scratchService.commitStagedArtifact(
                        completed.stagedArtifactPaths().get(0), targetOut, true, false
                );
                assertThat(finalSaved.getFileName().toString()).isEqualTo("extracted (1).md");
                assertThat(Files.readString(finalSaved, StandardCharsets.UTF_8)).contains("Extracted Markdown");
            }

            // Original input file SHA-256 must be 100% untouched (REQ-SAF-001)
            assertThat(ZeroHistoryConfigurationService.sha256Hex(fakeExtensionPdf)).isEqualTo(originalSha);
        }

        // After StagingAndScratchService.close(), zero session-* folders may remain in Scratch (REQ-PRV-008)
        try (var remaining = Files.list(scratchRoot)) {
            assertThat(remaining.toList()).isEmpty();
        }
    }
}
