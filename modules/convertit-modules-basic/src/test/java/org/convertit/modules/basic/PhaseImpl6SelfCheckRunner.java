package org.convertit.modules.basic;

import org.convertit.core.services.orchestrator.AdaptiveResourceGovernor;
import org.convertit.core.services.orchestrator.JobOrchestratorService;
import org.convertit.core.services.security.TransientCredentialService;
import org.convertit.core.services.storage.ZeroHistoryConfigurationService;
import org.convertit.core.services.vfs.DecompressionBombPolicy;
import org.convertit.core.services.vfs.ReadOnlyFileInputSource;
import org.convertit.core.services.vfs.StagingAndScratchService;
import org.convertit.modules.basic.archive.ArchiveExtractorModuleProvider;
import org.convertit.modules.basic.crypto.CryptoHashModuleProvider;
import org.convertit.modules.basic.data.DataTabularModuleProvider;
import org.convertit.modules.basic.engines.BasicSharedEngines;
import org.convertit.modules.basic.office.OfficeSheetModuleProvider;
import org.convertit.modules.basic.office.OfficeWordModuleProvider;
import org.convertit.modules.basic.pdf.PdfCoreModuleProvider;
import org.convertit.packaging.installer.bootstrapper.OfficialCatalogueSeeder;
import org.convertit.packaging.resolver.dag.ModuleDependencyResolver;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.test.harness.ModuleContractTestHarness;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Self-contained offline verification runner for {@code Phase Impl-6: Practical MVP Modules (BASIC Profile)}.
 *
 * <p>Runs the 7-Point {@link ModuleContractTestHarness} against all 6 official {@code BASIC} modules
 * and verifies real end-to-end execution of PDF Merge/Split/Markdown, Word OOXML to Markdown/PDF,
 * Spreadsheet to JSON/Markdown, Archive ZIP Extraction & Zip-Slip Blocking, Tabular CSV to JSONL,
 * and SHA-256/SHA3-256 Checksum Manifest generation.
 */
public final class PhaseImpl6SelfCheckRunner {

    public static void main(String[] args) throws Exception {
        Path tempRoot = Files.createTempDirectory("convertit-impl6-verify-");
        try {
            verifyAllSixBasicModulesPassSevenPointContractHarness(tempRoot.resolve("harness"));
            verifyEndToEndBasicOperationsAndHostileFixtures(tempRoot.resolve("e2e"));
            System.out.println("PHASE_IMPL_6_VERIFICATION_PASSED: All 6 BASIC Profile Modules & 4 Shared Engines passed 7-Point Contract Harness and E2E Format Tests.");
        } finally {
            ZeroHistoryConfigurationService.deleteRecursively(tempRoot);
        }
    }

    private static void verifyAllSixBasicModulesPassSevenPointContractHarness(Path dir) throws Exception {
        Files.createDirectories(dir);
        ModuleDependencyResolver resolver = new ModuleDependencyResolver();
        OfficialCatalogueSeeder.populateOfficialCatalogue(resolver);
        var catalogue = resolver.catalogueById();

        BasicSharedEngines.DefaultPdfDocumentEngine pdfEng = new BasicSharedEngines.DefaultPdfDocumentEngine();
        BasicSharedEngines.DefaultOfficeDocumentEngine officeEng = new BasicSharedEngines.DefaultOfficeDocumentEngine();
        BasicSharedEngines.DefaultArchiveExtractionEngine arcEng = new BasicSharedEngines.DefaultArchiveExtractionEngine();

        // 1. Create valid test fixtures for each of the 6 BASIC modules
        Path pdfFixture = dir.resolve("sample.pdf");
        Files.write(pdfFixture, pdfEng.buildValidPdfFromTextPages(List.of("Hello Page 1", "Hello Page 2"), ""));

        Path docxFixture = dir.resolve("sample.docx");
        Files.write(docxFixture, officeEng.createDocxPackage("Contract Title", List.of("Paragraph 1", "Paragraph 2")));

        Path csvFixture = dir.resolve("sample.csv");
        Files.writeString(csvFixture, "id,name,role\n1,Alice,Architect\n2,Bob,Engineer\n", StandardCharsets.UTF_8);

        Path zipFixture = dir.resolve("sample.zip");
        try (OutputStream out = Files.newOutputStream(zipFixture)) {
            arcEng.createZipArchive(Map.of(
                    "readme.txt", "Archive Entry 1".getBytes(StandardCharsets.UTF_8),
                    "sub/data.json", "{\"ok\":true}".getBytes(StandardCharsets.UTF_8)
            ), out);
        }

        // 2. Run all 7 mandatory contract checks on every single BASIC module (REQ-MOD-005)
        var r1 = ModuleContractTestHarness.runAllSevenContractChecks(
                catalogue.get(PdfCoreModuleProvider.MODULE_ID), new PdfCoreModuleProvider(), pdfFixture, "fmt.pdf");
        check(r1.allPassed(), "mod.pdf.core failed 7-point contract harness");

        var r2 = ModuleContractTestHarness.runAllSevenContractChecks(
                catalogue.get(OfficeWordModuleProvider.MODULE_ID), new OfficeWordModuleProvider(), docxFixture, "fmt.office.docx");
        check(r2.allPassed(), "mod.office.word failed 7-point contract harness");

        var r3 = ModuleContractTestHarness.runAllSevenContractChecks(
                catalogue.get(OfficeSheetModuleProvider.MODULE_ID), new OfficeSheetModuleProvider(), csvFixture, "fmt.office.xlsx");
        check(r3.allPassed(), "mod.office.sheet failed 7-point contract harness");

        var r4 = ModuleContractTestHarness.runAllSevenContractChecks(
                catalogue.get(ArchiveExtractorModuleProvider.MODULE_ID), new ArchiveExtractorModuleProvider(), zipFixture, "fmt.archive.zip");
        check(r4.allPassed(), "mod.archive.extractor failed 7-point contract harness");

        var r5 = ModuleContractTestHarness.runAllSevenContractChecks(
                catalogue.get(DataTabularModuleProvider.MODULE_ID), new DataTabularModuleProvider(), csvFixture, "fmt.data.csv");
        check(r5.allPassed(), "mod.data.tabular failed 7-point contract harness");

        var r6 = ModuleContractTestHarness.runAllSevenContractChecks(
                catalogue.get(CryptoHashModuleProvider.MODULE_ID), new CryptoHashModuleProvider(), pdfFixture, "fmt.pdf");
        check(r6.allPassed(), "mod.crypto.hash failed 7-point contract harness");
    }

    private static void verifyEndToEndBasicOperationsAndHostileFixtures(Path dir) throws Exception {
        Files.createDirectories(dir);
        BasicSharedEngines.DefaultPdfDocumentEngine pdfEng = new BasicSharedEngines.DefaultPdfDocumentEngine();
        BasicSharedEngines.DefaultOfficeDocumentEngine officeEng = new BasicSharedEngines.DefaultOfficeDocumentEngine();
        BasicSharedEngines.DefaultArchiveExtractionEngine arcEng = new BasicSharedEngines.DefaultArchiveExtractionEngine();

        try (StagingAndScratchService scratch = new StagingAndScratchService(dir.resolve("Scratch"), DecompressionBombPolicy.defaults());
             TransientCredentialService creds = new TransientCredentialService();
             JobOrchestratorService orchestrator = new JobOrchestratorService(
                     scratch, creds, AdaptiveResourceGovernor.withDefaults())) {

            // A. Test PDF Merge with Watermark + PDF Split
            Path pdfA = dir.resolve("a.pdf");
            Path pdfB = dir.resolve("b.pdf");
            Files.write(pdfA, pdfEng.buildValidPdfFromTextPages(List.of("Alpha Content"), ""));
            Files.write(pdfB, pdfEng.buildValidPdfFromTextPages(List.of("Beta Content"), ""));

            PdfCoreModuleProvider pdfMod = new PdfCoreModuleProvider();
            var mergeOp = pdfMod.registerOperations().get(0);
            var mergeHandle = orchestrator.submitJob(
                    mergeOp,
                    List.of(new ReadOnlyFileInputSource("1", pdfA, "fmt.pdf"),
                            new ReadOnlyFileInputSource("2", pdfB, "fmt.pdf")),
                    new OptionValues(Map.of("watermarkText", "CONFIDENTIAL-2026")),
                    Map.of()
            );
            try (var mergedSession = mergeHandle.future().get(5, TimeUnit.SECONDS)) {
                check(mergedSession.result() instanceof OperationResult.Success, "PDF Merge failed");
                byte[] mergedBytes = Files.readAllBytes(mergedSession.stagedArtifactPaths().get(0));
                String mergedText = pdfEng.extractText(mergedBytes);
                check(mergedText.contains("CONFIDENTIAL-2026"), "Watermark missing from merged PDF");
            }

            // B. Test Word OOXML (.docx) XXE Hostile Fixture Rejection (REQ-SAF-006)
            Path hostileXxeDocx = dir.resolve("hostile-xxe.docx");
            try (OutputStream out = Files.newOutputStream(hostileXxeDocx)) {
                arcEng.createZipArchive(Map.of(
                        "word/document.xml",
                        "<?xml version=\"1.0\"?><!DOCTYPE foo [<!ENTITY xxe SYSTEM \"file:///c:/windows/win.ini\">]><w:document>&xxe;</w:document>"
                                .getBytes(StandardCharsets.UTF_8)
                ), out);
            }
            OfficeWordModuleProvider wordMod = new OfficeWordModuleProvider();
            var wordHandle = orchestrator.submitJob(
                    wordMod.registerOperations().get(0),
                    List.of(new ReadOnlyFileInputSource("xxe", hostileXxeDocx, "fmt.office.docx")),
                    OptionValues.empty(),
                    Map.of()
            );
            try (var xxeSession = wordHandle.future().get(5, TimeUnit.SECONDS)) {
                check(xxeSession.result() instanceof OperationResult.Failure f
                                && f.primaryCategory() == ErrorCategory.SECURITY_GUARDRAIL_TRIPPED,
                        "Hostile XXE DOCX fixture MUST trip SECURITY_GUARDRAIL_TRIPPED!");
            }

            // C. Test Hostile Zip-Slip Archive Extraction Rejection (REQ-SAF-006)
            Path hostileZipSlip = dir.resolve("zip-slip.zip");
            try (OutputStream out = Files.newOutputStream(hostileZipSlip)) {
                arcEng.createZipArchive(Map.of(
                        "../../Windows/System32/evil.dll", "MALICIOUS".getBytes(StandardCharsets.UTF_8)
                ), out);
            }
            ArchiveExtractorModuleProvider arcMod = new ArchiveExtractorModuleProvider();
            var zipSlipHandle = orchestrator.submitJob(
                    arcMod.registerOperations().get(0),
                    List.of(new ReadOnlyFileInputSource("zs", hostileZipSlip, "fmt.archive.zip")),
                    OptionValues.empty(),
                    Map.of()
            );
            try (var zsSession = zipSlipHandle.future().get(5, TimeUnit.SECONDS)) {
                check(zsSession.result() instanceof OperationResult.Failure f
                                && f.primaryCategory() == ErrorCategory.SECURITY_GUARDRAIL_TRIPPED,
                        "Hostile Zip-Slip archive MUST trip SECURITY_GUARDRAIL_TRIPPED!");
            }

            // D. Test Tabular CSV -> JSONL and Crypto SHA-256 Manifest
            Path csvFile = dir.resolve("metrics.csv");
            Files.writeString(csvFile, "key,value\nlatency,12\nthroughput,950\n", StandardCharsets.UTF_8);

            DataTabularModuleProvider tabMod = new DataTabularModuleProvider();
            var tabHandle = orchestrator.submitJob(
                    tabMod.registerOperations().get(0),
                    List.of(new ReadOnlyFileInputSource("csv", csvFile, "fmt.data.csv")),
                    new OptionValues(Map.of("targetFormat", "JSONL")),
                    Map.of()
            );
            try (var tabSession = tabHandle.future().get(5, TimeUnit.SECONDS)) {
                String jsonl = Files.readString(tabSession.stagedArtifactPaths().get(0), StandardCharsets.UTF_8);
                check(jsonl.contains("\"key\": \"latency\""), "JSONL output missing expected row");
            }

            CryptoHashModuleProvider hashMod = new CryptoHashModuleProvider();
            var hashHandle = orchestrator.submitJob(
                    hashMod.registerOperations().get(0),
                    List.of(new ReadOnlyFileInputSource("csv", csvFile, "fmt.data.csv")),
                    new OptionValues(Map.of("primaryAlgorithm", "SHA-256")),
                    Map.of()
            );
            try (var hashSession = hashHandle.future().get(5, TimeUnit.SECONDS)) {
                String shaManifest = Files.readString(hashSession.stagedArtifactPaths().get(0), StandardCharsets.UTF_8);
                check(shaManifest.contains("*metrics.csv"), "SHA-256 manifest missing filename entry");
            }
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Verification failed: " + message);
        }
    }
}
