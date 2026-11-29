package org.convertit.sdk.api.options;

import java.util.Objects;
import java.util.Optional;

/** Declarative bounded floating-point option. */
public record DoubleRangeOption(
        String key,
        String label,
        String helpText,
        Double defaultValue,
        double min,
        double max,
        double step,
        String unitSuffix,
        OptionVisibility visibility,
        Optional<String> enabledWhenExpression
) implements OptionDescriptor<Double> {
    public DoubleRangeOption {
        Objects.requireNonNull(key, "key must not be null");
        if (key.isBlank()) throw new IllegalArgumentException("key must not be blank");
        Objects.requireNonNull(label, "label must not be null");
        Objects.requireNonNull(helpText, "helpText must not be null");
        Objects.requireNonNull(defaultValue, "defaultValue must not be null");
        if (Double.isNaN(min) || Double.isNaN(max) || min > max) {
            throw new IllegalArgumentException("Invalid [min, max] range: [" + min + ", " + max + "]");
        }
        if (defaultValue < min || defaultValue > max) {
            throw new IllegalArgumentException("defaultValue must be within [" + min + ", " + max + "]");
        }
        if (step <= 0.0) {
            throw new IllegalArgumentException("step must be > 0");
        }
        unitSuffix = unitSuffix == null ? "" : unitSuffix;
        Objects.requireNonNull(visibility, "visibility must not be null");
        enabledWhenExpression = enabledWhenExpression == null ? Optional.empty() : enabledWhenExpression;
    }
}
