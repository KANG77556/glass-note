package kr.glassnote.app;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

/** 폰 안의 기록 저장소. 드라이브에는 화면을 떠날 때 쓴다(DriveFile.sync). */
final class Notes extends SQLiteOpenHelper {
    static final int ALL = -1;

    static final class Note {
        long id;
        int kind;
        String text;
        long made;
        long due;
        boolean timed;
        boolean done;
        /** 찍은 사진 파일 이름. 문서에만 있다. */
        String photo = "";
        /** 로컬 OCR 좌표와 표 구조. 기존 기록은 빈 문자열. */
        String layout = "";
        /** 드라이브에 넣지 않는다. */
        boolean phoneOnly;
        /** 기한을 이미 알렸다. */
        boolean told;

        /** 목록에 보일 한 줄. */
        String title() {
            return kind == Sorter.DOC ? Sorter.title(text) : text;
        }

        /** 기한과 분류를 한 줄로. */
        String about(long now) {
            String when = kind == Sorter.TODO ? Sorter.when(due, timed, now) : "";
            return when.isEmpty() ? Sorter.NAMES[kind] : Sorter.NAMES[kind] + ", " + when + "까지";
        }
    }

    private static Notes one;
    private final Context c;

    private Notes(Context c) {
        super(c, "notes.db", null, 4);
        this.c = c;
    }

    static synchronized Notes of(Context c) {
        if (one == null) one = new Notes(c.getApplicationContext());
        return one;
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE note (id INTEGER PRIMARY KEY AUTOINCREMENT, kind INTEGER NOT NULL, text TEXT NOT NULL,"
                + " made INTEGER NOT NULL, due INTEGER NOT NULL DEFAULT 0, timed INTEGER NOT NULL DEFAULT 0,"
                + " done INTEGER NOT NULL DEFAULT 0, photo TEXT NOT NULL DEFAULT '', phone INTEGER NOT NULL DEFAULT 0,"
                + " told INTEGER NOT NULL DEFAULT 0, layout TEXT NOT NULL DEFAULT '')");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int from, int to) {
        // 기존 기록을 지우지 않고 칸만 더한다.
        if (from < 2) {
            db.execSQL("ALTER TABLE note ADD COLUMN photo TEXT NOT NULL DEFAULT ''");
            db.execSQL("ALTER TABLE note ADD COLUMN phone INTEGER NOT NULL DEFAULT 0");
        }
        if (from < 3) db.execSQL("ALTER TABLE note ADD COLUMN told INTEGER NOT NULL DEFAULT 0");
        if (from < 4) db.execSQL("ALTER TABLE note ADD COLUMN layout TEXT NOT NULL DEFAULT ''");
    }

    /** 새 기록이면 id를 채우고, 있던 기록이면 고친다. */
    void save(Note n) {
        // 화면에 떠 있던 옛 내용으로 저장해도 알린 사실은 잊지 않는다. 기한이 바뀌면 다시 알린다.
        Note old = n.id == 0 ? null : get(n.id);
        n.told = old != null && old.told && old.due == n.due;
        if (old != null && (n.done || old.due != n.due || n.kind != old.kind)) Reminders.hide(c, n.id);
        ContentValues v = new ContentValues();
        v.put("kind", n.kind);
        v.put("text", n.text);
        v.put("made", n.made);
        v.put("due", n.due);
        v.put("timed", n.timed ? 1 : 0);
        v.put("done", n.done ? 1 : 0);
        v.put("photo", n.photo);
        v.put("layout", n.layout);
        v.put("phone", n.phoneOnly ? 1 : 0);
        v.put("told", n.told ? 1 : 0);
        if (n.id == 0) n.id = getWritableDatabase().insertOrThrow("note", null, v);
        else getWritableDatabase().update("note", v, "id=?", new String[]{String.valueOf(n.id)});
        new Store(c).flag("dirty", true);
        Reminders.schedule(c);
    }

    void told(long id) {
        ContentValues v = new ContentValues();
        v.put("told", 1);
        getWritableDatabase().update("note", v, "id=?", new String[]{String.valueOf(id)});
    }

    Note get(long id) {
        List<Note> one = query("id=" + id, null, "id", 1);
        return one.isEmpty() ? null : one.get(0);
    }

    void delete(long id) {
        Note n = get(id);
        if (n != null && !n.photo.isEmpty() && !Photos.file(c, n.photo).delete()) {
            android.util.Log.w("GlassNote", "photo not deleted");
        }
        getWritableDatabase().delete("note", "id=?", new String[]{String.valueOf(id)});
        new Store(c).flag("dirty", true);
        Reminders.hide(c, id);
        Reminders.schedule(c);
    }

    List<Note> list(int kind, String find, int max) {
        StringBuilder where = new StringBuilder("1=1");
        List<String> args = new ArrayList<>();
        if (kind != ALL) {
            where.append(" AND kind=?");
            args.add(String.valueOf(kind));
        }
        if (!find.isEmpty()) {
            where.append(" AND instr(text, ?) > 0");
            args.add(find);
        }
        return query(where.toString(), args.toArray(new String[0]), "done, made DESC, id DESC", max);
    }

    /** 최근에 말한 순서. */
    List<Note> recent(int max) {
        return query("done=0", null, "made DESC, id DESC", max);
    }

    /** 끝내지 않은 할 일을 급한 순서로. */
    List<Note> todos() {
        return query("kind=" + Sorter.TODO + " AND done=0", null, "due=0, due, made", 500);
    }

    /** 상담은 어떤 경우에도 넣지 않는다. 폰에만 두기로 한 문서도 뺀다. */
    List<Note> forDrive() {
        return query("phone=0 AND kind<>" + Sorter.TALK, null, "kind, done, made DESC", 100_000);
    }

    private List<Note> query(String where, String[] args, String order, int max) {
        List<Note> out = new ArrayList<>();
        try (Cursor q = getReadableDatabase().query("note",
                new String[]{"id", "kind", "text", "made", "due", "timed", "done", "photo", "phone", "told", "layout"},
                where, args, null, null, order, String.valueOf(max))) {
            while (q.moveToNext()) {
                Note n = new Note();
                n.id = q.getLong(0);
                n.kind = q.getInt(1);
                n.text = q.getString(2);
                n.made = q.getLong(3);
                n.due = q.getLong(4);
                n.timed = q.getInt(5) != 0;
                n.done = q.getInt(6) != 0;
                n.photo = q.getString(7);
                n.phoneOnly = q.getInt(8) != 0;
                n.told = q.getInt(9) != 0;
                n.layout = q.getString(10);
                out.add(n);
            }
        }
        return out;
    }
}
