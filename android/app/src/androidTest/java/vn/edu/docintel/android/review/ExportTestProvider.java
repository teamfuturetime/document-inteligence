package vn.edu.docintel.android.review;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Synthetic test APK only. One cache file; never resolves arbitrary user paths. */
public final class ExportTestProvider extends ContentProvider {
    private static volatile CountDownLatch gate = new CountDownLatch(0);
    private static volatile boolean started;
    private static final AtomicInteger opened = new AtomicInteger();
    private static final AtomicInteger closed = new AtomicInteger();
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) { return "application/json"; }
    @Override public Cursor query(Uri uri, String[] p, String s, String[] a, String o) { return null; }
    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String s, String[] a) { throw new UnsupportedOperationException(); }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        if ("hold".equals(method)) { gate = new CountDownLatch(1); started = false; }
        if ("release".equals(method)) gate.countDown();
        Bundle result = new Bundle(); result.putBoolean("started", started);
        result.putInt("opened", opened.get()); result.putInt("closed", closed.get()); return result;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if ("denied".equals(uri.getLastPathSegment())) throw new SecurityException("synthetic denied destination");
        if ("unavailable".equals(uri.getLastPathSegment())) throw new FileNotFoundException("synthetic unavailable destination");
        if ("held".equals(uri.getLastPathSegment())) {
            started = true;
            try { if (!gate.await(10, TimeUnit.SECONDS)) throw new FileNotFoundException("bounded test gate"); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new FileNotFoundException("interrupted"); }
        }
        File file = new File(getContext().getCacheDir(), "synthetic-export.json");
        try {
            ParcelFileDescriptor result = ParcelFileDescriptor.open(file, "r".equals(mode) ? ParcelFileDescriptor.MODE_READ_ONLY :
                ParcelFileDescriptor.MODE_WRITE_ONLY | ParcelFileDescriptor.MODE_CREATE | ParcelFileDescriptor.MODE_TRUNCATE,
                new Handler(Looper.getMainLooper()), failure -> closed.incrementAndGet());
            opened.incrementAndGet();
            return result;
        } catch (IOException failure) {
            FileNotFoundException rejected = new FileNotFoundException("Synthetic destination unavailable");
            rejected.initCause(failure); throw rejected;
        }
    }
}
