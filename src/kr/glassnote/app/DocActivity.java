package kr.glassnote.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.text.InputType;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;

/** 문서를 찍어 글자를 뽑고, 읽어 주고, 저장한다. 저장한 문서를 다시 볼 때도 이 화면을 쓴다. */
public class DocActivity extends Activity {
    private static final int CHOOSE = 0;
    private static final int WAITING = 1;
    private static final int WORKING = 2;
    private static final int SHOWN = 3;

    private static final int CAMERA = 1;
    private static final int PICK = 2;
    private static final int ASK_GLASS = 3;
    private static final int ASK_GLASS_CAMERA = 4;
    private static final int ASK_PHONE = 5;
    private static final int EXPORT_HWPX = 6;

    private interface Source {
        File get() throws IOException;
    }

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable tick = this::tick;
    private Ui ui;
    private Reader reader;
    private int step = CHOOSE;
    private String message = "";
    private TextView messageView;
    private Notes.Note note;
    private Bitmap picture;
    private Glasses.Shot shot;
    private PhotoWatch watch;
    private boolean fromGlasses;
    /** 글자가 안 보여 저절로 돌려 본 횟수. 네 번이면 제자리다. */
    private int turns;

    static Intent view(Context c, long id) {
        return new Intent(c, DocActivity.class).putExtra("id", id);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ui = new Ui(this);
        reader = new Reader(this);
        long id = saved != null ? saved.getLong("id") : getIntent().getLongExtra("id", 0);
        if (id != 0) note = Notes.of(this).get(id);
        if (note != null) {
            step = SHOWN;
            loadPicture();
        }
        draw();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putLong("id", note == null ? 0 : note.id);
    }

    @Override
    protected void onStop() {
        super.onStop();
        DriveFile.sync(this);
    }

    @Override
    protected void onDestroy() {
        stopWaiting();
        handler.removeCallbacksAndMessages(null);
        reader.close();
        Speaker.stop();
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        draw();
    }

    // ---------- 글라스로 찍기 ----------

    private static String gallery() {
        return Build.VERSION.SDK_INT >= 33 ? "android.permission.READ_MEDIA_IMAGES" : Manifest.permission.READ_EXTERNAL_STORAGE;
    }

    private boolean granted(String p) {
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED;
    }

    private void glassShot() {
        if (granted(Manifest.permission.CAMERA) && granted(gallery())) {
            askGlasses();
            return;
        }
        requestPermissions(Build.VERSION.SDK_INT >= 34
                ? new String[]{Manifest.permission.CAMERA, gallery(), "android.permission.READ_MEDIA_VISUAL_USER_SELECTED"}
                : new String[]{Manifest.permission.CAMERA, gallery()}, ASK_GLASS);
    }

    /** 글라스 카메라는 폰 카메라와 따로 허락을 받는다. */
    private void askGlasses() {
        Glasses g = Glasses.find(this);
        if (g != null && g.hasCamera && granted(Manifest.permission.CAMERA) && !g.allowed()
                && g.requestPermission(this, ASK_GLASS_CAMERA)) return;
        waitForGlasses();
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (code == ASK_GLASS) askGlasses();
        else if (code == ASK_GLASS_CAMERA) waitForGlasses();
        else if (code == ASK_PHONE) {
            if (granted(Manifest.permission.CAMERA)) phoneShot();
            else choose("카메라 권한이 없습니다. 폰 설정에서 허용하거나 ‘사진 고르기’를 쓰세요.");
        }
    }

    private void waitForGlasses() {
        Glasses g = Glasses.find(this);
        boolean camera = g != null && g.hasCamera && granted(Manifest.permission.CAMERA) && g.allowed();
        if (!camera && !granted(gallery())) {
            choose("글라스 버튼으로 찍은 사진을 받으려면 사진 권한에서 ‘모두 허용’을 골라야 합니다.");
            return;
        }
        long[] last = granted(gallery()) ? Photos.newest(this) : null;
        watch = new PhotoWatch(System.currentTimeMillis(), last == null ? -1 : last[0]);
        fromGlasses = true;
        step = WAITING;
        if (camera) {
            message = "문서를 보고 잠시 멈춰 주세요.\n곧 저절로 찍습니다.";
            Speaker.say(this, "문서를 보고 멈춰 주세요");
            handler.postDelayed(() -> {
                if (step == WAITING) shot = g.shoot(handler, this::shotDone);
            }, 3_000);
        } else {
            message = "글라스 버튼으로 문서를 찍어 주세요.\n사진이 폰에 도착하면 저절로 읽습니다.";
            Speaker.say(this, "글라스 버튼으로 문서를 찍어 주세요");
        }
        draw();
        handler.postDelayed(tick, 1_000);
    }

    private void shotDone(byte[] jpeg, String reason) {
        shot = null;
        if (step != WAITING) return;
        if (jpeg != null) {
            work(() -> Photos.copy(this, jpeg));
            return;
        }
        Log.w("GlassNote", "glasses " + reason);
        if (!granted(gallery())) {
            choose("글라스로 찍지 못했습니다 (" + reason + ").");
            return;
        }
        message = "저절로 찍지 못했습니다 (" + reason + ").\n글라스 버튼으로 찍어 주세요. 사진이 도착하면 읽습니다.";
        Speaker.say(this, "글라스 버튼으로 문서를 찍어 주세요");
        draw();
    }

    private void tick() {
        if (step != WAITING) return;
        long[] newest = granted(gallery()) ? Photos.newest(this) : null;
        int state = watch.check(newest, System.currentTimeMillis());
        if (state == PhotoWatch.READY) {
            Uri photo = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, newest[0]);
            work(() -> Photos.copy(this, photo));
        } else if (state == PhotoWatch.TIMEOUT) {
            choose("2분 동안 사진이 오지 않았습니다. 글라스 앱에서 사진이 폰으로 들어오는지 확인하세요.");
        } else {
            handler.postDelayed(tick, 1_000);
        }
    }

    private void stopWaiting() {
        handler.removeCallbacks(tick);
        if (shot != null) shot.cancel();
        shot = null;
        watch = null;
    }

    private void choose(String why) {
        stopWaiting();
        step = CHOOSE;
        message = why;
        draw();
    }

    // ---------- 폰으로 찍기, 사진 고르기 ----------

    private void phoneShot() {
        if (!granted(Manifest.permission.CAMERA)) {
            requestPermissions(new String[]{Manifest.permission.CAMERA}, ASK_PHONE);
            return;
        }
        Intent i = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, ShotProvider.SHOT)
                .addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
        i.setClipData(ClipData.newRawUri("", ShotProvider.SHOT));
        File old = ShotProvider.file(this);
        if (old.exists() && !old.delete()) Log.w("GlassNote", "old shot");
        open(i, CAMERA);
    }

    private void pick() {
        open(new Intent(Intent.ACTION_GET_CONTENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), PICK);
    }

    private void open(Intent i, int code) {
        try {
            startActivityForResult(i, code);
        } catch (ActivityNotFoundException e) {
            choose("이 기능을 할 수 있는 앱이 폰에 없습니다.");
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (result != RESULT_OK) return;
        if (code == EXPORT_HWPX) {
            if (data != null && data.getData() != null && note != null) exportHwpx(data.getData());
            return;
        }
        fromGlasses = false;
        if (code == CAMERA) work(() -> ShotProvider.file(this));
        else if (code == PICK && data != null && data.getData() != null) {
            Uri photo = data.getData();
            work(() -> Photos.copy(this, photo));
        }
    }

    // ---------- 글자 읽기 ----------

    private void work(Source source) {
        stopWaiting();
        step = WORKING;
        message = "사진을 준비하는 중";
        picture = null;
        draw();
        new Thread(() -> {
            try {
                File from = source.get();
                String name = Photos.keep(this, from);
                if (!from.delete()) Log.w("GlassNote", "temp photo");
                turns = 0;
                handler.post(() -> readPhoto(name));
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                Log.w("GlassNote", "photo", e);
                handler.post(() -> choose("사진을 열지 못했습니다. 다시 찍어 주세요."));
            }
        }, "photo").start();
    }

    private void readPhoto(String name) {
        if (isDestroyed()) return;
        message = "글자를 읽는 중";
        draw();
        reader.read(Photos.file(this, name), new Reader.Result() {
            @Override
            public void progress(int done, int all) {
                message = "글자를 읽는 중 " + done + " / " + all;
                if (messageView != null) messageView.setText(message);
            }

            @Override
            public void done(String text, String layout, String problem) {
                finished(name, text, layout, problem);
            }
        });
    }

    private void finished(String name, String text, String layout, String problem) {
        if (isDestroyed()) return;
        boolean again = note != null;
        boolean grid = problem == null && FormDocument.hasTable(layout == null ? "" : layout);
        if (problem == null && !grid && text.replaceAll("[^가-힣A-Za-z0-9]", "").length() < 8 && turns < 4) {
            turns++;
            turn(name);
            return;
        }
        if (problem != null || (!grid && text.trim().isEmpty())) {
            String why = problem != null ? problem : "사진에서 글자를 찾지 못했습니다. 더 가까이, 밝은 곳에서 찍어 보세요.";
            Speaker.say(this, why);
            if (again) {
                step = SHOWN;
                loadPicture();
                draw();
                tell(why);
            } else {
                if (!Photos.file(this, name).delete()) Log.w("GlassNote", "photo");
                choose(why);
            }
            return;
        }
        if (!again) {
            note = new Notes.Note();
            note.kind = Sorter.DOC;
            note.photo = name;
            note.made = System.currentTimeMillis();
            note.phoneOnly = Sorter.personal(text);
        }
        note.text = text.trim();
        note.layout = layout == null ? "" : layout;
        if (Sorter.personal(note.text)) note.phoneOnly = true;
        Notes.of(this).save(note);
        step = SHOWN;
        loadPicture();
        draw();
        if (fromGlasses) Speaker.say(this, "문서를 저장했습니다.\n" + note.text);
    }

    private void loadPicture() {
        try {
            picture = note.photo.isEmpty() ? null : Photos.open(Photos.file(this, note.photo), 900, 0);
        } catch (IOException | RuntimeException e) {
            Log.w("GlassNote", "picture", e);
            picture = null;
        }
    }

    private void turn(String name) {
        Speaker.stop();
        step = WORKING;
        message = "사진을 돌리는 중";
        draw();
        new Thread(() -> {
            try {
                Photos.turn(this, name);
                handler.post(() -> readPhoto(name));
            } catch (IOException | RuntimeException | OutOfMemoryError e) {
                Log.w("GlassNote", "turn", e);
                handler.post(() -> {
                    if (note == null) {
                        choose("사진을 돌리지 못했습니다. 다시 찍어 주세요.");
                        return;
                    }
                    step = SHOWN;
                    draw();
                    tell("사진을 돌리지 못했습니다.");
                });
            }
        }, "photo").start();
    }

    // ---------- 화면 ----------

    private void draw() {
        messageView = null;
        if (step == WAITING || step == WORKING) getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        LinearLayout column = ui.page(step == SHOWN ? "문서" : "문서 찍기");
        if (step == CHOOSE) drawChoose(column);
        else if (step == SHOWN) drawShown(column);
        else drawBusy(column);
        ui.show(column);
        reader.attach();
    }

    private void drawChoose(LinearLayout column) {
        if (!message.isEmpty()) {
            TextView t = ui.text(message, 16, Ui.RED, true);
            t.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
            t.setBackground(ui.shape(0xFFFDECEC, ui.dp(16)));
            column.addView(t, Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(16)));
        }
        column.addView(ui.button("글라스로 찍기", 22, Ui.BLUE, Color.WHITE, ui.dp(28), this::glassShot), Ui.size(Ui.MATCH, ui.dp(120), ui.dp(16)));
        column.addView(ui.button("폰으로 찍기", 22, Ui.YELLOW, Ui.INK, ui.dp(28), this::phoneShot), Ui.size(Ui.MATCH, ui.dp(120), ui.dp(12)));
        column.addView(ui.button("사진 고르기", 18, Ui.SOFT, Ui.INK, ui.dp(24), this::pick), Ui.size(Ui.MATCH, ui.dp(68), ui.dp(12)));
        column.addView(ui.text("문서가 화면에 꽉 차게, 그림자 없이 찍으면 더 잘 읽습니다.\n글자는 폰 안에서만 읽고 사진은 이 앱 안에 저장합니다.", 15, Ui.GRAY, false),
                Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(20)));
    }

    private void drawBusy(LinearLayout column) {
        messageView = ui.text(message, 24, Ui.BLUE, true);
        messageView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        column.addView(messageView, Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(32)));
        if (step == WORKING) {
            column.addView(ui.text("글자가 많으면 1분쯤 걸릴 수 있습니다.", 16, Ui.GRAY, false), Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(12)));
            return;
        }
        column.addView(ui.button("그만두기", 17, Ui.SOFT, Ui.INK, ui.dp(20), () -> choose("")), Ui.size(Ui.MATCH, ui.dp(60), ui.dp(24)));
    }

    private void drawShown(LinearLayout column) {
        column.addView(ui.text(note.title(), 21, Ui.INK, true), Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(12)));

        LinearLayout first = new LinearLayout(this);
        add(first, ui.button("읽어 주기", 17, Ui.BLUE, Color.WHITE, ui.dp(20), () -> Speaker.play(this, note.text, false, null)));
        add(first, ui.button("멈추기", 17, Ui.SOFT, Ui.INK, ui.dp(20), Speaker::stop));
        column.addView(first, Ui.size(Ui.MATCH, ui.dp(60), ui.dp(14)));

        long now = System.currentTimeMillis();
        Sorter due = Sorter.deadline(note.text, now);
        if (due != null) {
            String when = Sorter.when(due.due, due.timed, now);
            column.addView(ui.button("할 일에 넣기: " + when + "까지", 17, Ui.YELLOW, Ui.INK, ui.dp(20), () -> addTodo(due)),
                    Ui.size(Ui.MATCH, ui.dp(60), ui.dp(8)));
        }

        if (picture != null) {
            ImageView i = new ImageView(this);
            i.setImageBitmap(picture);
            i.setAdjustViewBounds(true);
            i.setMaxHeight(ui.dp(220));
            i.setScaleType(ImageView.ScaleType.FIT_CENTER);
            i.setContentDescription("찍은 문서 사진");
            column.addView(i, Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(16)));
        }
        TextView body = ui.text(note.text, 17, Ui.INK, false);
        body.setTextIsSelectable(true);
        body.setLineSpacing(0, 1.35f);
        column.addView(body, Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(16)));
        column.addView(ui.text(FormDocument.summary(note.layout), 15, Ui.GRAY, false), Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(12)));
        if (picture != null && !note.photo.isEmpty()) {
            column.addView(ui.button("양식 다시 인식", 16, Ui.SOFT, Ui.BLUE, ui.dp(20), this::recognizeAgain),
                    Ui.size(Ui.MATCH, ui.dp(56), ui.dp(8)));
        }
        column.addView(ui.button("한글 HWPX로 저장", 17, Ui.BLUE, Color.WHITE, ui.dp(20), this::chooseHwpx),
                Ui.size(Ui.MATCH, ui.dp(60), ui.dp(12)));

        ui.row(column, "드라이브 저장", note.phoneOnly ? "이 문서는 드라이브에 넣지 않습니다" : DriveFile.linked(this)
                        ? "글자만 저장합니다. 학생 정보가 있으면 폰에만 두세요" : "설정에서 드라이브를 연결하면 글자를 저장합니다",
                note.phoneOnly ? "폰에만" : "드라이브에도", Ui.BLUE, () -> {
            note.phoneOnly = !note.phoneOnly;
            Notes.of(this).save(note);
            draw();
        });
        LinearLayout last = new LinearLayout(this);
        add(last, ui.button("고치기", 16, Ui.SOFT, Ui.INK, ui.dp(18), this::edit));
        if (picture != null) add(last, ui.button("돌려서 읽기", 16, Ui.SOFT, Ui.INK, ui.dp(18), () -> {
            turns = 0;
            turn(note.photo);
        }));
        add(last, ui.button("지우기", 16, Ui.SOFT, Ui.RED, ui.dp(18), this::askDelete));
        column.addView(last, Ui.size(Ui.MATCH, ui.dp(56), ui.dp(12)));
    }

    private void addTodo(Sorter due) {
        Notes.Note n = new Notes.Note();
        n.kind = Sorter.TODO;
        n.text = due.text;
        n.due = due.due;
        n.timed = due.timed;
        n.made = System.currentTimeMillis();
        n.phoneOnly = note.phoneOnly;
        Notes.of(this).save(n);
        tell("할 일에 넣었습니다.\n" + n.text);
    }

    private void edit() {
        EditText text = new EditText(this);
        text.setText(note.text);
        text.setTextSize(17);
        text.setTextColor(Ui.INK);
        text.setContentDescription("문서 내용");
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        text.setMaxLines(12);
        LinearLayout box = new LinearLayout(this);
        box.setPadding(ui.dp(20), ui.dp(8), ui.dp(20), 0);
        box.addView(text, new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP));
        new AlertDialog.Builder(this).setTitle("고치기").setView(box)
                .setNegativeButton("닫기", null)
                .setPositiveButton("저장", (d, w) -> {
                    String s = text.getText().toString().trim();
                    if (s.isEmpty()) return;
                    if (!note.text.equals(s)) note.layout = ""; // 고친 글자를 옛 OCR 좌표로 덮어쓰지 않는다.
                    note.text = s;
                    if (Sorter.personal(s)) note.phoneOnly = true;
                    Notes.of(this).save(note);
                    draw();
                }).show();
    }

    private void recognizeAgain() {
        new AlertDialog.Builder(this).setTitle("사진에서 양식 다시 인식")
                .setMessage("원본 사진은 그대로 둡니다. 성공하면 현재 글자와 표를 새 인식 결과로 바꿉니다. 직접 고친 내용이 있다면 먼저 저장해 두세요.")
                .setNegativeButton("취소", null).setPositiveButton("다시 인식", (d,w) -> {
                    Speaker.stop();
                    fromGlasses = false;
                    turns = 4; // 기존 원본 사진을 자동 회전하지 않는다.
                    step = WORKING;
                    readPhoto(note.photo);
                }).show();
    }

    private void chooseHwpx() {
        new AlertDialog.Builder(this).setTitle("한글 문서로 저장")
                .setMessage(FormDocument.summary(note.layout) + "\n\n글자와 표는 편집할 수 있습니다. 원본과 대조하고 개인정보가 있는 경우 저장 위치를 확인하세요.")
                .setNegativeButton("취소", null).setPositiveButton("저장 위치 선택", (d,w) -> {
                    String title = note.title().replaceAll("[^가-힣A-Za-z0-9 ._-]", "_");
                    if (title.length() > 60) title = title.substring(0, 60);
                    try {
                        startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                                .setType("application/hwp+zip").putExtra(Intent.EXTRA_TITLE, title + ".hwpx"), EXPORT_HWPX);
                    } catch (ActivityNotFoundException e) { tell("파일 저장 앱을 열지 못했습니다."); }
                }).show();
    }

    private void exportHwpx(Uri uri) {
        final String text = note.text, layout = note.layout;
        new Thread(() -> {
            String stage = "문서 구조 읽기";
            try {
                java.util.List<HwpxWriter.Block> blocks = FormDocument.blocks(text, layout);
                // 생성 성공 뒤에만 선택한 새 파일에 쓴다. 원본 기록과 사진은 수정하지 않는다.
                stage = "한글 파일 만들기";
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                try (InputStream template = getAssets().open("hwpx/skeleton.hwpx")) {
                    HwpxWriter.write(template, bytes, blocks);
                }
                stage = "저장 위치에 쓰기";
                // ACTION_CREATE_DOCUMENT에서 새로 만든 파일이므로 표준 쓰기 모드를 사용한다.
                try (OutputStream out = getContentResolver().openOutputStream(uri, "w")) {
                    if (out == null) throw new IOException("파일을 열지 못함");
                    bytes.writeTo(out);
                }
                handler.post(() -> { if (!isDestroyed()) tell("한글 HWPX 파일을 저장했습니다. 한글에서 열어 원본과 대조하세요."); });
            } catch (IOException | RuntimeException e) {
                // 경로, 이름, 문서 내용은 진단에 포함하지 않는다.
                final String diagnostic = stage + " (" + (e.getCause()==null?e:e.getCause()).getClass().getSimpleName() + ")";
                Log.w("GlassNote", "hwpx export: " + diagnostic);
                handler.post(() -> { if (!isDestroyed()) tell("한글 문서를 저장하지 못했습니다. 원본 기록은 그대로 있습니다.\n\n확인 단계: " + diagnostic + "\n저장 위치 오류라면 내장 저장소의 다운로드 폴더를 선택해 보세요."); });
            }
        }, "hwpx").start();
    }

    private void askDelete() {
        new AlertDialog.Builder(this).setMessage("이 문서와 사진을 지울까요? 되돌릴 수 없습니다.")
                .setNegativeButton("그대로 두기", null)
                .setPositiveButton("지우기", (d, w) -> {
                    Notes.of(this).delete(note.id);
                    finish();
                }).show();
    }

    private void tell(String s) {
        new AlertDialog.Builder(this).setMessage(s).setPositiveButton("알겠어요", null).show();
    }

    private void add(LinearLayout row, View v) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.MATCH, 1);
        if (row.getChildCount() > 0) p.leftMargin = ui.dp(8);
        row.addView(v, p);
    }
}
