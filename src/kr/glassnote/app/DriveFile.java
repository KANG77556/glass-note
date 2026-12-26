package kr.glassnote.app;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.util.Log;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 사용자가 파일 선택 창에서 고른 구글 드라이브 파일 하나에 기록을 다시 쓴다.
 * 구글 로그인이나 API 키가 필요 없고, 이 앱은 그 파일 말고는 드라이브를 볼 수 없다.
 */
final class DriveFile {
    private static final int RW = Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION;
    private static final ExecutorService QUEUE = Executors.newSingleThreadExecutor();

    private DriveFile() {
    }

    static boolean linked(Context c) {
        return !new Store(c).note("drive").isEmpty();
    }

    /** 파일을 만들 곳을 고르는 창. */
    static Intent pick() {
        return new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_TITLE, "업무 노트.txt");
    }

    /** 폰을 껐다 켜도 쓸 수 있는 권한을 받지 못하면 false. */
    static boolean link(Context c, Uri file) {
        try {
            c.getContentResolver().takePersistableUriPermission(file, RW);
        } catch (SecurityException e) {
            Log.w("GlassNote", "drive", e);
            return false;
        }
        new Store(c).note("drive", file.toString());
        write(c);
        return true;
    }

    /** 연결만 끊는다. 드라이브의 파일은 그대로 둔다. */
    static void unlink(Context c) {
        Store s = new Store(c);
        try {
            c.getContentResolver().releasePersistableUriPermission(Uri.parse(s.note("drive")), RW);
        } catch (SecurityException e) {
            Log.w("GlassNote", "drive", e);
        }
        s.note("drive", "");
        s.note("driveProblem", "");
    }

    /**
     * 바뀐 기록이 있으면 쓴다. 저장하자마자 쓰지 않는 까닭: 드라이브는 지난 내용도 보관하므로,
     * 잘못 나뉜 상담을 사용자가 고칠 틈을 준다.
     */
    static void sync(Context c) {
        if (new Store(c).flag("dirty")) write(c);
    }

    private static void write(Context context) {
        Context c = context.getApplicationContext();
        if (!linked(c)) return;
        QUEUE.execute(() -> {
            Store s = new Store(c);
            String to = s.note("drive");
            if (to.isEmpty()) return;
            s.flag("dirty", false); // 쓰는 사이에 바뀐 것은 다음에 다시 쓴다.
            try {
                byte[] all = page(Notes.of(c).forDrive(), System.currentTimeMillis()).getBytes(StandardCharsets.UTF_8);
                // "wt"는 전에 쓴 내용을 비우고 쓴다.
                try (OutputStream out = c.getContentResolver().openOutputStream(Uri.parse(to), "wt")) {
                    if (out == null) throw new IOException("파일을 열지 못함");
                    out.write(all);
                }
                s.note("driveProblem", "");
                s.saveNumber("driveTime", System.currentTimeMillis());
            } catch (IOException | RuntimeException e) {
                Log.w("GlassNote", "drive", e);
                s.flag("dirty", true);
                s.note("driveProblem", e.getClass().getSimpleName());
            }
        });
    }

    static String page(List<Notes.Note> notes, long now) {
        SimpleDateFormat day = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.KOREA);
        // 맨 앞 표시는 윈도우 메모장이 한글을 바로 읽게 한다.
        StringBuilder s = new StringBuilder("\uFEFF업무 노트\r\n").append(day.format(new Date(now)))
                .append(" 저장. 상담 기록은 폰에만 있습니다.\r\n앱이 이 파일을 다시 쓰므로 여기서 고친 내용은 남지 않습니다.\r\n");
        int kind = -1;
        for (Notes.Note n : notes) {
            if (n.kind == Sorter.TALK || n.phoneOnly) continue;
            if (n.kind != kind) {
                kind = n.kind;
                s.append("\r\n[").append(Sorter.NAMES[kind]).append("]\r\n");
            }
            if (kind == Sorter.DOC) {
                s.append("■ ").append(n.title()).append("  - ").append(day.format(new Date(n.made))).append("\r\n")
                        .append(n.text.replace("\n", "\r\n")).append("\r\n\r\n");
                continue;
            }
            if (kind == Sorter.TODO) s.append(n.done ? "[완료] " : "[ ] ");
            s.append(n.text.replace("\n", " "));
            if (kind == Sorter.TODO && n.due != 0) {
                s.append("  (기한 ").append(n.timed ? day.format(new Date(n.due)) : day.format(new Date(n.due)).substring(0, 10)).append(")");
            }
            s.append("  - ").append(day.format(new Date(n.made))).append("\r\n");
        }
        return s.toString();
    }
}
