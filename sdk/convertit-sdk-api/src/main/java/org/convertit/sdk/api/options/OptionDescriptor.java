package org.convertit.sdk.api.options;

import java.util.Optional;

/**
 * Sealed declarative UI option contract ({@code Doc 4 Section 5}).
 *
 * <p>Modules never construct or reference JavaFX UI controls directly. Instead, modules expose
 * {@code OptionDescriptor} schemas and the Core UI Shell renders theme-aware, keyboard-accessible
 * controls automatically.
 *
 * @param <T> logical value type of the option
 */
public sealed interface OptionDescriptor<T>
        permits BooleanOption,
                IntRangeOption,
                DoubleRangeOption,
                EnumChoiceOption,
                StringPatternOption,
                TransientPasswordOption {

    /** Unique machine key within the operation (e.g. {@code "compressionDpi"}). */
    String key();

    /** User-facing control label. */
    String label();

    /** Concise help tooltip / description shown below or beside the control. */
    String helpText();

    /** Default value pre-populated in Stage 4 (Configure Options). */
    T defaultValue();

    /** Progressive disclosure visibility ({@link OptionVisibility#ESSENTIAL} vs {@link OptionVisibility#ADVANCED}). */
    OptionVisibility visibility();

    /** Optional declarative condition under which this option is enabled (e.g. {@code "mode == 'CUSTOM'"}). */
    Optional<String> enabledWhenExpression();
}
