"""Prepare an isolated, unsigned Android source tree. Never copy signing data or release feeds."""
import argparse
import re
import shutil
from pathlib import Path

ROOT=Path(__file__).resolve().parents[1]
APP="kr.glassnote.app"
TRIAL="kr.glassnote.trial"

def replace_exact(p,old,new):
    s=p.read_text()
    if s.count(old)!=1:raise SystemExit(f"Unexpected content in {p.name}: {old[:50]}")
    p.write_text(s.replace(old,new))

def replace_range(p,start,end,replacement):
    s=p.read_text()
    begin=s.index(start);finish=s.index(end,begin)
    p.write_text(s[:begin]+replacement+s[finish:])

def prepare(target):
    if target.exists():raise SystemExit("Use a fresh output directory; existing files are not overwritten.")
    target.mkdir(parents=True)
    for name in ["src","res","assets","stubs"]:
        shutil.copytree(ROOT/name,target/name)
    shutil.copy2(ROOT/"AndroidManifest.xml",target/"AndroidManifest.xml")
    # Change every component, authority, action, shortcut and task affinity consistently.
    for p in [target/"AndroidManifest.xml",*list((target/"res").rglob("*.xml")),*list((target/"src").rglob("*.java"))]:
        s=p.read_text()
        if APP in s:p.write_text(s.replace(APP,TRIAL))
    old=target/"src/kr/glassnote/app"; src=target/"src/kr/glassnote/trial"
    old.rename(src)
    m=target/"AndroidManifest.xml"
    for permission in ["REQUEST_INSTALL_PACKAGES","UPDATE_PACKAGES_WITHOUT_USER_ACTION"]:
        replace_exact(m,f'    <uses-permission android:name="android.permission.{permission}" />\n',"")
    s=m.read_text()
    s,n=re.subn(r'        <service\s+android:name="\.UpdateJob".*?/>\n','',s,flags=re.S)
    if n!=1:raise SystemExit("UpdateJob component missing")
    s,n=re.subn(r'        <receiver\s+android:name="\.Updater".*?</receiver>\n','',s,flags=re.S)
    if n!=1:raise SystemExit("Updater component missing")
    m.write_text(s)
    # No installer, no update scheduler, no production endpoint in the trial.
    (src/"UpdateJob.java").unlink();(src/"UpdateFeed.java").unlink()
    (src/"Updater.java").write_text("""package kr.glassnote.trial;
import android.content.Context;
import android.content.Intent;
final class Updater {
    static volatile int visible;
    static volatile String message = "시험판은 자동 업데이트하지 않습니다";
    static Runnable refresh;
    static String ready(Context c) { return null; }
    static void onOpen(Context c) {}
    static boolean allowed(Context c) { return false; }
    static void now(Context c) {}
    static Intent allowScreen(Context c) { return new Intent(); }
}
""")
    # The Drive formatting function is retained for regression tests, but
    # the trial has no ability to link, overwrite or auto-sync a Drive file.
    drive=src/"DriveFile.java"
    replace_range(drive,"    private static final int RW","    static String page(","""
    static boolean linked(Context c) { return false; }
    static void sync(Context c) {}
    static boolean link(Context c, Uri file) { return false; }
    static void unlink(Context c) {}
""")
    settings=src/"SettingsActivity.java"
    replace_range(settings,"        boolean linked = DriveFile.linked(this);",'        ui.row(column, "상담 기록",',
                  '        ui.row(column, "시험판 저장", "시험판은 기존 드라이브 파일과 연결하지 않습니다", "폰에만", Ui.GRAY, () -> tell("독립 시험판", "기존 앱과 저장 공간이 분리됩니다."));\n')
    replace_range(settings,'        ui.head(column, "업데이트");',"        ui.show(column);",
                  '        ui.head(column, "시험판 정보");\n        ui.row(column, "자동 업데이트", "시험판은 자동 업데이트하지 않습니다", "꺼짐", Ui.GRAY, () -> tell("시험판", "새 시험판은 별도 APK로 설치합니다."));\n')
    replace_range(settings,"    private void link() {","    private void tell(","")
    replace_exact(src/"MainActivity.java",'ui.text("업무 노트", 24','ui.text("업무 노트 시험판", 24')
    # Remove unreachable production-update controls in the main page.
    replace_range(src/"MainActivity.java","        String update = Updater.ready(this);","        if (askReminders()) {","")
    replace_range(src/"DocActivity.java",'        ui.row(column, "드라이브 저장",',"        LinearLayout last = new LinearLayout(this);",
                  '        column.addView(ui.text("시험판 기록은 폰에만 저장됩니다.", 15, Ui.GRAY, false));\n')
    replace_exact(src/"DocActivity.java",'title + ".hwpx"','"시험판-" + title + ".hwpx"')
    replace_exact(src/"Reminders.java",'number("lead", LEADS[0])','number("lead", -1)')
    r=target/"res/values/values.xml"
    replace_exact(r,'<string name="app_name">업무 노트</string>','<string name="app_name">업무 노트 시험판</string>')
    replace_exact(r,'<string name="speak">말해서 기록</string>','<string name="speak">시험판 말해서 기록</string>')
    replace_exact(r,'<color name="icon_bg">#0A5CFF</color>','<color name="icon_bg">#7A3EF0</color>')
    # Java test for compatible processing/formatting is still available under original package names.
    (target/"test").mkdir()
    for name in ["SorterTest.java","HwpxWriterTest.java","FormDocumentTest.java","MergedFormTest.java","AndroidHwpxCompatibilityTest.java","PerspectiveFormTest.java","DenseFormTest.java"]:
        p=ROOT/"test"/name
        (target/"test"/name).write_text(p.read_text().replace(APP,TRIAL))
    print(f"Prepared distinct trial source: {target}")

if __name__=="__main__":
    p=argparse.ArgumentParser();p.add_argument("output",type=Path)
    prepare(p.parse_args().output.resolve())
