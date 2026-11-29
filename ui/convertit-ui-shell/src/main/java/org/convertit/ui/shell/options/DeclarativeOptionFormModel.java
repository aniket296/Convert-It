package org.convertit.ui.shell.options;

import org.convertit.sdk.api.options.BooleanOption;
import org.convertit.sdk.api.options.DoubleRangeOption;
import org.convertit.sdk.api.options.EnumChoiceOption;
import org.convertit.sdk.api.options.IntRangeOption;
import org.convertit.sdk.api.options.OptionDescriptor;
import org.convertit.sdk.api.options.OptionValues;
import org.convertit.sdk.api.options.OptionVisibility;
import org.convertit.sdk.api.options.StringPatternOption;
import org.convertit.sdk.api.options.TransientPasswordOption;
import org.convertit.sdk.api.security.TransientSecret;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Declarative UI Option Form Model for Stage 4 (Configure Options) ({@code REQ-GUI-006}, {@code REQ-SAF-010}).
 *
 * <p>Key Architectural Guarantees:
 * <ul>
 *   <li>Partitions options into {@link OptionVisibility#ESSENTIAL} (shown by default) and
 *       {@link OptionVisibility#ADVANCED} (inside the collapsible Advanced Settings accordion).</li>
 *   <li>Validates ranges, choices, and regex patterns before Stage 5 Pre-Flight Validation.</li>
 *   <li><strong>Strict Transient Password Isolation ({@code REQ-SAF-010}):</strong> Any option declared as
 *       {@link TransientPasswordOption} is accepted ONLY as a {@code char[]} array, wrapped immediately in a
 *       {@link TransientSecret}, never placed into {@link OptionValues} as a {@link String}, and zeroized
 *       deterministically via {@link #zeroizeAllSecrets()}.</li>
 * </ul>
 */
public final class DeclarativeOptionFormModel implements AutoCloseable {

    private final List<OptionDescriptor<?>> descriptors;
    private final Map<String, OptionDescriptor<?>> descriptorMap = new LinkedHashMap<>();
    private final Map<String, Object> regularValues = new LinkedHashMap<>();
    private final Map<String, TransientSecret> transientSecrets = new LinkedHashMap<>();
    private boolean advancedSectionExpanded = false;

    public DeclarativeOptionFormModel(List<OptionDescriptor<?>> descriptors) {
        Objects.requireNonNull(descriptors, "descriptors must not be null");
        this.descriptors = List.copyOf(descriptors);
        for (OptionDescriptor<?> desc : this.descriptors) {
            descriptorMap.put(desc.key(), desc);
            if (!(desc instanceof TransientPasswordOption)) {
                regularValues.put(desc.key(), desc.defaultValue());
            }
        }
    }

    /** Returns only the {@link OptionVisibility#ESSENTIAL} descriptors shown by default. */
    public List<OptionDescriptor<?>> essentialOptions() {
        return descriptors.stream()
                .filter(d -> d.visibility() == OptionVisibility.ESSENTIAL)
                .toList();
    }

    /** Returns only the {@link OptionVisibility#ADVANCED} descriptors placed in the collapsible accordion. */
    public List<OptionDescriptor<?>> advancedOptions() {
        return descriptors.stream()
                .filter(d -> d.visibility() == OptionVisibility.ADVANCED)
                .toList();
    }

    public boolean isAdvancedSectionExpanded() {
        return advancedSectionExpanded;
    }

    public void setAdvancedSectionExpanded(boolean expanded) {
        this.advancedSectionExpanded = expanded;
    }

    /**
     * Sets a regular (non-password) option value with compile-time and runtime schema validation.
     *
     * @throws IllegalArgumentException if {@code key} is unknown, is a {@link TransientPasswordOption},
     *                                  or violates the option's range/choice/pattern constraints
     */
    public void setOptionValue(String key, Object rawValue) {
        OptionDescriptor<?> desc = requireDescriptor(key);
        Objects.requireNonNull(rawValue, "rawValue must not be null");

        switch (desc) {
            case TransientPasswordOption ignored -> throw new IllegalArgumentException(
                    "SECURITY VIOLATION (REQ-SAF-010): TransientPasswordOption '" + key
                            + "' must be set via setTransientPassword(key, char[]) and never as a String/Object."
            );
            case BooleanOption ignored -> {
                if (!(rawValue instanceof Boolean b)) {
                    throw new IllegalArgumentException("Option '" + key + "' requires a Boolean value");
                }
                regularValues.put(key, b);
            }
            case IntRangeOption intOpt -> {
                if (!(rawValue instanceof Number n)) {
                    throw new IllegalArgumentException("Option '" + key + "' requires an Integer value");
                }
                int v = n.intValue();
                if (v < intOpt.min() || v > intOpt.max()) {
                    throw new IllegalArgumentException(
                            "Option '" + key + "' value " + v + " is outside [" + intOpt.min() + ", " + intOpt.max() + "]"
                    );
                }
                regularValues.put(key, v);
            }
            case DoubleRangeOption dblOpt -> {
                if (!(rawValue instanceof Number n)) {
                    throw new IllegalArgumentException("Option '" + key + "' requires a Double value");
                }
                double v = n.doubleValue();
                if (v < dblOpt.min() || v > dblOpt.max()) {
                    throw new IllegalArgumentException(
                            "Option '" + key + "' value " + v + " is outside [" + dblOpt.min() + ", " + dblOpt.max() + "]"
                    );
                }
                regularValues.put(key, v);
            }
            case EnumChoiceOption enumOpt -> {
                if (!(rawValue instanceof String s)) {
                    throw new IllegalArgumentException("Option '" + key + "' requires a String choice value");
                }
                boolean validChoice = enumOpt.choices().stream().anyMatch(c -> c.value().equals(s));
                if (!validChoice) {
                    throw new IllegalArgumentException("Option '" + key + "' value '" + s + "' is not an allowed choice");
                }
                regularValues.put(key, s);
            }
            case StringPatternOption strOpt -> {
                if (!(rawValue instanceof String s)) {
                    throw new IllegalArgumentException("Option '" + key + "' requires a String value");
                }
                if (s.length() > strOpt.maxLength()) {
                    throw new IllegalArgumentException(
                            "Option '" + key + "' exceeds maxLength (" + strOpt.maxLength() + ")"
                    );
                }
                if (!Pattern.matches(strOpt.validationRegex(), s)) {
                    throw new IllegalArgumentException(
                            "Option '" + key + "' does not match pattern '" + strOpt.validationRegex() + "'"
                    );
                }
                regularValues.put(key, s);
            }
        }
    }

    /**
     * Stores a transient password from a UI password field {@code char[]} buffer into a zeroizable
     * {@link TransientSecret}, immediately wiping the caller's {@code passwordChars} array and any
     * previously entered secret for that key ({@code REQ-SAF-010}).
     */
    public void setTransientPassword(String key, char[] passwordChars) {
        OptionDescriptor<?> desc = requireDescriptor(key);
        if (!(desc instanceof TransientPasswordOption)) {
            throw new IllegalArgumentException("Option '" + key + "' is not a TransientPasswordOption");
        }
        Objects.requireNonNull(passwordChars, "passwordChars must not be null");
        TransientSecret previous = transientSecrets.remove(key);
        if (previous != null) {
            previous.close();
        }
        transientSecrets.put(key, new TransientSecret(passwordChars));
    }

    /** Retrieves an active transient secret for job execution. */
    public Optional<TransientSecret> consumeSecret(String key) {
        return Optional.ofNullable(transientSecrets.get(key));
    }

    /** Builds the immutable {@link OptionValues} snapshot (guaranteed free of password strings). */
    public OptionValues buildOptionValues() {
        return new OptionValues(regularValues);
    }

    /** Zeroizes all transient secrets held in this form model ({@code REQ-SAF-010}). */
    public void zeroizeAllSecrets() {
        for (TransientSecret secret : transientSecrets.values()) {
            secret.close();
        }
        transientSecrets.clear();
    }

    @Override
    public void close() {
        zeroizeAllSecrets();
    }

    private OptionDescriptor<?> requireDescriptor(String key) {
        Objects.requireNonNull(key, "key must not be null");
        OptionDescriptor<?> desc = descriptorMap.get(key);
        if (desc == null) {
            throw new IllegalArgumentException("Unknown option key: " + key);
        }
        return desc;
    }
}
