package org.convertit.packaging.installer.bootstrapper;

import org.convertit.packaging.resolver.dag.ModuleDependencyResolver;
import org.convertit.sdk.api.manifest.ExecutionMode;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ModuleCapabilities;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.manifest.ReleaseChannel;

import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Seeds the complete official catalogue of 8 Shared Processing Engines and 26 Domain Modules
 * specified in {@code Document 6: Module Dependency and Compatibility Matrix}.
 *
 * <p>Guarantees:
 * <ul>
 *   <li>{@code BASIC} Profile resolves to 6 Core Stable Modules + 4 Shared Engines.</li>
 *   <li>{@code PRO} Profile resolves to 16 Stable Modules + 7 Shared Engines.</li>
 *   <li>{@code MASTER} Profile resolves to 24 Stable Modules + 8 Shared Engines.</li>
 *   <li>2 Opt-In {@code BETA} Modules ({@code mod.image.raw.heic} and {@code mod.office.legacy.ole})
 *       are never selected by {@code BASIC}, {@code PRO}, or {@code MASTER} ({@code REQ-INS-002}).</li>
 * </ul>
 */
public final class OfficialCatalogueSeeder {

    private OfficialCatalogueSeeder() {
    }

    /** Populates all 8 Shared Engines and 26 Official Domain Modules into {@code resolver}. */
    public static void populateOfficialCatalogue(ModuleDependencyResolver resolver) {
        Objects.requireNonNull(resolver, "resolver must not be null");

        Set<String> bothArch = Set.of("win-x64", "win-arm64");
        Set<InstallationProfile> pBasic = Set.of(InstallationProfile.BASIC, InstallationProfile.PRO, InstallationProfile.MASTER);
        Set<InstallationProfile> pPro = Set.of(InstallationProfile.PRO, InstallationProfile.MASTER);
        Set<InstallationProfile> pMaster = Set.of(InstallationProfile.MASTER);

        ModuleCapabilities inProcCaps = new ModuleCapabilities(true, true, true, false, false, 512);
        ModuleCapabilities isoCaps = new ModuleCapabilities(true, true, true, true, true, 1024);

        // --- 1. Eight Shared Processing Engines (Doc 6 Section 2) ---
        resolver.registerCatalogueManifest(engine("org.convertit.engine.pdf", "PDF & Vector Rendering Engine",
                ExecutionMode.IN_PROCESS_JVM, bothArch, pBasic, inProcCaps, 15_000_000L));
        resolver.registerCatalogueManifest(engine("org.convertit.engine.office", "Office & OpenDocument Engine",
                ExecutionMode.IN_PROCESS_JVM, bothArch, pBasic, inProcCaps, 20_000_000L));
        resolver.registerCatalogueManifest(engine("org.convertit.engine.crypto", "Cryptography & Hashing Engine",
                ExecutionMode.IN_PROCESS_JVM, bothArch, pBasic, inProcCaps, 10_000_000L));
        resolver.registerCatalogueManifest(engine("org.convertit.engine.archive.native", "Universal Archive & Container Worker",
                ExecutionMode.ISOLATED_PROCESS, bothArch, pBasic, isoCaps, 8_000_000L));
        resolver.registerCatalogueManifest(engine("org.convertit.engine.image", "Raster, Vector & Metadata Image Engine",
                ExecutionMode.IN_PROCESS_JVM, bothArch, pPro, inProcCaps, 16_000_000L));
        resolver.registerCatalogueManifest(engine("org.convertit.engine.media.native", "Audio/Video FFmpeg Worker Engine",
                ExecutionMode.ISOLATED_PROCESS, bothArch, pPro, isoCaps, 65_000_000L));
        resolver.registerCatalogueManifest(engine("org.convertit.engine.ocr.native", "Classical Tesseract OCR Worker Engine",
                ExecutionMode.ISOLATED_PROCESS, bothArch, pPro, isoCaps, 35_000_000L));
        resolver.registerCatalogueManifest(engine("org.convertit.engine.sqlite", "Embedded Relational & Columnar DB Engine",
                ExecutionMode.ISOLATED_PROCESS, bothArch, pMaster, isoCaps, 42_000_000L));

        // --- 2. Six BASIC Profile Domain Modules (Doc 6 Section 3) ---
        resolver.registerCatalogueManifest(mod("org.convertit.mod.pdf.core", "PDF Core Toolkit",
                ReleaseChannel.STABLE, pBasic, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 2_200_000L,
                List.of("org.convertit.engine.pdf"), List.of(), List.of("org.convertit.mod.ocr.tesseract")));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.office.word", "Word & Rich Text Toolkit",
                ReleaseChannel.STABLE, pBasic, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 2_100_000L,
                List.of("org.convertit.engine.office", "org.convertit.engine.pdf"), List.of(), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.data.tabular", "Tabular & Text Data Transformer",
                ReleaseChannel.STABLE, pBasic, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 1_500_000L,
                List.of(), List.of(), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.office.sheet", "Spreadsheet Toolkit",
                ReleaseChannel.STABLE, pBasic, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 2_300_000L,
                List.of("org.convertit.engine.office"), List.of("org.convertit.mod.data.tabular"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.archive.extractor", "Universal Archive Extractor & Creator",
                ReleaseChannel.STABLE, pBasic, ExecutionMode.ISOLATED_PROCESS, isoCaps, 2_500_000L,
                List.of("org.convertit.engine.archive.native", "org.convertit.engine.crypto"), List.of(),
                List.of("org.convertit.mod.recovery.carver")));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.crypto.hash", "Checksum, Hashing & Manifest Verifier",
                ReleaseChannel.STABLE, pBasic, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 1_400_000L,
                List.of("org.convertit.engine.crypto"), List.of(), List.of()));

        // --- 3. Ten Additional PRO Profile Domain Modules (16 cumulative) ---
        resolver.registerCatalogueManifest(mod("org.convertit.mod.pdf.security", "PDF Security, True Redaction & PDF/A",
                ReleaseChannel.STABLE, pPro, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 2_400_000L,
                List.of("org.convertit.engine.pdf", "org.convertit.engine.crypto"),
                List.of("org.convertit.mod.pdf.core"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.office.present.ebook", "Presentations & eBooks Toolkit",
                ReleaseChannel.STABLE, pPro, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 2_600_000L,
                List.of("org.convertit.engine.office", "org.convertit.engine.pdf"), List.of(), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.data.structured", "Structured Data & AI-Ready Corpus Exporter",
                ReleaseChannel.STABLE, pPro, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 3_100_000L,
                List.of("org.convertit.engine.office", "org.convertit.engine.pdf"),
                List.of("org.convertit.mod.data.tabular"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.image.core", "Batch Image Converter, Resizer & EXIF Sanitizer",
                ReleaseChannel.STABLE, pPro, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 3_200_000L,
                List.of("org.convertit.engine.image"), List.of(), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.ocr.tesseract", "Offline Classical OCR Toolkit",
                ReleaseChannel.STABLE, pPro, ExecutionMode.ISOLATED_PROCESS, isoCaps, 2_500_000L,
                List.of("org.convertit.engine.ocr.native", "org.convertit.engine.pdf", "org.convertit.engine.image"),
                List.of("org.convertit.mod.pdf.core"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.media.converter", "Audio & Video Transcoder & Remuxer",
                ReleaseChannel.STABLE, pPro, ExecutionMode.ISOLATED_PROCESS, isoCaps, 2_800_000L,
                List.of("org.convertit.engine.media.native"), List.of(), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.diff.duplicate", "File Comparison & Cryptographic Duplicate Finder",
                ReleaseChannel.STABLE, pPro, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 2_400_000L,
                List.of("org.convertit.engine.crypto", "org.convertit.engine.pdf"),
                List.of("org.convertit.mod.data.tabular"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.crypto.vault", "Authenticated File Encryption & Container Tool",
                ReleaseChannel.STABLE, pPro, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 1_800_000L,
                List.of("org.convertit.engine.crypto"), List.of("org.convertit.mod.crypto.hash"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.workflow.engine", "Visual DAG Workflow Pipeline Builder",
                ReleaseChannel.STABLE, pPro, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 2_600_000L,
                List.of(), List.of(), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.search.metadata", "Ephemeral In-Session Content Search & Metadata Analyzer",
                ReleaseChannel.STABLE, pPro, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 7_200_000L,
                List.of("org.convertit.engine.pdf", "org.convertit.engine.office", "org.convertit.engine.image"),
                List.of(), List.of()));

        // --- 4. Eight Additional MASTER Profile Domain Modules (24 cumulative Stable modules) ---
        resolver.registerCatalogueManifest(mod("org.convertit.mod.archive.diskimage", "Installer & Disk Image Payload Extractor",
                ReleaseChannel.STABLE, pMaster, ExecutionMode.ISOLATED_PROCESS, isoCaps, 3_400_000L,
                List.of("org.convertit.engine.archive.native"), List.of("org.convertit.mod.archive.extractor"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.dev.utilities", "Developer Workbench & JWT/X.509 Inspector",
                ReleaseChannel.STABLE, pMaster, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 3_200_000L,
                List.of("org.convertit.engine.crypto"), List.of("org.convertit.mod.data.structured"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.binary.inspect", "Static Executable & Binary Inspector (PE/ELF/Mach-O)",
                ReleaseChannel.STABLE, pMaster, ExecutionMode.ISOLATED_PROCESS, isoCaps, 3_600_000L,
                List.of("org.convertit.engine.crypto"), List.of(), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.db.inspect", "Database & Columnar Analyzer (SQLite/DuckDB/Parquet/Access)",
                ReleaseChannel.STABLE, pMaster, ExecutionMode.ISOLATED_PROCESS, isoCaps, 3_800_000L,
                List.of("org.convertit.engine.sqlite"), List.of("org.convertit.mod.data.tabular"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.cad.3d", "CAD & 3D Mesh Inspector & Converter (STL/OBJ/PLY/GLB/DXF)",
                ReleaseChannel.STABLE, pMaster, ExecutionMode.ISOLATED_PROCESS, isoCaps, 8_200_000L,
                List.of("org.convertit.engine.pdf", "org.convertit.engine.image"), List.of(), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.gis.geospatial", "GIS & Geospatial Converter (GeoJSON/KML/GPX/Shapefile)",
                ReleaseChannel.STABLE, pMaster, ExecutionMode.IN_PROCESS_JVM, inProcCaps, 12_500_000L,
                List.of("org.convertit.engine.archive.native"), List.of("org.convertit.mod.data.tabular"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.sci.specialist", "Scientific, Medical & Academic Toolkit (DICOM/FITS/NetCDF/BibTeX)",
                ReleaseChannel.STABLE, pMaster, ExecutionMode.ISOLATED_PROCESS, isoCaps, 18_400_000L,
                List.of("org.convertit.engine.image"), List.of("org.convertit.mod.data.tabular"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.recovery.carver", "Corrupt Container Repair & Signature File Carver",
                ReleaseChannel.STABLE, pMaster, ExecutionMode.ISOLATED_PROCESS, isoCaps, 3_500_000L,
                List.of("org.convertit.engine.archive.native", "org.convertit.engine.pdf"), List.of(), List.of()));

        // --- 5. Two Opt-In BETA Modules (Never auto-selected in Basic/Pro/Master per REQ-INS-002) ---
        resolver.registerCatalogueManifest(mod("org.convertit.mod.image.raw.heic", "Camera RAW & HEIC/AVIF Extended Codec Pack",
                ReleaseChannel.BETA, Set.of(), ExecutionMode.ISOLATED_PROCESS, isoCaps, 19_000_000L,
                List.of("org.convertit.engine.image"), List.of("org.convertit.mod.image.core"), List.of()));

        resolver.registerCatalogueManifest(mod("org.convertit.mod.office.legacy.ole", "Legacy Office Binary Deep Extractor (.doc/.xls/.ppt)",
                ReleaseChannel.BETA, Set.of(), ExecutionMode.ISOLATED_PROCESS, isoCaps, 4_200_000L,
                List.of("org.convertit.engine.office"), List.of("org.convertit.mod.office.word"), List.of()));
    }

    private static ModuleManifest engine(
            String id,
            String name,
            ExecutionMode mode,
            Set<String> arch,
            Set<InstallationProfile> profiles,
            ModuleCapabilities caps,
            long sizeBytes
    ) {
        return new ModuleManifest(
                id,
                ModuleManifest.ModuleKind.SHARED_ENGINE,
                name,
                name,
                "1.0.0",
                ReleaseChannel.STABLE,
                "Apache-2.0",
                "Convert It Official",
                "[1.0.0, 2.0.0)",
                arch,
                profiles,
                mode,
                id + ".EngineProvider",
                List.of(),
                List.of(),
                List.of(),
                Set.of(),
                caps,
                sizeBytes
        );
    }

    private static ModuleManifest mod(
            String id,
            String name,
            ReleaseChannel channel,
            Set<InstallationProfile> profiles,
            ExecutionMode mode,
            ModuleCapabilities caps,
            long sizeBytes,
            List<String> reqEngines,
            List<String> reqMods,
            List<String> optMods
    ) {
        return new ModuleManifest(
                id,
                ModuleManifest.ModuleKind.DOMAIN_MODULE,
                name,
                name,
                channel == ReleaseChannel.BETA ? "1.0.0-beta.1" : "1.0.0",
                channel,
                "Apache-2.0",
                "Convert It Official",
                "[1.0.0, 2.0.0)",
                Set.of("win-x64", "win-arm64"),
                profiles,
                mode,
                id + ".ModuleProvider",
                reqEngines.stream().map(e -> new ModuleManifest.DependencyRef(e, "[1.0.0, 2.0.0)")).toList(),
                reqMods.stream().map(m -> new ModuleManifest.DependencyRef(m, "[1.0.0, 2.0.0)")).toList(),
                optMods.stream().map(o -> new ModuleManifest.DependencyRef(o, "[1.0.0, 2.0.0)")).toList(),
                Set.of(),
                caps,
                sizeBytes
        );
    }
}
