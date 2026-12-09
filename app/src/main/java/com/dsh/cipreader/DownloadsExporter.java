package com.dsh.cipreader;

import android.annotation.TargetApi;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import java.io.IOException;
import java.io.OutputStream;
import java.util.List;

/**
 * MediaStore Downloads writer, kept separate so older Android versions never
 * load a class that references API 29 types.
 */
@TargetApi(Build.VERSION_CODES.Q)
public final class DownloadsExporter {

    private DownloadsExporter() {
    }

    public static String writeRows(ContentResolver resolver, String fileName, List<String[]> rows)
            throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, "text/csv");
        values.put(MediaStore.MediaColumns.RELATIVE_PATH,
                Environment.DIRECTORY_DOWNLOADS + "/DSH-Go");
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        Uri uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
        if (uri == null) {
            throw new IOException("无法在下载目录创建文件");
        }
        try (OutputStream os = resolver.openOutputStream(uri, "w")) {
            if (os == null) throw new IOException("无法写入下载目录");
            CsvWriter.writeRows(os, rows);
        }
        values.clear();
        values.put(MediaStore.MediaColumns.IS_PENDING, 0);
        resolver.update(uri, values, null, null);
        return "下载/DSH-Go/" + fileName;
    }
}
