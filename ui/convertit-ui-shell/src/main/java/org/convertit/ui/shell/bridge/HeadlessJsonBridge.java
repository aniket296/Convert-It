package org.convertit.ui.shell.bridge;

import org.convertit.core.services.detection.FormatDetectionService;
import org.convertit.core.services.orchestrator.AdaptiveResourceGovernor;
import org.convertit.core.services.orchestrator.JobOrchestratorService;
import org.convertit.core.services.security.TransientCredentialService;
import org.convertit.core.services.storage.StorageLocationsConfig;
import org.convertit.core.services.storage.ZeroHistoryConfigurationService;
import org.convertit.core.services.vfs.DecompressionBombPolicy;
import org.convertit.core.services.vfs.ReadOnlyFileInputSource;
import org.convertit.core.services.vfs.StagingAndScratchService;
import org.convertit.modules.basic.archive.ArchiveExtractorModuleProvider;
import org.convertit.modules.basic.crypto.CryptoHashModuleProvider;
import org.convertit.modules.basic.data.DataTabularModuleProvider;
import org.convertit.modules.basic.office.OfficeSheetModuleProvider;
import org.convertit.modules.basic.office.OfficeWordModuleProvider;
import org.convertit.modules.basic.pdf.PdfCoreModuleProvider;
import org.convertit.modules.master.dev.binary.BinaryInspectModuleProvider;
import org.convertit.modules.master.dev.database.DatabaseInspectModuleProvider;
import org.convertit.modules.master.dev.devtools.DevUtilitiesModuleProvider;
import org.convertit.modules.master.dev.diskimage.DiskImageModuleProvider;
import org.convertit.modules.master.specialist.beta.OptInBetaModules;
import org.convertit.modules.master.specialist.cad.Cad3dModuleProvider;
import org.convertit.modules.master.specialist.gis.GisGeospatialModuleProvider;
import org.convertit.modules.master.specialist.recovery.RecoveryCarverModuleProvider;
import org.convertit.modules.master.specialist.scientific.ScientificSpecialistModuleProvider;
import org.convertit.modules.pro.analysis.CryptoVaultModuleProvider;
import org.convertit.modules.pro.analysis.DiffDuplicateModuleProvider;
import org.convertit.modules.pro.analysis.SearchMetadataModuleProvider;
import org.convertit.modules.pro.analysis.WorkflowEngineModuleProvider;
import org.convertit.modules.pro.media.ImageCoreModuleProvider;
import org.convertit.modules.pro.media.MediaConverterModuleProvider;
import org.convertit.modules.pro.office.DataStructuredModuleProvider;
import org.convertit.modules.pro.office.OfficePresentEbookModuleProvider;
import org.convertit.modules.pro.pdf.OcrTesseractModuleProvider;
import org.convertit.modules.pro.pdf.PdfSecurityModuleProvider;
import org.convertit.packaging.installer.bootstrapper.FourProfileInstallerBootstrapper;
import org.convertit.packaging.resolver.dag.ModuleDependencyResolver;
import org.convertit.sdk.api.ConvertItModuleProvider;
import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.manifest.InstallOrigin;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.manifest.ReleaseChannel;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.options.BooleanOption;
import org.convertit.sdk.api.options.DoubleRangeOption;
import org.convertit.sdk.api.options.EnumChoiceOption;
import org.convertit.sdk.api.options.IntRangeOption;
import org.convertit.sdk.api.options.OptionDescriptor;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.options.StringPatternOption;
import org.convertit.sdk.api.options.TransientPasswordOption;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.ui.shell.ConvertItShellLauncher;
import org.convertit.ui.shell.catalogue.CatalogueOperationItem;
import org.convertit.ui.shell.catalogue.ModuleAvailabilityStatus;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Pure-JDK, zero-network NDJSON stdin/stdout RPC Bridge connecting the PySide6 desktop frontend
 * to the Java 21 Convert It backend (all 26 modules, 30 live executable operations, 4 profiles,
 * virtual-thread job orchestration, and Zero-History storage).
 */
public final class HeadlessJsonBridge implements AutoCloseable {

    private static final String APP_VERSION = "1.0.0";

    private final ConvertItShellLauncher shell;
    private final FourProfileInstallerBootstrapper bootstrapper;
    private final ZeroHistoryConfigurationService configService;
    private final StagingAndScratchService scratchService;
    private final TransientCredentialService credentialService;
    private final JobOrchestratorService orchestrator;
    private final FormatDetectionService formatDetector;
    private final String hostArch;

    private final Map<String, OperationHandler> handlersByOpId = new LinkedHashMap<>();
    private final Map<String, JobOrchestratorService.JobHandle> activeJobHandles = new ConcurrentHashMap<>();
    private final Map<String, JobOrchestratorService.CompletedJobSession> stagedSessions = new ConcurrentHashMap<>();
    private final Set<String> cancelledJobIds = ConcurrentHashMap.newKeySet();

    private volatile InstallationProfile activeProfile = InstallationProfile.PRO;
    private volatile boolean firstRun = true;
    private volatile String activeTheme = "LIGHT";
    private volatile boolean allowBetaModules = false;
    private volatile Set<String> customSelectedModules = Set.of();
    private volatile Set<String> enabledModuleIds = Set.of();

    private PrintStream protocolOut;

    public HeadlessJsonBridge() throws IOException {
        this(resolveDefaultStorageLocations());
    }

    public HeadlessJsonBridge(StorageLocationsConfig locations) throws IOException {
        Objects.requireNonNull(locations, "locations must not be null");
        this.shell = new ConvertItShellLauncher();
        this.bootstrapper = new FourProfileInstallerBootstrapper();
        this.configService = new ZeroHistoryConfigurationService(locations);
        this.scratchService = new StagingAndScratchService(locations.scratchRootPath(), DecompressionBombPolicy.defaults());
        this.credentialService = new TransientCredentialService();
        this.orchestrator = new JobOrchestratorService(
                this.scratchService,
                this.credentialService,
                AdaptiveResourceGovernor.withDefaults()
        );
        this.formatDetector = new FormatDetectionService();
        this.hostArch = detectHostArch();

        registerAll26Modules();
        loadPersistedProfileSettings();
        recomputeEnabledModules();
    }

    /** Verifies 1:1 parity between registered catalogue entries and live executable handlers. */
    public int verifyLoadedOperationsParity() {
        int catalogueCount = shell.catalogueService().listAll().size();
        int liveCount = handlersByOpId.size();
        if (catalogueCount != liveCount) {
            throw new IllegalStateException(
                    "Catalogue/handler mismatch: catalogue=" + catalogueCount + ", liveHandlers=" + liveCount
            );
        }
        return liveCount;
    }

    /**
     * Runs the blocking NDJSON stdin/stdout RPC loop until {@code shutdown} is received or stdin closes.
     * Redirects {@code System.out} to {@code System.err} so stdout carries strictly valid NDJSON lines.
     */
    public void runStdioLoop() throws IOException {
        this.protocolOut = System.out;
        System.setOut(System.err);

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String trimmed = line.trim();
                if (trimmed.isEmpty()) {
                    continue;
                }
                boolean shouldExit = handleRequestLine(trimmed);
                if (shouldExit) {
                    break;
                }
            }
        }
    }

    private boolean handleRequestLine(String rawJson) {
        Object requestId = null;
        try {
            Map<String, Object> req = MiniJson.parseObject(rawJson);
            requestId = req.get("id");
            String cmd = asString(req.get("cmd"), "");

            switch (cmd) {
                case "ping" -> handlePing(requestId);
                case "get_profiles" -> handleGetProfiles(requestId);
                case "set_profile" -> handleSetProfile(requestId, req);
                case "list_operations" -> handleListOperations(requestId);
                case "run_job" -> handleRunJob(requestId, req);
                case "cancel_job" -> handleCancelJob(requestId, req);
                case "commit_output" -> handleCommitOutput(requestId, req);
                case "discard_job" -> handleDiscardJob(requestId, req);
                case "shutdown" -> {
                    Map<String, Object> resp = new LinkedHashMap<>();
                    if (requestId != null) resp.put("id", requestId);
                    resp.put("ok", true);
                    resp.put("event", "shutdown");
                    emitJson(resp);
                    return true;
                }
                default -> emitError(requestId, "ERR_UNKNOWN_COMMAND", "Unknown command: " + cmd);
            }
        } catch (Exception ex) {
            emitError(requestId, "ERR_BRIDGE_REQUEST", ex.getMessage() == null ? ex.getClass().getSimpleName() : ex.getMessage());
        }
        return false;
    }

    private void handlePing(Object requestId) {
        Map<String, Object> resp = new LinkedHashMap<>();
        if (requestId != null) resp.put("id", requestId);
        resp.put("ok", true);
        resp.put("version", APP_VERSION);
        resp.put("firstRun", firstRun);
        resp.put("activeProfile", activeProfile.name());
        resp.put("theme", activeTheme);
        emitJson(resp);
    }

    private void handleGetProfiles(Object requestId) {
        List<Map<String, Object>> profiles = new ArrayList<>();
        profiles.add(buildProfileSummary(InstallationProfile.BASIC, "Basic",
                "Essential PDF, Word, Spreadsheet, Archive, CSV & Checksum tools."));
        profiles.add(buildProfileSummary(InstallationProfile.PRO, "Pro",
                "Basic + OCR, PDF Redaction, Images, Media, Vault Encryption, Diff & Workflows."));
        profiles.add(buildProfileSummary(InstallationProfile.MASTER, "Master",
                "All 24 stable modules including Binary, SQLite, Disk Image, CAD/3D, GIS, DICOM & Carving."));

        Map<String, Object> customProfile = new LinkedHashMap<>();
        customProfile.put("id", InstallationProfile.CUSTOMIZED.name());
        customProfile.put("name", "Customized");
        customProfile.put("description", "Pick individual modules and optionally opt into Beta codecs.");
        customProfile.put("moduleCount", customSelectedModules.isEmpty() ? enabledModuleIds.size() : customSelectedModules.size());
        customProfile.put("engineCount", 8);
        profiles.add(customProfile);

        List<Map<String, Object>> allModules = new ArrayList<>();
        for (ModuleManifest m : bootstrapper.resolver().catalogueById().values()) {
            if (m.kind() != ModuleManifest.ModuleKind.DOMAIN_MODULE) continue;
            Map<String, Object> modInfo = new LinkedHashMap<>();
            modInfo.put("moduleId", m.moduleId());
            modInfo.put("displayName", m.displayName());
            modInfo.put("channel", m.channel().name());
            modInfo.put("profiles", m.profiles().stream().map(Enum::name).sorted().toList());
            modInfo.put("enabled", enabledModuleIds.contains(m.moduleId()));
            allModules.add(modInfo);
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        if (requestId != null) resp.put("id", requestId);
        resp.put("ok", true);
        resp.put("activeProfile", activeProfile.name());
        resp.put("firstRun", firstRun);
        resp.put("theme", activeTheme);
        resp.put("allowBeta", allowBetaModules);
        resp.put("selectedModules", new ArrayList<>(enabledModuleIds));
        resp.put("profiles", profiles);
        resp.put("allModules", allModules);
        emitJson(resp);
    }

    private Map<String, Object> buildProfileSummary(InstallationProfile profile, String name, String description) {
        var res = bootstrapper.resolver().resolveForPresetProfile(profile, hostArch);
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("id", profile.name());
        item.put("name", name);
        item.put("description", description);
        item.put("moduleCount", res.orderedModulesToInstall().size());
        item.put("engineCount", res.orderedEnginesToInstall().size());
        return item;
    }

    private void handleSetProfile(Object requestId, Map<String, Object> req) throws IOException {
        String profileStr = asString(req.get("profile"), activeProfile.name()).toUpperCase(Locale.ROOT);
        InstallationProfile requestedProfile = InstallationProfile.valueOf(profileStr);

        if (req.containsKey("theme")) {
            String reqTheme = asString(req.get("theme"), activeTheme).toUpperCase(Locale.ROOT);
            if ("LIGHT".equals(reqTheme) || "DARK".equals(reqTheme)) {
                this.activeTheme = reqTheme;
            }
        }

        boolean reqAllowBeta = asBoolean(req.get("allowBeta"), this.allowBetaModules);
        List<String> selectedList = asStringList(req.get("selectedModules"));

        ModuleDependencyResolver.ResolutionResult resolved;
        if (requestedProfile == InstallationProfile.CUSTOMIZED) {
            if (selectedList.isEmpty()) {
                emitError(requestId, "ERR_EMPTY_CUSTOM_SELECTION", "Select at least one module for the Customized profile.");
                return;
            }
            Map<String, InstallOrigin> requested = new LinkedHashMap<>();
            boolean hasBeta = reqAllowBeta;
            for (String modId : selectedList) {
                requested.put(modId, InstallOrigin.USER_MANUAL);
                ModuleManifest m = bootstrapper.resolver().catalogueById().get(modId);
                if (m != null && m.channel() != ReleaseChannel.STABLE) {
                    hasBeta = true;
                }
            }
            resolved = bootstrapper.resolver().resolveCustomSelection(requested, hostArch, hasBeta);
            if (!resolved.valid()) {
                emitError(requestId, "ERR_PROFILE_RESOLUTION", String.join("; ", resolved.conflictErrors()));
                return;
            }
            this.allowBetaModules = hasBeta;
            this.customSelectedModules = Set.copyOf(selectedList);
        } else {
            resolved = bootstrapper.resolver().resolveForPresetProfile(requestedProfile, hostArch);
            if (!resolved.valid()) {
                emitError(requestId, "ERR_PROFILE_RESOLUTION", String.join("; ", resolved.conflictErrors()));
                return;
            }
            this.allowBetaModules = false;
            this.customSelectedModules = Set.of();
        }

        this.activeProfile = requestedProfile;
        this.firstRun = false;

        Set<String> resolvedIds = new LinkedHashSet<>();
        for (var unit : resolved.orderedModulesToInstall()) {
            resolvedIds.add(unit.manifest().moduleId());
        }
        this.enabledModuleIds = Set.copyOf(resolvedIds);
        persistProfileSettings();

        int enabledOpCount = (int) handlersByOpId.values().stream()
                .filter(h -> enabledModuleIds.contains(h.descriptor().moduleId()))
                .count();

        Map<String, Object> resp = new LinkedHashMap<>();
        if (requestId != null) resp.put("id", requestId);
        resp.put("ok", true);
        resp.put("activeProfile", activeProfile.name());
        resp.put("theme", activeTheme);
        resp.put("enabledModules", new ArrayList<>(enabledModuleIds));
        resp.put("operationCount", enabledOpCount);
        emitJson(resp);
    }

    private void handleListOperations(Object requestId) {
        List<Map<String, Object>> ops = new ArrayList<>();
        for (CatalogueOperationItem item : shell.catalogueService().listAll()) {
            OperationDescriptor d = item.descriptor();
            if (!enabledModuleIds.contains(d.moduleId())) {
                continue;
            }
            if (!handlersByOpId.containsKey(d.operationId())) {
                continue;
            }
            Map<String, Object> opMap = new LinkedHashMap<>();
            opMap.put("operationId", d.operationId());
            opMap.put("moduleId", d.moduleId());
            opMap.put("title", d.title());
            opMap.put("shortSummary", d.shortSummary());
            opMap.put("categoryId", d.categoryId());
            opMap.put("subcategoryId", d.subcategoryId());
            opMap.put("keywords", d.searchKeywords());
            opMap.put("multiplicity", d.multiplicity().name());
            opMap.put("requiresConfirmation", d.requiresConfirmation());

            FormatSupportEntry primaryFmt = d.supportedFormats().get(0);
            opMap.put("supportLevel", primaryFmt.supportLevel().name());
            opMap.put("limitationNote", primaryFmt.limitationDisclosure());
            opMap.put("options", serializeOptions(d.options()));
            ops.add(opMap);
        }

        Map<String, Object> resp = new LinkedHashMap<>();
        if (requestId != null) resp.put("id", requestId);
        resp.put("ok", true);
        resp.put("activeProfile", activeProfile.name());
        resp.put("operations", ops);
        emitJson(resp);
    }

    private void handleRunJob(Object requestId, Map<String, Object> req) {
        String jobId = asString(req.get("jobId"), UUID.randomUUID().toString());
        String operationId = asString(req.get("operationId"), "");
        List<String> inputPathStrings = asStringList(req.get("inputPaths"));
        Map<String, Object> rawOptions = asMap(req.get("options"));
        boolean confirmed = asBoolean(req.get("confirmed"), false);

        OperationHandler handler = handlersByOpId.get(operationId);
        if (handler == null) {
            emitError(requestId, "ERR_UNKNOWN_OPERATION", "Operation not found: " + operationId);
            return;
        }
        if (handler.descriptor().requiresConfirmation() && !confirmed) {
            emitError(requestId, "ERR_CONFIRMATION_REQUIRED",
                    "This operation requires explicit confirmation before running.");
            return;
        }
        if (inputPathStrings.isEmpty()) {
            emitError(requestId, "ERR_NO_INPUTS", "Please add at least one input file.");
            return;
        }

        List<InputSource> sources = new ArrayList<>();
        try {
            int idx = 1;
            for (String pathStr : inputPathStrings) {
                Path p = Path.of(pathStr).toAbsolutePath().normalize();
                if (!Files.isRegularFile(p)) {
                    emitError(requestId, "ERR_INPUT_NOT_FOUND", "Input file not found: " + p.getFileName());
                    return;
                }
                String fmtId = formatDetector.detectFormatId(p);
                sources.add(new ReadOnlyFileInputSource("in-" + (idx++), p, fmtId));
            }
        } catch (IOException ioEx) {
            emitError(requestId, "ERR_INPUT_READ", "Failed to read input file: " + ioEx.getMessage());
            return;
        }

        // Separate standard options from zeroizable TransientPasswordOption char[] secrets
        Map<String, Object> typedOptions = new LinkedHashMap<>();
        Map<String, char[]> transientPasswords = new LinkedHashMap<>();
        for (OptionDescriptor<?> opt : handler.descriptor().options()) {
            Object rawVal = rawOptions.get(opt.key());
            if (opt instanceof TransientPasswordOption) {
                if (rawVal != null) {
                    String s = rawVal.toString();
                    if (!s.isEmpty()) {
                        transientPasswords.put(opt.key(), s.toCharArray());
                    }
                }
                continue;
            }
            if (rawVal == null) {
                typedOptions.put(opt.key(), opt.defaultValue());
            } else if (opt instanceof BooleanOption) {
                typedOptions.put(opt.key(), asBoolean(rawVal, (Boolean) opt.defaultValue()));
            } else if (opt instanceof IntRangeOption) {
                typedOptions.put(opt.key(), asInt(rawVal, (Integer) opt.defaultValue()));
            } else if (opt instanceof DoubleRangeOption) {
                typedOptions.put(opt.key(), asDouble(rawVal, (Double) opt.defaultValue()));
            } else {
                typedOptions.put(opt.key(), rawVal.toString());
            }
        }

        // Acknowledge job acceptance immediately
        Map<String, Object> ack = new LinkedHashMap<>();
        if (requestId != null) ack.put("id", requestId);
        ack.put("ok", true);
        ack.put("jobId", jobId);
        ack.put("status", "SUBMITTED");
        emitJson(ack);

        // Execute asynchronously on Virtual Thread and stream progress + completion events
        Thread.ofVirtual().start(() -> {
            try {
                emitProgress(jobId, 10, "Validating inputs...");
                JobOrchestratorService.JobHandle handle = orchestrator.submitJob(
                        handler,
                        sources,
                        new OptionValues(typedOptions),
                        transientPasswords
                );
                activeJobHandles.put(jobId, handle);
                emitProgress(jobId, 35, "Processing locally...");

                JobOrchestratorService.CompletedJobSession session = handle.future().get();
                activeJobHandles.remove(jobId);

                if (cancelledJobIds.remove(jobId)) {
                    closeQuietly(session);
                    emitFailed(jobId, "Operation was cancelled by the user.", "");
                    return;
                }

                OperationResult result = session.result();
                if (result instanceof OperationResult.Success success) {
                    stagedSessions.put(jobId, session);
                    emitProgress(jobId, 100, "Completed.");
                    emitCompleted(jobId, session, buildSuccessSummary(success));
                } else if (result instanceof OperationResult.PartialSuccess partial) {
                    stagedSessions.put(jobId, session);
                    emitProgress(jobId, 100, "Completed with partial warnings.");
                    emitCompleted(jobId, session,
                            "Processed " + partial.succeededItemCount() + " item(s) ("
                                    + partial.failedOrSkippedItemCount() + " skipped/warning).");
                } else if (result instanceof OperationResult.Failure failure) {
                    closeQuietly(session);
                    emitFailed(jobId, failure.userMessage(), failure.remediationHint());
                }
            } catch (Exception ex) {
                activeJobHandles.remove(jobId);
                emitFailed(jobId, ex.getMessage() == null ? "Operation failed." : ex.getMessage(), "");
            } finally {
                for (char[] buf : transientPasswords.values()) {
                    Arrays.fill(buf, '\0');
                }
            }
        });
    }

    private void handleCancelJob(Object requestId, Map<String, Object> req) {
        String jobId = asString(req.get("jobId"), "");
        cancelledJobIds.add(jobId);
        JobOrchestratorService.JobHandle handle = activeJobHandles.remove(jobId);
        if (handle != null) {
            handle.cancel();
            try {
                JobOrchestratorService.CompletedJobSession finished =
                        handle.future().get(2, java.util.concurrent.TimeUnit.SECONDS);
                closeQuietly(finished);
            } catch (Exception ignored) {
            }
        }
        JobOrchestratorService.CompletedJobSession staged = stagedSessions.remove(jobId);
        closeQuietly(staged);

        Map<String, Object> resp = new LinkedHashMap<>();
        if (requestId != null) resp.put("id", requestId);
        resp.put("ok", true);
        resp.put("jobId", jobId);
        emitJson(resp);
    }

    private void handleCommitOutput(Object requestId, Map<String, Object> req) throws IOException {
        String jobId = asString(req.get("jobId"), "");
        String targetPathStr = asString(req.get("targetPath"), "");
        boolean isDirectory = asBoolean(req.get("isDirectory"), false);

        JobOrchestratorService.CompletedJobSession session = stagedSessions.remove(jobId);
        if (session == null) {
            emitError(requestId, "ERR_NO_STAGED_JOB", "No staged output found for jobId: " + jobId);
            return;
        }
        if (targetPathStr.isBlank()) {
            closeQuietly(session);
            emitError(requestId, "ERR_EMPTY_TARGET", "Target path must not be empty.");
            return;
        }

        List<String> committedPaths = new ArrayList<>();
        Path targetBase = Path.of(targetPathStr).toAbsolutePath().normalize();
        try {
            List<Path> artifacts = session.stagedArtifactPaths();
            if (!isDirectory && artifacts.size() == 1) {
                boolean explicitOverwrite = asBoolean(req.get("explicitOverwrite"), false);
                Path committed = scratchService.commitStagedArtifact(
                        artifacts.get(0),
                        targetBase,
                        !explicitOverwrite,
                        explicitOverwrite
                );
                committedPaths.add(committed.toString());
            } else {
                Files.createDirectories(targetBase);
                Path stagedRoot = session.workspace().stagedOutputDir();
                for (Path artifact : artifacts) {
                    Path rel = stagedRoot.relativize(artifact);
                    Path dest = targetBase.resolve(rel);
                    Path committed = scratchService.commitStagedArtifact(artifact, dest, true, false);
                    committedPaths.add(committed.toString());
                }
            }
        } finally {
            closeQuietly(session);
        }

        Path outputDir = isDirectory ? targetBase : targetBase.getParent();
        Map<String, Object> resp = new LinkedHashMap<>();
        if (requestId != null) resp.put("id", requestId);
        resp.put("ok", true);
        resp.put("jobId", jobId);
        resp.put("committedPaths", committedPaths);
        resp.put("outputDir", outputDir == null ? "" : outputDir.toString());
        emitJson(resp);
    }

    private void handleDiscardJob(Object requestId, Map<String, Object> req) {
        String jobId = asString(req.get("jobId"), "");
        JobOrchestratorService.CompletedJobSession session = stagedSessions.remove(jobId);
        closeQuietly(session);

        Map<String, Object> resp = new LinkedHashMap<>();
        if (requestId != null) resp.put("id", requestId);
        resp.put("ok", true);
        resp.put("jobId", jobId);
        emitJson(resp);
    }

    private void emitProgress(String jobId, int percent, String message) {
        Map<String, Object> evt = new LinkedHashMap<>();
        evt.put("event", "progress");
        evt.put("jobId", jobId);
        evt.put("percent", percent);
        evt.put("message", message);
        emitJson(evt);
    }

    private void emitCompleted(String jobId, JobOrchestratorService.CompletedJobSession session, String summary) {
        List<Path> artifacts = session.stagedArtifactPaths();
        String suggestedName = artifacts.isEmpty()
                ? "output.dat"
                : artifacts.get(0).getFileName().toString();
        Map<String, Object> evt = new LinkedHashMap<>();
        evt.put("event", "completed");
        evt.put("jobId", jobId);
        evt.put("stagedCount", artifacts.size());
        evt.put("suggestedFileName", suggestedName);
        evt.put("summary", summary);
        emitJson(evt);
    }

    private void emitFailed(String jobId, String error, String hint) {
        Map<String, Object> evt = new LinkedHashMap<>();
        evt.put("event", "failed");
        evt.put("jobId", jobId);
        evt.put("error", error == null ? "Unknown error" : error);
        evt.put("hint", hint == null ? "" : hint);
        emitJson(evt);
    }

    private void emitError(Object requestId, String code, String message) {
        Map<String, Object> resp = new LinkedHashMap<>();
        if (requestId != null) resp.put("id", requestId);
        resp.put("ok", false);
        resp.put("code", code);
        resp.put("error", message == null ? code : message);
        emitJson(resp);
    }

    private void emitJson(Map<String, Object> payload) {
        PrintStream out = this.protocolOut != null ? this.protocolOut : System.out;
        synchronized (out) {
            out.println(MiniJson.toJson(payload));
            out.flush();
        }
    }

    private List<Map<String, Object>> serializeOptions(List<OptionDescriptor<?>> options) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (OptionDescriptor<?> opt : options) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("key", opt.key());
            m.put("label", opt.label());
            m.put("helpText", opt.helpText());
            m.put("visibility", opt.visibility().name());
            m.put("defaultValue", opt.defaultValue());

            if (opt instanceof BooleanOption) {
                m.put("type", "BOOLEAN");
            } else if (opt instanceof IntRangeOption i) {
                m.put("type", "INT_RANGE");
                m.put("min", i.min());
                m.put("max", i.max());
                m.put("step", i.step());
                m.put("unit", i.unitSuffix());
            } else if (opt instanceof DoubleRangeOption d) {
                m.put("type", "DOUBLE_RANGE");
                m.put("min", d.min());
                m.put("max", d.max());
                m.put("step", d.step());
                m.put("unit", d.unitSuffix());
            } else if (opt instanceof EnumChoiceOption e) {
                m.put("type", "ENUM");
                List<Map<String, Object>> choices = new ArrayList<>();
                for (EnumChoiceOption.ChoiceItem c : e.choices()) {
                    Map<String, Object> cm = new LinkedHashMap<>();
                    cm.put("value", c.value());
                    cm.put("label", c.displayLabel());
                    cm.put("description", c.description());
                    choices.add(cm);
                }
                m.put("choices", choices);
            } else if (opt instanceof StringPatternOption s) {
                m.put("type", "STRING");
                m.put("maxLength", s.maxLength());
            } else if (opt instanceof TransientPasswordOption p) {
                m.put("type", "PASSWORD");
                m.put("required", p.confirmRetypeRequired());
                m.put("defaultValue", "");
            }
            list.add(m);
        }
        return list;
    }

    private void registerAll26Modules() {
        Map<String, ModuleManifest> manifests = bootstrapper.resolver().catalogueById();
        List<ConvertItModuleProvider> allProviders = List.of(
                new PdfCoreModuleProvider(),
                new OfficeWordModuleProvider(),
                new OfficeSheetModuleProvider(),
                new ArchiveExtractorModuleProvider(),
                new DataTabularModuleProvider(),
                new CryptoHashModuleProvider(),
                new PdfSecurityModuleProvider(),
                new OcrTesseractModuleProvider(),
                new OfficePresentEbookModuleProvider(),
                new DataStructuredModuleProvider(),
                new ImageCoreModuleProvider(),
                new MediaConverterModuleProvider(),
                new DiffDuplicateModuleProvider(),
                new CryptoVaultModuleProvider(),
                new SearchMetadataModuleProvider(),
                new WorkflowEngineModuleProvider(),
                new BinaryInspectModuleProvider(),
                new DatabaseInspectModuleProvider(),
                new DevUtilitiesModuleProvider(),
                new DiskImageModuleProvider(),
                new Cad3dModuleProvider(),
                new GisGeospatialModuleProvider(),
                new ScientificSpecialistModuleProvider(),
                new RecoveryCarverModuleProvider(),
                new OptInBetaModules.ImageRawHeicBetaModuleProvider(),
                new OptInBetaModules.OfficeLegacyOleBetaModuleProvider()
        );

        for (ConvertItModuleProvider provider : allProviders) {
            ModuleManifest manifest = manifests.get(provider.moduleId());
            if (manifest == null) continue;
            InstallationProfile minProfile = manifest.profiles().contains(InstallationProfile.BASIC)
                    ? InstallationProfile.BASIC
                    : manifest.profiles().contains(InstallationProfile.PRO)
                    ? InstallationProfile.PRO
                    : manifest.profiles().contains(InstallationProfile.MASTER)
                    ? InstallationProfile.MASTER
                    : InstallationProfile.CUSTOMIZED;
            ModuleAvailabilityStatus status = manifest.channel() == ReleaseChannel.STABLE
                    ? ModuleAvailabilityStatus.INSTALLED_READY
                    : ModuleAvailabilityStatus.AVAILABLE_IN_CATALOGUE;

            for (OperationHandler handler : provider.registerOperations()) {
                handlersByOpId.put(handler.descriptor().operationId(), handler);
                shell.catalogueService().registerOperation(new CatalogueOperationItem(
                        handler.descriptor(),
                        manifest.displayName(),
                        status,
                        minProfile,
                        manifest.channel()
                ));
            }
        }
    }

    private void loadPersistedProfileSettings() {
        Path settingsFile = configService.activeLocations().configRootPath().resolve("settings.json");
        if (!Files.isRegularFile(settingsFile)) {
            this.firstRun = true;
            this.activeProfile = InstallationProfile.PRO;
            return;
        }
        try {
            String raw = Files.readString(settingsFile, StandardCharsets.UTF_8);
            Map<String, Object> parsed = MiniJson.parseObject(raw);
            String prof = asString(parsed.get("activeProfile"), "");
            if (!prof.isBlank()) {
                this.activeProfile = InstallationProfile.valueOf(prof.toUpperCase(Locale.ROOT));
                this.firstRun = false;
            }
            String theme = asString(parsed.get("theme"), "LIGHT").toUpperCase(Locale.ROOT);
            if ("LIGHT".equals(theme) || "DARK".equals(theme)) {
                this.activeTheme = theme;
            }
            this.allowBetaModules = asBoolean(parsed.get("allowBeta"), false);
            List<String> customMods = asStringList(parsed.get("selectedModules"));
            if (!customMods.isEmpty()) {
                this.customSelectedModules = Set.copyOf(customMods);
            }
        } catch (Exception ignored) {
            this.firstRun = true;
            this.activeProfile = InstallationProfile.PRO;
        }
    }

    private void persistProfileSettings() throws IOException {
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("schemaVersion", 1);
        settings.put("activeProfile", activeProfile.name());
        settings.put("theme", activeTheme);
        settings.put("allowBeta", allowBetaModules);
        if (activeProfile == InstallationProfile.CUSTOMIZED) {
            settings.put("selectedModules", new ArrayList<>(customSelectedModules));
        }
        configService.saveGlobalSettingsJson(MiniJson.toJson(settings));
    }

    private void recomputeEnabledModules() {
        ModuleDependencyResolver.ResolutionResult res;
        if (activeProfile == InstallationProfile.CUSTOMIZED && !customSelectedModules.isEmpty()) {
            Map<String, InstallOrigin> req = new LinkedHashMap<>();
            for (String id : customSelectedModules) {
                req.put(id, InstallOrigin.USER_MANUAL);
            }
            res = bootstrapper.resolver().resolveCustomSelection(req, hostArch, allowBetaModules);
        } else {
            InstallationProfile preset = activeProfile == InstallationProfile.CUSTOMIZED
                    ? InstallationProfile.PRO
                    : activeProfile;
            res = bootstrapper.resolver().resolveForPresetProfile(preset, hostArch);
        }
        Set<String> ids = new LinkedHashSet<>();
        for (var unit : res.orderedModulesToInstall()) {
            ids.add(unit.manifest().moduleId());
        }
        this.enabledModuleIds = Set.copyOf(ids);
    }

    private static String buildSuccessSummary(OperationResult.Success success) {
        return "Completed " + success.processedItemCount() + " item(s), produced "
                + formatBytes(success.totalBytesProduced()) + " in " + success.elapsed().toMillis() + " ms.";
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.ROOT, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.ROOT, "%.2f MB", bytes / (1024.0 * 1024.0));
    }

    private static StorageLocationsConfig resolveDefaultStorageLocations() {
        String customConfig = System.getProperty("convertit.config.root");
        String customScratch = System.getProperty("convertit.scratch.root");
        if (customConfig != null && !customConfig.isBlank()) {
            Path cfg = Path.of(customConfig).toAbsolutePath().normalize();
            Path data = cfg.resolve("data");
            Path scratch = (customScratch != null && !customScratch.isBlank())
                    ? Path.of(customScratch).toAbsolutePath().normalize()
                    : cfg.resolve("Scratch");
            return new StorageLocationsConfig(1, cfg, data, scratch);
        }
        String localAppData = System.getenv("LOCALAPPDATA");
        String roamingAppData = System.getenv("APPDATA");
        if (localAppData != null && !localAppData.isBlank()) {
            Path local = Path.of(localAppData);
            Path roaming = (roamingAppData != null && !roamingAppData.isBlank()) ? Path.of(roamingAppData) : local;
            return StorageLocationsConfig.defaultForBaseDir(roaming, local);
        }
        Path tmp = Path.of(System.getProperty("java.io.tmpdir"), "ConvertItLocal");
        return new StorageLocationsConfig(1, tmp.resolve("config"), tmp.resolve("data"), tmp.resolve("Scratch"));
    }

    private static String detectHostArch() {
        String arch = System.getProperty("os.arch", "amd64").toLowerCase(Locale.ROOT);
        if (arch.contains("aarch64") || arch.contains("arm64")) return "win-arm64";
        return "win-x64";
    }

    private static void closeQuietly(JobOrchestratorService.CompletedJobSession session) {
        if (session == null) return;
        try {
            session.close();
        } catch (IOException ignored) {
        }
    }

    private static String asString(Object o, String fallback) {
        return o == null ? fallback : o.toString();
    }

    private static boolean asBoolean(Object o, boolean fallback) {
        if (o instanceof Boolean b) return b;
        if (o instanceof String s) return Boolean.parseBoolean(s);
        return fallback;
    }

    private static int asInt(Object o, int fallback) {
        if (o instanceof Number n) return n.intValue();
        if (o instanceof String s) {
            try { return Integer.parseInt(s.trim()); } catch (NumberFormatException ignored) {}
        }
        return fallback;
    }

    private static double asDouble(Object o, double fallback) {
        if (o instanceof Number n) return n.doubleValue();
        if (o instanceof String s) {
            try { return Double.parseDouble(s.trim()); } catch (NumberFormatException ignored) {}
        }
        return fallback;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object o) {
        if (o instanceof Map<?, ?> m) {
            return (Map<String, Object>) m;
        }
        return Map.of();
    }

    private static List<String> asStringList(Object o) {
        if (!(o instanceof List<?> raw)) {
            return List.of();
        }
        List<String> out = new ArrayList<>(raw.size());
        for (Object item : raw) {
            if (item != null) out.add(item.toString());
        }
        return out;
    }

    @Override
    public void close() throws IOException {
        for (JobOrchestratorService.JobHandle h : activeJobHandles.values()) {
            h.cancel();
        }
        activeJobHandles.clear();
        for (JobOrchestratorService.CompletedJobSession s : stagedSessions.values()) {
            closeQuietly(s);
        }
        stagedSessions.clear();
        orchestrator.close();
        scratchService.close();
        shell.close();
    }

    // =========================================================================================
    // Minimal Pure-JDK Recursive-Descent JSON Parser & Serializer (Zero External Dependencies)
    // =========================================================================================
    private static final class MiniJson {
        private final String src;
        private int pos;

        private MiniJson(String src) {
            this.src = src;
        }

        static Map<String, Object> parseObject(String json) {
            MiniJson p = new MiniJson(json);
            p.skipWs();
            Map<String, Object> obj = p.readObject();
            return obj;
        }

        private Object readValue() {
            skipWs();
            if (pos >= src.length()) throw new IllegalArgumentException("Unexpected end of JSON");
            char c = src.charAt(pos);
            return switch (c) {
                case '{' -> readObject();
                case '[' -> readArray();
                case '"' -> readString();
                case 't' -> readLiteral("true", Boolean.TRUE);
                case 'f' -> readLiteral("false", Boolean.FALSE);
                case 'n' -> readLiteral("null", null);
                default -> readNumber();
            };
        }

        private Map<String, Object> readObject() {
            expect('{');
            Map<String, Object> map = new LinkedHashMap<>();
            skipWs();
            if (peek('}')) {
                pos++;
                return map;
            }
            while (true) {
                skipWs();
                String key = readString();
                skipWs();
                expect(':');
                Object val = readValue();
                map.put(key, val);
                skipWs();
                if (peek('}')) {
                    pos++;
                    return map;
                }
                expect(',');
            }
        }

        private List<Object> readArray() {
            expect('[');
            List<Object> list = new ArrayList<>();
            skipWs();
            if (peek(']')) {
                pos++;
                return list;
            }
            while (true) {
                list.add(readValue());
                skipWs();
                if (peek(']')) {
                    pos++;
                    return list;
                }
                expect(',');
            }
        }

        private String readString() {
            expect('"');
            StringBuilder sb = new StringBuilder();
            while (pos < src.length()) {
                char c = src.charAt(pos++);
                if (c == '"') return sb.toString();
                if (c == '\\') {
                    if (pos >= src.length()) throw new IllegalArgumentException("Incomplete escape");
                    char esc = src.charAt(pos++);
                    switch (esc) {
                        case '"', '\\', '/' -> sb.append(esc);
                        case 'b' -> sb.append('\b');
                        case 'f' -> sb.append('\f');
                        case 'n' -> sb.append('\n');
                        case 'r' -> sb.append('\r');
                        case 't' -> sb.append('\t');
                        case 'u' -> {
                            String hex = src.substring(pos, pos + 4);
                            sb.append((char) Integer.parseInt(hex, 16));
                            pos += 4;
                        }
                        default -> throw new IllegalArgumentException("Invalid escape: \\" + esc);
                    }
                } else {
                    sb.append(c);
                }
            }
            throw new IllegalArgumentException("Unterminated JSON string");
        }

        private Object readLiteral(String lit, Object val) {
            if (!src.startsWith(lit, pos)) {
                throw new IllegalArgumentException("Expected " + lit + " at pos " + pos);
            }
            pos += lit.length();
            return val;
        }

        private Number readNumber() {
            int start = pos;
            while (pos < src.length()) {
                char c = src.charAt(pos);
                if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
                    pos++;
                } else {
                    break;
                }
            }
            String token = src.substring(start, pos);
            if (token.indexOf('.') >= 0 || token.indexOf('e') >= 0 || token.indexOf('E') >= 0) {
                return Double.parseDouble(token);
            }
            long l = Long.parseLong(token);
            if (l >= Integer.MIN_VALUE && l <= Integer.MAX_VALUE) return (int) l;
            return l;
        }

        private void skipWs() {
            while (pos < src.length() && Character.isWhitespace(src.charAt(pos))) pos++;
        }

        private boolean peek(char expected) {
            return pos < src.length() && src.charAt(pos) == expected;
        }

        private void expect(char expected) {
            if (pos >= src.length() || src.charAt(pos) != expected) {
                throw new IllegalArgumentException("Expected '" + expected + "' at pos " + pos);
            }
            pos++;
        }

        static String toJson(Object value) {
            StringBuilder sb = new StringBuilder(256);
            writeJson(sb, value);
            return sb.toString();
        }

        private static void writeJson(StringBuilder sb, Object value) {
            if (value == null) {
                sb.append("null");
            } else if (value instanceof Boolean || value instanceof Number) {
                sb.append(value);
            } else if (value instanceof String s) {
                writeString(sb, s);
            } else if (value instanceof Map<?, ?> map) {
                sb.append('{');
                boolean first = true;
                for (Map.Entry<?, ?> e : map.entrySet()) {
                    if (!first) sb.append(',');
                    first = false;
                    writeString(sb, String.valueOf(e.getKey()));
                    sb.append(':');
                    writeJson(sb, e.getValue());
                }
                sb.append('}');
            } else if (value instanceof Iterable<?> iter) {
                sb.append('[');
                boolean first = true;
                for (Object item : iter) {
                    if (!first) sb.append(',');
                    first = false;
                    writeJson(sb, item);
                }
                sb.append(']');
            } else {
                writeString(sb, String.valueOf(value));
            }
        }

        private static void writeString(StringBuilder sb, String s) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"' -> sb.append("\\\"");
                    case '\\' -> sb.append("\\\\");
                    case '\b' -> sb.append("\\b");
                    case '\f' -> sb.append("\\f");
                    case '\n' -> sb.append("\\n");
                    case '\r' -> sb.append("\\r");
                    case '\t' -> sb.append("\\t");
                    default -> {
                        if (c < 0x20) {
                            sb.append(String.format("\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                    }
                }
            }
            sb.append('"');
        }
    }
}
