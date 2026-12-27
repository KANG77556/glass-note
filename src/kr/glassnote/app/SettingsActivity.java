package kr.glassnote.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.widget.LinearLayout;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** 저장할 곳, 마이크, 소리. */
public class SettingsActivity extends Activity {
    private static final int PICK = 1;
    private static final String[] READ = {"글라스만", "폰도", "끄기"};
    private Ui ui;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        ui = new Ui(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Updater.refresh = this::draw;
        draw();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {
        super.onConfigurationChanged(c);
        draw();
    }

    private void draw() {
        Store s = new Store(this);
        LinearLayout column = ui.page("설정");
        ui.head(column, "저장");
        boolean linked = DriveFile.linked(this);
        String problem = s.note("driveProblem");
        long time = s.number("driveTime", 0);
        String about = !linked ? "기록할 파일을 드라이브에 한 번 만들면 그 뒤로 저절로 저장합니다"
                : !problem.isEmpty() ? "저장하지 못했습니다. 눌러서 파일을 다시 만드세요"
                : time == 0 ? "저장하는 중" : "마지막 저장 " + new SimpleDateFormat("M월 d일 HH:mm", Locale.KOREA).format(new Date(time));
        ui.row(column, "구글 드라이브에 저장", about, !linked ? "꺼짐" : problem.isEmpty() ? "켜짐" : "안 됨",
                !linked ? Ui.GRAY : problem.isEmpty() ? Ui.BLUE : Ui.RED, linked && problem.isEmpty() ? this::unlink : this::link);
        ui.row(column, "상담 기록", "학생 정보를 지키려고 드라이브에는 넣지 않습니다", "폰에만", Ui.BLUE, () -> tell("상담 기록",
                "상담으로 나뉜 기록은 이 폰의 앱 안에만 있습니다. 앱을 지우면 함께 사라집니다.\n\n상담이 아닌 분류로 나뉘었는데 학생 정보가 들어 있으면 분류를 상담으로 바꾸세요. 드라이브 파일에서도 빠집니다."));

        ui.head(column, "말하기");
        boolean phone = s.flag("phoneMic");
        ui.row(column, "마이크", "글라스를 고르면 연결됐을 때 글라스 마이크를 씁니다", phone ? "폰" : "글라스", Ui.BLUE, () -> {
            s.flag("phoneMic", !phone);
            draw();
        });
        int read = (int) s.number("read", Speaker.GLASSES);
        ui.row(column, "소리로 알려 주기", "저장한 분류와 기한을 말해 줍니다. 상담 내용은 읽지 않습니다", READ[read], Ui.BLUE, () -> {
            s.saveNumber("read", (read + 1) % READ.length);
            draw();
        });
        ui.head(column, "할 일 알림");
        int lead = Reminders.lead(this);
        boolean may = Reminders.allowed(this);
        ui.row(column, "기한 알림", lead < 0 ? "기한이 다가와도 알리지 않습니다"
                        : "폰 알림과 함께 글라스로 읽어 줍니다. 날짜만 있는 할 일은 그날 오전 8시에 알립니다",
                lead < 0 ? "끄기" : lead == 60 ? "1시간 전" : lead + "분 전", lead < 0 ? Ui.GRAY : Ui.BLUE, () -> {
            int k = 0;
            while (Reminders.LEADS[k] != lead) k++;
            s.saveNumber("lead", Reminders.LEADS[(k + 1) % Reminders.LEADS.length]);
            Reminders.schedule(this);
            draw();
        });
        if (!may && lead >= 0) {
            ui.row(column, "폰 알림 권한", "지금은 글라스 소리로만 알립니다", "허용 필요", Ui.RED, () -> {
                boolean first = !s.flag("remindAsked");
                s.flag("remindAsked", true);
                if (first || shouldShowRequestPermissionRationale(Reminders.PERMISSION)) requestPermissions(new String[]{Reminders.PERMISSION}, 2);
                else startActivity(Reminders.screen(this));
            });
        }

        ui.head(column, "도움말");
        ui.row(column, "말하는 방법", "예문 보기", "", Ui.BLUE, () -> tell("이렇게 말해 보세요",
                "“내일 4시까지 공문 회신하기”\n할 일로 저장하고 기한을 찾습니다.\n\n“2학년 3반 교과서 84쪽까지 나갔음”\n수업으로 저장합니다.\n\n“상담 기록, 진로 고민 이야기함”\n상담으로 폰에만 저장합니다.\n\n“할 일 읽어 줘”\n남은 할 일을 급한 순서로 읽습니다.\n\n“취소”\n저장하지 않습니다."));
        ui.row(column, "음성 인식", "내 말이 어디에서 글자로 바뀌는지", "", Ui.BLUE, () -> tell("음성 인식",
                "먼저 폰 안에서만 알아듣는 방식을 씁니다. 폰에 한국어가 준비되어 있지 않으면 폰의 기본 음성 인식을 쓰는데, 이때는 말한 소리가 그 회사 서버로 갈 수 있습니다.\n\n어느 쪽을 썼는지는 저장할 때마다 화면에 나옵니다. 상담을 말하기 전에 확인하세요."));

        ui.head(column, "업데이트");
        boolean auto = Updater.enabled(this);
        boolean install = Updater.allowed(this);
        ui.row(column, "자동 업데이트", "앱을 쓰지 않을 때 새 버전을 설치합니다", !auto ? "꺼짐" : install ? "켜짐" : "허용 필요",
                !auto ? Ui.GRAY : install ? Ui.BLUE : Ui.RED, () -> {
            if (auto && !install) {
                startActivity(Updater.allowScreen(this));
                return;
            }
            Updater.enable(this, !auto);
            draw();
        });
        ui.row(column, "지금 확인", Updater.message.isEmpty() ? "지금 버전 " + Updater.self(this).versionName : Updater.message, "", Ui.BLUE, () -> {
            if (Updater.ready(this) != null && !Updater.allowed(this)) startActivity(Updater.allowScreen(this));
            else Updater.now(this);
        });
        ui.show(column);
    }

    private void link() {
        new AlertDialog.Builder(this)
                .setTitle("드라이브에 파일 만들기")
                .setMessage("다음 화면에서 왼쪽 위 메뉴를 열어 ‘드라이브’를 고르고 저장을 누르세요.\n\n할 일, 수업, 메모가 그 파일에 저장됩니다. 상담은 들어가지 않습니다.")
                .setNegativeButton("닫기", null)
                .setPositiveButton("계속", (d, w) -> {
                    try {
                        startActivityForResult(DriveFile.pick(), PICK);
                    } catch (ActivityNotFoundException e) {
                        tell("파일 선택 창을 열지 못했습니다", "폰의 ‘파일’ 앱이 꺼져 있는지 확인하세요.");
                    }
                }).show();
    }

    private void unlink() {
        new AlertDialog.Builder(this)
                .setMessage("드라이브 저장을 끌까요? 드라이브에 있는 파일은 그대로 남습니다.")
                .setNegativeButton("그대로 두기", null)
                .setPositiveButton("끄기", (d, w) -> {
                    DriveFile.unlink(this);
                    draw();
                }).show();
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        super.onActivityResult(code, result, data);
        if (code != PICK || result != RESULT_OK || data == null || data.getData() == null) return;
        if (!DriveFile.link(this, data.getData())) {
            tell("이 위치에는 저장할 수 없습니다", "이 위치는 앱이 계속 쓰도록 허용하지 않습니다. ‘드라이브’를 골랐는지 확인하고 다시 해 보세요.");
            return;
        }
        // 드라이브에 다 쓴 뒤 결과를 보여 준다.
        getWindow().getDecorView().postDelayed(() -> {
            if (!isDestroyed()) draw();
        }, 3_000);
    }

    private void tell(String title, String message) {
        new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("알겠어요", null).show();
    }
}
