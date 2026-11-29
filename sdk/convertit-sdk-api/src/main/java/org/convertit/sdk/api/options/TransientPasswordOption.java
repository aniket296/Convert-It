package org.convertit.sdk.api.options;

import java.util.Objects;
import java.util.Optional;

/**
 * Special option descriptor instructing the Core UI to render a masked password input
 * backed directly by {@code TransientCredentialService} ({@code REQ-SAF-010}).
 *
 * <p>Values of this option are NEVER stored in {@link OptionValues} as {@link String}, never saved
 * to {@code module-settings\} or {@code .citflow} workflow files, and are consumed exclusively via
 * {@code ExecutionContext.consumeSecret(key)}.
 */
public record TransientPasswordOption(
        String key,
        String label,
        String helpText,
        boolean confirmRetypeRequired,
        OptionVisibility visibility,
        Optional<String> enabledWhenExpression
) implements OptionDescriptor<String> {
    public TransientPasswordOption {
        Objects.requireNonNull(key, "key must not be null");
        if (key.isBlank()) throw new IllegalArgumentException("key must not be blank");
        Objects.requireNonNull(label, "label must not be null");
        Objects.requireNonNull(helpText, "helpText must not be null");
        Objects.requireNonNull(visibility, "visibility must not be null");
        enabledWhenExpression = enabledWhenExpression == null ? Optional.empty() : enabledWhenExpression;
    }

    @Override
    public String defaultValue() {
        return "";
    }
}
