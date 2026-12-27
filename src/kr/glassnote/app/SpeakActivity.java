package kr.glassnote.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.List;

/** 말을 듣고, 나누고, 저장한 뒤 소리로 알려 주는 창. */
public class SpeakActivity extends Activity implements Ear.Heard {
    private static final int LISTENING = 0;
    private static final int SAVED = 1;
    private static final int MISSED = 2;
    private static final int READING = 3;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private Ui ui;
    private Ear ear;
    private Notes.Note note;
    private int step;
    private String state = "준비하는 중";
    private String words = "";
    private boolean asked;
    private TextView stateView;
    private TextView wordsView;

    static Intent intent(Context c) {
        return new Intent(c, SpeakActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    }

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ui = new Ui(this);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // 폰이 메모리를 비웠다가 다시 연 것이면 저절로 듣기 시작하지 않는다.
        if (saved == null) begin();
        else finish();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (step != LISTENING || ear == null) begin();
    }

    private void begin() {
        halt();
        note = null;
        words = "";
        step = LISTENING;
        state = "준비하는 중";
        draw();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            if (!asked) {
                asked = true;
                requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
            } else {
                missed("마이크 권한이 필요함");
            }
            return;
        }
        ear = new Ear(this, this);
        // 글라스에는 화면이 없으므로 언제 말하면 되는지 소리로 알린다.
        ear.start(Speaker.allowed(this) && !new Store(this).flag("phoneMic") ? "말씀하세요" : null);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (results.length == 0) return;
        if (results[0] == PackageManager.PERMISSION_GRANTED) begin();
        else missed("마이크 권한이 필요함");
    }

    // ---------- 들은 말 ----------

    @Override
    public void now(String s, String text) {
        state = s;
        words = text;
        if (step == LISTENING && stateView != null) {
            stateView.setText(state);
            wordsView.setText(words);
        }
    }

    @Override
    public void done(String text, String problem) {
        boolean inside = ear != null && ear.insidePhone();
        ear = null;
        if (problem != null) {
            missed(problem);
            return;
        }
        if (Sorter.cancels(text)) {
            speak("저장하지 않았습니다");
            finish();
            return;
        }
        if (Sorter.asksToRead(text)) {
            readTodos();
            return;
        }
        long now = System.currentTimeMillis();
        Sorter s = Sorter.sort(text, now);
        note = new Notes.Note();
        note.kind = s.kind;
        note.text = s.text;
        note.due = s.due;
        note.timed = s.timed;
        note.made = now;
        try {
            Notes.of(this).save(note);
        } catch (RuntimeException e) {
            android.util.Log.e("GlassNote", "save", e);
            words = text;
            missed("저장하지 못함. 폰 저장 공간을 확인하세요");
            return;
        }
        step = SAVED;
        state = inside ? "폰 안에서만 알아들었습니다" : "폰의 인터넷 음성 인식을 썼습니다";
        draw();
        // 상담 내용이 옆 사람에게 들리지 않게 분류와 기한만 말한다.
        speak(savedLine());
    }

    private String savedLine() {
        String when = note.kind == Sorter.TODO ? Sorter.when(note.due, note.timed, System.currentTimeMillis()) : "";
        return Sorter.NAMES[note.kind] + (note.kind == Sorter.MEMO ? "로" : note.kind == Sorter.TODO ? "로" : "으로")
                + " 저장했습니다" + (when.isEmpty() ? "" : ". " + when + "까지입니다");
    }

    private void readTodos() {
        List<Notes.Note> all = Notes.of(this).todos();
        long now = System.currentTimeMillis();
        StringBuilder s = new StringBuilder(all.isEmpty() ? "남은 할 일이 없습니다" : "남은 할 일은 " + all.size() + "개입니다. ");
        StringBuilder look = new StringBuilder();
        for (int i = 0; i < Math.min(5, all.size()); i++) {
            Notes.Note n = all.get(i);
            s.append(i + 1).append("번, ").append(n.text).append(". ");
            look.append(i + 1).append(". ").append(n.text).append('\n');
        }
        step = READING;
        state = all.isEmpty() ? "남은 할 일이 없습니다" : "급한 할 일부터 읽습니다";
        words = look.toString().trim();
        draw();
        speak(s.toString());
    }

    private void missed(String problem) {
        step = MISSED;
        state = problem;
        draw();
        speak(problem.startsWith("마이크 권한") ? "폰에서 마이크를 허용해 주세요" : problem);
    }

    /** 통화 소리 길에서 돌아온 뒤에 말해야 첫마디가 잘리지 않는다. */
    private void speak(String s) {
        Context app = getApplicationContext();
        handler.postDelayed(() -> Speaker.say(app, s), 700);
    }

    /** 폰이 주머니에 있어도 창과 화면이 계속 켜져 있지 않게 한다. */
    private final Runnable idle = () -> {
        if (Speaker.speaking()) waitIdle();
        else finish();
    };

    private void waitIdle() {
        handler.removeCallbacks(idle);
        if (step != LISTENING) handler.postDelayed(idle, 25_000);
    }

    @Override
    public void onUserInteraction() {
        super.onUserInteraction();
        waitIdle();
    }

    private void halt() {
        handler.removeCallbacksAndMessages(null);
        if (ear != null) ear.stop();
        ear = null;
        Speaker.stop();
    }

    @Override
    protected void onStop() {
        super.onStop();
        DriveFile.sync(this);
        // 다른 앱으로 넘어가면 마이크를 놓는다. 권한 창이 떠 있을 때는 이 창이 멈추지 않는다.
        if (ear != null && !isChangingConfigurations()) {
            ear.stop();
            ear = null;
            finish();
        }
    }

    @Override
    protected void onDestroy() {
        if (ear != null) ear.stop();
        ear = null;
        super.onDestroy();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        draw();
    }

    // ---------- 화면 ----------

    private void close() {
        halt();
        finish();
    }

    private void draw() {
        stateView = null;
        wordsView = null;
        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setPadding(ui.dp(24), ui.dp(28), ui.dp(24), ui.dp(20));
        sheet.setClickable(true);
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.WHITE);
        float r = ui.dp(28);
        boolean wide = getResources().getConfiguration().screenWidthDp > 600;
        g.setCornerRadii(wide ? new float[]{r, r, r, r, r, r, r, r} : new float[]{r, r, r, r, 0, 0, 0, 0});
        sheet.setBackground(g);

        if (step == SAVED) drawSaved(sheet);
        else drawListening(sheet);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(sheet, new ScrollView.LayoutParams(Ui.MATCH, Ui.WRAP));
        FrameLayout root = new FrameLayout(this);
        root.setOnClickListener(v -> close());
        root.setContentDescription("닫기");
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(wide ? ui.dp(520) : Ui.MATCH, Ui.WRAP,
                wide ? Gravity.CENTER : Gravity.BOTTOM);
        root.addView(scroll, p);
        root.setOnApplyWindowInsetsListener((v, in) -> {
            v.setPadding(in.getSystemWindowInsetLeft(), in.getSystemWindowInsetTop(), in.getSystemWindowInsetRight(), 0);
            sheet.setPadding(ui.dp(24), ui.dp(28), ui.dp(24), ui.dp(20) + (wide ? 0 : in.getSystemWindowInsetBottom()));
            return in;
        });
        setContentView(root, new ViewGroup.LayoutParams(Ui.MATCH, Ui.MATCH));
        root.requestApplyInsets();
        waitIdle();
    }

    private void drawListening(LinearLayout sheet) {
        stateView = ui.text(state, 24, step == MISSED ? Ui.RED : Ui.BLUE, true);
        stateView.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        sheet.addView(stateView);
        wordsView = ui.text(words, 20, Ui.INK, false);
        wordsView.setMinHeight(ui.dp(96));
        if (step == LISTENING) wordsView.setHint("예: 내일 4시까지 공문 회신하기");
        wordsView.setHintTextColor(0xFF6B7280);
        sheet.addView(wordsView, Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(12)));
        LinearLayout row = new LinearLayout(this);
        if (step == LISTENING) {
            add(row, ui.button("취소", 17, Ui.SOFT, Ui.INK, ui.dp(20), this::close), 1);
            add(row, ui.button("다 말했어요", 17, Ui.BLUE, Color.WHITE, ui.dp(20), () -> {
                if (ear != null) ear.finish();
            }), 2);
        } else if (step == READING) {
            add(row, ui.button("닫기", 17, Ui.SOFT, Ui.INK, ui.dp(20), this::close), 1);
            add(row, ui.button("말해서 기록", 17, Ui.BLUE, Color.WHITE, ui.dp(20), this::begin), 2);
        } else if (state.startsWith("마이크 권한")) {
            add(row, ui.button("닫기", 17, Ui.SOFT, Ui.INK, ui.dp(20), this::close), 1);
            add(row, ui.button("마이크 허용하기", 17, Ui.BLUE, Color.WHITE, ui.dp(20), () -> {
                close();
                startActivity(new Intent("android.settings.APPLICATION_DETAILS_SETTINGS",
                        Uri.fromParts("package", getPackageName(), null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            }), 2);
        } else {
            add(row, ui.button("닫기", 17, Ui.SOFT, Ui.INK, ui.dp(20), this::close), 1);
            add(row, ui.button("다시 말하기", 17, Ui.BLUE, Color.WHITE, ui.dp(20), this::begin), 2);
        }
        sheet.addView(row, Ui.size(Ui.MATCH, ui.dp(60), ui.dp(16)));
    }

    private void drawSaved(LinearLayout sheet) {
        long now = System.currentTimeMillis();
        TextView title = ui.text(note.about(now), 24, Ui.BLUE, true);
        title.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        sheet.addView(title);
        sheet.addView(ui.text(note.text, 20, Ui.INK, false), Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(12)));
        String where = note.kind == Sorter.TALK ? "폰에만 저장했습니다"
                : DriveFile.linked(this) ? "폰에 저장했고, 이 창을 닫으면 드라이브에도 저장합니다" : "폰에 저장했습니다";
        long alarm = Reminders.at(this, note, now);
        if (alarm != 0) where += "\n" + Sorter.when(alarm, true, now) + "에 알려 드립니다";
        sheet.addView(ui.text(where + "\n" + state, 14, Ui.GRAY, false), Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(12)));

        sheet.addView(ui.text("분류가 다르면 눌러서 바꾸세요", 15, Ui.INK, true), Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(20)));
        LinearLayout kinds = new LinearLayout(this);
        for (int i = 0; i < Sorter.SPOKEN; i++) {
            int k = i;
            boolean on = note.kind == k;
            Button b = ui.button(Sorter.NAMES[k], 16, on ? Ui.INK : Ui.SOFT, on ? Color.WHITE : Ui.INK, ui.dp(16), () -> {
                note.kind = k;
                if (k == Sorter.TODO && note.due == 0) {
                    Sorter again = Sorter.sort("할 일: " + note.text, note.made);
                    note.due = again.due;
                    note.timed = again.timed;
                }
                Notes.of(this).save(note);
                draw();
            });
            b.setSelected(on);
            b.setSingleLine(true);
            add(kinds, b, 1);
        }
        sheet.addView(kinds, Ui.size(Ui.MATCH, ui.dp(52), ui.dp(8)));

        LinearLayout row = new LinearLayout(this);
        add(row, ui.button("지우기", 17, Ui.SOFT, Ui.RED, ui.dp(20), this::askDelete), 1);
        add(row, ui.button("더 말하기", 17, Ui.SOFT, Ui.INK, ui.dp(20), this::begin), 1);
        add(row, ui.button("완료", 17, Ui.BLUE, Color.WHITE, ui.dp(20), this::close), 1);
        sheet.addView(row, Ui.size(Ui.MATCH, ui.dp(60), ui.dp(16)));
    }

    private void askDelete() {
        new AlertDialog.Builder(this)
                .setMessage("방금 저장한 기록을 지울까요?")
                .setNegativeButton("그대로 두기", null)
                .setPositiveButton("지우기", (d, w) -> {
                    Notes.of(this).delete(note.id);
                    if (!isDestroyed()) close();
                }).show();
    }

    private void add(LinearLayout row, View v, int weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.MATCH, weight);
        if (row.getChildCount() > 0) p.leftMargin = ui.dp(8);
        row.addView(v, p);
    }
}
