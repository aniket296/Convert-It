package org.convertit.ui.shell.window;

import org.convertit.ui.shell.catalogue.OperationCatalogueService;
import org.convertit.ui.shell.pipeline.EightStagePipelineController;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Multi-Window Workspace Manager ({@code REQ-GUI-007}, {@code REQ-PRV-008}, {@code REQ-PRV-010}).
 *
 * <p>Allows the user to open multiple independent Convert It windows simultaneously, run concurrent
 * operations across windows without shared-state corruption, and guarantees that closing a window
 * or closing the application deterministically wipes all ephemeral session file references and
 * transient secrets.
 */
public final class MultiWindowWorkspaceManager implements AutoCloseable {

    /** Represents a single open application window with its own independent 8-stage pipeline controller. */
    public record WorkspaceWindowSession(
            String windowId,
            String windowTitle,
            EightStagePipelineController pipelineController
    ) implements AutoCloseable {
        public WorkspaceWindowSession {
            Objects.requireNonNull(windowId, "windowId must not be null");
            Objects.requireNonNull(windowTitle, "windowTitle must not be null");
            Objects.requireNonNull(pipelineController, "pipelineController must not be null");
        }

        @Override
        public void close() {
            pipelineController.close();
        }
    }

    private final OperationCatalogueService catalogueService;
    private final Map<String, WorkspaceWindowSession> activeWindows = new ConcurrentHashMap<>();

    public MultiWindowWorkspaceManager(OperationCatalogueService catalogueService) {
        this.catalogueService = Objects.requireNonNull(catalogueService, "catalogueService must not be null");
    }

    public OperationCatalogueService catalogueService() {
        return catalogueService;
    }

    /** Opens a new independent workspace window positioned at Stage 1 (Operation Catalogue). */
    public WorkspaceWindowSession openNewWindow(String customTitle) {
        String windowId = "win-" + UUID.randomUUID();
        String title = (customTitle == null || customTitle.isBlank())
                ? "Convert It — Document Toolkit & Universal File Extractor"
                : customTitle;
        WorkspaceWindowSession session = new WorkspaceWindowSession(
                windowId,
                title,
                new EightStagePipelineController()
        );
        activeWindows.put(windowId, session);
        return session;
    }

    public Optional<WorkspaceWindowSession> findWindow(String windowId) {
        return Optional.ofNullable(activeWindows.get(windowId));
    }

    public List<WorkspaceWindowSession> activeWindows() {
        return List.copyOf(activeWindows.values());
    }

    /** Closes a specific workspace window and wipes all ephemeral pipeline state and transient secrets. */
    public void closeWindow(String windowId) {
        WorkspaceWindowSession removed = activeWindows.remove(windowId);
        if (removed != null) {
            removed.close();
        }
    }

    /** Closes all open windows on application exit, leaving zero persistent operation history ({@code REQ-PRV-008}). */
    @Override
    public void close() {
        for (WorkspaceWindowSession session : activeWindows.values()) {
            session.close();
        }
        activeWindows.clear();
    }
}
