"""가상 폰에서 앱을 실제로 눌러 보고 화면과 결과를 out/에 남긴다."""
import os, re, subprocess, time, traceback
ONLY = []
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
    if ONLY and name not in ONLY: return
    if ONLY: sh('pm', 'grant', PKG, 'android.permission.RECORD_AUDIO')
    sh('input', 'keyevent', '3'); app()
    try: f()
    except Exception: log('단계 오류', name, traceback.format_exc()[-500:])

FOLDED, OPEN = (1248, 1972), (2448, 1848)
sh('settings', 'put', 'system', 'screen_off_timeout', '1800000'); sh('input', 'keyevent', '82')
sh('settings', 'put', 'global', 'hide_error_dialogs', '1'); time.sleep(20); home()
OLD = '0.3.0'; adb('install', '-r', f'release/glass-note-{OLD}.apk'); adb('install', '-r', 'ci/fake/out/fake.apk')
sh('pm', 'grant', 'ci.ears', 'android.permission.RECORD_AUDIO'); sh('settings', 'put', 'secure', 'voice_recognition_service', 'ci.ears/ci.Fake'); adb('logcat', '-b', 'all', '-c')

if ONLY: adb('install', '-r', f'release/glass-note-{NAME}.apk', t=200)
def upgrade():
    sh('pm', 'grant', PKG, 'android.permission.RECORD_AUDIO'); app(); speech('메모 예전 기록'); tap('말하기', True); wait('분류가 다르면', 30); tap('완료', True); home()
    adb('install', '-r', f'release/glass-note-{NAME}.apk', t=200); v = sh('dumpsys', 'package', PKG); app(); check('덮어 설치해도 기록 유지', f'versionName={NAME}' in v and has('예전 기록'))
    sh('pm', 'clear', PKG); sh('pm', 'revoke', PKG, 'android.permission.RECORD_AUDIO')
step('덮어 설치', upgrade)
def looks():
    screen(*FOLDED); app(); shot('01_main'); check('첫 화면', has('말하기') and has('문서 찍기') and has('최근 기록'))
    tap('문서 찍기'); shot('02_doc'); check('문서 찍기 화면', has('글라스로 찍기') and has('폰으로 찍기')); tap('닫기', True)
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
def doc():
    app(); tap('문서 찍기'); tap('글라스로 찍기')
    for k in range(4):
        x = nodes(); t = next((t for t, b, c in x if t in ('Allow all', '모두 허용', 'While using the app', '앱 사용 중에만 허용')), None)
        if not t: break
        tap(t, True)
    check('글라스 사진 기다림', has('글라스 버튼으로 문서를 찍어')); shot('50_wait')
    sh('mkdir', '-p', '/sdcard/DCIM/Glasses'); adb('push', 'ci/doc.jpg', '/sdcard/DCIM/Glasses/doc.jpg'); sh('content', 'call', '--uri', 'content://media/', '--method', 'scan_volume', '--arg', 'external_primary')
    t0 = time.time(); time.sleep(3); shot('51_reading'); ok = wait('읽어 주기', 170); log('읽는 데 걸린 시간', round(time.time() - t0), '초'); shot('52_doc'); x = ' '.join(t for t, b, c in nodes()); open('out/doc.txt', 'w').write(x)
    check('글자 읽기', ok and '겨울방학 일정' in x and '교무기획부' in x and '학생과 학부모에게' in x); check('기한 찾기', '할 일에 넣기' in x and '오후 4시까지' in x, x[:120])
    tap('할 일에 넣기'); check('할 일에 넣음', has('할 일에 넣었습니다')); tap('알겠어요'); tap('돌려서 읽기', scroll=4); ok = wait('읽어 주기', 200); x = ' '.join(t for t, b, c in nodes()); check('돌려서 다시 읽기', ok and '교무기획부' in x); shot('53_turned')
    tap('닫기', True) if has('닫기') else None; app(); shot('54_main'); check('첫 화면에 문서', has('(제출)')); tap('전체 보기'); shot('55_list'); tap('문서', True); check('문서만 거르기', not has('(제출)')); home()
step('문서', doc)
def picked():
    app(); tap('문서 찍기'); tap('사진 고르기'); time.sleep(3); shot('56_pick'); home()
    app(); tap('문서 찍기'); tap('폰으로 찍기'); time.sleep(6); shot('57_camera')
    top = lambda: ' '.join(re.findall(r'topResumedActivity=.*', sh('dumpsys', 'activity', 'activities')))
    log('카메라 화면', top()); open('out/camera.txt', 'w').write(str(nodes()))
    for k in range(4):
        if 'kr.glassnote' in top(): break
        x = nodes(); t = next((t for want in ('While using the app', 'Allow', 'NEXT', 'Next', 'Done', 'Shutter') for t, b, c in x if t == want), None)
        if not t: log('카메라 단추 없음', [t for t, b, c in x if t][:12]); break
        tap(t, True); time.sleep(3)
    shot('58_after_camera'); log('찍은 뒤', top()); time.sleep(25); shot('59_camera_result'); x = ' '.join(t for t, b, c in nodes()); check('폰으로 찍기에서 돌아옴', '글자를 찾지 못했습니다' in x or '읽어 주기' in x, x[:150]); home()
step('다른 방법', picked)
def remind():
    app(); tap('설정', True); tap('기한 알림', scroll=3); tap('기한 알림'); check('10분 전으로 바꾸기', has('10분 전')); tap('소리로 알려 주기'); shot('60_settings'); app()
    import datetime
    t = datetime.datetime.strptime(sh('date', '+%Y-%m-%d_%H:%M').strip(), '%Y-%m-%d_%H:%M') + datetime.timedelta(minutes=13)
    speech(f"{t.month}월 {t.day}일 {'오전' if t.hour < 12 else '오후'} {t.hour % 12 or 12}시 {t.minute}분까지 보고서 내기"); tap('말하기', True); check('알릴 시각 보여 줌', wait('알려 드립니다', 30)); shot('61_saved'); tap('완료', True)
    if tap('할 일 알림을 받으려면'): shot('62_ask'); tap('Allow', True) if has('Allow') else tap('허용', True)
    al = sh('dumpsys', 'alarm'); check('정확한 알람 예약', PKG + '.REMIND' in al)
    home(); sh('am', 'kill', PKG); sh('input', 'keyevent', '223'); end = time.time() + 330; got = False
    while time.time() < end and not got: time.sleep(5); got = '보고서 내기' in sh('dumpsys', 'notification', '--noredact')
    check('앱이 꺼져 있어도 제때 알림', got); time.sleep(20); lg = adb('logcat', '-d', '-s', 'GlassNote'); check('소리로 알림', 'reminder spoken' in lg)
    sh('input', 'keyevent', '224'); sh('wm', 'dismiss-keyguard'); time.sleep(2); sh('cmd', 'statusbar', 'expand-notifications'); time.sleep(3); shot('63_notification')
    if not has('완료'): b = next((b for t, b, c in nodes() if '보고서 내기' in t), None); b and sh('input', 'swipe', str((b[0]+b[2])//2), str(b[1]), str((b[0]+b[2])//2), str(b[1] + 500), '300'); time.sleep(1)
    tap('완료', True); sh('cmd', 'statusbar', 'collapse'); time.sleep(1); app(); check('알림에서 완료 처리', not has('보고서 내기')); shot('64_main')
    check('한 번만 알림', '보고서 내기' not in sh('dumpsys', 'notification', '--noredact').split('Archive')[0].split('mArchive')[0])
step('알림', remind)
def quick():
    home(); speech('메모 어시스턴트 단추'); sh('cmd', 'role', 'add-role-holder', '--user', '0', 'android.app.role.ASSISTANT', PKG); time.sleep(5); ok = []
    for k in range(3): home(); time.sleep(2); sh('input', 'keyevent', '219'); ok.append(wait('분류가 다르면', 30)); shot('40_assist'); ok[-1] and tap('완료', True)
    check('측면 버튼(어시스턴트) 세 번', all(ok), ok)
    home(); speech('메모 타일'); sh('cmd', 'statusbar', 'add-tile', PKG + '/.QuickTile'); time.sleep(2); sh('cmd', 'statusbar', 'click-tile', PKG + '/.QuickTile'); check('빠른 설정', wait('분류가 다르면', 30)); time.sleep(45); check('가만두면 창이 닫힘', not has('분류가 다르면'))
step('빠른 실행', quick)
def monkey():
    sh('monkey', '-p', PKG, '--pct-syskeys', '0', '-s', '7', '--throttle', '60', '1500', t=300); home()
step('무작위', monkey)
def update():
    import urllib.request
    try: live = re.search(r'versionName=(\S+)', urllib.request.urlopen('https://raw.githubusercontent.com/KANG77556/glass-note/main/release/latest.txt', timeout=30).read().decode()).group(1)
    except Exception: live = OLD
    if live == OLD: log('건너뜀: 새 버전이 아직 배포되지 않음'); return
    ver = lambda: (re.findall(r'versionName=(\S+)', sh('dumpsys', 'package', PKG)) or ['없음'])[0]
    adb('uninstall', PKG); adb('install', f'release/glass-note-{OLD}.apk'); sh('appops', 'set', PKG, 'REQUEST_INSTALL_PACKAGES', 'allow'); app(); time.sleep(8); shot('70_update'); check('새 버전 버튼', has(f'새 버전 {live} 설치')); home(); time.sleep(3)
    sh('cmd', 'jobscheduler', 'run', '-f', PKG, '1')
    for _ in range(60):
        if ver() == live: break
        time.sleep(1)
    check('뒤에서 자동 업데이트', ver() == live, ver())
step('업데이트', update)
c = crashes(); check('치명적 오류 없음', not c, c[:6])
open('out/crash.txt', 'w').write(adb('logcat', '-d', '-b', 'crash')); open('out/log.txt', 'w').write(adb('logcat', '-d', '-s', 'GlassNote', 'FAKE', 'AndroidRuntime'))

# The report must not advertise successful CI when an assertion failed.
# Write evidence first so the workflow's always() upload preserves diagnostics.
if any(line.startswith(('실패 ', '단계 오류 ')) for line in report):
    raise SystemExit(1)
