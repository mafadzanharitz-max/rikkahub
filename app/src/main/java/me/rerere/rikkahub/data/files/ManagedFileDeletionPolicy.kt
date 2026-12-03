package me.rerere.rikkahub.data.files

/**
 * Managed-file metadata and Knowledge scope may be removed only after the bytes are gone.
 * A file that was already absent is also safe to forget.
 */
internal fun shouldRemoveManagedFileRecord(
    fileExisted: Boolean,
    deletionSucceeded: Boolean,
): Boolean = !fileExisted || deletionSucceeded
