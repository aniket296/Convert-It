package org.convertit.sdk.api;

import org.convertit.sdk.api.manifest.ModuleManifest;

import java.util.Optional;

/**
 * Core-supplied activation context passed to {@link ConvertItModuleProvider#onActivate(ModuleContext)}.
 */
public interface ModuleContext {

    /** Running Core SDK API version (e.g. {@code "1.0.0"}). */
    String coreApiVersion();

    /** Verified manifest of the module being activated. */
    ModuleManifest manifest();

    /**
     * Acquires a Shared Processing Engine declared in the module's {@code requiredEngines} manifest list.
     *
     * @param engineContractClass service interface class of the shared engine
     * @param <E>                 engine interface type
     * @return active shared engine instance
     * @throws IllegalArgumentException if the engine was not declared in {@code requiredEngines}
     */
    <E> E acquireSharedEngine(Class<E> engineContractClass);

    /** Queries an optional shared engine if installed and active. */
    <E> Optional<E> findOptionalEngine(Class<E> engineContractClass);
}
