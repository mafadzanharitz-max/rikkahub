import unittest
from pathlib import Path


class SQLiteExtensionSecuritySourceTest(unittest.TestCase):
    def test_native_extension_loader_uses_c_api_only_and_closes_loading_window(self):
        source_path = (
            Path(__file__).resolve().parents[2]
            / "third_party/sqlite-android/src/main/jni/sqlite/android_database_SQLiteConnection.cpp"
        )
        source = source_path.read_text(encoding="utf-8")
        start = source.index("static void nativeLoadExtension(")
        end = source.index("static JNINativeMethod sMethods[]", start)
        function = source[start:end]

        self.assertIn("char* errorMessage = NULL;", function)
        self.assertIn("SQLITE_DBCONFIG_ENABLE_LOAD_EXTENSION, 1", function)
        self.assertIn("SQLITE_DBCONFIG_ENABLE_LOAD_EXTENSION, 0", function)
        self.assertNotIn("sqlite3_enable_load_extension", function)
        self.assertIn("sqlite3_errmsg(connection->db)", function)
        self.assertIn("sqlite3_free(errorMessage)", function)


if __name__ == "__main__":
    unittest.main()
