package org.convertit.sdk.api.options;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Declarative single-choice dropdown or radio group option. */
public record EnumChoiceOption(
        String key,
        String label,
        String helpText,
        String defaultValue,
        List<ChoiceItem> choices,
        OptionVisibility visibility,
        Optional<String> enabledWhenExpression
) implements OptionDescriptor<String> {

    public record ChoiceItem(String value, String displayLabel, String description) {
        public ChoiceItem {
            Objects.requireNonNull(value, "value must not be null");
            if (value.isBlank()) throw new IllegalArgumentException("value must not be blank");
            Objects.requireNonNull(displayLabel, "displayLabel must not be null");
            description = description == null ? "" : description;
        }
    }

    public EnumChoiceOption {
        Objects.requireNonNull(key, "key must not be null");
        if (key.isBlank()) throw new IllegalArgumentException("key must not be blank");
        Objects.requireNonNull(label, "label must not be null");
        Objects.requireNonNull(helpText, "helpText must not be null");
        Objects.requireNonNull(defaultValue, "defaultValue must not be null");
        Objects.requireNonNull(choices, "choices must not be null");
        if (choices.isEmpty()) {
            throw new IllegalArgumentException("choices must not be empty");
        }
        choices = List.copyOf(choices);
        boolean foundDefault = choices.stream().anyMatch(c -> c.value().equals(defaultValue));
        if (!foundDefault) {
            throw new IllegalArgumentException("defaultValue '" + defaultValue + "' is not present in choices");
        }
        Objects.requireNonNull(visibility, "visibility must not be null");
        enabledWhenExpression = enabledWhenExpression == null ? Optional.empty() : enabledWhenExpression;
    }
}
