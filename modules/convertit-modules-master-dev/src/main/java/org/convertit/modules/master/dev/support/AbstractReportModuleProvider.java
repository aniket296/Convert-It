package org.convertit.modules.master.dev.support;

import org.convertit.sdk.api.ConvertItModuleProvider;
import org.convertit.sdk.api.ModuleContext;
import org.convertit.sdk.api.format.FormatDescriptor;
import org.convertit.sdk.api.operation.OperationHandler;

import java.util.List;
import java.util.Objects;

/** Base provider for stateless inspection modules. */
public abstract class AbstractReportModuleProvider implements ConvertItModuleProvider {

    private final String moduleId;
    private final List<FormatDescriptor> formats;
    private final List<OperationHandler> operations;

    protected AbstractReportModuleProvider(
            String moduleId, List<FormatDescriptor> formats, List<OperationHandler> operations) {
        this.moduleId = Objects.requireNonNull(moduleId, "moduleId must not be null");
        this.formats = List.copyOf(formats);
        this.operations = List.copyOf(operations);
    }

    @Override
    public final String moduleId() {
        return moduleId;
    }

    @Override
    public void onActivate(ModuleContext context) {
    }

    @Override
    public final List<FormatDescriptor> registerFormats() {
        return formats;
    }

    @Override
    public final List<OperationHandler> registerOperations() {
        return operations;
    }

    @Override
    public void onDeactivate() {
    }
}
