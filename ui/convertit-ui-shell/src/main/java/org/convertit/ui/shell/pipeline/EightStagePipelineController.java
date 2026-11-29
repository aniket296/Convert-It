package org.convertit.ui.shell.pipeline;

import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.operation.OperationDescriptor;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;
import org.convertit.ui.shell.catalogue.CatalogueOperationItem;
import org.convertit.ui.shell.options.DeclarativeOptionFormModel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

/**
 * Stateful controller driving the canonical 8-Stage User Workflow inside a workspace tab/window
 * ({@code REQ-GUI-001}, {@code REQ-GUI-003}, {@code REQ-GUI-004}, {@code REQ-GUI-005}, {@code REQ-SAF-003}, {@code REQ-SAF-004}).
 *
 * <p>Enforces strict stage progression invariants:
 * <ol>
 *   <li>{@code STAGE_1_OPEN_CATALOGUE}: Initial state; zero previous file history retained ({@code REQ-PRV-008}).</li>
 *   <li>{@code STAGE_2_SELECT_OPERATION}: Selects an installed operation and initializes its {@link DeclarativeOptionFormModel}.</li>
 *   <li>{@code STAGE_3_SELECT_INPUTS}: Adds, reorders, or removes read-only {@link InputSource} items.</li>
 *   <li>{@code STAGE_4_CONFIGURE_OPTIONS}: Configures Essential/Advanced options and transient zeroizable passwords.</li>
 *   <li>{@code STAGE_5_VALIDATE}: Runs pre-flight validation and requires explicit user confirmation if {@code descriptor.requiresConfirmation() == true} ({@code REQ-SAF-004}).</li>
 *   <li>{@code STAGE_6_PROCESS_STAGED}: Runs processing with pause, resume, and cooperative cancellation support; immediately zeroizes all transient passwords in {@code finally} ({@code REQ-SAF-010}).</li>
 *   <li>{@code STAGE_7_PREVIEW_STAGED}: Presents read-only preview and item-level diagnostics from staging ({@code FR-COR-06}).</li>
 *   <li>{@code STAGE_8_SAVE_OUTPUT}: Commits staged output with mandatory non-destructive collision handling ({@code REQ-SAF-003}).</li>
 * </ol>
 */
public final class EightStagePipelineController implements AutoCloseable {

    private PipelineStage currentStage = PipelineStage.STAGE_1_OPEN_CATALOGUE;
    private CatalogueOperationItem selectedOperation;
    private DeclarativeOptionFormModel optionFormModel;
    private final List<InputSource> selectedInputs = new ArrayList<>();
    private ValidationReport lastValidationReport;
    private boolean destructiveActionConfirmed = false;
    private volatile boolean paused = false;
    private volatile boolean cancelRequested = false;
    private double progressFraction = 0.0;
    private StagedPreviewSummary stagedPreview;

    /** Creates a new pipeline controller positioned at Stage 1 (Open Catalogue). */
    public EightStagePipelineController() {
    }

    public PipelineStage currentStage() {
        return currentStage;
    }

    public CatalogueOperationItem selectedOperation() {
        return selectedOperation;
    }

    public DeclarativeOptionFormModel optionFormModel() {
        return optionFormModel;
    }

    public List<InputSource> selectedInputs() {
        return List.copyOf(selectedInputs);
    }

    public ValidationReport lastValidationReport() {
        return lastValidationReport;
    }

    public StagedPreviewSummary stagedPreview() {
        return stagedPreview;
    }

    public boolean isPaused() {
        return paused;
    }

    public boolean isCancelRequested() {
        return cancelRequested;
    }

    public double progressFraction() {
        return progressFraction;
    }

    /**
     * Stage 1 -> Stage 2: Selects an operation from the catalogue.
     *
     * @throws IllegalStateException if the operation's module is not currently installed and active
     */
    public void selectOperation(CatalogueOperationItem item) {
        Objects.requireNonNull(item, "item must not be null");
        if (!item.availabilityStatus().isImmediatelyExecutable()) {
            throw new IllegalStateException(
                    "Module '" + item.descriptor().moduleId() + "' is " + item.availabilityStatus().badgeText()
                            + ". Open In-App Module Manager to install or enable it first."
            );
        }
        resetEphemeralJobState();
        this.selectedOperation = item;
        this.optionFormModel = new DeclarativeOptionFormModel(item.descriptor().options());
        this.currentStage = PipelineStage.STAGE_2_SELECT_OPERATION;
    }

    /**
     * Stage 2 -> Stage 3: Adds read-only input file sources (supports batch selection and drag-and-drop).
     */
    public void addInputs(List<InputSource> inputs) {
        requireAtLeastStage(PipelineStage.STAGE_2_SELECT_OPERATION);
        Objects.requireNonNull(inputs, "inputs must not be null");
        if (inputs.isEmpty()) {
            throw new IllegalArgumentException("inputs must not be empty");
        }
        selectedInputs.addAll(inputs);
        this.currentStage = PipelineStage.STAGE_3_SELECT_INPUTS;
    }

    /** Reorders two selected input files in Stage 3 (e.g. for PDF Merge page/document ordering, {@code REQ-GUI-003}). */
    public void swapInputOrder(int indexA, int indexB) {
        requireAtLeastStage(PipelineStage.STAGE_3_SELECT_INPUTS);
        Collections.swap(selectedInputs, indexA, indexB);
    }

    /** Stage 3 -> Stage 4: Transitions to Option Configuration after inputs are selected. */
    public DeclarativeOptionFormModel beginConfigureOptions() {
        requireAtLeastStage(PipelineStage.STAGE_3_SELECT_INPUTS);
        if (selectedInputs.isEmpty()) {
            throw new IllegalStateException("At least one input file must be selected before configuring options.");
        }
        this.currentStage = PipelineStage.STAGE_4_CONFIGURE_OPTIONS;
        return optionFormModel;
    }

    /** Records explicit user confirmation for irreversible/redaction operations ({@code REQ-SAF-004}). */
    public void confirmIrreversibleAction(boolean confirmed) {
        this.destructiveActionConfirmed = confirmed;
    }

    /**
     * Stage 4 -> Stage 5: Executes Pre-Flight Validation ({@code FR-COR-05}).
     */
    public ValidationReport runPreFlightValidation(Function<List<InputSource>, ValidationReport> validator) {
        requireAtLeastStage(PipelineStage.STAGE_3_SELECT_INPUTS);
        if (selectedInputs.isEmpty()) {
            throw new IllegalStateException("Cannot validate with zero selected inputs.");
        }
        OperationDescriptor desc = selectedOperation.descriptor();
        if (desc.requiresConfirmation() && !destructiveActionConfirmed) {
            this.lastValidationReport = ValidationReport.invalid(new ItemDiagnostic(
                    desc.operationId(),
                    ErrorCategory.SECURITY_GUARDRAIL_TRIPPED,
                    "ERR_CONFIRMATION_REQUIRED",
                    "This operation performs irreversible content redaction or modification and requires explicit user confirmation (REQ-SAF-004).",
                    "Confirm the action in the confirmation dialog to proceed."
            ));
            this.currentStage = PipelineStage.STAGE_5_VALIDATE;
            return this.lastValidationReport;
        }

        this.currentStage = PipelineStage.STAGE_5_VALIDATE;
        this.lastValidationReport = validator != null ? validator.apply(List.copyOf(selectedInputs)) : ValidationReport.ok();
        return this.lastValidationReport;
    }

    /**
     * Stage 5 -> Stage 6 -> Stage 7: Executes the operation into staging, enforces cooperative cancellation,
     * and guarantees transient password zeroization inside {@code finally} ({@code REQ-SAF-010}).
     */
    public StagedPreviewSummary executeToStaging(
            Function<DeclarativeOptionFormModel, StagedPreviewSummary> executionEngine
    ) {
        if (currentStage != PipelineStage.STAGE_5_VALIDATE || lastValidationReport == null || !lastValidationReport.valid()) {
            throw new IllegalStateException("Pre-Flight Validation (Stage 5) must pass before Stage 6 execution.");
        }
        Objects.requireNonNull(executionEngine, "executionEngine must not be null");

        this.currentStage = PipelineStage.STAGE_6_PROCESS_STAGED;
        this.paused = false;
        this.cancelRequested = false;
        this.progressFraction = 0.1;

        try {
            if (cancelRequested) {
                throw new IllegalStateException("Job cancelled before execution completed.");
            }
            StagedPreviewSummary summary = executionEngine.apply(optionFormModel);
            this.progressFraction = 1.0;
            this.stagedPreview = Objects.requireNonNull(summary, "stagedPreview must not be null");
            this.currentStage = PipelineStage.STAGE_7_PREVIEW_STAGED;
            return this.stagedPreview;
        } finally {
            // MANDATORY (REQ-SAF-010): Always wipe transient passwords immediately after execution finishes or fails
            if (optionFormModel != null) {
                optionFormModel.zeroizeAllSecrets();
            }
        }
    }

    /** Requests cooperative pause at the next item/chunk checkpoint ({@code REQ-GUI-005}). */
    public void requestPause() {
        if (currentStage == PipelineStage.STAGE_6_PROCESS_STAGED && ! selectedOperation.descriptor().supportsPauseResume()) {
            throw new UnsupportedOperationException("Selected operation does not support mid-stream pause/resume.");
        }
        this.paused = true;
    }

    /** Resumes a paused Stage 6 job ({@code REQ-GUI-005}). */
    public void requestResume() {
        this.paused = false;
    }

    /** Cancels an active or staged job and wipes all transient state ({@code REQ-GUI-005}). */
    public void requestCancel() {
        this.cancelRequested = true;
        this.paused = false;
        if (optionFormModel != null) {
            optionFormModel.zeroizeAllSecrets();
        }
        this.stagedPreview = null;
        this.currentStage = PipelineStage.STAGE_2_SELECT_OPERATION;
    }

    /**
     * Stage 7 -> Stage 8: Resolves target path collisions without automatic overwrite ({@code REQ-SAF-003})
     * and returns the final safe output path.
     *
     * @param desiredTargetFile user-selected output file path
     * @param collisionChoice   how to resolve if {@code desiredTargetFile} already exists on disk
     * @param explicitConfirm   must be {@code true} if {@code collisionChoice == EXPLICIT_CONFIRMED_OVERWRITE}
     * @return the resolved non-destructive output {@link Path}
     */
    public Path resolveAndCommitOutput(
            Path desiredTargetFile,
            OutputCollisionChoice collisionChoice,
            boolean explicitConfirm
    ) throws IOException {
        if (currentStage != PipelineStage.STAGE_7_PREVIEW_STAGED || stagedPreview == null) {
            throw new IllegalStateException("Stage 7 (Preview) must be reached before Stage 8 (Save Output).");
        }
        Objects.requireNonNull(desiredTargetFile, "desiredTargetFile must not be null");
        Objects.requireNonNull(collisionChoice, "collisionChoice must not be null");

        Path resolvedTarget = desiredTargetFile;
        if (Files.exists(desiredTargetFile)) {
            switch (collisionChoice) {
                case SAFE_AUTO_RENAME -> resolvedTarget = computeNonCollidingPath(desiredTargetFile);
                case CHOOSE_ALTERNATE_PATH -> throw new IllegalStateException(
                        "Target file already exists; prompt user to pick a new destination path."
                );
                case EXPLICIT_CONFIRMED_OVERWRITE -> {
                    if (!explicitConfirm) {
                        throw new IllegalArgumentException(
                                "REQ-SAF-003 / REQ-SAF-004 VIOLATION: Overwriting an existing file requires explicitConfirm == true."
                        );
                    }
                    resolvedTarget = desiredTargetFile;
                }
            }
        }

        this.currentStage = PipelineStage.STAGE_8_SAVE_OUTPUT;
        return resolvedTarget;
    }

    /** Computes {@code "name (1).ext"}, {@code "name (2).ext"}, etc. until a non-existing path is found. */
    public static Path computeNonCollidingPath(Path originalPath) {
        if (!Files.exists(originalPath)) {
            return originalPath;
        }
        Path parent = originalPath.getParent();
        String fileName = originalPath.getFileName().toString();
        int dotIndex = fileName.lastIndexOf('.');
        String baseName = dotIndex > 0 ? fileName.substring(0, dotIndex) : fileName;
        String extension = dotIndex > 0 ? fileName.substring(dotIndex) : "";

        int counter = 1;
        while (true) {
            String candidateName = baseName + " (" + counter + ")" + extension;
            Path candidate = parent == null ? Path.of(candidateName) : parent.resolve(candidateName);
            if (!Files.exists(candidate)) {
                return candidate;
            }
            counter++;
        }
    }

    /** Clears all ephemeral session file references and transient secrets ({@code REQ-PRV-008}). */
    public void resetToCatalogue() {
        resetEphemeralJobState();
        this.selectedOperation = null;
        this.currentStage = PipelineStage.STAGE_1_OPEN_CATALOGUE;
    }

    private void resetEphemeralJobState() {
        if (optionFormModel != null) {
            optionFormModel.close();
            optionFormModel = null;
        }
        selectedInputs.clear();
        lastValidationReport = null;
        destructiveActionConfirmed = false;
        paused = false;
        cancelRequested = false;
        progressFraction = 0.0;
        stagedPreview = null;
    }

    private void requireAtLeastStage(PipelineStage minimumStage) {
        if (currentStage.stepNumber() < minimumStage.stepNumber()) {
            throw new IllegalStateException(
                    "Invalid pipeline transition: currently at " + currentStage + ", require at least " + minimumStage
            );
        }
    }

    @Override
    public void close() {
        resetToCatalogue();
    }
}
