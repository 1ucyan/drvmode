package com.haval.modebar;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Lets the system installer read the downloaded update, and nothing else, for as long as it was asked to. */
public class ApkProvider extends ContentProvider {
    private static final String TYPE = "application/vnd.android.package-archive";
    private static final Uri APK = Uri.parse("content://com.haval.modebar.update/DrvMode-F7.apk");

    static Intent install(String action) {
        return new Intent(action).setDataAndType(APK, TYPE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!APK.equals(uri) || !"r".equals(mode)) {
            throw new FileNotFoundException(uri + " " + mode);
        }
        return ParcelFileDescriptor.open(file(), ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Cursor query(Uri uri, String[] columns, String where, String[] values, String order) {
        MatrixCursor cursor = new MatrixCursor(new String[] {OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.addRow(new Object[] {file().getName(), file().length()});
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        return TYPE;
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String where, String[] values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String where, String[] args) {
        throw new UnsupportedOperationException();
    }

    private File file() {
        Context context = getContext();
        return Updater.apk(context);
    }
}
