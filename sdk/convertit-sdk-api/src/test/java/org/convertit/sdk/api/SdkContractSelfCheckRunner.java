package org.convertit.sdk.api;

import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.format.MagicSignature;
import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.manifest.ExecutionMode;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ModuleCapabilities;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.manifest.ReleaseChannel;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.options.BooleanOption;
import org.convertit.sdk.api.options.EnumChoiceOption;
import org.convertit.sdk.api.options.IntRangeOption;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.options.OptionVisibility;
import org.convertit.sdk.api.options.StringPatternOption;
import org.convertit.sdk.api.options.TransientPasswordOption;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;
import org.convertit.sdk.api.security.TransientSecret;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Self-contained Java 21 invariant verification runner for {@code convertit-sdk-api}
 * ({@code Phase Impl-1.3}), allowing 100% offline verification even before external
 * Gradle test runner JARs are downloaded.
 */
public final class SdkContractSelfCheckRunner {

    public static void main(String[] args) {
        verifyTransientSecretZeroization();
        verifySupportLevelDisclosures();
        verifyMagicSignatures();
        verifyModuleManifestSecurityRules();
        verifyOptionsAndResults();
        System.out.println("PHASE_IMPL_1_VERIFICATION_PASSED: All 5 Core SDK Contract suites succeeded.");
    }

    private static void verifyTransientSecretZeroization() {
        char[] rawInput = "MyTopSecretPdfKey!2026".toCharArray();
        TransientSecret secret = new TransientSecret(rawInput);

        for (char c : rawInput) {
            check(c == '\0', "Source char[] was not zeroized on construction");
        }
        check(!secret.isDestroyed(), "Secret should not be destroyed yet");
        check(secret.length() == 22, "Unexpected secret length");
        check(!secret.toString().contains("MyTopSecretPdfKey"), "toString() leaked secret");

        char[] borrowed = secret.borrowChars();
        check("MyTopSecretPdfKey!2026".equals(new String(borrowed)), "Borrowed chars mismatch");

        secret.close();
        check(secret.isDestroyed(), "Secret should be marked destroyed after close()");
        for (char c : borrowed) {
            check(c == '\0', "Internal char[] was not zeroized on close()");
        }
        expectThrows(IllegalStateException.class, secret::borrowChars);
    }

    private static void verifySupportLevelDisclosures() {
        FormatSupportEntry full = new FormatSupportEntry("fmt.pdf", "fmt.pdf", SupportLevel.FULL, "");
        check(full.supportLevel() == SupportLevel.FULL, "Expected FULL support");

        expectThrows(IllegalArgumentException.class, () ->
                new FormatSupportEntry("fmt.office.docx", "fmt.pdf", SupportLevel.LIMITED, "   "));

        FormatSupportEntry limited = new FormatSupportEntry(
                "fmt.office.docx", "fmt.pdf", SupportLevel.LIMITED,
                "Pure-Java layout rendering omits custom 3D SmartArt animations.");
        check(limited.limitationDisclosure().contains("SmartArt"), "Disclosure not preserved");
    }

    private static void verifyMagicSignatures() {
        MagicSignature sig = new MagicSignature(0, "%PDF-".getBytes(StandardCharsets.US_ASCII));
        check(sig.matches("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII)), "PDF magic should match");
        check(!sig.matches("PK\u0003\u0004".getBytes(StandardCharsets.US_ASCII)), "ZIP magic should not match PDF");

        FormatDescriptor fmt = new FormatDescriptor(
                "fmt.pdf", "Portable Document Format", "DOCUMENTS",
                Set.of(".PDF", "pdf"), Set.of("application/pdf"), List.of(sig), true);
        check(fmt.extensions().equals(Set.of("pdf")), "Extensions not normalized");
    }

    private static void verifyModuleManifestSecurityRules() {
        ModuleCapabilities nativeCaps = new ModuleCapabilities(true, true, false, true, true, 512);
        expectThrows(IllegalArgumentException.class, () -> new ModuleManifest(
                "org.convertit.mod.media.converter",
                ModuleManifest.ModuleKind.DOMAIN_MODULE,
                "Media Converter", "FFmpeg wrapper", "1.0.0",
                ReleaseChannel.STABLE, "Apache-2.0", "Convert It Official",
                "[1.0.0, 2.0.0)", Set.of("win-x64"),
                Set.of(InstallationProfile.PRO), ExecutionMode.IN_PROCESS_JVM,
                "org.convertit.mod.media.MediaModule",
                List.of(), List.of(), List.of(), Set.of(), nativeCaps, 2048000L));

        ModuleCapabilities pureJavaCaps = new ModuleCapabilities(true, true, true, false, false, 256);
        expectThrows(IllegalArgumentException.class, () -> new ModuleManifest(
                "org.convertit.mod.image.raw.heic",
                ModuleManifest.ModuleKind.DOMAIN_MODULE,
                "RAW & HEIC Beta", "Beta pack", "1.0.0-beta.1",
                ReleaseChannel.BETA, "Apache-2.0", "Convert It Official",
                "[1.0.0, 2.0.0)", Set.of("win-x64"),
                Set.of(InstallationProfile.MASTER), ExecutionMode.ISOLATED_PROCESS,
                "org.convertit.mod.image.raw.RawModule",
                List.of(), List.of(), List.of(), Set.of(), pureJavaCaps, 1024000L));

        expectThrows(IllegalArgumentException.class, () -> new ModuleManifest(
                "org.convertit.mod.pdf.core",
                ModuleManifest.ModuleKind.DOMAIN_MODULE,
                "PDF Core", "PDF Core", "1.0.0",
                ReleaseChannel.STABLE, "Apache-2.0", "Convert It Official",
                "[1.0.0, 2.0.0)", Set.of("win-x64", "win-x86"),
                Set.of(InstallationProfile.BASIC), ExecutionMode.IN_PROCESS_JVM,
                "org.convertit.mod.pdf.core.PdfCoreModuleProvider",
                List.of(), List.of(), List.of(), Set.of(), pureJavaCaps, 1485200L));
    }

    private static void verifyOptionsAndResults() {
        IntRangeOption dpiOption = new IntRangeOption(
                "dpi", "Render DPI", "Target DPI", 150, 72, 600, 10, "DPI",
                OptionVisibility.ESSENTIAL, Optional.empty());
        EnumChoiceOption modeOption = new EnumChoiceOption(
                "mode", "Mode", "Select mode", "BALANCED",
                List.of(new EnumChoiceOption.ChoiceItem("FAST", "Fast", ""),
                        new EnumChoiceOption.ChoiceItem("BALANCED", "Balanced", "")),
                OptionVisibility.ESSENTIAL, Optional.empty());
        TransientPasswordOption pwdOption = new TransientPasswordOption(
                "pdfPassword", "Password", "Transient password", false,
                OptionVisibility.ESSENTIAL, Optional.empty());

        OperationDescriptor opDesc = new OperationDescriptor(
                "op.pdf.compress", "org.convertit.mod.pdf.core",
                "Compress PDF", "Reduce PDF size", "cat.pdf", "subcat.pdf.optimize",
                List.of("compress"), InputMultiplicity.MULTI_FILE_BATCH,
                true, true, false,
                List.of(new FormatSupportEntry("fmt.pdf", "fmt.pdf", SupportLevel.FULL, "")),
                List.of(dpiOption, modeOption, pwdOption,
                        new BooleanOption("stripMeta", "Strip", "Remove XMP", true, OptionVisibility.ADVANCED, Optional.empty()),
                        new StringPatternOption("pages", "Pages", "Range", "1-5", "^[0-9,\\-\\s]*$", 64, OptionVisibility.ADVANCED, Optional.empty())));
        check(opDesc.options().size() == 5, "Expected 5 options");

        OptionValues values = new OptionValues(Map.of("dpi", 300, "stripMeta", true, "mode", "FAST"));
        check(values.getInt("dpi", 150) == 300, "Option int lookup failed");
        check(values.getBoolean("stripMeta", false), "Option boolean lookup failed");

        ItemDiagnostic diag = new ItemDiagnostic(
                "corrupted.pdf", ErrorCategory.CORRUPTED_STRUCTURE,
                "ERR_PDF_XREF", "Damaged XRef", "Run repair");
        OperationResult.PartialSuccess partial = new OperationResult.PartialSuccess(
                9, 1, 512000L, Duration.ofMillis(420), List.of(diag), Map.of());
        check(partial.succeededItemCount() == 9, "PartialSuccess count mismatch");
        check(ValidationReport.ok().valid(), "ValidationReport.ok() should be valid");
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
