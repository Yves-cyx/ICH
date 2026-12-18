package com.yingjian.feiyi.feature.waterfall;

import android.content.ClipData;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.MediaStore.Video.Media;
import android.util.Log;
import androidx.annotation.RequiresApi;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InterruptedIOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

/** A share grants temporary access to one cached MP4. Only Save creates a public copy. */
final class StageMovies {
    public static final class Provider extends FileProvider {}

    private static final String MIME = "video/mp4";
    private static final String ALBUM = "水帘洞";
    private static final String TAG = "StageMovies";

    private StageMovies() {}

    static File create(Context context) throws IOException {
        File folder = directory(context.getCacheDir(), "waterfall-movies");
        // A receiving app may still be reading the previous show after the stage closes.
        long cutoff = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(1);
        File[] previous = folder.listFiles();
        if (previous != null) {
            for (File file : previous) {
                checkCancelled();
                if (file.getName().endsWith(".mp4") && file.lastModified() < cutoff) discard(file);
            }
        }
        checkCancelled();
        return File.createTempFile(ALBUM + "-", ".mp4", folder);
    }

    static Intent share(Context context, File movie) {
        Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".waterfall.movies", movie);
        Intent intent = new Intent(Intent.ACTION_SEND).setType(MIME)
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri(movie.getName(), uri));
        return intent;
    }

    static Uri save(Context context, File movie) throws IOException {
        checkCancelled();
        String date = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.ROOT).format(new Date());
        String name = ALBUM + "_" + date + ".mp4";
        if (Build.VERSION.SDK_INT >= 29) return publish(context.getContentResolver(), movie, name);
        return saveLegacy(context, movie, name);
    }

    @RequiresApi(29)
    private static Uri publish(ContentResolver resolver, File movie, String name) throws IOException {
        ContentValues values = new ContentValues();
        values.put(Media.DISPLAY_NAME, name);
        values.put(Media.MIME_TYPE, MIME);
        values.put(Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/" + ALBUM);
        values.put(Media.IS_PENDING, 1);
        Uri uri = resolver.insert(Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values);
        if (uri == null) throw new IOException("Cannot create gallery entry");
        try {
            try (OutputStream out = resolver.openOutputStream(uri, "w")) {
                if (out == null) throw new IOException("Cannot open gallery entry");
                copy(movie, out);
            }
            checkCancelled();
            values.clear();
            values.put(Media.IS_PENDING, 0);
            if (resolver.update(uri, values, null, null) != 1) throw new IOException("Cannot publish movie");
            return uri;
        } catch (IOException | RuntimeException | OutOfMemoryError failure) {
            try {
                resolver.delete(uri, null, null);
            } catch (RuntimeException cleanup) {
                failure.addSuppressed(cleanup);
            }
            throw failure;
        }
    }

    @SuppressWarnings("deprecation") // Android 7–9 only. The activity requests storage access on Save.
    private static Uri saveLegacy(Context context, File movie, String name) throws IOException {
        File root = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES);
        File folder = directory(root, ALBUM);
        File target = new File(folder, name);
        File partial = File.createTempFile(".stage-", ".tmp", folder);
        try {
            try (OutputStream out = new FileOutputStream(partial)) {
                copy(movie, out);
            }
            checkCancelled();
            if (target.exists() || !partial.renameTo(target)) throw new IOException("Cannot publish movie");
        } finally {
            discard(partial);
        }
        MediaScannerConnection.scanFile(context, new String[]{target.getAbsolutePath()},
                new String[]{MIME}, null);
        // The scanner runs asynchronously. Never pass this local path to an external app.
        return Uri.fromFile(target);
    }

    private static void copy(File movie, OutputStream out) throws IOException {
        try (FileInputStream in = new FileInputStream(movie)) {
            long size = in.getChannel().size();
            byte[] buffer = new byte[64 * 1024];
            long written = 0;
            int count;
            while ((count = in.read(buffer)) != -1) {
                checkCancelled();
                out.write(buffer, 0, count);
                written += count;
            }
            if (written == 0 || written != size) throw new IOException("Incomplete movie");
        }
    }

    private static void checkCancelled() throws InterruptedIOException {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException("Save cancelled");
    }

    private static File directory(File root, String name) throws IOException {
        File folder = new File(root, name);
        if (!folder.isDirectory() && !folder.mkdirs() && !folder.isDirectory()) {
            throw new IOException("Cannot create movie directory");
        }
        return folder;
    }

    private static void discard(File file) {
        if (file.exists() && !file.delete()) Log.w(TAG, "Cannot remove expired or incomplete movie");
    }
}
