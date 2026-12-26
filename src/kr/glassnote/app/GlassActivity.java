package kr.glassnote.app;

import android.app.Activity;
import android.app.ActivityOptions;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/** 시험 기능. 글라스에서 "업무 노트 열어 줘"라고 했을 때 폰에서 기록을 시작한다. */
public class GlassActivity extends Activity {
    private TextToSpeech tts;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) {
            finish();
            return;
        }
        boolean started = startOnPhone();
        if (started) { // 말하기 창은 폰이 잠겨 있어도 열린다.
            finish();
            return;
        }
        String say = "폰에서 업무 노트를 열지 못했습니다.";
        tts = new TextToSpeech(this, status -> {
            if (status != TextToSpeech.SUCCESS || tts == null) return;
            tts.setLanguage(Locale.KOREAN);
            tts.speak(say, TextToSpeech.QUEUE_FLUSH, null, "say");
        });
        new Handler(Looper.getMainLooper()).postDelayed(this::finish, 5_000);
    }

    private boolean startOnPhone() {
        try {
            ActivityOptions phone = ActivityOptions.makeBasic();
            ActivityOptions.class.getMethod("setLaunchDisplayId", int.class).invoke(phone, 0);
            startActivity(SpeakActivity.intent(this), phone.toBundle());
            return true;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        tts = null;
        super.onDestroy();
    }
}
