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
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit verification suite for the Core SDK API contracts ({@code Phase Impl-1.3}).
 */
class CoreSdkContractTest {

    @Test
    void transientSecretZeroizesSourceOnCreationAndWipesBufferOnClose() {
        char[] rawInput = "MyTopSecretPdfKey!2026".toCharArray();
        TransientSecret secret = new TransientSecret(rawInput);

        // Source array must be immediately wiped with '\0' upon construction (REQ-SAF-010)
        for (char c : rawInput) {
            assertThat(c).isEqualTo('\0');
        }

        assertThat(secret.isDestroyed()).isFalse();
        assertThat(secret.length()).isEqualTo(22);
        assertThat(secret.toString()).doesNotContain("MyTopSecretPdfKey");

        char[] borrowed = secret.borrowChars();
        assertThat(new String(borrowed)).isEqualTo("MyTopSecretPdfKey!2026");

        secret.close();

        assertThat(secret.isDestroyed()).isTrue();
        assertThat(secret.length()).isZero();
        for (char c : borrowed) {
            assertThat(c).isEqualTo('\0');
        }
        assertThatThrownBy(secret::borrowChars)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("zeroized");
    }

    @Test
    void supportLevelEnforcesMandatoryLimitationDisclosureWhenNotFull() {
        FormatSupportEntry fullEntry = new FormatSupportEntry("fmt.pdf", "fmt.pdf", SupportLevel.FULL, "");
        assertThat(fullEntry.supportLevel()).isEqualTo(SupportLevel.FULL);

        assertThatThrownBy(() -> new FormatSupportEntry("fmt.office.docx", "fmt.pdf", SupportLevel.LIMITED, "   "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("requires a non-empty limitationDisclosure");

        FormatSupportEntry limitedEntry = new FormatSupportEntry(
                "fmt.office.docx",
                "fmt.pdf",
                SupportLevel.LIMITED,
                "Pure-Java layout rendering omits custom 3D SmartArt animations."
        );
        assertThat(limitedEntry.limitationDisclosure()).contains("SmartArt");
    }

    @Test
    void magicSignatureMatchesExactAndBitmaskedHeaders() {
        byte[] pdfMagic = "%PDF-".getBytes(StandardCharsets.US_ASCII);
        MagicSignature sig = new MagicSignature(0, pdfMagic);

        assertThat(sig.matches("%PDF-1.7\n".getBytes(StandardCharsets.US_ASCII))).isTrue();
        assertThat(sig.matches("PK\u0003\u0004".getBytes(StandardCharsets.US_ASCII))).isFalse();
        assertThat(sig.matches(new byte[]{0x25, 0x50})).isFalse();

        FormatDescriptor pdfFmt = new FormatDescriptor(
                "fmt.pdf",
                "Portable Document Format",
                "DOCUMENTS",
                Set.of(".PDF", "pdf"),
                Set.of("application/pdf"),
                List.of(sig),
                true
        );
        assertThat(pdfFmt.extensions()).containsExactly("pdf");
    }

    @Test
    void moduleManifestRejectsNativeCapabilitiesInInProcessJvmModeAndRejects32BitX86() {
        ModuleCapabilities nativeCaps = new ModuleCapabilities(true, true, false, true, true, 512);

        // Rule: Native modules MUST use ISOLATED_PROCESS (Doc 4 Section 2.3 & REQ-MOD-004)
        assertThatThrownBy(() -> new ModuleManifest(
                "org.convertit.mod.media.converter",
                ModuleManifest.ModuleKind.DOMAIN_MODULE,
                "Media Converter",
                "FFmpeg wrapper",
                "1.0.0",
                ReleaseChannel.STABLE,
                "Apache-2.0",
                "Convert It Official",
                "[1.0.0, 2.0.0)",
                Set.of("win-x64"),
                Set.of(InstallationProfile.PRO, InstallationProfile.MASTER),
                ExecutionMode.IN_PROCESS_JVM,
                "org.convertit.mod.media.MediaModule",
                List.of(),
                List.of(),
                List.of(),
                Set.of(),
                nativeCaps,
                2048000L
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("ERR_MANIFEST_SECURITY_VIOLATION");

        // Rule: Beta modules cannot be included in default BASIC/PRO/MASTER profiles (REQ-INS-002)
        ModuleCapabilities pureJavaCaps = new ModuleCapabilities(true, true, true, false, false, 256);
        assertThatThrownBy(() -> new ModuleManifest(
                "org.convertit.mod.image.raw.heic",
                ModuleManifest.ModuleKind.DOMAIN_MODULE,
                "RAW & HEIC Beta Pack",
                "Beta codecs",
                "1.0.0-beta.1",
                ReleaseChannel.BETA,
                "Apache-2.0",
                "Convert It Official",
                "[1.0.0, 2.0.0)",
                Set.of("win-x64"),
                Set.of(InstallationProfile.MASTER),
                ExecutionMode.ISOLATED_PROCESS,
                "org.convertit.mod.image.raw.RawModule",
                List.of(),
                List.of(),
                List.of(),
                Set.of(),
                pureJavaCaps,
                1024000L
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("REQ-INS-002");

        // Rule: 32-bit win-x86 is formally unsupported (REQ-FND-007)
        assertThatThrownBy(() -> new ModuleManifest(
                "org.convertit.mod.pdf.core",
                ModuleManifest.ModuleKind.DOMAIN_MODULE,
                "PDF Core",
                "PDF Core ops",
                "1.0.0",
                ReleaseChannel.STABLE,
                "Apache-2.0",
                "Convert It Official",
                "[1.0.0, 2.0.0)",
                Set.of("win-x64", "win-x86"),
                Set.of(InstallationProfile.BASIC),
                ExecutionMode.IN_PROCESS_JVM,
                "org.convertit.mod.pdf.core.PdfCoreModuleProvider",
                List.of(),
                List.of(),
                List.of(),
                Set.of(),
                pureJavaCaps,
                1485200L
        )).isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("win-x86");
    }

    @Test
    void optionDescriptorsAndOperationResultHierarchyValidateInvariants() {
        IntRangeOption dpiOption = new IntRangeOption(
                "dpi", "Render DPI", "Target rasterization DPI",
                150, 72, 600, 10, "DPI", OptionVisibility.ESSENTIAL, Optional.empty()
        );
        EnumChoiceOption modeOption = new EnumChoiceOption(
                "mode", "Compression Mode", "Select compression level",
                "BALANCED",
                List.of(
                        new EnumChoiceOption.ChoiceItem("FAST", "Fast", "Minimal compression"),
                        new EnumChoiceOption.ChoiceItem("BALANCED", "Balanced", "Recommended quality/size")
                ),
                OptionVisibility.ESSENTIAL,
                Optional.empty()
        );
        TransientPasswordOption pwdOption = new TransientPasswordOption(
                "pdfPassword", "Document Password", "Transient password zeroized after job",
                false, OptionVisibility.ESSENTIAL, Optional.empty()
        );

        OperationDescriptor opDesc = new OperationDescriptor(
                "op.pdf.compress",
                "org.convertit.mod.pdf.core",
                "Compress PDF",
                "Reduce PDF file size offline",
                "cat.pdf",
                "subcat.pdf.optimize",
                List.of("compress", "shrink", "optimize"),
                InputMultiplicity.MULTI_FILE_BATCH,
                true,
                true,
                false,
                List.of(new FormatSupportEntry("fmt.pdf", "fmt.pdf", SupportLevel.FULL, "")),
                List.of(dpiOption, modeOption, pwdOption,
                        new BooleanOption("stripMeta", "Strip Metadata", "Remove XMP", true, OptionVisibility.ADVANCED, Optional.empty()),
                        new StringPatternOption("pageRange", "Page Range", "Pages", "1-5", "^[0-9,\\-\\s]*$", 64, OptionVisibility.ADVANCED, Optional.empty()))
        );
        assertThat(opDesc.options()).hasSize(5);

        OptionValues values = new OptionValues(Map.of("dpi", 300, "stripMeta", true, "mode", "FAST"));
        assertThat(values.getInt("dpi", 150)).isEqualTo(300);
        assertThat(values.getBoolean("stripMeta", false)).isTrue();
        assertThat(values.getString("mode", "BALANCED")).isEqualTo("FAST");

        ItemDiagnostic diag = new ItemDiagnostic(
                "corrupted-entry.pdf",
                ErrorCategory.CORRUPTED_STRUCTURE,
                "ERR_PDF_XREF_DAMAGED",
                "XRef stream at offset 4128 is truncated.",
                "Run PDF Repair operation first."
        );
        OperationResult.PartialSuccess partial = new OperationResult.PartialSuccess(
                9, 1, 512000L, Duration.ofMillis(420), List.of(diag), Map.of("pagesProcessed", "42")
        );
        assertThat(partial.succeededItemCount()).isEqualTo(9);
        assertThat(partial.itemDiagnostics()).containsExactly(diag);
        assertThat(ValidationReport.ok().valid()).isTrue();
    }
}
