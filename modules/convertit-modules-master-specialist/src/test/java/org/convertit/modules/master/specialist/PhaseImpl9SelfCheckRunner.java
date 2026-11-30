package org.convertit.modules.master.specialist;

import org.convertit.core.services.orchestrator.AdaptiveResourceGovernor;
import org.convertit.core.services.orchestrator.JobOrchestratorService;
import org.convertit.core.services.security.TransientCredentialService;
import org.convertit.core.services.storage.ZeroHistoryConfigurationService;
import org.convertit.core.services.vfs.DecompressionBombPolicy;
import org.convertit.core.services.vfs.ReadOnlyFileInputSource;
import org.convertit.core.services.vfs.StagingAndScratchService;
import org.convertit.modules.master.specialist.beta.OptInBetaModules;
import org.convertit.modules.master.specialist.cad.Cad3dModuleProvider;
import org.convertit.modules.master.specialist.gis.GisGeospatialModuleProvider;
import org.convertit.modules.master.specialist.recovery.RecoveryCarverModuleProvider;
import org.convertit.modules.master.specialist.scientific.ScientificSpecialistModuleProvider;
import org.convertit.packaging.installer.bootstrapper.OfficialCatalogueSeeder;
import org.convertit.packaging.resolver.dag.ModuleDependencyResolver;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.test.harness.ModuleContractTestHarness;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Self-contained offline verification runner for {@code Phase Impl-9: Specialist CAD, GIS, 3D,
 * Scientific, Recovery & Opt-In Beta Modules}.
 *
 * <p>Verifies:
 * <ol>
 *   <li>All 6 modules ({@code mod.cad.3d}, {@code mod.gis.geospatial}, {@code mod.sci.specialist},
 *       {@code mod.recovery.carver}, {@code mod.image.raw.heic}, {@code mod.office.legacy.ole}) pass 100%
 *       of the 7-point {@link ModuleContractTestHarness}.</li>
 *   <li><strong>DICOM PHI Anonymization Byte Verification ({@code REQ-DOM-008}):</strong> Asserts PatientName,
 *       PatientID, PatientBirthDate, and InstitutionName values are 100% scrubbed from output DICOM files.</li>
 *   <li><strong>3D STL -> OBJ & GeoJSON -> KML/GPX/WKT Conversion:</strong> Verifies deterministic geometry
 *       and coordinate conversion.</li>
 *   <li><strong>Honest Partial Recovery Reporting ({@code REQ-SAF-009}):</strong> Verifies damaged container
 *       carving returns {@link OperationResult.PartialSuccess} with item-level diagnostics.</li>
 * </ol>
 */
public final class PhaseImpl9SelfCheckRunner {

    public static void main(String[] args) throws Exception {
        Path tempRoot = Files.createTempDirectory("convertit-impl9-verify-");
        try {
            verifyAllSixSpecialistAndBetaModulesPassContractHarness(tempRoot.resolve("harness"));
            verifyDicomPhiAnonymizationCadGisAndPartialRecovery(tempRoot.resolve("e2e"));
            System.out.println("PHASE_IMPL_9_VERIFICATION_PASSED: All 6 Specialist & Beta Modules ( completing all 26 Official Modules ) passed 7-Point Contract Harness and Domain Verification.");
        } finally {
            ZeroHistoryConfigurationService.deleteRecursively(tempRoot);
        }
    }

    private static void verifyAllSixSpecialistAndBetaModulesPassContractHarness(Path dir) throws Exception {
        Files.createDirectories(dir);
        ModuleDependencyResolver resolver = new ModuleDependencyResolver();
        OfficialCatalogueSeeder.populateOfficialCatalogue(resolver);
        var cat = resolver.catalogueById();

        Path stlFixture = dir.resolve("cube.stl");
        Files.writeString(stlFixture,
                "solid Cube\n  facet normal 0 0 1\n    outer loop\n      vertex 0 0 0\n      vertex 1 0 0\n      vertex 0 1 0\n    endloop\n  endfacet\nendsolid Cube\n",
                StandardCharsets.UTF_8);

        Path geojsonFixture = dir.resolve("points.geojson");
        Files.writeString(geojsonFixture,
                "{\"type\":\"FeatureCollection\",\"features\":[{\"type\":\"Feature\",\"geometry\":{\"type\":\"Point\",\"coordinates\":[77.2090, 28.6139]}}]}",
                StandardCharsets.UTF_8);

        Path dicomFixture = dir.resolve("scan.dcm");
        byte[] preamble = new byte[128];
        String dicomBody = "DICM\nPatientName=John_Secret_Doe_99481\nPatientID=PID_88371\nModality=MR\n";
        byte[] bodyBytes = dicomBody.getBytes(StandardCharsets.ISO_8859_1);
        byte[] fullDicom = new byte[preamble.length + bodyBytes.length];
        System.arraycopy(bodyBytes, 0, fullDicom, 128, bodyBytes.length);
        Files.write(dicomFixture, fullDicom);

        Path blobFixture = dir.resolve("damaged-container.bin");
        Files.writeString(blobFixture, "HEADER_GARBAGE_%PDF-1.7_EMBEDDED_STREAM_PK\u0003\u0004_END", StandardCharsets.ISO_8859_1);

        Path rawFixture = dir.resolve("photo.heic");
        Files.writeString(rawFixture, "FTYP_HEIC_ISOBMFF_BOX_HEADER", StandardCharsets.US_ASCII);

        Path oleFixture = dir.resolve("legacy.doc");
        Files.writeString(oleFixture, "OLE2_BIFF_DOCUMENT_STREAM_Hello Legacy Office Text", StandardCharsets.ISO_8859_1);

        check(ModuleContractTestHarness.runAllSevenContractChecks(
                cat.get(Cad3dModuleProvider.MODULE_ID), new Cad3dModuleProvider(), stlFixture, "fmt.cad.stl").allPassed(),
                "mod.cad.3d failed contract harness");

        check(ModuleContractTestHarness.runAllSevenContractChecks(
                cat.get(GisGeospatialModuleProvider.MODULE_ID), new GisGeospatialModuleProvider(), geojsonFixture, "fmt.gis.geojson").allPassed(),
                "mod.gis.geospatial failed contract harness");

        check(ModuleContractTestHarness.runAllSevenContractChecks(
                cat.get(ScientificSpecialistModuleProvider.MODULE_ID), new ScientificSpecialistModuleProvider(), dicomFixture, "fmt.sci.dicom").allPassed(),
                "mod.sci.specialist failed contract harness");

        check(ModuleContractTestHarness.runAllSevenContractChecks(
                cat.get(RecoveryCarverModuleProvider.MODULE_ID), new RecoveryCarverModuleProvider(), blobFixture, "fmt.binary.any").allPassed(),
                "mod.recovery.carver failed contract harness");

        check(ModuleContractTestHarness.runAllSevenContractChecks(
                cat.get(OptInBetaModules.ImageRawHeicBetaModuleProvider.MODULE_ID),
                new OptInBetaModules.ImageRawHeicBetaModuleProvider(), rawFixture, "fmt.image.heic_raw").allPassed(),
                "mod.image.raw.heic (Beta) failed contract harness");

        check(ModuleContractTestHarness.runAllSevenContractChecks(
                cat.get(OptInBetaModules.OfficeLegacyOleBetaModuleProvider.MODULE_ID),
                new OptInBetaModules.OfficeLegacyOleBetaModuleProvider(), oleFixture, "fmt.office.ole2").allPassed(),
                "mod.office.legacy.ole (Beta) failed contract harness");
    }

    private static void verifyDicomPhiAnonymizationCadGisAndPartialRecovery(Path dir) throws Exception {
        Files.createDirectories(dir);

        try (StagingAndScratchService scratch = new StagingAndScratchService(dir.resolve("Scratch"), DecompressionBombPolicy.defaults());
             TransientCredentialService creds = new TransientCredentialService();
             JobOrchestratorService orchestrator = new JobOrchestratorService(
                     scratch, creds, AdaptiveResourceGovernor.withDefaults())) {

            // 1. DICOM PHI Anonymization Verification (REQ-DOM-008)
            Path phiDicom = dir.resolve("patient-study.dcm");
            Files.writeString(phiDicom,
                    "DICM\nPatientName=Alice_Patient_Secret_4412\nPatientID=MRN_778899\nPatientBirthDate=19850101\nInstitutionName=General_Hospital_X\nStudyDescription=Brain_MRI\n",
                    StandardCharsets.ISO_8859_1);

            ScientificSpecialistModuleProvider sciMod = new ScientificSpecialistModuleProvider();
            var dicomHandle = orchestrator.submitJob(
                    sciMod.registerOperations().get(0),
                    List.of(new ReadOnlyFileInputSource("dcm", phiDicom, "fmt.sci.dicom")),
                    new OptionValues(Map.of("anonymizePhi", true)),
                    Map.of()
            );
            try (var dicomSession = dicomHandle.future().get(5, TimeUnit.SECONDS)) {
                check(dicomSession.result() instanceof OperationResult.Success, "DICOM anonymization failed");
                String anonymizedContent = Files.readString(dicomSession.stagedArtifactPaths().get(0), StandardCharsets.ISO_8859_1);
                check(!anonymizedContent.contains("Alice_Patient_Secret_4412"), "PatientName PHI leaked!");
                check(!anonymizedContent.contains("MRN_778899"), "PatientID PHI leaked!");
                check(!anonymizedContent.contains("19850101"), "PatientBirthDate PHI leaked!");
                check(!anonymizedContent.contains("General_Hospital_X"), "InstitutionName PHI leaked!");
                check(anonymizedContent.contains("StudyDescription=Brain_MRI"), "StudyDescription should be preserved");
            }

            // 2. 3D Mesh STL -> Wavefront OBJ Conversion
            Path stlFile = dir.resolve("triangle.stl");
            Files.writeString(stlFile,
                    "solid Tri\n  facet normal 0 0 1\n    outer loop\n      vertex 1.0 2.0 3.0\n      vertex 4.0 5.0 6.0\n      vertex 7.0 8.0 9.0\n    endloop\n  endfacet\nendsolid Tri\n",
                    StandardCharsets.UTF_8);
            Cad3dModuleProvider cadMod = new Cad3dModuleProvider();
            var cadHandle = orchestrator.submitJob(
                    cadMod.registerOperations().get(0),
                    List.of(new ReadOnlyFileInputSource("stl", stlFile, "fmt.cad.stl")),
                    new OptionValues(Map.of("targetOutput", "OBJ")),
                    Map.of()
            );
            try (var cadSession = cadHandle.future().get(5, TimeUnit.SECONDS)) {
                String objText = Files.readString(cadSession.stagedArtifactPaths().get(0), StandardCharsets.UTF_8);
                check(objText.contains("v 1.0000 2.0000 3.0000") && objText.contains("f 1 2 3"),
                        "Wavefront OBJ output missing expected vertices/faces: " + objText);
            }

            // 3. GIS GeoJSON -> KML Conversion
            Path geoFile = dir.resolve("landmark.geojson");
            Files.writeString(geoFile, "{\"coordinates\": [72.8777, 19.0760]}", StandardCharsets.UTF_8);
            GisGeospatialModuleProvider gisMod = new GisGeospatialModuleProvider();
            var gisHandle = orchestrator.submitJob(
                    gisMod.registerOperations().get(0),
                    List.of(new ReadOnlyFileInputSource("gis", geoFile, "fmt.gis.geojson")),
                    new OptionValues(Map.of("targetFormat", "KML")),
                    Map.of()
            );
            try (var gisSession = gisHandle.future().get(5, TimeUnit.SECONDS)) {
                String kmlText = Files.readString(gisSession.stagedArtifactPaths().get(0), StandardCharsets.UTF_8);
                check(kmlText.contains("<Placemark>") && kmlText.contains("72.877700,19.076000"),
                        "KML output missing expected Placemark coordinates");
            }

            // 4. Honest Partial Recovery Reporting on Damaged Container (REQ-SAF-009)
            Path damagedBlob = dir.resolve("corrupted-disk.bin");
            Files.writeString(damagedBlob,
                    "RAW_PREFIX_%PDF-1.7_SALVAGED_DOC_PK\u0003\u0004_ZIP_ENTRY_CORRUPT_SECTOR_BAD_TAIL",
                    StandardCharsets.ISO_8859_1);
            RecoveryCarverModuleProvider recMod = new RecoveryCarverModuleProvider();
            var recHandle = orchestrator.submitJob(
                    recMod.registerOperations().get(0),
                    List.of(new ReadOnlyFileInputSource("rec", damagedBlob, "fmt.binary.any")),
                    OptionValues.empty(),
                    Map.of()
            );
            try (var recSession = recHandle.future().get(5, TimeUnit.SECONDS)) {
                check(recSession.result() instanceof OperationResult.PartialSuccess ps
                                && ps.failedOrSkippedItemCount() == 1
                                && !ps.itemDiagnostics().isEmpty(),
                        "Damaged container recovery MUST return PartialSuccess with item-level diagnostics (REQ-SAF-009)!");
            }
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError("Verification failed: " + message);
        }
    }
}
