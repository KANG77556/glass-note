package kr.glassnote.app;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.media.AudioManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/** 첫 화면. 큰 버튼 두 개와 최근 기록 세 줄. */
public class MainActivity extends Activity {
    private Ui ui;
    private AudioManager audio;
    private TextView status;
    private final AudioDeviceCallback devices = new AudioDeviceCallback() {
        @Override
        public void onAudioDevicesAdded(AudioDeviceInfo[] d) {
            showStatus();
        }

        @Override
        public void onAudioDevicesRemoved(AudioDeviceInfo[] d) {
            showStatus();
        }
    };

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ui = new Ui(this);
        audio = (AudioManager) getSystemService(Context.AUDIO_SERVICE);
    }

    @Override
    protected void onStart() {
        super.onStart();
        DriveFile.sync(this);
        audio.registerAudioDeviceCallback(devices, null);
    }

    @Override
    protected void onStop() {
        audio.unregisterAudioDeviceCallback(devices);
        super.onStop();
    }

    @Override
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        // 말하기 창은 이 화면을 멈추지 않고 위에 뜨므로, 닫혔을 때 새 기록을 다시 읽는다.
        if (focus) draw();
    }

    @Override
    protected void onResume() {
        super.onResume();
        Updater.refresh = this::draw;
        Updater.onOpen(this);
        draw();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        draw();
    }

    private void showStatus() {
        if (status == null) return;
        String name = Speaker.soundName(audio);
        status.setText(name == null ? "글라스 연결 안 됨, 폰으로 듣습니다" : name + " 연결됨");
        status.setTextColor(name == null ? Ui.GRAY : 0xFF00703F);
    }

    private void draw() {
        LinearLayout column = new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(ui.dp(20), ui.dp(16), ui.dp(20), ui.dp(16));

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout names = new LinearLayout(this);
        names.setOrientation(LinearLayout.VERTICAL);
        names.addView(ui.text("업무 노트", 24, Ui.INK, true));
        status = ui.text("", 14, Ui.GRAY, false);
        names.addView(status);
        top.addView(names, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        top.addView(ui.button("설정", 15, Ui.SOFT, Ui.INK, ui.dp(24),
                () -> startActivity(new Intent(this, SettingsActivity.class))), new LinearLayout.LayoutParams(ui.dp(68), ui.dp(48)));
        column.addView(top, Ui.size(Ui.MATCH, Ui.WRAP, 0));

        String update = Updater.ready(this);
        if (update != null) {
            column.addView(ui.button(Updater.message.isEmpty() ? "새 버전 " + update + " 설치" : Updater.message, 15, Ui.SOFT, Ui.BLUE,
                    ui.dp(16), () -> {
                if (Updater.allowed(this)) Updater.now(this);
                else startActivity(Updater.allowScreen(this));
            }), Ui.size(Ui.MATCH, ui.dp(52), ui.dp(12)));
        }

        if (askReminders()) {
            column.addView(ui.button("할 일 알림을 받으려면 눌러서 허용하세요", 15, Ui.SOFT, Ui.BLUE, ui.dp(16), () -> {
                new Store(this).flag("remindAsked", true);
                requestPermissions(new String[]{Reminders.PERMISSION}, 1);
            }), Ui.size(Ui.MATCH, ui.dp(52), ui.dp(12)));
        }

        String problem = new Store(this).note("driveProblem");
        if (!problem.isEmpty()) {
            TextView warn = ui.text("구글 드라이브에 저장하지 못했습니다. 기록은 폰에 있습니다. 눌러서 다시 연결하세요.", 15, Ui.RED, true);
            warn.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
            warn.setBackground(ui.shape(0xFFFDECEC, ui.dp(16)));
            warn.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
            column.addView(warn, Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(12)));
        }

        column.addView(big(R.drawable.mic, "말하기", "할 일, 상담, 수업으로 알아서 나눠요", Ui.BLUE, Color.WHITE,
                () -> startActivity(SpeakActivity.intent(this))), tall(ui.dp(16)));
        column.addView(big(R.drawable.camera, "문서 찍기", "글자를 뽑아 읽어주고 저장해요", Ui.YELLOW, Ui.INK,
                () -> startActivity(new Intent(this, DocActivity.class))), tall(ui.dp(14)));

        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ui.text("최근 기록", 18, Ui.INK, true), new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        android.widget.Button all = ui.button("전체 보기", 15, Color.WHITE, Ui.BLUE, ui.dp(16), this::open);
        all.setSingleLine(true); // 글자를 크게 쓰는 폰에서도 잘리지 않게 한다.
        head.addView(all, new LinearLayout.LayoutParams(Ui.WRAP, ui.dp(48)));
        column.addView(head, Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(12)));

        List<Notes.Note> recent = Notes.of(this).recent(3);
        if (recent.isEmpty()) {
            TextView empty = ui.text("‘말하기’를 누르고 “내일 4시까지 공문 회신하기”처럼 말해 보세요.", 16, Ui.GRAY, false);
            column.addView(empty, Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(4)));
        }
        for (Notes.Note n : recent) {
            View line = new View(this);
            line.setBackgroundColor(0xFFE3E3E3);
            column.addView(line, Ui.size(Ui.MATCH, ui.dp(1), 0));
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(ui.dp(52));
            row.setBackground(ui.shape(Color.WHITE, 0));
            row.setOnClickListener(v -> {
                if (n.kind == Sorter.DOC) startActivity(DocActivity.view(this, n.id));
                else open();
            });
            // 상담 내용은 첫 화면에 드러내지 않는다.
            TextView words = ui.text(n.kind == Sorter.TALK ? "상담 기록" : n.title(), 17, Ui.INK, false);
            words.setSingleLine(true);
            words.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(words, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.WRAP, Ui.WRAP);
            p.leftMargin = ui.dp(12);
            row.addView(ui.text(Sorter.NAMES[n.kind], 14, Ui.GRAY, false), p);
            column.addView(row, Ui.size(Ui.MATCH, Ui.WRAP, 0));
        }
        ui.show(column);
        showStatus();
    }

    /** 알릴 할 일이 생겼을 때 한 번만 권한을 권한다. 그 뒤에는 설정에서 켤 수 있다. */
    private boolean askReminders() {
        if (Reminders.allowed(this) || new Store(this).flag("remindAsked")) return false;
        long now = System.currentTimeMillis();
        for (Notes.Note n : Notes.of(this).todos()) if (Reminders.at(this, n, now) != 0) return true;
        return false;
    }

    private void open() {
        startActivity(new Intent(this, NotesActivity.class));
    }

    private static LinearLayout.LayoutParams tall(int top) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Ui.MATCH, Ui.WRAP, 1);
        p.topMargin = top;
        return p;
    }

    private View big(int icon, String title, String about, int bg, int fg, Runnable click) {
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.VERTICAL);
        b.setPadding(ui.dp(22), ui.dp(20), ui.dp(22), ui.dp(20));
        b.setMinimumHeight(ui.dp(170));
        b.setBackground(ui.shape(bg, ui.dp(28)));
        b.setOnClickListener(v -> click.run());
        ImageView i = new ImageView(this);
        i.setImageResource(icon);
        b.addView(i, new LinearLayout.LayoutParams(ui.dp(56), ui.dp(56)));
        b.addView(new View(this), new LinearLayout.LayoutParams(1, 0, 1));
        b.addView(ui.text(title, 34, fg, true));
        b.addView(ui.text(about, 16, fg, false));
        return b;
    }
}
