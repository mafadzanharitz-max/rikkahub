package io.requery.android.database.sqlite;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteException;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import java.io.File;
import java.util.Locale;
import org.junit.Test;
import org.junit.runner.RunWith;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

@RunWith(AndroidJUnit4.class)
public class SQLiteExtensionSecurityTest {
    @Test
    public void customExtensionLoadsWithoutExposingSqlLoadExtension() {
        Context targetContext = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Context testContext = InstrumentationRegistry.getInstrumentation().getContext();
        File extension = new File(testContext.getApplicationInfo().nativeLibraryDir, "libsimple.so");
        assertTrue("Expected libsimple.so in the instrumentation APK", extension.isFile());

        File databaseFile = new File(targetContext.getCacheDir(), "sqlite-extension-security.db");
        SQLiteDatabaseConfiguration configuration = new SQLiteDatabaseConfiguration(
                databaseFile.getAbsolutePath(), SQLiteDatabase.CREATE_IF_NECESSARY);
        configuration.customExtensions.add(new SQLiteCustomExtension(extension.getAbsolutePath(), null));

        SQLiteDatabase database = SQLiteDatabase.openDatabase(configuration, null, null);
        try {
            database.execSQL("CREATE VIRTUAL TABLE search USING fts5(text, tokenize='simple')");
            database.execSQL("INSERT INTO search(text) VALUES ('hello extension')");
            assertEquals(1L, database.longForQuery(
                    "SELECT count(*) FROM search WHERE search MATCH 'hello'", null));

            try (Cursor ignored = database.rawQuery(
                    "SELECT load_extension(?)", new String[]{extension.getAbsolutePath()})) {
                fail("SQL load_extension() must remain unavailable after native extension registration");
            } catch (SQLiteException expected) {
                String message = expected.getMessage();
                String normalized = message == null ? "" : message.toLowerCase(Locale.ROOT);
                assertTrue("Unexpected SQL extension-loader failure: " + message,
                        normalized.contains("no such function") || normalized.contains("not authorized"));
            }

            assertEquals(1L, database.longForQuery(
                    "SELECT count(*) FROM search WHERE search MATCH 'hello'", null));
        } finally {
            database.close();
            SQLiteDatabase.deleteDatabase(databaseFile);
        }
    }
}
