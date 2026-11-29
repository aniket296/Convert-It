package org.convertit.sdk.api.options;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * Type-safe immutable bag of user-configured option values passed to an operation during
 * pre-flight validation and execution.
 *
 * <p>Note: Transient passwords ({@link TransientPasswordOption}) are never stored in {@code OptionValues};
 * they are accessed via {@code ExecutionContext.consumeSecret(key)} ({@code REQ-SAF-010}).
 */
public final class OptionValues {

    private final Map<String, Object> values;

    public OptionValues(Map<String, Object> values) {
        this.values = values == null ? Map.of() : Map.copyOf(values);
    }

    public static OptionValues empty() {
        return new OptionValues(Map.of());
    }

    public boolean getBoolean(String key, boolean fallback) {
        Object val = values.get(key);
        return val instanceof Boolean b ? b : fallback;
    }

    public int getInt(String key, int fallback) {
        Object val = values.get(key);
        return val instanceof Number n ? n.intValue() : fallback;
    }

    public double getDouble(String key, double fallback) {
        Object val = values.get(key);
        return val instanceof Number n ? n.doubleValue() : fallback;
    }

    public String getString(String key, String fallback) {
        Object val = values.get(key);
        return val instanceof String s ? s : fallback;
    }

    public Optional<Object> getRaw(String key) {
        Objects.requireNonNull(key, "key must not be null");
        return Optional.ofNullable(values.get(key));
    }

    public Map<String, Object> asMap() {
        return values;
    }
}
