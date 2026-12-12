package me.rerere.rikkahub.data.repository

import me.rerere.rikkahub.data.db.entity.MessageNodeEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class UnreadableMessageNodePreservationTest {
    @Test
    fun `preserves unreadable rows between their surviving neighbors`() {
        val previous = listOf(
            node("a", 0, "[]"),
            node("unknown-1", 1, "not-json"),
            node("unknown-2", 2, "not-json"),
            node("b", 3, "[]"),
            node("c", 4, "[]"),
        )

        val result = preserveUnreadableMessageNodeOrder(
            readableNodes = listOf(node("a", 0, "new-a"), node("b", 1, "new-b"), node("c", 2, "new-c")),
            previousNodes = previous,
            unreadableNodeIds = setOf("unknown-1", "unknown-2"),
        )

        assertEquals(listOf("a", "unknown-1", "unknown-2", "b", "c"), result.map { it.id })
        assertEquals(listOf(0, 1, 2, 3, 4), result.map { it.nodeIndex })
        assertEquals("not-json", result[1].messages)
        assertEquals("not-json", result[2].messages)
    }

    @Test
    fun `retains all unreadable rows when no readable nodes remain`() {
        val previous = listOf(
            node("unknown-1", 4, "raw-one"),
            node("unknown-2", 9, "raw-two"),
        )

        val result = preserveUnreadableMessageNodeOrder(
            readableNodes = emptyList(),
            previousNodes = previous,
            unreadableNodeIds = setOf("unknown-1", "unknown-2"),
        )

        assertEquals(listOf("unknown-1", "unknown-2"), result.map { it.id })
        assertEquals(listOf(0, 1), result.map { it.nodeIndex })
        assertEquals(listOf("raw-one", "raw-two"), result.map { it.messages })
    }

    @Test
    fun `preserves relative order of trailing unreadable rows after predecessor`() {
        val previous = listOf(
            node("a", 0, "[]"),
            node("unknown-1", 1, "raw-one"),
            node("unknown-2", 2, "raw-two"),
        )

        val result = preserveUnreadableMessageNodeOrder(
            readableNodes = listOf(node("a", 0, "new-a")),
            previousNodes = previous,
            unreadableNodeIds = setOf("unknown-1", "unknown-2"),
        )

        assertEquals(listOf("a", "unknown-1", "unknown-2"), result.map { it.id })
        assertEquals(listOf("raw-one", "raw-two"), result.drop(1).map { it.messages })
    }

    @Test
    fun `keeps unreadable row in place when a new node is appended`() {
        val previous = listOf(
            node("a", 0, "[]"),
            node("unknown", 1, "raw-future-payload", selectIndex = 3),
            node("b", 2, "[]"),
        )

        val result = preserveUnreadableMessageNodeOrder(
            readableNodes = listOf(
                node("a", 0, "new-a"),
                node("b", 1, "new-b"),
                node("new", 2, "new-node"),
            ),
            previousNodes = previous,
            unreadableNodeIds = setOf("unknown"),
        )

        assertEquals(listOf("a", "unknown", "b", "new"), result.map { it.id })
        assertEquals("raw-future-payload", result[1].messages)
        assertEquals(3, result[1].selectIndex)
    }

    @Test
    fun `places unreadable row before surviving successor when predecessor was deleted`() {
        val previous = listOf(node("a", 0, "[]"), node("unknown", 1, "bad"), node("b", 2, "[]"))

        val result = preserveUnreadableMessageNodeOrder(
            readableNodes = listOf(node("b", 0, "new-b")),
            previousNodes = previous,
            unreadableNodeIds = setOf("unknown"),
        )

        assertEquals(listOf("unknown", "b"), result.map { it.id })
    }

    @Test
    fun `places unreadable row after surviving predecessor when successor was deleted`() {
        val previous = listOf(node("a", 0, "[]"), node("unknown", 1, "bad"), node("b", 2, "[]"))

        val result = preserveUnreadableMessageNodeOrder(
            readableNodes = listOf(node("a", 0, "new-a"), node("c", 1, "new-c")),
            previousNodes = previous,
            unreadableNodeIds = setOf("unknown"),
        )

        assertEquals(listOf("a", "unknown", "c"), result.map { it.id })
    }

    @Test
    fun `uses successor anchor deterministically after readable nodes are reordered`() {
        val previous = listOf(node("a", 0, "[]"), node("unknown", 1, "bad"), node("b", 2, "[]"))

        val result = preserveUnreadableMessageNodeOrder(
            readableNodes = listOf(node("b", 0, "new-b"), node("a", 1, "new-a")),
            previousNodes = previous,
            unreadableNodeIds = setOf("unknown"),
        )

        assertEquals(listOf("unknown", "b", "a"), result.map { it.id })
    }

    @Test
    fun `falls back to bounded old position when both readable anchors disappeared`() {
        val previous = listOf(node("a", 0, "[]"), node("unknown", 1, "bad"), node("b", 2, "[]"))

        val result = preserveUnreadableMessageNodeOrder(
            readableNodes = listOf(node("x", 0, "new-x"), node("y", 1, "new-y")),
            previousNodes = previous,
            unreadableNodeIds = setOf("unknown"),
        )

        assertEquals(listOf("x", "unknown", "y"), result.map { it.id })
    }

    @Test
    fun `rejects duplicate persisted IDs and unreadable ID collisions`() {
        val duplicatePrevious = listOf(node("unknown", 0, "bad"), node("unknown", 1, "bad"))

        assertThrows(IllegalArgumentException::class.java) {
            preserveUnreadableMessageNodeOrder(emptyList(), duplicatePrevious, setOf("unknown"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            preserveUnreadableMessageNodeOrder(
                listOf(node("unknown", 0, "[]")),
                listOf(node("unknown", 1, "bad")),
                setOf("unknown"),
            )
        }
    }

    private fun node(id: String, index: Int, messages: String, selectIndex: Int = 0) = MessageNodeEntity(
        id = id,
        conversationId = "conversation-1",
        nodeIndex = index,
        messages = messages,
        selectIndex = selectIndex,
    )
}
