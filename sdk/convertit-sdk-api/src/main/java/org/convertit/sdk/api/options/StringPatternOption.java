package org.convertit.sdk.api.options;

import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/** Declarative validated text option (e.g. page range expression {@code "1-3, 5"} or watermark text). */
public record StringPatternOption(
        String key,
        String label,
        String helpText,
        String defaultValue,
        String validationRegex,
        int maxLength,
        OptionVisibility visibility,
        Optional<String> enabledWhenExpression
) implements OptionDescriptor<String> {
    public StringPatternOption {
        Objects.requireNonNull(key, "key must not be null");
        if (key.isBlank()) throw new IllegalArgumentException("key must not be blank");
        Objects.requireNonNull(label, "label must not be null");
        Objects.requireNonNull(helpText, "helpText must not be null");
        defaultValue = defaultValue == null ? "" : defaultValue;
        validationRegex = (validationRegex == null || validationRegex.isBlank()) ? ".*" : validationRegex;
        Pattern.compile(validationRegex); // Fail-fast if regex is invalid
        if (maxLength <= 0) {
            throw new IllegalArgumentException("maxLength must be > 0");
        }
        Objects.requireNonNull(visibility, "visibility must not be null");
        enabledWhenExpression = enabledWhenExpression == null ? Optional.empty() : enabledWhenExpression;
    }
}
