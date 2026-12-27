package kr.glassnote.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.List;

/** 기한이 다가온 할 일을 폰 알림과 글라스 소리로 알린다. 가장 가까운 시각 하나만 예약해 둔다. */
public final class Reminders extends BroadcastReceiver {
    static final String PERMISSION = "android.permission.POST_NOTIFICATIONS";
    /** 고를 수 있는 미리 알림(분). -1은 끄기. */
    static final int[] LEADS = {30, 60, 10, -1};
    private static final String FIRE = "kr.glassnote.app.REMIND";
    private static final String DONE = "kr.glassnote.app.DONE";
    private static final String CHANNEL = "todo";

    static int lead(Context c) {
        return (int) new Store(c).number("lead", LEADS[0]);
    }

    static boolean allowed(Context c) {
        return Build.VERSION.SDK_INT < 33 || c.checkSelfPermission(PERMISSION) == PackageManager.PERMISSION_GRANTED;
    }

    /** 이 할 일을 알릴 시각. 알리지 않으면 0. */
    static long at(Context c, Notes.Note n, long now) {
        int lead = lead(c);
        if (lead < 0 || n.kind != Sorter.TODO || n.done || n.told || n.due == 0) return 0;
        return Sorter.remindAt(n.due, n.timed, lead, now);
    }

    /** 할 일이나 설정이 바뀔 때마다 부른다. */
    static void schedule(Context c) {
        long now = System.currentTimeMillis();
        long next = 0;
        for (Notes.Note n : Notes.of(c).todos()) {
            long t = at(c, n, now);
            if (t != 0 && (next == 0 || t < next)) next = t;
        }
        AlarmManager alarms = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        PendingIntent fire = PendingIntent.getBroadcast(c, 0, new Intent(FIRE, null, c, Reminders.class),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        if (next == 0) {
            alarms.cancel(fire);
            return;
        }
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, fire);
        } catch (SecurityException e) { // 정확한 알람을 막은 폰에서는 몇 분 늦을 수 있다.
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, fire);
        }
    }

    @Override
    public void onReceive(Context c, Intent i) {
        String action = String.valueOf(i.getAction());
        if (action.equals(DONE)) {
            Notes.Note n = Notes.of(c).get(i.getLongExtra("id", 0));
            if (n != null) {
                n.done = true;
                Notes.of(c).save(n);
                DriveFile.sync(c);
            }
        } else if (action.equals(FIRE) || action.equals(Intent.ACTION_BOOT_COMPLETED)) {
            fire(c);
        } else { // 앱 업데이트, 시계나 시간대 변경
            schedule(c);
        }
    }

    private void fire(Context c) {
        long now = System.currentTimeMillis();
        int lead = lead(c);
        List<Notes.Note> due = new ArrayList<>();
        if (lead >= 0) {
            for (Notes.Note n : Notes.of(c).todos()) {
                if (n.due != 0 && !n.told && Sorter.remindNow(n.due, n.timed, lead, now)) due.add(n);
            }
        }
        for (Notes.Note n : due) {
            Notes.of(c).told(n.id);
            try {
                show(c, n, now);
            } catch (ReflectiveOperationException | RuntimeException e) {
                Log.w("GlassNote", "notify", e);
            }
        }
        schedule(c);
        if (!due.isEmpty() && maySpeak(c)) speak(c, due, now);
    }

    /** 통화 중이거나 방해 금지이거나, 말하는 중이거나 문서를 읽는 중이면 끼어들지 않는다. */
    private static boolean maySpeak(Context c) {
        AudioManager audio = (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
        NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        return Speaker.allowed(c) && audio.getMode() == AudioManager.MODE_NORMAL && !Ear.active && !Speaker.speaking()
                && m.getCurrentInterruptionFilter() <= NotificationManager.INTERRUPTION_FILTER_ALL;
    }

    private void speak(Context c, List<Notes.Note> due, long now) {
        StringBuilder s = new StringBuilder(due.size() == 1 ? "할 일 알림. " : "할 일 " + due.size() + "개 알림. ");
        for (int i = 0; i < Math.min(3, due.size()); i++) {
            Notes.Note n = due.get(i);
            s.append(Sorter.when(n.due, n.timed, now)).append("까지, ").append(n.text).append(". ");
        }
        // 다 읽을 때까지 앱이 꺼지지 않게 붙들되, 안드로이드가 정한 시간은 넘기지 않는다.
        PendingResult hold = goAsync();
        Handler h = new Handler(Looper.getMainLooper());
        boolean[] over = {false};
        Runnable end = () -> {
            if (over[0]) return;
            over[0] = true;
            Log.i("GlassNote", "reminder spoken");
            hold.finish();
        };
        h.postDelayed(end, 25_000);
        Speaker.play(c.getApplicationContext(), s.toString(), false, end);
    }

    // ---------- 알림 ----------

    private static void show(Context c, Notes.Note n, long now) throws ReflectiveOperationException {
        if (!allowed(c)) return;
        NotificationManager m = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "할 일 알림", 4);
        channel.setDescription("기한이 다가온 할 일을 알립니다");
        NotificationManager.class.getMethod("createNotificationChannel", NotificationChannel.class).invoke(m, channel);
        int id = (int) n.id;
        PendingIntent open = PendingIntent.getActivity(c, 0, new Intent(c, NotesActivity.class).putExtra("kind", Sorter.TODO)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP), PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        PendingIntent done = PendingIntent.getBroadcast(c, id, new Intent(DONE, null, c, Reminders.class).putExtra("id", n.id),
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Notification.Builder.class.getConstructor(Context.class, String.class).newInstance(c, CHANNEL);
        String when = Sorter.when(n.due, n.timed, now) + "까지";
        m.notify(id, b.setSmallIcon(R.drawable.tile).setColor(Ui.BLUE).setContentTitle(n.text).setContentText(when)
                .setCategory(Notification.CATEGORY_REMINDER).setAutoCancel(true).setContentIntent(open)
                .addAction(new Notification.Action.Builder(null, "완료", done).build()).build());
    }

    static void hide(Context c, long id) {
        ((NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE)).cancel((int) id);
    }

    /** 폰의 앱 알림 설정 화면. */
    static Intent screen(Context c) {
        return new Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", c.getPackageName());
    }
}
