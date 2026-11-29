package org.convertit.sdk.api;

import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;

import java.util.List;

/**
 * Primary Service Provider Interface (SPI) implemented by every installable Convert It module
 * ({@code Doc 4 Section 3.1}).
 *
 * <p>Implementations must be stateless at construction time and perform resource initialization
 * lazily inside {@link #onActivate(ModuleContext)}.
 */
public interface ConvertItModuleProvider {

    /** Returns the permanent unique module ID matching {@code module-manifest.json}. */
    String moduleId();

    /**
     * Invoked lazily by the Core Host when the user first selects an operation from this module.
     *
     * @param context core activation context providing access to declared Shared Processing Engines
     * @throws ModuleInitializationException if activation fails
     */
    void onActivate(ModuleContext context) throws ModuleInitializationException;

    /** Returns all file formats registered or enriched by this module. */
    List<FormatDescriptor> registerFormats();

    /** Returns all executable operations provided by this module. */
    List<OperationHandler> registerOperations();

    /**
     * Invoked when the module is disabled, drained for update, or during application shutdown.
     * Must release all module-scoped caches within 2,000 ms.
     */
    void onDeactivate();
}
