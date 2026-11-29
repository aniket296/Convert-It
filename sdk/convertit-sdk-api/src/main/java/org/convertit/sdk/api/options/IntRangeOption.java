package org.convertit.sdk.api.options;

import java.util.Objects;
import java.util.Optional;

/** Declarative bounded integer slider/spinner option. */
public record IntRangeOption(
        String key,
        String label,
        String helpText,
        Integer defaultValue,
        int min,
        int max,
        int step,
        String unitSuffix,
        OptionVisibility visibility,
        Optional<String> enabledWhenExpression
) implements OptionDescriptor<Integer> {
    public IntRangeOption {
        Objects.requireNonNull(key, "key must not be null");
        if (key.isBlank()) throw new IllegalArgumentException("key must not be blank");
        Objects.requireNonNull(label, "label must not be null");
        Objects.requireNonNull(helpText, "helpText must not be null");
        Objects.requireNonNull(defaultValue, "defaultValue must not be null");
        if (min > max) {
            throw new IllegalArgumentException("min (" + min + ") must be <= max (" + max + ")");
        }
        if (defaultValue < min || defaultValue > max) {
            throw new IllegalArgumentException("defaultValue (" + defaultValue + ") must be within [" + min + ", " + max + "]");
        }
        if (step <= 0) {
            throw new IllegalArgumentException("step must be > 0");
        }
        unitSuffix = unitSuffix == null ? "" : unitSuffix;
        Objects.requireNonNull(visibility, "visibility must not be null");
        enabledWhenExpression = enabledWhenExpression == null ? Optional.empty() : enabledWhenExpression;
    }
}
