package org.convertit.ui.shell.catalogue;

import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ReleaseChannel;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.InputMultiplicity;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.options.BooleanOption;
import org.convertit.sdk.api.options.EnumChoiceOption;
import org.convertit.sdk.api.options.IntRangeOption;
import org.convertit.sdk.api.options.OptionVisibility;
import org.convertit.sdk.api.options.StringPatternOption;
import org.convertit.sdk.api.options.TransientPasswordOption;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Real-time searchable Operation Catalogue engine ({@code REQ-GUI-002}, {@code FR-COR-01}, {@code FR-COR-02}).
 *
 * <p>Supports sub-millisecond filtering across categories, subcategories, keywords, input/output format IDs,
 * and module installation status without touching disk I/O on the UI thread ({@code NFR-PERF-01}).
 */
public final class OperationCatalogueService {

    private final Map<String, CatalogueOperationItem> itemsById = new ConcurrentHashMap<>();

    /** Creates an empty operation catalogue service. */
    public OperationCatalogueService() {
    }

    /** Registers or updates an operation item in the catalogue. */
    public void registerOperation(CatalogueOperationItem item) {
        Objects.requireNonNull(item, "item must not be null");
        itemsById.put(item.descriptor().operationId(), item);
    }

    /** Looks up a registered operation by its permanent ID. */
    public Optional<CatalogueOperationItem> findById(String operationId) {
        return Optional.ofNullable(itemsById.get(operationId));
    }

    /** Returns all registered operations sorted by category and title. */
    public List<CatalogueOperationItem> listAll() {
        return itemsById.values().stream()
                .sorted(Comparator.comparing((CatalogueOperationItem i) -> i.descriptor().categoryId())
                        .thenComparing(i -> i.descriptor().title()))
                .toList();
    }

    /**
     * Filters the catalogue by search query, optional category ID, optional format ID, and installed-only toggle.
     *
     * @param query               free-text search query (matches title, summary, keywords, format IDs, or operation ID)
     * @param categoryIdFilter    optional category ID filter (null or blank for all categories)
     * @param inputFormatIdFilter optional detected input format ID (e.g. from Windows Explorer context menu handoff)
     * @param installedOnly       if {@code true}, hides uninstalled/disabled modules ({@code FR-COR-02})
     * @return immutable sorted list of matching catalogue items
     */
    public List<CatalogueOperationItem> search(
            String query,
            String categoryIdFilter,
            String inputFormatIdFilter,
            boolean installedOnly
    ) {
        String normQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        String normCat = categoryIdFilter == null ? "" : categoryIdFilter.trim();
        String normFmt = inputFormatIdFilter == null ? "" : inputFormatIdFilter.trim().toLowerCase(Locale.ROOT);

        List<CatalogueOperationItem> results = new ArrayList<>();
        for (CatalogueOperationItem item : itemsById.values()) {
            if (installedOnly && !item.availabilityStatus().isImmediatelyExecutable()) {
                continue;
            }
            OperationDescriptor desc = item.descriptor();
            if (!normCat.isEmpty() && !desc.categoryId().equalsIgnoreCase(normCat)) {
                continue;
            }
            if (!normFmt.isEmpty() && desc.supportedFormats().stream()
                    .noneMatch(f -> f.inputFormatId().toLowerCase(Locale.ROOT).contains(normFmt))) {
                continue;
            }
            if (!normQuery.isEmpty() && !matchesQuery(item, normQuery)) {
                continue;
            }
            results.add(item);
        }

        results.sort(Comparator.comparing((CatalogueOperationItem i) -> i.descriptor().categoryId())
                .thenComparing(i -> i.descriptor().title()));
        return List.copyOf(results);
    }

    private static boolean matchesQuery(CatalogueOperationItem item, String normQuery) {
        OperationDescriptor d = item.descriptor();
        if (d.title().toLowerCase(Locale.ROOT).contains(normQuery)) return true;
        if (d.shortSummary().toLowerCase(Locale.ROOT).contains(normQuery)) return true;
        if (d.operationId().toLowerCase(Locale.ROOT).contains(normQuery)) return true;
        if (item.moduleDisplayName().toLowerCase(Locale.ROOT).contains(normQuery)) return true;
        for (String kw : d.searchKeywords()) {
            if (kw.toLowerCase(Locale.ROOT).contains(normQuery)) return true;
        }
        for (FormatSupportEntry fmt : d.supportedFormats()) {
            if (fmt.inputFormatId().toLowerCase(Locale.ROOT).contains(normQuery)
                    || fmt.outputFormatId().toLowerCase(Locale.ROOT).contains(normQuery)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Populates a baseline representative catalogue across the 18 product domains so the Application Shell
     * can be navigated, searched, and verified end-to-end immediately in Phase Impl-2.
     */
    public void seedDefaultCatalogueMetadata() {
        registerOperation(new CatalogueOperationItem(
                new OperationDescriptor(
                        "op.pdf.merge",
                        "org.convertit.mod.pdf.core",
                        "Merge PDF Files",
                        "Combine multiple PDF documents in custom order with optional page ranges.",
                        "cat.pdf",
                        "subcat.pdf.organize",
                        List.of("merge", "combine", "join", "binder", "pdf"),
                        InputMultiplicity.MULTI_FILE_AGGREGATE,
                        true,
                        true,
                        false,
                        List.of(new FormatSupportEntry("fmt.pdf", "fmt.pdf", SupportLevel.FULL, "")),
                        List.of(
                                new BooleanOption("preserveBookmarks", "Preserve Bookmarks",
                                        "Merge PDF outline trees into top-level chapters", true,
                                        OptionVisibility.ESSENTIAL, Optional.empty()),
                                new BooleanOption("normalizePageSizes", "Normalize Page Dimensions",
                                        "Scale mixed A4/Letter pages to match the first page", false,
                                        OptionVisibility.ADVANCED, Optional.empty())
                        )
                ),
                "PDF Core Toolkit",
                ModuleAvailabilityStatus.INSTALLED_READY,
                InstallationProfile.BASIC,
                ReleaseChannel.STABLE
        ));

        registerOperation(new CatalogueOperationItem(
                new OperationDescriptor(
                        "op.pdf.true_redact_sanitize",
                        "org.convertit.mod.pdf.security",
                        "True Content Redaction & Metadata Sanitizer",
                        "Permanently remove sensitive text glyphs, image regions, XMP metadata, and embedded JS.",
                        "cat.pdf",
                        "subcat.pdf.security",
                        List.of("redact", "sanitize", "strip", "security", "password", "pdf"),
                        InputMultiplicity.SINGLE_FILE,
                        true,
                        false,
                        true, // Irreversible/destructive content removal requires confirmation (REQ-SAF-004)
                        List.of(new FormatSupportEntry("fmt.pdf", "fmt.pdf", SupportLevel.FULL, "")),
                        List.of(
                                new StringPatternOption("redactPattern", "Text / Regex to Redact",
                                        "Exact term or pattern to purge from PDF content streams",
                                        "CONFIDENTIAL", ".+", 256, OptionVisibility.ESSENTIAL, Optional.empty()),
                                new TransientPasswordOption("pdfUnlockPassword", "PDF Unlock Password (If Encrypted)",
                                        "Held only in zeroizable char[] for this job", false,
                                        OptionVisibility.ESSENTIAL, Optional.empty()),
                                new BooleanOption("stripXmpAndJs", "Strip All XMP Metadata & JavaScript Actions",
                                        "Purges document info, XMP packets, and /JS actions", true,
                                        OptionVisibility.ADVANCED, Optional.empty())
                        )
                ),
                "PDF Security & Redaction Toolkit",
                ModuleAvailabilityStatus.INSTALLED_READY,
                InstallationProfile.PRO,
                ReleaseChannel.STABLE
        ));

        registerOperation(new CatalogueOperationItem(
                new OperationDescriptor(
                        "op.archive.extract",
                        "org.convertit.mod.archive.extractor",
                        "Universal Archive Extractor",
                        "Safely inspect and extract ZIP, 7Z, TAR, GZ, XZ, ZSTD, and RAR archives with bomb protection.",
                        "cat.archive",
                        "subcat.archive.extract",
                        List.of("extract", "unzip", "unrar", "7z", "tar", "zstd", "archive"),
                        InputMultiplicity.MULTI_FILE_BATCH,
                        true,
                        true,
                        false,
                        List.of(
                                new FormatSupportEntry("fmt.archive.zip", "fmt.folder", SupportLevel.FULL, ""),
                                new FormatSupportEntry("fmt.archive.7z", "fmt.folder", SupportLevel.FULL, ""),
                                new FormatSupportEntry("fmt.archive.rar", "fmt.folder", SupportLevel.FULL, "")
                        ),
                        List.of(
                                new StringPatternOption("includeGlob", "Include File Filter (Glob)",
                                        "Filter entries to extract (e.g. *.pdf or *)", "*", ".+", 128,
                                        OptionVisibility.ESSENTIAL, Optional.empty()),
                                new TransientPasswordOption("archivePassword", "Archive Password (Optional)",
                                        "Transient decryption password zeroized after extraction", false,
                                        OptionVisibility.ESSENTIAL, Optional.empty()),
                                new IntRangeOption("maxRatioOverride", "Max Expansion Ratio Ceiling",
                                        "Decompression bomb safety ceiling (X:1)", 100, 10, 500, 10, ":1",
                                        OptionVisibility.ADVANCED, Optional.empty())
                        )
                ),
                "Universal Archive Extractor",
                ModuleAvailabilityStatus.INSTALLED_READY,
                InstallationProfile.BASIC,
                ReleaseChannel.STABLE
        ));

        registerOperation(new CatalogueOperationItem(
                new OperationDescriptor(
                        "op.office.word_convert",
                        "org.convertit.mod.office.word",
                        "Convert Word (DOCX) to PDF / Markdown",
                        "Convert DOCX documents to PDF or AI-ready structured Markdown locally.",
                        "cat.office",
                        "subcat.office.word",
                        List.of("word", "docx", "pdf", "markdown", "convert", "ai-ready"),
                        InputMultiplicity.MULTI_FILE_BATCH,
                        true,
                        true,
                        false,
                        List.of(
                                new FormatSupportEntry("fmt.office.docx", "fmt.pdf", SupportLevel.LIMITED,
                                        "Preserves text, tables, and images; proprietary 3D SmartArt animations render flattened."),
                                new FormatSupportEntry("fmt.office.docx", "fmt.data.markdown", SupportLevel.FULL, "")
                        ),
                        List.of(
                                new EnumChoiceOption("targetFormat", "Target Output Format",
                                        "Choose output representation", "PDF",
                                        List.of(
                                                new EnumChoiceOption.ChoiceItem("PDF", "PDF Document (.pdf)", "Paginated document"),
                                                new EnumChoiceOption.ChoiceItem("MARKDOWN", "AI-Ready Markdown (.md)", "Clean structural Markdown")
                                        ),
                                        OptionVisibility.ESSENTIAL, Optional.empty())
                        )
                ),
                "Word & Rich Text Toolkit",
                ModuleAvailabilityStatus.INSTALLED_READY,
                InstallationProfile.BASIC,
                ReleaseChannel.STABLE
        ));

        registerOperation(new CatalogueOperationItem(
                new OperationDescriptor(
                        "op.sci.dicom_anonymize_and_inspect",
                        "org.convertit.mod.sci.specialist",
                        "DICOM Medical Inspector & PHI Anonymizer",
                        "Inspect DICOM tags, export image frames, or strip patient PHI tags per DICOM PS3.15.",
                        "cat.scientific",
                        "subcat.scientific.medical",
                        List.of("dicom", "dcm", "medical", "anonymize", "phi", "scientific"),
                        InputMultiplicity.MULTI_FILE_BATCH,
                        true,
                        true,
                        false,
                        List.of(new FormatSupportEntry("fmt.sci.dicom", "fmt.sci.dicom", SupportLevel.FULL, "")),
                        List.of(
                                new BooleanOption("stripPatientPhi", "Strip Patient PHI Tags (PS3.15 Basic Profile)",
                                        "Removes PatientName, PatientID, BirthDate, and Institution tags into a new copy",
                                        true, OptionVisibility.ESSENTIAL, Optional.empty())
                        )
                ),
                "Scientific, Medical & Academic Toolkit",
                ModuleAvailabilityStatus.AVAILABLE_IN_CATALOGUE,
                InstallationProfile.MASTER,
                ReleaseChannel.STABLE
        ));
    }
}
