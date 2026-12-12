package me.rerere.rikkahub.data.files

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ManagedFileDeletionPolicyTest {
    @Test
    fun retainsMetadataWhenPhysicalDeletionFails() {
        assertFalse(shouldRemoveManagedFileRecord(fileExisted = true, deletionSucceeded = false))
    }

    @Test
    fun removesMetadataWhenPhysicalFileWasDeleted() {
        assertTrue(shouldRemoveManagedFileRecord(fileExisted = true, deletionSucceeded = true))
    }

    @Test
    fun removesStaleMetadataWhenPhysicalFileIsAlreadyMissing() {
        assertTrue(shouldRemoveManagedFileRecord(fileExisted = false, deletionSucceeded = false))
    }
}
