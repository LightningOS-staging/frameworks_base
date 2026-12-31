/*
 * SPDX-FileCopyrightText: 2026 LightningOS
 * SPDX-License-Identifier: Apache-2.0
 */

package com.android.packageinstaller.v2.ui;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Process;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.FileNotFoundException;

public final class ApkFile {

    private final Context mContext;
    private final Uri mUri;
    private final long mSize;

    private ApkFile(Context context, Uri uri, long size) {
        mContext = context;
        mUri = uri;
        mSize = size;
    }

    public static boolean isWritable(@NonNull Context context, @NonNull Uri uri) {
        return context.checkUriPermission(uri, Process.myPid(), Process.myUid(),
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    @Nullable
    public static ApkFile from(@NonNull Context context, @Nullable Uri uri) {
        if (uri == null || !DocumentsContract.isDocumentUri(context, uri)
                || !isWritable(context, uri)) {
            return null;
        }
        final String[] columns = {Document.COLUMN_FLAGS, Document.COLUMN_SIZE};
        try (Cursor cursor = context.getContentResolver().query(uri, columns, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()
                    || (cursor.getInt(0) & Document.FLAG_SUPPORTS_DELETE) == 0) {
                return null;
            }
            return new ApkFile(context, uri, cursor.getLong(1));
        } catch (RuntimeException e) {
            return null;
        }
    }

    public long getSize() {
        return mSize;
    }

    public boolean delete() {
        try {
            return DocumentsContract.deleteDocument(mContext.getContentResolver(), mUri);
        } catch (FileNotFoundException | RuntimeException e) {
            return false;
        }
    }
}
