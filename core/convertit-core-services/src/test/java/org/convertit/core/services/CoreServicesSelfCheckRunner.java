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
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;
import org.convertit.sdk.api.security.SecurityGuardrailException;
import org.convertit.sdk.api.security.TransientSecret;

import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Self-contained offline verification runner for {@code convertit-core-services} ({@code Phase Impl-3}).
 */
public final class CoreServicesSelfCheckRunner {

    public static void main(String[] args) throws Exception {
        Path tempRoot = Files.createTempDirectory("convertit-impl3-verify-");
        try {
            verifyZeroHistoryStorageAndAtomicRelocation(tempRoot.resolve("t1"));
            verifyZipSlipReservedNamesAndBombGuardrails(tempRoot.resolve("t2"));
            verifyMagicByteDetectionOrchestratorAndCanaryZeroHistory(tempRoot.resolve("t3"));
            verifyCooperativeCancellationAndPauseResumeLatency(tempRoot.resolve("t4"));
            System.out.println("PHASE_IMPL_3_VERIFICATION_PASSED: All 4 Core Services & Safety/Privacy suites succeeded.");
        } finally {
            ZeroHistoryConfigurationService.deleteRecursively(tempRoot);
        }
    }

    private static void verifyZeroHistoryStorageAndAtomicRelocation(Path dir) throws Exception {
        StorageLocationsConfig initial = StorageLocationsConfig.defaultForBaseDir(
                dir.resolve("Roaming"), dir.resolve("Local")
        );
        ZeroHistoryConfigurationService cfgService = new ZeroHistoryConfigurationService(initial);

        Path savedSettings = cfgService.saveGlobalSettingsJson("{\"schemaVersion\": 1, \"ui\": {\"theme\": \"DARK_PRIMER\"}}");
        check(Files.exists(savedSettings), "Settings file not created");

        expectThrows(SecurityGuardrailException.class, () ->
                cfgService.saveGlobalSettingsJson("{\"recentFiles\": [\"C:\\\\Users\\\\Aniket\\\\secret.pdf\"]}"));

        expectThrows(SecurityGuardrailException.class, () ->
                cfgService.saveWorkflowTemplate("wf1", "{\"lastInputPath\": \"D:\\\\secret\\\\doc.pdf\"}"));

        expectThrows(SecurityGuardrailException.class, () ->
                cfgService.saveModuleDefaultSettings("org.convertit.mod.pdf.core", Map.of("pdfPassword", "12345")));

        Path validWf = cfgService.saveWorkflowTemplate("clean-wf",
                "{\"schemaVersion\": 1, \"workflowId\": \"clean-wf\", \"nodes\": [], \"edges\": []}");
        check(Files.exists(validWf), "Valid workflow template should be saved");

        // Atomic Relocation (REQ-OPS-002)
        Path pkgFile = initial.dataRootPath().resolve("cache").resolve("packages").resolve("mod-pdf-core-1.0.0.citmod");
        Files.writeString(pkgFile, "SIGNED_CITMOD_BINARY_CONTENT", StandardCharsets.UTF_8);

        Path newStore = dir.resolve("RelocatedDriveD");
        StorageLocationsConfig updated = cfgService.relocateDataRootAtomically(newStore);
        check(updated.dataRootPath().equals(newStore.toAbsolutePath().normalize()), "Data root pointer not updated");
        check(Files.exists(newStore.resolve("cache").resolve("packages").resolve("mod-pdf-core-1.0.0.citmod")),
                "Package not copied during atomic relocation");
    }

    private static void verifyZipSlipReservedNamesAndBombGuardrails(Path dir) throws Exception {
        DecompressionBombPolicy policy = new DecompressionBombPolicy(5, 2048L, 4096L, 3, 1024L);
        GuardedStagingOutputSink sink = new GuardedStagingOutputSink(
                dir.resolve("staged"), dir.resolve("tmp"), 512L, policy
        );

        expectThrows(SecurityGuardrailException.class, () -> sink.createArtifact("../../evil.bat", "fmt.data.txt"));
        expectThrows(SecurityGuardrailException.class, () -> sink.createArtifact("..\\..\\startup\\evil.exe", "fmt.binary.pe"));
        expectThrows(SecurityGuardrailException.class, () -> sink.createArtifact("C:\\Windows\\evil.dll", "fmt.binary.pe"));
        expectThrows(SecurityGuardrailException.class, () -> sink.createArtifact("doc.txt:hidden_ads", "fmt.data.txt"));
        expectThrows(SecurityGuardrailException.class, () -> sink.createArtifact("folder/CON.txt", "fmt.data.txt"));
        expectThrows(SecurityGuardrailException.class, () -> sink.createArtifact("NUL", "fmt.data.txt"));

        // Hybrid Scratch Buffer: <= 1024B in memory, > 1024B on disk
        try (SeekableByteChannel memScratch = sink.allocateScratchBuffer(256L)) {
            memScratch.write(ByteBuffer.wrap("IN_RAM".getBytes(StandardCharsets.UTF_8)));
            check(memScratch.size() == 6L, "In-memory scratch size mismatch");
        }
        try (SeekableByteChannel diskScratch = sink.allocateScratchBuffer(4096L)) {
            diskScratch.write(ByteBuffer.wrap("ON_DISK".getBytes(StandardCharsets.UTF_8)));
            check(diskScratch.size() == 7L, "Disk scratch size mismatch");
        }

        // Single-entry decompression bomb cap
        try (StagedArtifact art = sink.createArtifact("sub/out.txt", "fmt.data.txt");
             OutputStream out = art.openOutputStream()) {
            expectThrows(SecurityGuardrailException.class, () -> {
                try {
                    out.write(new byte[3000]);
                } catch (java.io.IOException e) {
                    throw new RuntimeException(e);
                }
            });
        }
    }

    private static void verifyMagicByteDetectionOrchestratorAndCanaryZeroHistory(Path dir) throws Exception {
        Files.createDirectories(dir);
        FormatDetectionService detector = new FormatDetectionService();
        Path canaryInput = dir.resolve("CANARY_SECRET_DOC_99182.txt");
        Files.writeString(canaryInput, "%PDF-1.7\nCANARY_BODY_PAYLOAD_77162", StandardCharsets.US_ASCII);
        String originalHash = ZeroHistoryConfigurationService.sha256Hex(canaryInput);

        // Magic byte verification overrides spoofed .txt extension (FR-COR-05)
        check("fmt.pdf".equals(detector.detectFormatId(canaryInput)), "Magic byte detection failed for PDF");

        // Create stale orphan session from simulated prior crash
        Path scratchRoot = dir.resolve("Scratch");
        Path orphanSession = scratchRoot.resolve("session-crashed-orphan");
        Files.createDirectories(orphanSession);
        Files.writeString(orphanSession.resolve("leftover.tmp"), "ORPHAN", StandardCharsets.UTF_8);

        try (StagingAndScratchService scratch = new StagingAndScratchService(scratchRoot, DecompressionBombPolicy.defaults());
             TransientCredentialService creds = new TransientCredentialService();
             JobOrchestratorService orchestrator = new JobOrchestratorService(
                     scratch, creds, AdaptiveResourceGovernor.withDefaults())) {

            check(!Files.exists(orphanSession), "Orphan session from crash was not swept at startup (REQ-SAF-005)");

            ReadOnlyFileInputSource inputSource = new ReadOnlyFileInputSource("item-1", canaryInput, "fmt.pdf");
            OperationHandler handler = createTestHandler((ctx) -> {
                TransientSecret sec = ctx.consumeSecret("pdfPwd").orElseThrow();
                check("CANARY_PWD_88271".equals(new String(sec.borrowChars())), "Password mismatch");
                try (StagedArtifact art = ctx.outputSink().createArtifact("output.md", "fmt.data.markdown");
                     OutputStream out = art.openOutputStream()) {
                    out.write("# Clean Output\n".getBytes(StandardCharsets.UTF_8));
                }
                return new OperationResult.Success(1, 15L, Duration.ofMillis(10), Map.of());
            });

            char[] rawPwd = "CANARY_PWD_88271".toCharArray();
            JobOrchestratorService.JobHandle handle = orchestrator.submitJob(
                    handler, List.of(inputSource), OptionValues.empty(), Map.of("pdfPwd", rawPwd)
            );
            for (char c : rawPwd) {
                check(c == '\0', "Caller rawPwd array not zeroized on job submission");
            }

            try (JobOrchestratorService.CompletedJobSession completed = handle.future().get(5, TimeUnit.SECONDS)) {
                check(completed.finalState() == JobOrchestratorService.JobState.STAGED_READY, "Expected STAGED_READY");
                check(creds.activeJobSecretCount() == 0, "Job secrets were not zeroized after job completion");

                Path existingDest = dir.resolve("Out").resolve("output.md");
                Files.createDirectories(existingDest.getParent());
                Files.writeString(existingDest, "EXISTING", StandardCharsets.UTF_8);

                // Verify collision block when autoRename=false and explicitOverwrite=false
                expectThrows(Exception.class, () -> {
                    try {
                        scratch.commitStagedArtifact(completed.stagedArtifactPaths().get(0), existingDest, false, false);
                    } catch (java.io.IOException e) {
                        throw new RuntimeException(e);
                    }
                });

                // Verify safe auto-rename (REQ-SAF-003)
                Path committed = scratch.commitStagedArtifact(
                        completed.stagedArtifactPaths().get(0), existingDest, true, false
                );
                check("output (1).md".equals(committed.getFileName().toString()), "Expected output (1).md");
            }

            // Source file immutability check (REQ-SAF-001)
            check(originalHash.equals(ZeroHistoryConfigurationService.sha256Hex(canaryInput)),
                    "Input file SHA-256 changed!");
        }

        // Canary Zero-History check on Scratch after close (REQ-PRV-008)
        try (var remaining = Files.list(scratchRoot)) {
            check(remaining.toList().isEmpty(), "Scratch directory not empty after session close!");
        }
    }

    private static void verifyCooperativeCancellationAndPauseResumeLatency(Path dir) throws Exception {
        Files.createDirectories(dir);
        Path scratchRoot = dir.resolve("Scratch");
        Path dummyFile = dir.resolve("sample.pdf");
        Files.writeString(dummyFile, "%PDF-1.7\nStream", StandardCharsets.US_ASCII);

        try (StagingAndScratchService scratch = new StagingAndScratchService(scratchRoot, DecompressionBombPolicy.defaults());
             TransientCredentialService creds = new TransientCredentialService();
             JobOrchestratorService orchestrator = new JobOrchestratorService(
                     scratch, creds, AdaptiveResourceGovernor.withDefaults())) {

            CountDownLatch enteredLoop = new CountDownLatch(1);
            ReadOnlyFileInputSource input = new ReadOnlyFileInputSource("item-1", dummyFile, "fmt.pdf");

            OperationHandler slowHandler = createTestHandler((ctx) -> {
                enteredLoop.countDown();
                for (int i = 0; i < 200; i++) {
                    ctx.progress().checkCancelledAndPausePoint();
                    Thread.sleep(10);
                }
                return new OperationResult.Success(1, 0L, Duration.ofMillis(100), Map.of());
            });

            JobOrchestratorService.JobHandle handle = orchestrator.submitJob(
                    slowHandler, List.of(input), OptionValues.empty(), Map.of()
            );
            check(enteredLoop.await(2, TimeUnit.SECONDS), "Worker did not start in time");

            // Test Pause & Resume
            handle.pause();
            check(handle.state() == JobOrchestratorService.JobState.PAUSED, "Expected PAUSED state");
            handle.resume();

            // Test Cancellation Latency <= 500ms (NFR-PERF-04)
            long cancelStart = System.nanoTime();
            handle.cancel();
            JobOrchestratorService.CompletedJobSession cancelledSession = handle.future().get(2, TimeUnit.SECONDS);
            long cancelLatencyMs = (System.nanoTime() - cancelStart) / 1_000_000;

            check(cancelLatencyMs <= 500L, "Cancellation exceeded 500ms SLA: " + cancelLatencyMs + "ms");
            check(cancelledSession.finalState() == JobOrchestratorService.JobState.CANCELLED, "Expected CANCELLED state");
        }
    }

    @FunctionalInterface
    private interface TestExecLambda {
        OperationResult run(ExecutionContext ctx) throws Exception;
    }

    private static OperationHandler createTestHandler(TestExecLambda lambda) {
        return new OperationHandler() {
            @Override
            public OperationDescriptor descriptor() {
                return new OperationDescriptor(
                        "op.pdf.test", "org.convertit.mod.pdf.core",
                        "Test Op", "Summary", "cat.pdf", "subcat.pdf",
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
                    return lambda.run(context);
                } catch (org.convertit.sdk.api.execution.OperationCancelledException e) {
                    throw e;
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }
        };
    }

    @FunctionalInterface
    private interface ThrowingAction {
        void run() throws Exception;
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Verification failed: " + message);
        }
    }

    private static void expectThrows(Class<? extends Throwable> expected, ThrowingAction action) {
        try {
            action.run();
        } catch (Throwable t) {
            if (expected.isInstance(t) || (t.getCause() != null && expected.isInstance(t.getCause()))) {
                return;
            }
            throw new AssertionError("Expected " + expected.getName() + " but caught " + t, t);
        }
        throw new AssertionError("Expected " + expected.getName() + " to be thrown, but nothing was thrown.");
    }
}
