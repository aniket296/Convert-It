package org.convertit.ui.shell.pipeline;

/**
 * The canonical 8-Stage User Workflow mandated by {@code REQ-GUI-001} and {@code FR-COR-03}:
 * {@code Open application -> Select operation -> Select files/folders -> Configure options ->
 * Validate -> Process -> Preview -> Save output}.
 */
public enum PipelineStage {
    /** Stage 1: Application opened & workspace ready at the Operation Catalogue. */
    STAGE_1_OPEN_CATALOGUE(1, "Open Application"),

    /** Stage 2: User selects an operation from the searchable catalogue. */
    STAGE_2_SELECT_OPERATION(2, "Select Operation"),

    /** Stage 3: User selects or drags input files/folders and reorders or filters them. */
    STAGE_3_SELECT_INPUTS(3, "Select Files / Folders"),

    /** Stage 4: User configures Essential or Advanced operation options (and optional transient password). */
    STAGE_4_CONFIGURE_OPTIONS(4, "Configure Options"),

    /** Stage 5: Pre-Flight Validation verifies magic bytes, staging disk space, and support levels. */
    STAGE_5_VALIDATE(5, "Pre-Flight Validate"),

    /** Stage 6: Staged execution with live progress, pause/resume, and cooperative cancellation. */
    STAGE_6_PROCESS_STAGED(6, "Process (Staged)"),

    /** Stage 7: Read-only preview and metadata/diagnostic inspection of staged output artifacts. */
    STAGE_7_PREVIEW_STAGED(7, "Preview & Inspect"),

    /** Stage 8: Commit staged artifacts to user-chosen destination with collision protection. */
    STAGE_8_SAVE_OUTPUT(8, "Save Output");

    private final int stepNumber;
    private final String title;

    PipelineStage(int stepNumber, String title) {
        this.stepNumber = stepNumber;
        this.title = title;
    }

    public int stepNumber() {
        return stepNumber;
    }

    public String title() {
        return title;
    }
}
