package org.convertit.ui.shell.pipeline;

/**
 * User-selected collision resolution policy when saving staged output to a destination path
 * where a file of the same name already exists ({@code REQ-SAF-003}, {@code Doc 7 Section 5.2}).
 *
 * <p>Automatic silent overwrite is strictly prohibited.
 */
public enum OutputCollisionChoice {
    /**
     * Default safe choice: automatically appends a numeric suffix (e.g. {@code "report (1).pdf"})
     * using atomic {@code StandardOpenOption.CREATE_NEW}.
     */
    SAFE_AUTO_RENAME,

    /** User selects a different target folder so no existing file is touched. */
    CHOOSE_ALTERNATE_PATH,

    /**
     * User explicitly checks the irreversible overwrite confirmation box in the modal prompt
     * ({@code REQ-SAF-004}).
     */
    EXPLICIT_CONFIRMED_OVERWRITE
}
