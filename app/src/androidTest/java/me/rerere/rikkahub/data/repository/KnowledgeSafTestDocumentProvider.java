package me.rerere.rikkahub.data.repository;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.util.Base64;

import java.io.FileNotFoundException;
import java.io.IOException;

public final class KnowledgeSafTestDocumentProvider extends ContentProvider {
    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(
            Uri uri,
            String[] projection,
            String selection,
            String[] selectionArgs,
            String sortOrder
    ) {
        String[] columns = projection == null
                ? new String[] { OpenableColumns.DISPLAY_NAME }
                : projection;
        MatrixCursor cursor = new MatrixCursor(columns);
        Object[] row = new Object[columns.length];
        String displayName = uri.getQueryParameter("name");
        if (displayName == null) {
            displayName = "saf-source.txt";
        }
        for (int index = 0; index < columns.length; index++) {
            if (OpenableColumns.DISPLAY_NAME.equals(columns[index])) {
                row[index] = displayName;
            }
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return "text/plain";
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        String encoded = uri.getQueryParameter("data");
        if (encoded == null) {
            throw new FileNotFoundException("SAF fixture payload was not provided");
        }
        byte[] payload;
        try {
            payload = Base64.decode(encoded, Base64.DEFAULT);
        } catch (IllegalArgumentException error) {
            FileNotFoundException failure = new FileNotFoundException("SAF fixture payload is invalid");
            failure.initCause(error);
            throw failure;
        }

        final ParcelFileDescriptor[] pipe;
        try {
            pipe = ParcelFileDescriptor.createPipe();
        } catch (IOException error) {
            FileNotFoundException failure = new FileNotFoundException("Unable to create SAF fixture pipe");
            failure.initCause(error);
            throw failure;
        }

        Thread writer = new Thread(() -> {
            try (ParcelFileDescriptor.AutoCloseOutputStream output =
                         new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                output.write(payload);
            } catch (IOException ignored) {
                // The consumer may close the stream early; that is a valid cancellation path.
            }
        }, "knowledge-saf-fixture-writer");
        writer.start();
        return pipe[0];
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        return null;
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        return 0;
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        return 0;
    }
}
