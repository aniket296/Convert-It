package org.convertit.sdk.api.options;

import java.util.Objects;
import java.util.Optional;

/** Declarative boolean toggle option. */
public record BooleanOption(
        String key,
        String label,
        String helpText,
        Boolean defaultValue,
        OptionVisibility visibility,
        Optional<String> enabledWhenExpression
) implements OptionDescriptor<Boolean> {
    public BooleanOption {
        Objects.requireNonNull(key, "key must not be null");
        if (key.isBlank()) throw new IllegalArgumentException("key must not be blank");
        Objects.requireNonNull(label, "label must not be null");
        Objects.requireNonNull(helpText, "helpText must not be null");
        Objects.requireNonNull(defaultValue, "defaultValue must not be null");
        Objects.requireNonNull(visibility, "visibility must not be null");
        enabledWhenExpression = enabledWhenExpression == null ? Optional.empty() : enabledWhenExpression;
    }
}
