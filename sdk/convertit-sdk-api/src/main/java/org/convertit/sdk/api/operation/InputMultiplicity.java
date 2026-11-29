package org.convertit.sdk.api.operation;

/**
 * Defines how an operation consumes one or multiple user-selected inputs ({@code Doc 4 Section 5.1}).
 */
public enum InputMultiplicity {
    /** Operates on a single input file per execution (or 1-to-1 across batch items). */
    SINGLE_FILE,

    /** Processes N independent files in batch (e.g. Convert 50 DOCX files to 50 PDF files). */
    MULTI_FILE_BATCH,

    /** Aggregates N input files into a single output artifact (e.g. Merge PDFs, Create Archive, Diff 2 Files). */
    MULTI_FILE_AGGREGATE,

    /** Operates over a recursively selected directory structure (e.g. Duplicate Finder, Ephemeral Search). */
    DIRECTORY_TREE
}
