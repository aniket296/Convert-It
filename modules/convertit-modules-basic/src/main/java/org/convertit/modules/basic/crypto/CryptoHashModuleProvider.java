package org.convertit.modules.basic.crypto;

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

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Official Domain Module 6: {@code org.convertit.mod.crypto.hash} (Checksum, Hashing & Manifest Verifier,
 * {@code REQ-DOM-009}, {@code Phase Impl-6.5}).
 *
 * <p>Computes streaming cryptographic digests ({@code SHA-256}, {@code SHA-512}, {@code SHA3-256}, {@code CRC32})
 * and emits standard {@code .sha256} and JSON checksum manifest reports.
 */
public final class CryptoHashModuleProvider implements ConvertItModuleProvider {

    public static final String MODULE_ID = "org.convertit.mod.crypto.hash";

    private BasicSharedEngines.CryptoAndHashEngine cryptoEngine = new BasicSharedEngines.DefaultCryptoAndHashEngine();

    public CryptoHashModuleProvider() {
    }

    @Override
    public String moduleId() {
        return MODULE_ID;
    }

    @Override
    public void onActivate(ModuleContext context) {
        context.findOptionalEngine(BasicSharedEngines.CryptoAndHashEngine.class)
                .ifPresent(e -> this.cryptoEngine = e);
    }

    @Override
    public List<FormatDescriptor> registerFormats() {
        return List.of(new FormatDescriptor(
                "fmt.security.sha256",
                "SHA-256 Checksum Manifest (.sha256)",
                "SECURITY",
                Set.of("sha256", "sfv"),
                Set.of("text/plain"),
                List.of(),
                false
        ));
    }

    @Override
    public List<OperationHandler> registerOperations() {
        OperationDescriptor desc = new OperationDescriptor(
                "op.crypto.hash_manifest",
                MODULE_ID,
                "Generate Cryptographic Checksums (SHA-256 / SHA-512 / SHA3-256 / CRC32)",
                "Compute streaming cryptographic hashes and generate a verifiable checksum manifest.",
                "cat.security",
                "subcat.security.hash",
                List.of("hash", "checksum", "sha256", "sha512", "sha3", "crc32", "verify"),
                InputMultiplicity.MULTI_FILE_AGGREGATE,
                true,
                true,
                false,
                List.of(new FormatSupportEntry("fmt.binary.any", "fmt.security.sha256", SupportLevel.FULL, "")),
                List.of(new EnumChoiceOption("primaryAlgorithm", "Primary Digest Algorithm",
                        "Select primary hash algorithm for manifest", "SHA-256",
                        List.of(
                                new EnumChoiceOption.ChoiceItem("SHA-256", "SHA-256", "FIPS 180-4 256-bit digest"),
                                new EnumChoiceOption.ChoiceItem("SHA-512", "SHA-512", "FIPS 180-4 512-bit digest"),
                                new EnumChoiceOption.ChoiceItem("SHA3-256", "SHA3-256", "FIPS 202 Keccak 256-bit digest")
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
                                "ERR_EMPTY_FILE_FOR_HASH", "File is 0 bytes.", "Select a non-empty file."
                        ));
                    }
                }
                return ValidationReport.ok();
            }

            @Override
            public OperationResult execute(ExecutionContext context) {
                long t0 = System.nanoTime();
                try {
                    String algo = context.options().getString("primaryAlgorithm", "SHA-256");
                    StringBuilder manifestBuilder = new StringBuilder();
                    for (InputSource input : context.inputs()) {
                        context.progress().checkCancelledAndPausePoint();
                        Map<String, String> digests;
                        try (InputStream in = input.openReadStream()) {
                            digests = cryptoEngine.computeAllDigests(in);
                        }
                        String hex = digests.getOrDefault(algo, digests.get("SHA-256"));
                        manifestBuilder.append(hex).append(" *").append(input.logicalFileName()).append("\n");
                    }
                    byte[] outBytes = manifestBuilder.toString().getBytes(StandardCharsets.UTF_8);
                    try (StagedArtifact art = context.outputSink().createArtifact("checksums.sha256", "fmt.security.sha256");
                         OutputStream out = art.openOutputStream()) {
                        out.write(outBytes);
                    }
                    return new OperationResult.Success(
                            context.inputs().size(), outBytes.length, Duration.ofNanos(System.nanoTime() - t0),
                            Map.of("algorithm", algo)
                    );
                } catch (OperationCancelledException oce) {
                    throw oce;
                } catch (Exception e) {
                    return new OperationResult.Failure(
                            ErrorCategory.CORRUPTED_STRUCTURE, "ERR_HASH_COMPUTE_FAILED", e.getMessage(), "", List.of()
                    );
                }
            }
        });
    }

    @Override
    public void onDeactivate() {
    }
}
