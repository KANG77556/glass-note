"""가상 폰에서 앱을 실제로 눌러 보고 화면과 결과를 out/에 남긴다."""
import os, re, subprocess, time, traceback
PKG = 'kr.glassnote.app'; NAME = re.search(r'versionName=(\S+)', open('release/latest.txt').read()).group(1)
os.makedirs('out', exist_ok=True); report = []
def adb(*a, t=90):
    try: return subprocess.run(['adb', *a], capture_output=True, text=True, timeout=t).stdout
    except subprocess.TimeoutExpired: return ''
def sh(*a, t=60): return adb('shell', *a, t=t)
def log(*a):
    s = ' '.join(map(str, a)); print(s, flush=True); report.append(s); open('out/report.txt', 'w').write('\n'.join(report))
def check(name, good, more=''): log('통과' if good else '실패', name, more)
def shot(name): open(f'out/{name}.png', 'wb').write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True, timeout=60).stdout)
def nodes():
    x = ''; out = []
    for k in range(3):
        p = f'/sdcard/u{time.time_ns()}.xml'; r = sh('uiautomator', 'dump', p); x = sh('cat', p)
        if '<node' in x: break
        time.sleep(1.5)
    else: log('화면을 읽지 못함', r.strip()[:80])
    for n in re.findall(r'<node [^>]*>', x):
        g = lambda k: re.search(' ' + k + r'="([^"]*)"', n).group(1)
        out.append((g('text') or g('content-desc'), list(map(int, re.findall(r'\d+', g('bounds')))), g('class')))
    return out
def has(text): return any(text in t for t, b, c in nodes())
def tap(text, exact=False, scroll=0):
    for k in range(scroll + 1):
        for t, b, c in nodes():
            if t == text or (not exact and text in t):
                sh('input', 'tap', str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2)); time.sleep(1.5); return True
        if k < scroll: sh('input', 'swipe', '500', '1500', '500', '800', '300'); time.sleep(.8)
    log('못 찾음:', text); return False
def wait(text, sec):
    end = time.time() + sec
    while time.time() < end:
        if has(text): return True
        time.sleep(.5)
    return False
def speech(s): sh('settings', 'put', 'global', 'fake_speech', f"'{s}'")
def app(): sh('am', 'start', '-W', '-f', '0x14000000', '-n', PKG + '/.MainActivity'); time.sleep(2)
def home(): sh('input', 'keyevent', '3'); time.sleep(1.5)
def screen(w, h, d=420): sh('wm', 'size', f'{w}x{h}'); sh('wm', 'density', str(d)); time.sleep(3)
def crashes(): return [l for l in adb('logcat', '-d', '-b', 'crash').split('\n') if PKG in l]
def step(name, f):
    sh('input', 'keyevent', '3'); app()
    try: f()
    except Exception: log('단계 오류', name, traceback.format_exc()[-500:])

FOLDED, OPEN = (1248, 1972), (2448, 1848)
sh('settings', 'put', 'system', 'screen_off_timeout', '1800000'); sh('input', 'keyevent', '82')
sh('settings', 'put', 'global', 'hide_error_dialogs', '1'); time.sleep(20); home()
adb('install', '-r', f'release/glass-note-{NAME}.apk'); adb('install', '-r', 'ci/fake/out/fake.apk')
sh('pm', 'grant', 'ci.ears', 'android.permission.RECORD_AUDIO'); sh('cmd', 'appops', 'set', 'ci.ears', 'RECORD_AUDIO', 'allow'); sh('settings', 'put', 'secure', 'voice_recognition_service', 'ci.ears/ci.Fake'); adb('logcat', '-b', 'all', '-c')

def looks():
    screen(*FOLDED); app(); shot('01_main'); check('첫 화면', has('말하기') and has('문서 찍기') and has('최근 기록'))
    tap('문서 찍기'); check('문서 찍기 안내', has('다음 버전')); tap('알겠어요')
step('화면', looks)
def say(text, expect, sec=30):
    speech(text); tap('말하기', True); return wait(expect, sec)
def voice():
    speech('내일 4시까지 공문 회신하기'); tap('말하기', True); shot('10_permission')
    for t in ('While using the app', '앱 사용 중에만 허용'):
        if has(t): tap(t); break
    time.sleep(2); shot('11_listening')
    check('할 일로 저장하고 기한 찾기', wait('할 일, 내일 오후 4시까지', 40)); shot('12_saved'); tap('완료', True)
    check('첫 화면에 새 기록', has('내일 4시까지 공문 회신하기'))
    check('상담으로 저장', say('진로 상담 비밀 내용', '폰에만 저장했습니다')); shot('13_counsel'); tap('완료', True)
    check('첫 화면에 상담 내용 숨김', has('상담 기록') and not has('비밀'))
    check('수업으로 저장', say('2학년 3반 교과서 84쪽까지 나갔음', '분류가 다르면')); tap('메모', True); check('분류 바꾸기', wait('메모', 3)); tap('수업', True); tap('더 말하기', True)
    check('더 말하기', wait('분류가 다르면', 30)); tap('지우기', True); tap('지우기', True); time.sleep(1); check('방금 기록 지우기', has('최근 기록'))
    check('못 들으면 알림', say('none', '말을 알아듣지 못함')); shot('14_missed'); tap('닫기', True)
    check('할 일 읽기', say('할 일 읽어 줘', '1. 내일 4시까지')); shot('15_read'); tap('닫기', True)
    say('취소', '최근 기록', 15); time.sleep(8); check('취소하면 저장 안 함', not has('취소')); shot('16_main')
step('말하기', voice)
def notes():
    tap('전체 보기'); shot('20_notes'); check('목록', has('공문 회신하기') and has('비밀 내용') and has('84쪽'))
    tap('상담', True); check('분류로 거르기', has('비밀') and not has('84쪽')); tap('전체', True)
    b = next(b for t, b, c in nodes() if c.endswith('CheckBox')); sh('input', 'tap', str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2)); time.sleep(1); shot('21_done')
    tap('84쪽'); shot('22_edit'); check('고치기 창', has('고치기')); sh('input', 'keyevent', '4'); time.sleep(1)
    if has('고치기'): tap('닫기', True)
    screen(*OPEN); shot('23_notes_open'); app(); shot('24_main_open'); speech('메모 펼친 화면'); tap('말하기', True); wait('분류가 다르면', 30); shot('25_saved_open'); tap('완료', True); screen(*FOLDED)
    sh('settings', 'put', 'system', 'font_scale', '1.5'); time.sleep(2); app(); shot('26_bigfont'); speech('메모 큰 글자'); tap('말하기', True); wait('분류가 다르면', 30); shot('27_bigfont_saved'); sh('input', 'keyevent', '4'); sh('settings', 'put', 'system', 'font_scale', '1.0'); time.sleep(2)
step('목록', notes)
def drive():
    app(); tap('설정', True); shot('30_settings'); tap('구글 드라이브에 저장'); tap('계속', True); time.sleep(4); shot('31_picker')
    if not (tap('SAVE') if has('SAVE') else tap('Save')): return
    time.sleep(6); shot('32_linked'); f = next((x for x in sh('find', '/sdcard/Download', '/sdcard/Documents', '-name', "'*.txt'").split('\n') if x), '')
    s = sh('cat', f"'{f}'") if f else ''; open('out/drive.txt', 'w').write(s)
    check('고른 파일에 저장', '공문 회신하기' in s and '84쪽' in s, f); check('파일에 상담 없음', bool(s) and '비밀' not in s); check('설정 켜짐', has('마지막 저장'))
    sh('am', 'force-stop', PKG); app(); say('메모 앱을 껐다 켠 뒤', '분류가 다르면'); tap('완료', True); home(); time.sleep(4); check('앱을 껐다 켜도 이어서 저장', '껐다 켠 뒤' in sh('cat', f"'{f}'"))
step('파일 저장', drive)
def quick():
    home(); speech('메모 어시스턴트 단추'); sh('cmd', 'role', 'add-role-holder', '--user', '0', 'android.app.role.ASSISTANT', PKG); sh('input', 'keyevent', '219'); check('측면 버튼(어시스턴트)', wait('분류가 다르면', 30)); shot('40_assist'); tap('완료', True)
    home(); speech('메모 타일'); sh('cmd', 'statusbar', 'add-tile', PKG + '/.QuickTile'); time.sleep(2); sh('cmd', 'statusbar', 'click-tile', PKG + '/.QuickTile'); check('빠른 설정', wait('분류가 다르면', 30)); time.sleep(45); check('가만두면 창이 닫힘', not has('분류가 다르면'))
step('빠른 실행', quick)
def monkey():
    sh('monkey', '-p', PKG, '--pct-syskeys', '0', '-s', '7', '--throttle', '60', '1500', t=300); home()
step('무작위', monkey)
c = crashes(); check('치명적 오류 없음', not c, c[:6])
open('out/crash.txt', 'w').write(adb('logcat', '-d', '-b', 'crash')); open('out/log.txt', 'w').write(adb('logcat', '-d', '-s', 'GlassNote', 'FAKE', 'AndroidRuntime'))
