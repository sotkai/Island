package dev.sotkai.island;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/** A read-only, per-export URI. Only rendered PNG files live in this private cache. */
public final class ExportProvider extends ContentProvider {
    private static final long LIFETIME = 60 * 60_000L;
    private static final String DIR = "exports";
    private static final Pattern PNG = Pattern.compile("[a-f0-9]{32}\\.png");

    static Uri write(Context context, Bitmap result) throws IOException {
        File folder = new File(context.getCacheDir(), DIR);
        if (!folder.mkdirs() && !folder.isDirectory()) throw new IOException();
        clean(folder);
        String filename = UUID.randomUUID().toString().replace("-", "") + ".png";
        File file = new File(folder, filename);
        try (FileOutputStream output = new FileOutputStream(file)) {
            if (!result.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException();
        }
        return new Uri.Builder().scheme("content").authority(context.getPackageName() + ".exports")
                .appendPath(filename).build();
    }

    private static void clean(File folder) {
        File[] files = folder.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.lastModified() < System.currentTimeMillis() - LIFETIME) {
                // Files that cannot be deleted are still rejected by resolve().
                file.delete();
            }
        }
    }

    @Override public boolean onCreate() {
        Context c = getContext();
        if (c != null) Apps.IO.execute(() -> clean(new File(c.getCacheDir(), DIR)));
        return true;
    }

    private File resolve(Uri uri) {
        Context c = getContext();
        String name = uri.getLastPathSegment();
        if (c == null || !uri.getAuthority().equals(c.getPackageName() + ".exports")
                || uri.getPathSegments().size() != 1 || name == null || !PNG.matcher(name).matches()) return null;
        File file = new File(new File(c.getCacheDir(), DIR), name);
        return file.isFile() && file.lastModified() >= System.currentTimeMillis() - LIFETIME ? file : null;
    }

    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        File file = resolve(uri);
        if (file == null || !"r".equals(mode)) throw new FileNotFoundException();
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override public String getType(Uri uri) { return "image/png"; }

    @Override public Cursor query(Uri uri, String[] projection, String selection,
                                  String[] args, String sortOrder) {
        File file = resolve(uri);
        if (file == null) return null;
        if (projection == null) projection = new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(projection, 1);
        MatrixCursor.RowBuilder row = cursor.newRow();
        for (String key : projection) {
            if (OpenableColumns.DISPLAY_NAME.equals(key)) row.add("Island.png");
            else if (OpenableColumns.SIZE.equals(key)) row.add(file.length());
            else row.add(null);
        }
        return cursor;
    }

    @Override public Uri insert(Uri u, ContentValues v) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri u, ContentValues v, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u, String s, String[] a) { throw new UnsupportedOperationException(); }
}
