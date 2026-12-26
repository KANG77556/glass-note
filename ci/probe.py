import subprocess, time, re, os
os.makedirs('out', exist_ok=True)
src = open('ci/drive.py').read().split('def looks():')[0]; exec(src)
sh('pm', 'grant', PKG, 'android.permission.RECORD_AUDIO'); speech('메모 시험')
def go(n):
    home(); adb('logcat', '-c'); sh('am', 'start', '-n', PKG + '/.SpeakActivity'); time.sleep(4)
    open(f'out/{n}_app.txt', 'w').write(sh('cmd', 'appops', 'get', PKG) + '\n---\n' + sh('cmd', 'appops', 'get', 'ci.ears') + '\n---\n' + sh('dumpsys', 'activity', 'processes', 'ci.ears')[:6000])
    ok = wait('분류가 다르면', 15); open(f'out/{n}_log.txt', 'w').write(adb('logcat', '-d')); check(n, ok); tap('완료', True) if ok else home()
go('1_inside_first'); go('2_default_only')
sh('am', 'start', '-n', 'ci.ears/ci.Page'); time.sleep(2); go('3_after_page')
print(sh('cmd', 'appops', 'set', '--uid', 'ci.ears', 'RECORD_AUDIO', 'allow')); go('4_uid_allow')
