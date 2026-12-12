# Vendored requery sqlite-android

Vendored from [requery/sqlite-android](https://github.com/requery/sqlite-android).

- Upstream commit: `80cedc8888df2fe1d22d7f9bf8d9287f621624be`
- Upstream module: `sqlite-android`
- License: Apache-2.0; see [LICENSE](LICENSE).
- SQLite amalgamation: 3.50.4, fetched from the same official SQLite archive used by this upstream revision.
- Product ABI: `armeabi-v7a`.

## Local security patch

`src/main/jni/sqlite/android_database_SQLiteConnection.cpp` changes
`nativeLoadExtension()` to use `sqlite3_db_config(SQLITE_DBCONFIG_ENABLE_LOAD_EXTENSION)`.
Only the C extension-loading API is enabled while the configured extension is loaded, then it is disabled.
The SQL `load_extension()` function remains unavailable. The error pointer is initialized and error
formatting safely falls back to `sqlite3_errmsg()` when SQLite does not allocate an error string.

Review native ABI, FTS5/tokenizer behavior, Android API 27 compatibility, and Release packaging before
updating the upstream revision or SQLite amalgamation.
