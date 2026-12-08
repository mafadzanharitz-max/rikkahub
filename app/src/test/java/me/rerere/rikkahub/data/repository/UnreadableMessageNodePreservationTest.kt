package me.rerere.rikkahub.data.repository

import me.rerere.rikkahub.data.db.entity.MessageNodeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertThrows
import org.junit.Test

class UnreadableMessageNodePreservationTest {
    @Test
    fun `preserves raw unreadable rows after readable rows with unique ordered indexes`() {
        val readable = listOf(
            node(id = "readable-1", index = 9, messages = """[{"text":"new"}]"""),
            node(id = "readable-2", index = 12, messages = """[{"text":"newer"}]"""),
        )
        val unreadable = node(id = "legacy-broken", index = 1, messages = """[{"text":"broken\uD800"}]""")

        val result = appendPreservedUnreadableNodes(readable, listOf(unreadable))

        assertEquals(listOf("readable-1", "readable-2", "legacy-broken"), result.map { it.id })
        assertEquals(listOf(0, 1, 2), result.map { it.nodeIndex })
        assertEquals(unreadable.messages, result.last().messages)
        assertEquals(unreadable.selectIndex, result.last().selectIndex)
        assertNotSame(unreadable, result.last())
    }

    @Test
    fun `keeps an empty readable conversation's unreadable rows`() {
        val unreadable = node(id = "legacy-broken", index = 4, messages = "not-json")

        val result = appendPreservedUnreadableNodes(emptyList(), listOf(unreadable))

        assertEquals(listOf(unreadable.copy(nodeIndex = 0)), result)
    }

    @Test
    fun `rejects duplicate IDs instead of overwriting unreadable data`() {
        val readable = node(id = "same-id", index = 0, messages = "[]")
        val unreadable = node(id = "same-id", index = 1, messages = "not-json")

        assertThrows(IllegalArgumentException::class.java) {
            appendPreservedUnreadableNodes(listOf(readable), listOf(unreadable))
        }
    }

    private fun node(id: String, index: Int, messages: String) = MessageNodeEntity(
        id = id,
        conversationId = "conversation-1",
        nodeIndex = index,
        messages = messages,
        selectIndex = 0,
    )
}
