package vn.edu.docintel.android.selection;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Test APK process has no target APK Kotlin runtime. Keep its provider platform-only. */
public final class SyntheticImageProvider extends ContentProvider {
    private static volatile CountDownLatch gate = new CountDownLatch(0);
    private static volatile boolean started;
    @Override public boolean onCreate() { return true; }
    @Override public String getType(Uri uri) {
        String kind = uri.getLastPathSegment();
        if ("no-metadata".equals(kind)) return null;
        return "jpeg".equals(kind) || "invoice-jpeg".equals(kind) || "rotated".equals(kind) || "mismatch".equals(kind) ? "image/jpeg" : "image/png";
    }
    @Override public Cursor query(Uri uri, String[] projection, String selection, String[] selectionArgs, String sortOrder) {
        // getType() may swallow provider exceptions. Query/read access is the permission oracle.
        if ("denied".equals(uri.getLastPathSegment())) throw new SecurityException("synthetic permission loss");
        if ("no-metadata".equals(uri.getLastPathSegment())) throw new UnsupportedOperationException();
        MatrixCursor cursor = new MatrixCursor(new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.addRow(new Object[]{"synthetic.png", 1}); // False advertised size.
        return cursor;
    }
    @Override public Bundle call(String method, String arg, Bundle extras) {
        if ("hold".equals(method)) { gate = new CountDownLatch(1); started = false; }
        if ("release".equals(method)) gate.countDown();
        Bundle result = new Bundle(); result.putBoolean("started", started); return result;
    }
    @Override public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) throw new SecurityException("read only");
        String kind = uri.getLastPathSegment();
        if ("failure".equals(kind)) throw new IllegalStateException("synthetic provider failure");
        try {
            if ("held".equals(kind)) {
                started = true;
                try { if (!gate.await(8, TimeUnit.SECONDS)) throw new IOException("test gate deadline"); }
                catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new IOException("interrupted test gate"); }
            }
            File file = File.createTempFile("picker-fixture-", ".img", getContext().getCacheDir());
            try (FileOutputStream output = new FileOutputStream(file)) {
                byte[] signature = new byte[]{(byte)137,80,78,71,13,10,26,10};
                if ("invoice".equals(kind)) {
                    try (java.io.InputStream source = getContext().getAssets().open("synthetic-invoice.png")) {
                        byte[] buffer = new byte[8192]; int count;
                        while ((count = source.read(buffer)) != -1) output.write(buffer, 0, count);
                    }
                } else if ("application".equals(kind)) {
                    renderApplication(output);
                } else if ("invoice-jpeg".equals(kind)) {
                    try (java.io.InputStream source = getContext().getAssets().open("synthetic-invoice.png")) {
                        Bitmap bitmap = BitmapFactory.decodeStream(source);
                        if (bitmap == null) throw new IOException("Synthetic invoice did not decode");
                        try {
                            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, output)) throw new IOException("Synthetic JPEG encode failed");
                        } finally { bitmap.recycle(); }
                    }
                } else if ("oversize".equals(kind)) {
                    byte[] bytes = new byte[5_242_881]; System.arraycopy(signature,0,bytes,0,8); output.write(bytes);
                } else if ("corrupt".equals(kind)) output.write(signature);
                else if (!"empty".equals(kind)) {
                    boolean large = "large".equals(kind);
                    Bitmap bitmap = Bitmap.createBitmap(large ? 2400 : 160, large ? 1000 : 100, Bitmap.Config.ARGB_8888);
                    bitmap.eraseColor(Color.BLUE);
                    bitmap.compress("jpeg".equals(kind) || "rotated".equals(kind) ? Bitmap.CompressFormat.JPEG : Bitmap.CompressFormat.PNG,95,output);
                    bitmap.recycle();
                }
            }
            if ("rotated".equals(kind)) {
                ExifInterface exif = new ExifInterface(file.getAbsolutePath());
                exif.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(ExifInterface.ORIENTATION_ROTATE_90)); exif.saveAttributes();
            }
            ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY);
            file.delete(); return descriptor;
        } catch (IOException error) { throw new FileNotFoundException("synthetic fixture IO failure"); }
    }
    private static void renderApplication(FileOutputStream output) throws IOException {
        Bitmap bitmap = Bitmap.createBitmap(1000, 1300, Bitmap.Config.ARGB_8888);
        try {
            Canvas canvas = new Canvas(bitmap);
            canvas.drawColor(Color.WHITE);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            paint.setColor(Color.BLACK);
            paint.setTextSize(37);
            String[] lines = {
                "ĐƠN ĐỀ NGHỊ", "Họ và tên: Nguyễn Văn Mẫu", "Mã sinh viên: 001234",
                "Ngày sinh: 01/02/2004", "Lớp: K24A", "Khoa: Công nghệ thông tin",
                "Nội dung đề nghị: Cấp giấy xác nhận", "Ngày đề nghị: 18/12/2026"
            };
            for (int i = 0; i < lines.length; i++) canvas.drawText(lines[i], 65, 120 + i * 125, paint);
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) throw new IOException("Application PNG encode failed");
        } finally {
            bitmap.recycle();
        }
    }

    @Override public Uri insert(Uri uri, ContentValues values) { throw new UnsupportedOperationException(); }
    @Override public int delete(Uri uri, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }
    @Override public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) { throw new UnsupportedOperationException(); }
}
