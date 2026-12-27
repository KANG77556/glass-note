package kr.glassnote.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 전체 기록. 분류로 거르고, 찾고, 고치고, 지운다. */
public class NotesActivity extends Activity {
    private static final int MAX = 200;

    private Ui ui;
    private int kind = Notes.ALL;
    private String find = "";
    private LinearLayout list;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ui = new Ui(this);
        kind = getIntent().getIntExtra("kind", Notes.ALL);
        if (saved != null) {
            kind = saved.getInt("kind", Notes.ALL);
            find = saved.getString("find", "");
        }
        draw();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("kind", kind);
        out.putString("find", find);
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        draw();
    }

    @Override
    protected void onStop() {
        super.onStop();
        DriveFile.sync(this);
    }

    @Override
    protected void onRestart() {
        super.onRestart();
        fill();
    }

    private void draw() {
        LinearLayout column = ui.page("기록");
        EditText search = new EditText(this);
        search.setHint("기록에서 찾기");
        search.setText(find);
        search.setTextSize(17);
        search.setTextColor(Ui.INK);
        search.setHintTextColor(0xFF5F6673);
        search.setSingleLine(true);
        search.setInputType(InputType.TYPE_CLASS_TEXT);
        search.setPadding(ui.dp(16), 0, ui.dp(16), 0);
        search.setBackground(ui.shape(Ui.SOFT, ui.dp(16)));
        search.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                find = s.toString().trim();
                fill();
            }
        });
        column.addView(search, Ui.size(Ui.MATCH, ui.dp(52), ui.dp(16)));

        LinearLayout kinds = new LinearLayout(this);
        for (int i = -1; i < Sorter.NAMES.length; i++) {
            int k = i;
            boolean on = kind == k;
            Button b = ui.button(k < 0 ? "전체" : Sorter.NAMES[k], 15, on ? Ui.INK : Ui.SOFT, on ? Color.WHITE : Ui.INK,
                    ui.dp(14), () -> {
                kind = k;
                draw();
            });
            // 여섯 칸이 글자를 크게 쓰는 폰에서도 한 줄에 들어가게 한다.
            b.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 15 * Math.min(1.1f, getResources().getConfiguration().fontScale));
            b.setSelected(on);
            b.setSingleLine(true);
            b.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ui.dp(48), 1);
            if (i >= 0) p.leftMargin = ui.dp(6);
            kinds.addView(b, p);
        }
        column.addView(kinds, Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(10)));
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        column.addView(list, Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(12)));
        // 화면을 열자마자 자판이 올라오지 않게 한다.
        column.setFocusableInTouchMode(true);
        fill();
        ui.show(column);
    }

    private void fill() {
        list.removeAllViews();
        List<Notes.Note> all = Notes.of(this).list(kind, find, MAX);
        if (all.isEmpty()) {
            list.addView(ui.text(find.isEmpty() ? "아직 기록이 없습니다. 첫 화면에서 ‘말하기’를 누르세요." : "‘" + find + "’이(가) 들어간 기록이 없습니다.",
                    16, Ui.GRAY, false), Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(16)));
        }
        long now = System.currentTimeMillis();
        SimpleDateFormat day = new SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA);
        for (Notes.Note n : all) list.addView(row(n, now, day), Ui.size(Ui.MATCH, Ui.WRAP, 0));
        if (all.size() == MAX) {
            list.addView(ui.text("최근 " + MAX + "개까지 보입니다. 더 오래된 기록은 찾기로 볼 수 있습니다.", 14, Ui.GRAY, false),
                    Ui.size(Ui.MATCH, Ui.WRAP, ui.dp(16)));
        }
    }

    private View row(Notes.Note n, long now, SimpleDateFormat day) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(ui.dp(72));
        row.setPadding(0, ui.dp(10), 0, ui.dp(10));
        row.setBackground(ui.shape(Color.WHITE, ui.dp(12)));
        row.setOnClickListener(v -> {
            if (n.kind == Sorter.DOC) startActivity(DocActivity.view(this, n.id));
            else edit(n);
        });
        if (n.kind == Sorter.TODO) {
            CheckBox done = new CheckBox(this);
            done.setChecked(n.done);
            done.setMinimumWidth(ui.dp(48));
            done.setMinimumHeight(ui.dp(48));
            done.setContentDescription(n.text + " 끝냄");
            done.setOnClickListener(v -> {
                n.done = done.isChecked();
                Notes.of(this).save(n);
                fill();
            });
            row.addView(done);
        }
        LinearLayout words = new LinearLayout(this);
        words.setOrientation(LinearLayout.VERTICAL);
        TextView t = ui.text(n.title(), 17, n.done ? Ui.GRAY : Ui.INK, !n.done);
        if (n.done) t.setPaintFlags(t.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
        words.addView(t);
        boolean late = n.kind == Sorter.TODO && !n.done && n.due != 0 && (n.timed ? n.due : n.due + 86_400_000L) < now;
        words.addView(ui.text(n.about(now) + (late ? " (지남)" : "") + " · " + day.format(new Date(n.made)),
                14, late ? Ui.RED : Ui.GRAY, false));
        row.addView(words, new LinearLayout.LayoutParams(0, Ui.WRAP, 1));
        return row;
    }

    // ---------- 고치기 ----------

    private void edit(Notes.Note n) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(24), ui.dp(12), ui.dp(24), 0);
        EditText text = new EditText(this);
        text.setText(n.text);
        text.setTextSize(18);
        text.setTextColor(Ui.INK);
        text.setContentDescription("기록 내용");
        text.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        box.addView(text);
        int[] chosen = {n.kind};
        LinearLayout kinds = new LinearLayout(this);
        box.addView(kinds, Ui.size(Ui.MATCH, ui.dp(48), ui.dp(12)));
        choices(kinds, chosen);
        new AlertDialog.Builder(this)
                .setTitle("고치기")
                .setView(box)
                .setPositiveButton("저장", (d, w) -> {
                    String s = text.getText().toString().trim();
                    if (s.isEmpty()) return;
                    // 글을 고쳤으면 기한도 다시 찾는다. 날짜는 처음 말한 때를 기준으로 센다.
                    if (!s.equals(n.text) || chosen[0] != n.kind) {
                        Sorter again = Sorter.sort("할 일: " + s, n.made);
                        boolean todo = chosen[0] == Sorter.TODO && again.kind == Sorter.TODO;
                        if (!s.equals(n.text) || todo) {
                            n.due = todo ? again.due : 0;
                            n.timed = todo && again.timed;
                        }
                    }
                    n.text = s;
                    n.kind = chosen[0];
                    Notes.of(this).save(n);
                    fill();
                })
                .setNegativeButton("닫기", null)
                .setNeutralButton("지우기", (d, w) -> new AlertDialog.Builder(this)
                        .setMessage("이 기록을 지울까요? 되돌릴 수 없습니다.")
                        .setNegativeButton("그대로 두기", null)
                        .setPositiveButton("지우기", (d2, w2) -> {
                            Notes.of(this).delete(n.id);
                            fill();
                        }).show())
                .show();
    }

    private void choices(LinearLayout row, int[] chosen) {
        row.removeAllViews();
        for (int i = 0; i < Sorter.SPOKEN; i++) {
            int k = i;
            boolean on = chosen[0] == k;
            Button b = ui.button(Sorter.NAMES[k], 15, on ? Ui.INK : Ui.SOFT, on ? Color.WHITE : Ui.INK, ui.dp(14), () -> {
                chosen[0] = k;
                choices(row, chosen);
            });
            b.setSelected(on);
            b.setSingleLine(true);
            b.setPadding(0, 0, 0, 0);
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, Ui.MATCH, 1);
            if (i > 0) p.leftMargin = ui.dp(6);
            row.addView(b, p);
        }
    }
}
