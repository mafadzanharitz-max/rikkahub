#!/usr/bin/env python3
"""Execute the repository's Knowledge 35->36->37->38 migration SQL on host SQLite.

This verifies migration SQL, schema shape, scope-key backfill, uniqueness, FK
cascade and preservation of existing chunks when embedding columns are added.
It does NOT verify Room/Requery runtime, Android SQLite behavior, or the ARMv7
native FTS5 tokenizer.
"""
from __future__ import annotations

import ast
import re
import sqlite3
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
MIGRATIONS = ROOT / "app/src/main/java/me/rerere/rikkahub/data/db/migrations"


def migration_statements(filename: str) -> list[str]:
    source = (MIGRATIONS / filename).read_text(encoding="utf-8")
    marker = "db.execSQL("
    expressions: list[str] = []
    offset = 0

    # Scan Kotlin call boundaries while respecting normal and triple-quoted strings.
    while (start := source.find(marker, offset)) >= 0:
        i = start + len(marker)
        expression_start = i
        depth = 1
        in_string = False
        in_raw_string = False
        escaped = False
        while i < len(source) and depth:
            if in_raw_string:
                if source.startswith('"""', i):
                    in_raw_string = False
                    i += 3
                    continue
                i += 1
                continue
            if in_string:
                char = source[i]
                if escaped:
                    escaped = False
                elif char == "\\":
                    escaped = True
                elif char == '"':
                    in_string = False
                i += 1
                continue
            if source.startswith('"""', i):
                in_raw_string = True
                i += 3
                continue
            char = source[i]
            if char == '"':
                in_string = True
            elif char == '(':
                depth += 1
            elif char == ')':
                depth -= 1
            i += 1
        if depth:
            raise AssertionError(f"Unterminated db.execSQL call in {filename}")
        expressions.append(source[expression_start:i - 1].strip())
        offset = i

    if not expressions:
        raise AssertionError(f"No db.execSQL calls found in {filename}")

    statements: list[str] = []
    for expression in expressions:
        if expression.startswith('"""'):
            end = expression.find('"""', 3)
            if end < 0:
                raise AssertionError(f"Unterminated Kotlin raw string in {filename}")
            statements.append(expression[3:end].strip())
            continue
        literals = re.findall(r'"(?:\\.|[^"\\])*"', expression)
        if not literals:
            raise AssertionError(f"Unsupported SQL expression in {filename}: {expression}")
        statements.append("".join(ast.literal_eval(item) for item in literals))
    return statements


def apply_migration(connection: sqlite3.Connection, filename: str) -> None:
    connection.execute("BEGIN")
    try:
        for statement in migration_statements(filename):
            connection.execute(statement)
        connection.commit()
    except Exception:
        connection.rollback()
        raise


class KnowledgeMigrationSqlTest(unittest.TestCase):
    def setUp(self) -> None:
        self.connection = sqlite3.connect(":memory:")
        self.connection.execute("PRAGMA foreign_keys = ON")
        apply_migration(self.connection, "Migration_35_36.kt")

    def tearDown(self) -> None:
        self.connection.close()

    def _insert_source(self, source_id: str, uri: str, workspace_id: str | None) -> None:
        columns = {row[1] for row in self.connection.execute("PRAGMA table_info(knowledge_sources)")}
        if "scope_key" in columns:
            self.connection.execute(
                """
                INSERT INTO knowledge_sources(
                    id, source_uri, workspace_id, display_name, mime_type, size_bytes,
                    content_sha256, status, indexed_at, error_message, created_at, updated_at,
                    scope_key
                ) VALUES (?, ?, ?, ?, 'text/plain', 1, 'sha256', 'INDEXED', NULL, NULL, 1, 1, ?)
                """,
                (source_id, uri, workspace_id, source_id, workspace_id or ""),
            )
        else:
            self.connection.execute(
                """
                INSERT INTO knowledge_sources(
                    id, source_uri, workspace_id, display_name, mime_type, size_bytes,
                    content_sha256, status, indexed_at, error_message, created_at, updated_at
                ) VALUES (?, ?, ?, ?, 'text/plain', 1, 'sha256', 'INDEXED', NULL, NULL, 1, 1)
                """,
                (source_id, uri, workspace_id, source_id),
            )

    def test_35_to_36_creates_expected_knowledge_tables_and_indexes(self) -> None:
        tables = {
            row[0] for row in self.connection.execute(
                "SELECT name FROM sqlite_master WHERE type = 'table'"
            )
        }
        self.assertTrue({"knowledge_sources", "knowledge_chunks"} <= tables)

        source_columns = {
            row[1] for row in self.connection.execute("PRAGMA table_info(knowledge_sources)")
        }
        self.assertTrue({
            "id", "source_uri", "workspace_id", "display_name", "mime_type",
            "size_bytes", "content_sha256", "status", "indexed_at",
            "error_message", "created_at", "updated_at",
        } <= source_columns)

        indexes = {
            row[1] for row in self.connection.execute("PRAGMA index_list(knowledge_sources)")
        }
        self.assertTrue({
            "index_knowledge_sources_source_uri",
            "index_knowledge_sources_workspace_id",
            "index_knowledge_sources_status",
        } <= indexes)

    def test_36_to_37_backfills_workspace_and_global_scope_keys(self) -> None:
        self._insert_source("workspace-source", "file:///same.txt", "workspace-a")
        self._insert_source("global-source", "file:///global.txt", None)
        self.connection.commit()

        apply_migration(self.connection, "Migration_36_37.kt")

        rows = dict(self.connection.execute("SELECT id, scope_key FROM knowledge_sources"))
        self.assertEqual("workspace-a", rows["workspace-source"])
        self.assertEqual("", rows["global-source"])

        indexes = {
            row[1] for row in self.connection.execute("PRAGMA index_list(knowledge_sources)")
        }
        self.assertIn("index_knowledge_sources_scope_key_source_uri", indexes)
        self.assertNotIn("index_knowledge_sources_source_uri", indexes)

    def test_same_uri_is_unique_within_scope_but_allowed_across_workspaces(self) -> None:
        self._insert_source("source-a", "file:///shared.txt", "workspace-a")
        self.connection.commit()
        apply_migration(self.connection, "Migration_36_37.kt")

        with self.assertRaises(sqlite3.IntegrityError):
            self._insert_source("duplicate-a", "file:///shared.txt", "workspace-a")

        self._insert_source("source-b", "file:///shared.txt", "workspace-b")
        self.connection.commit()
        self.assertEqual(
            2,
            self.connection.execute(
                "SELECT COUNT(*) FROM knowledge_sources WHERE source_uri = 'file:///shared.txt'"
            ).fetchone()[0],
        )

    def test_global_scope_uri_remains_unique(self) -> None:
        self._insert_source("global-a", "file:///global.txt", None)
        self.connection.commit()
        apply_migration(self.connection, "Migration_36_37.kt")

        with self.assertRaises(sqlite3.IntegrityError):
            self._insert_source("global-b", "file:///global.txt", None)

    def test_chunk_foreign_key_cascades_when_source_is_deleted(self) -> None:
        self._insert_source("source-a", "file:///a.txt", "workspace-a")
        self.connection.execute(
            """
            INSERT INTO knowledge_chunks(
                id, source_id, ordinal, content, char_start, char_end,
                page_number, token_estimate
            ) VALUES ('chunk-a', 'source-a', 0, 'content', 0, 7, NULL, 1)
            """
        )
        self.connection.commit()

        self.connection.execute("DELETE FROM knowledge_sources WHERE id = 'source-a'")
        self.assertEqual(
            0,
            self.connection.execute(
                "SELECT COUNT(*) FROM knowledge_chunks WHERE id = 'chunk-a'"
            ).fetchone()[0],
        )


    def test_37_to_38_adds_optional_embeddings_without_losing_existing_chunks(self) -> None:
        self._insert_source("source-embedding", "file:///embedding.txt", "workspace-a")
        self.connection.commit()
        apply_migration(self.connection, "Migration_36_37.kt")
        self.connection.execute(
            """
            INSERT INTO knowledge_chunks(
                id, source_id, ordinal, content, char_start, char_end,
                page_number, token_estimate
            ) VALUES ('chunk-existing', 'source-embedding', 0, 'preserved text', 0, 14, NULL, 4)
            """
        )
        self.connection.commit()
        apply_migration(self.connection, "Migration_37_38.kt")
        columns = {row[1] for row in self.connection.execute("PRAGMA table_info(knowledge_chunks)")}
        self.assertTrue({"embedding", "embedding_model_key", "embedding_dimension"} <= columns)
        indexes = {row[1] for row in self.connection.execute("PRAGMA index_list(knowledge_chunks)")}
        self.assertIn("index_knowledge_chunks_embedding_model_key", indexes)
        row = self.connection.execute(
            "SELECT content, embedding, embedding_model_key, embedding_dimension FROM knowledge_chunks WHERE id = 'chunk-existing'"
        ).fetchone()
        self.assertEqual("preserved text", row[0])
        self.assertEqual((None, None, None), row[1:])

if __name__ == "__main__":
    unittest.main()
