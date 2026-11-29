package org.convertit.ui.shell.catalogue;

import org.convertit.sdk.api.format.SupportLevel;
import org.convertit.sdk.api.manifest.InstallationProfile;
import org.convertit.sdk.api.manifest.ReleaseChannel;
import org.convertit.sdk.api.operation.FormatSupportEntry;
import org.convertit.sdk.api.operation.OperationDescriptor;

import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Enriched catalogue card model pairing an {@link OperationDescriptor} with its owning module's
 * installation status, profile tier, release channel, and highest/lowest format support level
 * ({@code REQ-GUI-002}, {@code REQ-OPS-004}).
 */
public record CatalogueOperationItem(
        OperationDescriptor descriptor,
        String moduleDisplayName,
        ModuleAvailabilityStatus availabilityStatus,
        InstallationProfile minimumProfile,
        ReleaseChannel channel
) {
    public CatalogueOperationItem {
        Objects.requireNonNull(descriptor, "descriptor must not be null");
        Objects.requireNonNull(moduleDisplayName, "moduleDisplayName must not be null");
        Objects.requireNonNull(availabilityStatus, "availabilityStatus must not be null");
        Objects.requireNonNull(minimumProfile, "minimumProfile must not be null");
        Objects.requireNonNull(channel, "channel must not be null");
    }

    /** Returns the primary {@link SupportLevel} badge for this operation. */
    public SupportLevel primarySupportLevel() {
        return descriptor.supportedFormats().get(0).supportLevel();
    }

    /** Returns all unique input format IDs accepted by this operation. */
    public Set<String> acceptedInputFormatIds() {
        return descriptor.supportedFormats().stream()
                .map(FormatSupportEntry::inputFormatId)
                .collect(Collectors.toUnmodifiableSet());
    }

    /** Returns all unique output format IDs produced by this operation. */
    public Set<String> producedOutputFormatIds() {
        return descriptor.supportedFormats().stream()
                .map(FormatSupportEntry::outputFormatId)
                .collect(Collectors.toUnmodifiableSet());
    }
}
