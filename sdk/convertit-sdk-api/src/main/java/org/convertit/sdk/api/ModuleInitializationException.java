package org.convertit.sdk.api;

/**
 * Thrown by {@link ConvertItModuleProvider#onActivate(ModuleContext)} if a module or shared engine
 * fails to initialize during lazy activation.
 */
public class ModuleInitializationException extends Exception {

    public ModuleInitializationException(String message) {
        super(message);
    }

    public ModuleInitializationException(String message, Throwable cause) {
        super(message, cause);
    }
}
