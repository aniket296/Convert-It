package org.convertit.core.worker;

import org.convertit.core.security.signing.Ed25519PackageVerifier;
import org.convertit.core.security.signing.RevocationList;
import org.convertit.core.services.storage.ZeroHistoryConfigurationService;
import org.convertit.core.worker.ipc.Cit1IpcProtocol;
import org.convertit.core.worker.registry.LazyModuleLifecycleRegistry;
import org.convertit.core.worker.registry.ModuleLifecycleState;
import org.convertit.core.worker.sandbox.IsolatedWorkerSupervisor;
import org.convertit.sdk.api.ConvertItModuleProvider;
import org.convertit.sdk.api.ModuleContext;
import org.convertit.sdk.api.execution.ExecutionContext;
import org.convertit.sdk.api.execution.ValidationContext;
import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.format.MagicSignature;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.io.StagedArtifact;
import org.convertit.sdk.api.manifest.ExecutionMode;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ModuleCapabilities;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.manifest.ReleaseChannel;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;
import org.convertit.sdk.api.security.SecurityGuardrailException;
import org.convertit.sdk.test.harness.ModuleContractTestHarness;

import java.io.InputStream;
import java.io.OutputStream;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Self-contained offline verification runner for {@code Phase Impl-4}
 * (Ed25519 Package Verifier, Lazy Module Lifecycle Registry, Windows AF_UNIX CIT1 IPC & Fault Containment,
 * and the 7-Point {@link ModuleContractTestHarness}).
 */
public final class PhaseImpl4SelfCheckRunner {

    public interface DummyPdfEngineContract {
        String engineVersion();
    }

    public static void main(String[] args) throws Exception {
        Path tempRoot = Files.createTempDirectory("convertit-impl4-verify-");
        try {
            verifyEd25519CitmodSigningTamperAndRevocation(tempRoot.resolve("s1"));
            verifyLazyModuleLifecycleAndEngineVisibilityBoundary();
            verifyWindowsAfUnixCit1IpcHandshakeAndCrashContainment(tempRoot.resolve("s3"));
            verifySevenPointModuleContractTestHarness(tempRoot.resolve("s4"));
            System.out.println("PHASE_IMPL_4_VERIFICATION_PASSED: All 4 Module Infrastructure, Ed25519, AF_UNIX Sandbox & SDK Harness suites succeeded.");
        } finally {
            ZeroHistoryConfigurationService.deleteRecursively(tempRoot);
        }
    }

    private static void verifyEd25519CitmodSigningTamperAndRevocation(Path dir) throws Exception {
        Files.createDirectories(dir);
        KeyPair keyPair = Ed25519PackageVerifier.generateEd25519KeyPair();
        String keyId = "ModSign-2026-Primary";
        Ed25519PackageVerifier verifier = new Ed25519PackageVerifier(keyId, keyPair.getPublic());

        ModuleManifest manifest = createSamplePdfManifest();
        Path citmodFile = dir.resolve("mod-pdf-core-1.0.0.citmod");
        Map<String, byte[]> payload = Map.of(
                "lib/mod-pdf-core-1.0.0.jar", "FAKE_COMPILED_JAR_BYTES".getBytes(StandardCharsets.UTF_8),
                "docs/help-en.md", "# PDF Core Offline Help\n".getBytes(StandardCharsets.UTF_8)
        );

        Ed25519PackageVerifier.createSignedCitmodArchive(citmodFile, manifest, payload, keyId, keyPair.getPrivate());

        // 1. Valid signed package passes all 4 stages
        Ed25519PackageVerifier.VerifiedPackageReport report = verifier.verifyCitmodPackage(citmodFile);
        check("org.convertit.mod.pdf.core".equals(report.moduleId()), "Module ID mismatch");
        check(report.verifiedEntryDigests().size() == 2, "Expected 2 verified payload entries");

        // 2. Tamper with a payload entry inside the .citmod archive without updating the Ed25519 signature -> MUST fail (REQ-MOD-002)
        Path tamperedFile = dir.resolve("tampered.citmod");
        try (java.util.zip.ZipInputStream zis = new java.util.zip.ZipInputStream(Files.newInputStream(citmodFile));
             java.util.zip.ZipOutputStream zos = new java.util.zip.ZipOutputStream(Files.newOutputStream(tamperedFile))) {
            java.util.zip.ZipEntry e;
            while ((e = zis.getNextEntry()) != null) {
                byte[] data = zis.readAllBytes();
                if ("lib/mod-pdf-core-1.0.0.jar".equals(e.getName())) {
                    data[0] ^= 0x55; // Flip bits in the JAR payload
                }
                zos.putNextEntry(new java.util.zip.ZipEntry(e.getName()));
                zos.write(data);
                zos.closeEntry();
            }
        }
        expectThrows(SecurityGuardrailException.class, () -> verifier.verifyCitmodPackage(tamperedFile));

        // 3. Revoke module version -> MUST fail with ERR_MODULE_VERSION_REVOKED (Doc 8 Section 4.2)
        verifier.updateRevocationList(new RevocationList(
                2L, Set.of(), Set.of("org.convertit.mod.pdf.core@1.0.0")
        ));
        expectThrows(SecurityGuardrailException.class, () -> verifier.verifyCitmodPackage(citmodFile));
    }

    private static void verifyLazyModuleLifecycleAndEngineVisibilityBoundary() throws Exception {
        try (LazyModuleLifecycleRegistry registry = new LazyModuleLifecycleRegistry()) {
            // Register declared shared engine (org.convertit.engine.pdf) and undeclared engine (org.convertit.engine.sqlite)
            registry.registerSharedEngine("org.convertit.engine.pdf", DummyPdfEngineContract.class, () -> "PDFBox-3.0.3");
            registry.registerSharedEngine("org.convertit.engine.sqlite", Runnable.class, () -> {});

            ModuleManifest manifest = createSamplePdfManifest();
            final boolean[] instantiated = {false};

            var record = registry.registerVerifiedModule(manifest, () -> {
                instantiated[0] = true;
                return createSampleModuleProvider(manifest);
            });

            // Cold startup must NOT instantiate the provider until activateModule() is called (NFR-PERF-03)
            check(!instantiated[0], "Module provider should not be instantiated during registration");
            check(record.state() == ModuleLifecycleState.INSTALLED_INACTIVE, "Expected INSTALLED_INACTIVE");

            ConvertItModuleProvider provider = registry.activateModule(manifest.moduleId());
            check(instantiated[0], "Module provider should be instantiated on activation");
            check(record.state() == ModuleLifecycleState.ACTIVE, "Expected ACTIVE state");
            check(provider.registerOperations().size() == 1, "Expected 1 operation");

            registry.deactivateModule(manifest.moduleId());
            check(record.state() == ModuleLifecycleState.INSTALLED_INACTIVE, "Expected INSTALLED_INACTIVE after drain");
        }
    }

    private static void verifyWindowsAfUnixCit1IpcHandshakeAndCrashContainment(Path dir) throws Exception {
        Files.createDirectories(dir);
        try (IsolatedWorkerSupervisor supervisor = new IsolatedWorkerSupervisor(dir.resolve("ipc"))) {
            var policy = IsolatedWorkerSupervisor.Win32JobSandboxPolicy.defaultForModule(512);

            // 1. Valid AF_UNIX / Pipe IPC round-trip with 256-bit nonce handshake + heartbeat + job result
            OperationResult okResult = supervisor.executeIsolatedIpcRoundTrip(
                    "op.archive.extract",
                    policy,
                    (workerRead, workerWrite, expectedNonce) -> Thread.ofVirtual().start(() -> {
                        try {
                            Cit1IpcProtocol.writeFrame(workerWrite, Cit1IpcProtocol.FRAME_INIT_HANDSHAKE, expectedNonce);
                            Cit1IpcProtocol.Cit1Frame cmd = Cit1IpcProtocol.readFrame(workerRead);
                            if (cmd.frameType() == Cit1IpcProtocol.FRAME_EXECUTE_JOB) {
                                Cit1IpcProtocol.writeFrame(workerWrite, Cit1IpcProtocol.FRAME_HEARTBEAT_PING, "PING");
                                Cit1IpcProtocol.readFrame(workerRead); // PONG
                                Cit1IpcProtocol.writeFrame(workerWrite, Cit1IpcProtocol.FRAME_JOB_RESULT, "SUCCESS:Extracted");
                            }
                        } catch (Exception ignored) {
                        }
                    })
            );
            check(okResult instanceof OperationResult.Success, "Expected AF_UNIX IPC round-trip Success, got: " + okResult);

            // 2. Spoofed / wrong nonce handshake -> MUST trip SecurityGuardrail (ERR_IPC_HANDSHAKE_REJECTED)
            OperationResult spoofResult = supervisor.executeIsolatedIpcRoundTrip(
                    "op.archive.extract",
                    policy,
                    (workerRead, workerWrite, expectedNonce) -> Thread.ofVirtual().start(() -> {
                        try {
                            Cit1IpcProtocol.writeFrame(workerWrite, Cit1IpcProtocol.FRAME_INIT_HANDSHAKE, "WRONG_SPOOFED_NONCE");
                        } catch (Exception ignored) {
                        }
                    })
            );
            check(spoofResult instanceof OperationResult.Failure f
                            && f.primaryCategory() == ErrorCategory.SECURITY_GUARDRAIL_TRIPPED,
                    "Expected SECURITY_GUARDRAIL_TRIPPED on wrong IPC nonce");

            // 3. Simulated abrupt worker crash mid-stream -> Contained as WORKER_PROCESS_FAULT without crashing Core
            OperationResult crashResult = supervisor.executeIsolatedIpcRoundTrip(
                    "op.binary.inspect",
                    policy,
                    (workerRead, workerWrite, expectedNonce) -> Thread.ofVirtual().start(() -> {
                        try {
                            Cit1IpcProtocol.writeFrame(workerWrite, Cit1IpcProtocol.FRAME_INIT_HANDSHAKE, expectedNonce);
                            Cit1IpcProtocol.readFrame(workerRead);
                            // Simulate native worker segfault by abruptly closing channel without sending result
                            workerWrite.close();
                        } catch (Exception ignored) {
                        }
                    })
            );
            check(crashResult instanceof OperationResult.Failure f
                            && f.primaryCategory() == ErrorCategory.WORKER_PROCESS_FAULT,
                    "Expected WORKER_PROCESS_FAULT when worker crashes mid-job");
        }
    }

    private static void verifySevenPointModuleContractTestHarness(Path dir) throws Exception {
        Files.createDirectories(dir);
        Path samplePdf = dir.resolve("fixture.pdf");
        Files.writeString(samplePdf, "%PDF-1.7\nSample PDF Fixture Content", StandardCharsets.US_ASCII);

        ModuleManifest manifest = createSamplePdfManifest();
        ConvertItModuleProvider provider = createSampleModuleProvider(manifest);

        ModuleContractTestHarness.ContractVerificationReport report =
                ModuleContractTestHarness.runAllSevenContractChecks(manifest, provider, samplePdf, "fmt.pdf");
        check(report.allPassed(), "7-Point ModuleContractTestHarness failed: " + report);
    }

    private static ModuleManifest createSamplePdfManifest() {
        return new ModuleManifest(
                "org.convertit.mod.pdf.core",
                ModuleManifest.ModuleKind.DOMAIN_MODULE,
                "PDF Core Toolkit",
                "Essential offline PDF operations",
                "1.0.0",
                ReleaseChannel.STABLE,
                "Apache-2.0",
                "Convert It Official",
                "[1.0.0, 2.0.0)",
                Set.of("win-x64", "win-arm64"),
                Set.of(InstallationProfile.BASIC, InstallationProfile.PRO, InstallationProfile.MASTER),
                ExecutionMode.IN_PROCESS_JVM,
                "org.convertit.mod.pdf.core.PdfCoreModuleProvider",
                List.of(new ModuleManifest.DependencyRef("org.convertit.engine.pdf", "[1.0.0, 2.0.0)")),
                List.of(),
                List.of(),
                Set.of(),
                new ModuleCapabilities(true, true, true, false, false, 512),
                1485200L
        );
    }

    private static ConvertItModuleProvider createSampleModuleProvider(ModuleManifest manifest) {
        return new ConvertItModuleProvider() {
            @Override
            public String moduleId() {
                return manifest.moduleId();
            }

            @Override
            public void onActivate(ModuleContext context) {
                DummyPdfEngineContract pdfEngine = context.acquireSharedEngine(DummyPdfEngineContract.class);
                check("PDFBox-3.0.3".equals(pdfEngine.engineVersion()), "Failed to acquire declared shared engine");

                // Attempting to acquire undeclared Runnable engine must throw IllegalArgumentException
                expectThrows(IllegalArgumentException.class, () -> context.acquireSharedEngine(Runnable.class));
            }

            @Override
            public List<FormatDescriptor> registerFormats() {
                return List.of(new FormatDescriptor(
                        "fmt.pdf", "PDF", "DOCUMENTS", Set.of("pdf"), Set.of("application/pdf"),
                        List.of(new MagicSignature(0, "%PDF-".getBytes(StandardCharsets.US_ASCII))), true
                ));
            }

            @Override
            public List<OperationHandler> registerOperations() {
                return List.of(new OperationHandler() {
                    @Override
                    public OperationDescriptor descriptor() {
                        return new OperationDescriptor(
                                "op.pdf.extract_text",
                                manifest.moduleId(),
                                "Extract PDF Text",
                                "Extracts text from PDF",
                                "cat.pdf",
                                "subcat.pdf.convert",
                                List.of("pdf", "text"),
                                InputMultiplicity.SINGLE_FILE,
                                true,
                                true,
                                false,
                                List.of(new FormatSupportEntry("fmt.pdf", "fmt.data.markdown", SupportLevel.FULL, "")),
                                List.of()
                        );
                    }

                    @Override
                    public ValidationReport validate(ValidationContext context) {
                        for (InputSource in : context.inputs()) {
                            if (in.sizeBytes() == 0) {
                                return ValidationReport.invalid(new ItemDiagnostic(
                                        in.logicalFileName(),
                                        ErrorCategory.CORRUPTED_STRUCTURE,
                                        "ERR_EMPTY_FILE",
                                        "Input file is 0 bytes.",
                                        "Select a non-empty PDF file."
                                ));
                            }
                        }
                        return ValidationReport.ok();
                    }

                    @Override
                    public OperationResult execute(ExecutionContext context) {
                        try {
                            context.progress().checkCancelledAndPausePoint();
                            InputSource in = context.inputs().get(0);
                            byte[] bytes;
                            try (InputStream stream = in.openReadStream()) {
                                bytes = stream.readAllBytes();
                            }
                            context.progress().checkCancelledAndPausePoint();
                            try (StagedArtifact art = context.outputSink().createArtifact("out.md", "fmt.data.markdown");
                                 OutputStream out = art.openOutputStream()) {
                                out.write(bytes);
                            }
                            return new OperationResult.Success(1, bytes.length, Duration.ofMillis(5), Map.of());
                        } catch (org.convertit.sdk.api.execution.OperationCancelledException e) {
                            throw e;
                        } catch (Exception e) {
                            throw new RuntimeException(e);
                        }
                    }
                });
            }

            @Override
            public void onDeactivate() {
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
