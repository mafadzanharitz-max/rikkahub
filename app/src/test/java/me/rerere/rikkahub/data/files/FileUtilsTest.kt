package me.rerere.rikkahub.data.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileUtilsTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `exclusive creation retries a collision without changing the existing file`() {
        val existing = folder.newFile("occupied.txt").apply { writeText("keep me") }
        val names = ArrayDeque(listOf("occupied.txt", "created.txt"))

        val created = FileUtils.createUniqueFile(folder.root, { names.removeFirst() })

        assertEquals("created.txt", created.name)
        assertTrue(created.isFile)
        assertEquals("keep me", existing.readText())
    }

    @Test
    fun `exclusive creation rejects repeated collisions and preserves existing content`() {
        val existing = folder.newFile("occupied.txt").apply { writeText("keep me") }

        val error = runCatching {
            FileUtils.createUniqueFile(folder.root, { "occupied.txt" }, maxAttempts = 2)
        }.exceptionOrNull()

        assertTrue(error is java.io.IOException)
        assertEquals("keep me", existing.readText())
    }
}
