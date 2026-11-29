package org.convertit.core.worker.registry;

import org.convertit.sdk.api.ConvertItModuleProvider;
import org.convertit.sdk.api.ModuleContext;
import org.convertit.sdk.api.ModuleInitializationException;
import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.manifest.ModuleManifest;
import org.convertit.sdk.api.operation.OperationHandler;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Manages the lazy lifecycle of installed modules ({@code Doc 4 Section 3}, {@code NFR-PERF-03}).
 *
 * <p>Cold startup indexes only {@link ModuleManifest} metadata ({@code INSTALLED_INACTIVE}) in {@code < 1.8 s}.
 * Actual {@link ConvertItModuleProvider} instantiation and {@code onActivate(ModuleContext)} invocation occur
 * lazily when the user first selects an operation from that module.
 */
public final class LazyModuleLifecycleRegistry implements AutoCloseable {

    public static final String CORE_API_VERSION = "1.0.0";

    public static final class RegisteredModuleRecord {
        private final ModuleManifest manifest;
        private final Supplier<ConvertItModuleProvider> providerFactory;
        private volatile ModuleLifecycleState state;
        private volatile ConvertItModuleProvider activeProvider;

        private RegisteredModuleRecord(
                ModuleManifest manifest,
                Supplier<ConvertItModuleProvider> providerFactory,
                ModuleLifecycleState initialState
        ) {
            this.manifest = manifest;
            this.providerFactory = providerFactory;
            this.state = initialState;
        }

        public ModuleManifest manifest() { return manifest; }
        public ModuleLifecycleState state() { return state; }
        public Optional<ConvertItModuleProvider> activeProvider() { return Optional.ofNullable(activeProvider); }
    }

    private final Map<String, RegisteredModuleRecord> modulesById = new ConcurrentHashMap<>();
    private final Map<String, Map<Class<?>, Object>> enginesByEngineId = new ConcurrentHashMap<>();

    /** Creates an empty module lifecycle registry. */
    public LazyModuleLifecycleRegistry() {
    }

    /** Registers a shared processing engine contract instance under its permanent engine ID. */
    public <E> void registerSharedEngine(String engineId, Class<E> contractClass, E engineInstance) {
        Objects.requireNonNull(engineId, "engineId must not be null");
        Objects.requireNonNull(contractClass, "contractClass must not be null");
        Objects.requireNonNull(engineInstance, "engineInstance must not be null");
        enginesByEngineId.computeIfAbsent(engineId, k -> new ConcurrentHashMap<>())
                .put(contractClass, engineInstance);
    }

    /**
     * Registers a verified module in {@link ModuleLifecycleState#INSTALLED_INACTIVE} without
     * instantiating or activating its provider class yet (lazy cold-start optimization, {@code NFR-PERF-03}).
     */
    public RegisteredModuleRecord registerVerifiedModule(
            ModuleManifest manifest,
            Supplier<ConvertItModuleProvider> providerFactory
    ) {
        Objects.requireNonNull(manifest, "manifest must not be null");
        Objects.requireNonNull(providerFactory, "providerFactory must not be null");
        RegisteredModuleRecord record = new RegisteredModuleRecord(
                manifest, providerFactory, ModuleLifecycleState.INSTALLED_INACTIVE
        );
        modulesById.put(manifest.moduleId(), record);
        return record;
    }

    public Optional<RegisteredModuleRecord> findModule(String moduleId) {
        return Optional.ofNullable(modulesById.get(moduleId));
    }

    /**
     * Lazily activates a module if it is currently {@link ModuleLifecycleState#INSTALLED_INACTIVE},
     * enforcing that the module can only acquire shared engines explicitly declared in its
     * {@code requiredEngines} manifest list ({@code Doc 3 Section 4.2}).
     */
    public synchronized ConvertItModuleProvider activateModule(String moduleId) throws ModuleInitializationException {
        RegisteredModuleRecord record = modulesById.get(moduleId);
        if (record == null) {
            throw new ModuleInitializationException("Module is not registered: " + moduleId);
        }
        if (record.state == ModuleLifecycleState.ACTIVE && record.activeProvider != null) {
            return record.activeProvider;
        }
        if (record.state != ModuleLifecycleState.INSTALLED_INACTIVE) {
            throw new ModuleInitializationException(
                    "Module '" + moduleId + "' cannot be activated from state " + record.state
            );
        }

        record.state = ModuleLifecycleState.ACTIVATING;
        try {
            ConvertItModuleProvider provider = record.providerFactory.get();
            if (!record.manifest.moduleId().equals(provider.moduleId())) {
                throw new ModuleInitializationException(
                        "Provider moduleId '" + provider.moduleId()
                                + "' does not match manifest '" + record.manifest.moduleId() + "'"
                );
            }
            ModuleContext ctx = new ScopedModuleContext(record.manifest);
            provider.onActivate(ctx);
            record.activeProvider = provider;
            record.state = ModuleLifecycleState.ACTIVE;
            return provider;
        } catch (Exception e) {
            record.state = ModuleLifecycleState.FAULTED;
            if (e instanceof ModuleInitializationException mie) {
                throw mie;
            }
            throw new ModuleInitializationException("Activation failed for " + moduleId + ": " + e.getMessage(), e);
        }
    }

    /** Drains and deactivates an active module back to {@link ModuleLifecycleState#INSTALLED_INACTIVE}. */
    public synchronized void deactivateModule(String moduleId) {
        RegisteredModuleRecord record = modulesById.get(moduleId);
        if (record == null || record.state != ModuleLifecycleState.ACTIVE) {
            return;
        }
        record.state = ModuleLifecycleState.DRAINING;
        try {
            if (record.activeProvider != null) {
                record.activeProvider.onDeactivate();
            }
        } finally {
            record.activeProvider = null;
            record.state = ModuleLifecycleState.INSTALLED_INACTIVE;
        }
    }

    @Override
    public synchronized void close() {
        for (String moduleId : modulesById.keySet()) {
            deactivateModule(moduleId);
        }
    }

    private final class ScopedModuleContext implements ModuleContext {
        private final ModuleManifest manifest;

        private ScopedModuleContext(ModuleManifest manifest) {
            this.manifest = manifest;
        }

        @Override
        public String coreApiVersion() {
            return CORE_API_VERSION;
        }

        @Override
        public ModuleManifest manifest() {
            return manifest;
        }

        @Override
        @SuppressWarnings("unchecked")
        public <E> E acquireSharedEngine(Class<E> engineContractClass) {
            Objects.requireNonNull(engineContractClass, "engineContractClass must not be null");
            // Enforce JPMS/Manifest visibility boundary: module can only access engines declared in requiredEngines
            for (ModuleManifest.DependencyRef engineRef : manifest.requiredEngines()) {
                Map<Class<?>, Object> contracts = enginesByEngineId.get(engineRef.targetId());
                if (contracts != null && contracts.containsKey(engineContractClass)) {
                    return (E) contracts.get(engineContractClass);
                }
            }
            throw new IllegalArgumentException(
                    "VISIBILITY VIOLATION: Module '" + manifest.moduleId()
                            + "' attempted to acquire undeclared or unavailable shared engine "
                            + engineContractClass.getName()
            );
        }

        @Override
        @SuppressWarnings("unchecked")
        public <E> Optional<E> findOptionalEngine(Class<E> engineContractClass) {
            for (Map<Class<?>, Object> contracts : enginesByEngineId.values()) {
                if (contracts.containsKey(engineContractClass)) {
                    return Optional.of((E) contracts.get(engineContractClass));
                }
            }
            return Optional.empty();
        }
    }
}
