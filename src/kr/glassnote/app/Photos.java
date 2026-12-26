package kr.glassnote.app;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;

/** 문서 사진. 갤러리가 아니라 앱 안에만 둔다. */
final class Photos {
    /** 긴 쪽 크기. A4의 작은 글씨를 읽으면서 폰이 버거워하지 않는 정도. */
    private static final int LONG = 2400;

    private Photos() {
    }

    static File file(Context c, String name) {
        File dir = new File(c.getFilesDir(), "docs");
        if (!dir.isDirectory() && !dir.mkdirs()) android.util.Log.w("GlassNote", "docs folder");
        return new File(dir, name);
    }

    static File copy(Context c, Uri from) throws IOException {
        File to = new File(c.getCacheDir(), "in.jpg");
        try (InputStream in = c.getContentResolver().openInputStream(from); OutputStream out = new FileOutputStream(to)) {
            if (in == null) throw new IOException("사진을 열지 못함");
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) out.write(b, 0, n);
        }
        return to;
    }

    static File copy(Context c, byte[] jpeg) throws IOException {
        File to = new File(c.getCacheDir(), "in.jpg");
        try (OutputStream out = new FileOutputStream(to)) {
            out.write(jpeg);
        }
        return to;
    }

    /** 똑바로 세우고 알맞은 크기로 줄여 앱 안에 저장한다. 저장한 이름을 돌려준다. */
    static String keep(Context c, File from) throws IOException {
        int turn = 0;
        try {
            int o = new ExifInterface(from.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
            turn = o == ExifInterface.ORIENTATION_ROTATE_90 ? 90 : o == ExifInterface.ORIENTATION_ROTATE_180 ? 180
                    : o == ExifInterface.ORIENTATION_ROTATE_270 ? 270 : 0;
        } catch (IOException ignored) {
            // 방향 정보가 없는 사진
        }
        String name = System.currentTimeMillis() + ".jpg";
        write(open(from, LONG, turn), file(c, name));
        return name;
    }

    /** 옆으로 찍힌 사진을 오른쪽으로 90도 돌린다. */
    static void turn(Context c, String name) throws IOException {
        File f = file(c, name);
        write(open(f, LONG, 90), f);
    }

    static Bitmap open(File f, int max, int turn) throws IOException {
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getPath(), o);
        int big = Math.max(o.outWidth, o.outHeight);
        if (big <= 0) throw new IOException("사진 파일이 아님");
        o.inJustDecodeBounds = false;
        o.inSampleSize = Math.max(1, Integer.highestOneBit(big / max));
        Bitmap b = BitmapFactory.decodeFile(f.getPath(), o);
        if (b == null) throw new IOException("사진을 읽지 못함");
        float k = Math.min(1f, (float) max / Math.max(b.getWidth(), b.getHeight()));
        if (k == 1f && turn == 0) return b;
        Matrix m = new Matrix();
        m.postScale(k, k);
        m.postRotate(turn);
        return Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), m, true);
    }

    private static void write(Bitmap b, File to) throws IOException {
        File part = new File(to.getPath() + ".part");
        try (OutputStream out = new FileOutputStream(part)) {
            if (!b.compress(Bitmap.CompressFormat.JPEG, 90, out)) throw new IOException("사진을 저장하지 못함");
        }
        if (!part.renameTo(to)) throw new IOException("사진을 저장하지 못함");
    }

    /** 갤러리의 가장 새 사진 {번호, 추가된 시각(초), 크기}. */
    static long[] newest(Context c) {
        try (Cursor q = c.getContentResolver().query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                new String[]{"_id", "date_added", "_size"}, null, null, "date_added DESC, _id DESC")) {
            if (q != null && q.moveToFirst()) return new long[]{q.getLong(0), q.getLong(1), q.getLong(2)};
        } catch (RuntimeException e) {
            android.util.Log.w("GlassNote", "gallery", e);
        }
        return null;
    }
}
