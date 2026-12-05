package vn.edu.docintel.android.upload;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Test APK only. Deterministic gates, bounded emergency release, platform-only runtime. */
public final class UploadGateProvider extends ContentProvider {
    private static volatile CountDownLatch gate = new CountDownLatch(0);
    private static final AtomicInteger started = new AtomicInteger();
    private static final AtomicInteger canceled = new AtomicInteger();
    private static final List<ParcelFileDescriptor> writers = new ArrayList<>();
    @Override public boolean onCreate() { return true; }
    private static void hold(CancellationSignal signal, boolean cooperative) {
        if (signal != null) signal.setOnCancelListener(canceled::incrementAndGet);
        started.incrementAndGet();
        long end = android.os.SystemClock.elapsedRealtime() + 20000;
        while (gate.getCount() > 0) {
            if (cooperative && signal != null) signal.throwIfCanceled();
            if (android.os.SystemClock.elapsedRealtime() >= end) throw new IllegalStateException("Test gate emergency deadline");
            try { gate.await(20, TimeUnit.MILLISECONDS); }
            catch (InterruptedException ignored) { /* hostile provider ignores worker interruption */ }
        }
    }
    @Override public String getType(Uri uri) {
        if ("held-type".equals(uri.getLastPathSegment())) hold(null, false);
        return "image/png";
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
        return query(uri, projection, selection, args, order, null);
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order, CancellationSignal signal) {
        if ("held-query".equals(uri.getLastPathSegment())) hold(signal, true);
        MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.addRow(new Object[]{"synthetic.png", 1}); return cursor;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        return openFile(uri, mode, null);
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode, CancellationSignal signal) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new SecurityException("read only");
        String kind = uri.getLastPathSegment();
        if ("held-open".equals(kind)) hold(signal, true);
        if ("hostile-open".equals(kind)) hold(signal, false);
        if ("late-pipe".equals(kind)) hold(signal, false);
        try {
            if ("held-read".equals(kind) || "late-pipe".equals(kind)) {
                ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
                synchronized (writers) { writers.add(pipe[1]); }
                started.incrementAndGet(); return pipe[0];
            }
            File file = File.createTempFile("upload-input-", ".png", getContext().getCacheDir());
            try (FileOutputStream output = new FileOutputStream(file)) {
                Bitmap bitmap = Bitmap.createBitmap(160, 100, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(Color.BLUE); bitmap.compress(Bitmap.CompressFormat.PNG, 95, output); bitmap.recycle();
            }
            ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            file.delete(); return descriptor;
        } catch (IOException failure) { throw new FileNotFoundException("Synthetic provider IO failed"); }
    }
    @Override public AssetFileDescriptor openAssetFile(Uri uri, String mode, CancellationSignal signal) throws FileNotFoundException {
        return new AssetFileDescriptor(openFile(uri, mode, signal), 0, AssetFileDescriptor.UNKNOWN_LENGTH);
    }
    @Override public AssetFileDescriptor openTypedAssetFile(Uri uri, String filter, Bundle opts, CancellationSignal signal) throws FileNotFoundException {
        return openAssetFile(uri, "r", signal);
    }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        if ("hold".equals(method)) { gate = new CountDownLatch(1); started.set(0); canceled.set(0); }
        if ("unblock".equals(method)) gate.countDown();
        if ("release".equals(method)) {
            gate.countDown();
            synchronized (writers) {
                for (ParcelFileDescriptor writer : writers) try { writer.close(); } catch (IOException ignored) { }
                writers.clear();
            }
        }
        int closed = 0;
        synchronized (writers) {
            for (ParcelFileDescriptor writer : writers) try {
                StructPollfd poll = new StructPollfd(); poll.fd = writer.getFileDescriptor(); poll.events = (short) OsConstants.POLLOUT;
                Os.poll(new StructPollfd[]{poll}, 0);
                if ((poll.revents & OsConstants.POLLERR) != 0) closed++;
            } catch (Exception failure) { throw new IllegalStateException("Cannot inspect test pipe", failure); }
        }
        Bundle result = new Bundle(); result.putInt("started", started.get()); result.putInt("canceled", canceled.get());
        result.putInt("closed", closed); return result;
    }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] args) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] args) { throw new UnsupportedOperationException(); }
}
