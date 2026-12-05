#!/usr/bin/env python3
"""Exercise the repository's actual Knowledge FTS SQL against host SQLite FTS5.

The host tokenizer is SQLite's built-in tokenizer, not Android's libsimple tokenizer.
This test specifically verifies the SQL join, INDEXED-state filter, and the two authorized
scope keys (Workspace + current conversation) without requiring an Android emulator or
changing the ARMv7 release ABI.
"""
from __future__ import annotations

import re
import sqlite3
import textwrap
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
REPOSITORY = ROOT / "app/src/main/java/me/rerere/rikkahub/data/repository/KnowledgeRepository.kt"


def load_search_sql() -> str:
    source = REPOSITORY.read_text(encoding="utf-8")
    match = re.search(
        r"db\.query\(\s*\"\"\"(.*?)\"\"\"\.trimIndent\(\)",
        source,
        flags=re.DOTALL,
    )
    if match is None:
        raise AssertionError("Could not locate KnowledgeRepository.search() SQL query")
    return textwrap.dedent(match.group(1)).replace("$STATUS_INDEXED", "INDEXED").strip()


class KnowledgeScopeSqlTest(unittest.TestCase):
    def setUp(self) -> None:
        self.connection = sqlite3.connect(":memory:")
        self.connection.create_function("simple_snippet", -1, lambda *_args: "")
        self.connection.executescript(
            """
            CREATE TABLE managed_files (
                id INTEGER PRIMARY KEY
            );
            CREATE TABLE workspaces (
                id TEXT PRIMARY KEY
            );
            CREATE TABLE knowledge_sources (
                id TEXT PRIMARY KEY,
                display_name TEXT NOT NULL,
                source_uri TEXT NOT NULL,
                workspace_id TEXT,
                scope_key TEXT NOT NULL,
                status TEXT NOT NULL
            );
            CREATE TABLE knowledge_chunks (
                id TEXT PRIMARY KEY,
                source_id TEXT NOT NULL,
                ordinal INTEGER NOT NULL,
                content TEXT NOT NULL,
                char_start INTEGER NOT NULL,
                char_end INTEGER NOT NULL,
                page_number INTEGER
            );
            CREATE VIRTUAL TABLE knowledge_chunks_fts USING fts5(
                content, chunk_id UNINDEXED, source_id UNINDEXED
            );
            """
        )
        self.connection.executemany(
            "INSERT INTO workspaces(id) VALUES (?)",
            [("workspace-a",), ("workspace-b",)],
        )
        self.search_sql = load_search_sql()
        self._add_source("source-a", "workspace-a", "workspace-a", "INDEXED", "orbit archive")
        self._add_source("source-b", "workspace-b", "workspace-b", "INDEXED", "comet archive")
        self._add_source("source-global", None, "", "INDEXED", "galaxy archive")
        self._add_source("source-pending", "workspace-a", "workspace-a", "PENDING", "pendingtoken archive")
        self._add_source("source-failed", "workspace-a", "workspace-a", "FAILED", "failedtoken archive")
        self._add_source("source-chat-a", None, "conversation:chat-a", "INDEXED", "chatonlytoken archive")
        self._add_source("source-chat-b", None, "conversation:chat-b", "INDEXED", "otherchatoken archive")

    def tearDown(self) -> None:
        self.connection.close()

    def _add_source(
        self, source_id: str, workspace_id: str | None, scope_key: str,
        status: str, content: str
    ) -> None:
        self.connection.execute(
            """
            INSERT INTO knowledge_sources(id, display_name, source_uri, workspace_id, scope_key, status)
            VALUES (?, ?, ?, ?, ?, ?)
            """,
            (source_id, source_id, f"workspace:///{source_id}", workspace_id, scope_key, status),
        )
        chunk_id = f"chunk-{source_id}"
        self.connection.execute(
            """
            INSERT INTO knowledge_chunks(id, source_id, ordinal, content, char_start, char_end, page_number)
            VALUES (?, ?, 0, ?, 0, ?, NULL)
            """,
            (chunk_id, source_id, content, len(content)),
        )
        self.connection.execute(
            "INSERT INTO knowledge_chunks_fts(content, chunk_id, source_id) VALUES (?, ?, ?)",
            (content, chunk_id, source_id),
        )
        self.connection.commit()

    def _add_chat_source(
        self, source_id: str, managed_file_id: int, content: str, managed_file_exists: bool
    ) -> None:
        self.connection.execute(
            """
            INSERT INTO knowledge_sources(id, display_name, source_uri, workspace_id, scope_key, status)
            VALUES (?, ?, ?, NULL, ?, 'INDEXED')
            """,
            (source_id, source_id, f"chatfile://{managed_file_id}", "conversation:chat-a"),
        )
        chunk_id = f"chunk-{source_id}"
        self.connection.execute(
            """
            INSERT INTO knowledge_chunks(id, source_id, ordinal, content, char_start, char_end, page_number)
            VALUES (?, ?, 0, ?, 0, ?, NULL)
            """,
            (chunk_id, source_id, content, len(content)),
        )
        self.connection.execute(
            "INSERT INTO knowledge_chunks_fts(content, chunk_id, source_id) VALUES (?, ?, ?)",
            (content, chunk_id, source_id),
        )
        if managed_file_exists:
            self.connection.execute(
                "INSERT INTO managed_files(id) VALUES (?)", (managed_file_id,)
            )
        self.connection.commit()

    def _search_source_ids(
        self, term: str, workspace_id: str | None, conversation_id: str | None = None
    ) -> list[str]:
        conversation_scope = f"conversation:{conversation_id}" if conversation_id else (workspace_id or "")
        cursor = self.connection.execute(
            self.search_sql,
            (term, workspace_id or "", conversation_scope, 20),
        )
        return [row[1] for row in cursor.fetchall()]

    def test_workspace_a_cannot_retrieve_workspace_b_source(self) -> None:
        self.assertEqual(["source-a"], self._search_source_ids("orbit", "workspace-a"))
        self.assertEqual([], self._search_source_ids("orbit", "workspace-b"))

    def test_workspace_b_cannot_retrieve_workspace_a_source(self) -> None:
        self.assertEqual(["source-b"], self._search_source_ids("comet", "workspace-b"))
        self.assertEqual([], self._search_source_ids("comet", "workspace-a"))

    def test_global_scope_cannot_retrieve_workspace_sources(self) -> None:
        self.assertEqual(["source-global"], self._search_source_ids("galaxy", None))
        self.assertEqual([], self._search_source_ids("orbit", None))

    def test_workspace_scope_cannot_retrieve_global_sources(self) -> None:
        self.assertEqual([], self._search_source_ids("galaxy", "workspace-a"))

    def test_pending_and_failed_sources_are_never_retrieved(self) -> None:
        self.assertEqual([], self._search_source_ids("pendingtoken", "workspace-a"))
        self.assertEqual([], self._search_source_ids("failedtoken", "workspace-a"))

    def test_chat_attachment_requires_a_managed_file_record(self) -> None:
        self._add_chat_source("source-chatfile-present", 101, "validchatfiletoken", True)
        self._add_chat_source("source-chatfile-missing", 102, "missingchatfiletoken", False)

        self.assertEqual(
            ["source-chatfile-present"],
            self._search_source_ids("validchatfiletoken", "workspace-a", "chat-a"),
        )
        self.assertEqual(
            [],
            self._search_source_ids("missingchatfiletoken", "workspace-a", "chat-a"),
        )

    def test_chat_attachments_are_visible_only_in_their_own_conversation(self) -> None:
        self.assertEqual(
            ["source-chat-a"],
            self._search_source_ids("chatonlytoken", "workspace-a", "chat-a"),
        )
        self.assertEqual(
            [],
            self._search_source_ids("chatonlytoken", "workspace-a", "chat-b"),
        )
        self.assertEqual([], self._search_source_ids("otherchatoken", None, "chat-a"))


if __name__ == "__main__":
    unittest.main()
