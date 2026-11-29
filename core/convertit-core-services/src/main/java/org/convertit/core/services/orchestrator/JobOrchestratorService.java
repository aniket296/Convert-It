package org.convertit.core.services.orchestrator;

import org.convertit.core.services.security.TransientCredentialService;
import org.convertit.core.services.vfs.StagingAndScratchService;
import org.convertit.sdk.api.execution.ExecutionContext;
import org.convertit.sdk.api.execution.OperationCancelledException;
import org.convertit.sdk.api.execution.ProgressTracker;
import org.convertit.sdk.api.execution.ValidationContext;
import org.convertit.sdk.api.io.InputSource;
import org.convertit.sdk.api.io.StagingOutputSink;
import org.convertit.sdk.api.operation.OperationHandler;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.result.ErrorCategory;
import org.convertit.sdk.api.result.ItemDiagnostic;
import org.convertit.sdk.api.result.OperationResult;
import org.convertit.sdk.api.result.ValidationReport;
import org.convertit.sdk.api.security.SecurityGuardrailException;
import org.convertit.sdk.api.security.TransientSecret;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Central Job Orchestrator Service executing single operations, batch jobs, and DAG steps on
 * Java 21 Virtual Threads governed by {@link AdaptiveResourceGovernor} ({@code Doc 3 Section 3},
 * {@code REQ-GUI-005}, {@code REQ-SAF-005}, {@code REQ-SAF-010}, {@code NFR-PERF-04}).
 *
 * <p>Key Enforced Invariants:
 * <ul>
 *   <li>Allocates an isolated {@link StagingAndScratchService.JobStagingWorkspace} per job.</li>
 *   <li>Supports cooperative Pause/Resume at loop checkpoints and preemptive/cooperative Cancellation
 *       within {@code <= 500 ms} ({@code NFR-PERF-04}).</li>
 *   <li>Automatically wipes all job-scoped {@link TransientSecret} buffers inside {@code finally}
 *       as soon as execution finishes, fails, or is cancelled ({@code REQ-SAF-010}).</li>
 *   <li>Automatically deletes the job staging directory if the job fails or is cancelled ({@code REQ-SAF-005}).</li>
 * </ul>
 */
public final class JobOrchestratorService implements AutoCloseable {

    public enum JobState {
        CREATED,
        VALIDATING,
        RUNNING,
        PAUSED,
        STAGED_READY,
        CANCELLED,
        FAILED
    }

    /** Live handle returned to the caller/UI to monitor, pause, resume, cancel, or await a submitted job. */
    public static final class JobHandle {
        private final String jobId;
        private final CompletableFuture<CompletedJobSession> future;
        private final ControllableProgressTracker tracker;
        private volatile JobState state = JobState.CREATED;

        private JobHandle(
                String jobId,
                CompletableFuture<CompletedJobSession> future,
                ControllableProgressTracker tracker
        ) {
            this.jobId = jobId;
            this.future = future;
            this.tracker = tracker;
        }

        public String jobId() { return jobId; }
        public JobState state() { return state; }
        public CompletableFuture<CompletedJobSession> future() { return future; }
        public long completedUnits() { return tracker.completedUnits; }
        public long totalUnits() { return tracker.totalUnits; }
        public String currentLabel() { return tracker.currentLabel; }

        /** Requests cooperative pause at the next checkpoint ({@code REQ-GUI-005}). */
        public void pause() {
            tracker.requestPause();
            if (state == JobState.RUNNING) {
                state = JobState.PAUSED;
            }
        }

        /** Resumes a paused job ({@code REQ-GUI-005}). */
        public void resume() {
            tracker.requestResume();
            if (state == JobState.PAUSED) {
                state = JobState.RUNNING;
            }
        }

        /** Requests immediate job cancellation ({@code NFR-PERF-04}). */
        public void cancel() {
            state = JobState.CANCELLED;
            tracker.requestCancel();
        }
    }

    /** Holds the completed operation result and its staged output artifacts awaiting Stage 7 Preview / Stage 8 Commit. */
    public record CompletedJobSession(
            String jobId,
            JobState finalState,
            OperationResult result,
            List<Path> stagedArtifactPaths,
            StagingAndScratchService.JobStagingWorkspace workspace
    ) implements AutoCloseable {
        @Override
        public void close() throws IOException {
            if (workspace != null) {
                workspace.close();
            }
        }
    }

    private final StagingAndScratchService scratchService;
    private final TransientCredentialService credentialService;
    private final AdaptiveResourceGovernor resourceGovernor;
    private final ExecutorService virtualThreadExecutor;
    private final Map<String, JobHandle> activeHandles = new ConcurrentHashMap<>();
    private final Map<Class<?>, Object> sharedEngines = new ConcurrentHashMap<>();

    public JobOrchestratorService(
            StagingAndScratchService scratchService,
            TransientCredentialService credentialService,
            AdaptiveResourceGovernor resourceGovernor
    ) {
        this.scratchService = Objects.requireNonNull(scratchService, "scratchService must not be null");
        this.credentialService = Objects.requireNonNull(credentialService, "credentialService must not be null");
        this.resourceGovernor = Objects.requireNonNull(resourceGovernor, "resourceGovernor must not be null");
        this.virtualThreadExecutor = Executors.newVirtualThreadPerTaskExecutor();
    }

    /** Registers a shared processing engine contract instance for injection into {@link ExecutionContext}. */
    public <E> void registerSharedEngine(Class<E> contractClass, E engineInstance) {
        Objects.requireNonNull(contractClass, "contractClass must not be null");
        Objects.requireNonNull(engineInstance, "engineInstance must not be null");
        sharedEngines.put(contractClass, engineInstance);
    }

    /** Submits an operation for asynchronous Stage 5 Validation + Stage 6 Staged Execution. */
    public JobHandle submitJob(
            OperationHandler handler,
            List<InputSource> inputs,
            OptionValues options,
            Map<String, char[]> transientPasswords
    ) {
        Objects.requireNonNull(handler, "handler must not be null");
        Objects.requireNonNull(inputs, "inputs must not be null");
        final OptionValues effectiveOptions = options == null ? OptionValues.empty() : options;

        String jobId = UUID.randomUUID().toString();
        if (transientPasswords != null) {
            for (Map.Entry<String, char[]> entry : transientPasswords.entrySet()) {
                credentialService.storeJobSecret(jobId, entry.getKey(), entry.getValue());
            }
        }

        ControllableProgressTracker tracker = new ControllableProgressTracker();
        CompletableFuture<CompletedJobSession> future = new CompletableFuture<>();
        JobHandle handle = new JobHandle(jobId, future, tracker);
        activeHandles.put(jobId, handle);

        virtualThreadExecutor.submit(() -> executeJobInternal(handle, handler, inputs, effectiveOptions, tracker, future));
        return handle;
    }

    private void executeJobInternal(
            JobHandle handle,
            OperationHandler handler,
            List<InputSource> inputs,
            OptionValues options,
            ControllableProgressTracker tracker,
            CompletableFuture<CompletedJobSession> future
    ) {
        String jobId = handle.jobId();
        StagingAndScratchService.JobStagingWorkspace workspace = null;
        boolean permitAcquired = false;
        boolean keepStagingForPreview = false;

        try {
            resourceGovernor.acquireJobPermit();
            permitAcquired = true;

            handle.state = JobState.VALIDATING;
            ValidationContext valCtx = new DefaultValidationContext(jobId, inputs, options);
            ValidationReport valReport = handler.validate(valCtx);
            if (!valReport.valid()) {
                handle.state = JobState.FAILED;
                ItemDiagnostic primary = valReport.issues().isEmpty()
                        ? new ItemDiagnostic(jobId, ErrorCategory.INVALID_INPUT_FORMAT, "ERR_PREFLIGHT_FAILED", "Validation failed", "")
                        : valReport.issues().get(0);
                OperationResult.Failure failResult = new OperationResult.Failure(
                        primary.category(), primary.errorCode(), primary.userMessage(), primary.remediationHint(), valReport.issues()
                );
                future.complete(new CompletedJobSession(jobId, JobState.FAILED, failResult, List.of(), null));
                return;
            }

            long totalInputBytes = inputs.stream().mapToLong(InputSource::sizeBytes).sum();
            workspace = scratchService.allocateJobWorkspace(jobId, totalInputBytes);

            handle.state = JobState.RUNNING;
            ExecutionContext execCtx = new DefaultExecutionContext(
                    jobId, inputs, options, workspace.outputSink(), tracker
            );

            tracker.checkCancelledAndPausePoint();
            OperationResult opResult = handler.execute(execCtx);
            tracker.checkCancelledAndPausePoint();

            if (opResult instanceof OperationResult.Failure) {
                handle.state = JobState.FAILED;
                future.complete(new CompletedJobSession(jobId, JobState.FAILED, opResult, List.of(), null));
            } else {
                handle.state = JobState.STAGED_READY;
                keepStagingForPreview = true;
                future.complete(new CompletedJobSession(
                        jobId,
                        JobState.STAGED_READY,
                        opResult,
                        workspace.outputSink().createdArtifactPaths(),
                        workspace
                ));
            }
        } catch (OperationCancelledException e) {
            handle.state = JobState.CANCELLED;
            cleanupWorkspaceOnFailureOrCancel(workspace);
            workspace = null;
            OperationResult.Failure cancelledResult = new OperationResult.Failure(
                    ErrorCategory.USER_CANCELLED,
                    "ERR_USER_CANCELLED",
                    "Operation was cancelled by the user.",
                    "",
                    List.of()
            );
            future.complete(new CompletedJobSession(jobId, JobState.CANCELLED, cancelledResult, List.of(), null));
        } catch (SecurityGuardrailException e) {
            handle.state = JobState.FAILED;
            cleanupWorkspaceOnFailureOrCancel(workspace);
            workspace = null;
            OperationResult.Failure secFail = new OperationResult.Failure(
                    ErrorCategory.SECURITY_GUARDRAIL_TRIPPED,
                    e.guardrailCode(),
                    e.getMessage(),
                    "Inspect the input file for path traversal or excessive compression ratios.",
                    List.of()
            );
            future.complete(new CompletedJobSession(jobId, JobState.FAILED, secFail, List.of(), null));
        } catch (Exception e) {
            handle.state = JobState.FAILED;
            cleanupWorkspaceOnFailureOrCancel(workspace);
            workspace = null;
            OperationResult.Failure errResult = new OperationResult.Failure(
                    ErrorCategory.CORRUPTED_STRUCTURE,
                    "ERR_EXECUTION_FAILURE",
                    e.getMessage() == null ? "Execution failed" : e.getMessage(),
                    "",
                    List.of()
            );
            future.complete(new CompletedJobSession(jobId, JobState.FAILED, errResult, List.of(), null));
        } finally {
            // 1. MANDATORY (REQ-SAF-010): Always wipe transient passwords immediately in finally{}
            credentialService.destroyJobSecrets(jobId);

            // 2. MANDATORY (REQ-SAF-005): If job failed or was cancelled, ensure staging workspace is wiped
            if (!keepStagingForPreview && workspace != null) {
                cleanupWorkspaceOnFailureOrCancel(workspace);
            }

            if (permitAcquired) {
                resourceGovernor.releaseJobPermit();
            }
            activeHandles.remove(jobId);
        }
    }

    private static void cleanupWorkspaceOnFailureOrCancel(StagingAndScratchService.JobStagingWorkspace workspace) {
        if (workspace != null) {
            try {
                workspace.close();
            } catch (Exception ignored) {
            }
        }
    }

    /** Cancels all active jobs and shuts down the virtual thread executor within <= 3 seconds ({@code REQ-PRV-010}). */
    @Override
    public void close() {
        for (JobHandle handle : activeHandles.values()) {
            handle.cancel();
        }
        activeHandles.clear();
        virtualThreadExecutor.shutdownNow();
        credentialService.close();
    }

    private final class DefaultValidationContext implements ValidationContext {
        private final String jobId;
        private final List<InputSource> inputs;
        private final OptionValues options;

        private DefaultValidationContext(String jobId, List<InputSource> inputs, OptionValues options) {
            this.jobId = jobId;
            this.inputs = List.copyOf(inputs);
            this.options = options;
        }

        @Override public String jobId() { return jobId; }
        @Override public List<InputSource> inputs() { return inputs; }
        @Override public OptionValues options() { return options; }

        @Override
        public Optional<TransientSecret> peekSecret(String optionKey) {
            return credentialService.getJobSecret(jobId, optionKey);
        }

        @Override
        public <E> E acquireSharedEngine(Class<E> engineContractClass) {
            return resolveEngine(engineContractClass);
        }
    }

    private final class DefaultExecutionContext implements ExecutionContext {
        private final String jobId;
        private final List<InputSource> inputs;
        private final OptionValues options;
        private final StagingOutputSink outputSink;
        private final ProgressTracker progress;

        private DefaultExecutionContext(
                String jobId,
                List<InputSource> inputs,
                OptionValues options,
                StagingOutputSink outputSink,
                ProgressTracker progress
        ) {
            this.jobId = jobId;
            this.inputs = List.copyOf(inputs);
            this.options = options;
            this.outputSink = outputSink;
            this.progress = progress;
        }

        @Override public String jobId() { return jobId; }
        @Override public List<InputSource> inputs() { return inputs; }
        @Override public OptionValues options() { return options; }
        @Override public StagingOutputSink outputSink() { return outputSink; }
        @Override public ProgressTracker progress() { return progress; }

        @Override
        public Optional<TransientSecret> consumeSecret(String optionKey) {
            return credentialService.getJobSecret(jobId, optionKey);
        }

        @Override
        public <E> E acquireSharedEngine(Class<E> engineContractClass) {
            return resolveEngine(engineContractClass);
        }
    }

    @SuppressWarnings("unchecked")
    private <E> E resolveEngine(Class<E> engineContractClass) {
        Object engine = sharedEngines.get(engineContractClass);
        if (engine == null) {
            throw new IllegalArgumentException("Shared engine not registered: " + engineContractClass.getName());
        }
        return (E) engine;
    }

    private static final class ControllableProgressTracker implements ProgressTracker {
        private final ReentrantLock pauseLock = new ReentrantLock();
        private final Condition unpausedCondition = pauseLock.newCondition();
        private volatile boolean paused = false;
        private volatile boolean cancelled = false;
        private volatile long completedUnits = 0;
        private volatile long totalUnits = 0;
        private volatile String currentLabel = "";

        @Override
        public void reportProgress(long completedUnits, long totalUnits, String currentItemLabel) {
            this.completedUnits = completedUnits;
            this.totalUnits = totalUnits;
            this.currentLabel = currentItemLabel == null ? "" : currentItemLabel;
        }

        @Override
        public void checkCancelledAndPausePoint() throws OperationCancelledException {
            if (cancelled || Thread.currentThread().isInterrupted()) {
                throw new OperationCancelledException();
            }
            if (paused) {
                pauseLock.lock();
                try {
                    while (paused && !cancelled) {
                        unpausedCondition.await();
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new OperationCancelledException();
                } finally {
                    pauseLock.unlock();
                }
                if (cancelled) {
                    throw new OperationCancelledException();
                }
            }
        }

        @Override
        public boolean isCancelRequested() {
            return cancelled;
        }

        private void requestPause() {
            pauseLock.lock();
            try {
                paused = true;
            } finally {
                pauseLock.unlock();
            }
        }

        private void requestResume() {
            pauseLock.lock();
            try {
                paused = false;
                unpausedCondition.signalAll();
            } finally {
                pauseLock.unlock();
            }
        }

        private void requestCancel() {
            pauseLock.lock();
            try {
                cancelled = true;
                paused = false;
                unpausedCondition.signalAll();
            } finally {
                pauseLock.unlock();
            }
        }
    }
}
