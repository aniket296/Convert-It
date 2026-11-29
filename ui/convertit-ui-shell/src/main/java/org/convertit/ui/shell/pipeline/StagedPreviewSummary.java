package org.convertit.ui.shell.pipeline;

import org.convertit.sdk.api.result.OperationResult;

import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Read-only preview model displayed in Stage 7 (Preview & Inspect, {@code REQ-GUI-004}, {@code FR-COR-06})
 * before the user commits staged files to their final destination in Stage 8.
 *
 * @param stagedArtifactNames relative filenames staged in {@code job-<uuid>/staged-output/}
 * @param operationResult     structured result (Success or PartialSuccess with item-level diagnostics)
 * @param previewTextSnippet  read-only text/table/structure preview snippet
 * @param extractedMetadata   key-value metadata summary inspected from the staged artifact
 */
public record StagedPreviewSummary(
        List<String> stagedArtifactNames,
        OperationResult operationResult,
        String previewTextSnippet,
        Map<String, String> extractedMetadata
) {
    public StagedPreviewSummary {
        Objects.requireNonNull(stagedArtifactNames, "stagedArtifactNames must not be null");
        stagedArtifactNames = List.copyOf(stagedArtifactNames);
        Objects.requireNonNull(operationResult, "operationResult must not be null");
        previewTextSnippet = previewTextSnippet == null ? "" : previewTextSnippet;
        extractedMetadata = extractedMetadata == null ? Map.of() : Map.copyOf(extractedMetadata);
    }
}
