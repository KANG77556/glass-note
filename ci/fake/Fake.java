package ci;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;
import android.util.Log;
import java.util.ArrayList;
import java.util.Collections;

public class Fake extends RecognitionService {
    private final Handler h = new Handler();
    private interface Step { void go() throws Exception; }

    @Override protected void onStartListening(Intent i, Callback to) {
        String said = String.valueOf(Settings.Global.getString(getContentResolver(), "fake_speech"));
        Log.i("FAKE", "listen " + i.getStringExtra("android.speech.extra.LANGUAGE"));
        run(() -> to.readyForSpeech(new Bundle()), 200);
        if (said.equals("none")) { run(() -> to.error(SpeechRecognizer.ERROR_NO_MATCH), 2500); return; }
        run(() -> to.partialResults(words(said.substring(0, 2))), 1500);
        run(() -> to.results(words(said)), 7000);
    }
    private static Bundle words(String s) {
        Bundle b = new Bundle();
        b.putStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION, new ArrayList<>(Collections.singletonList(s)));
        return b;
    }
    private void run(Step s, long after) { h.postDelayed(() -> { try { s.go(); } catch (Exception e) { Log.i("FAKE", "ears " + e); } }, after); }
    @Override protected void onCancel(Callback to) { h.removeCallbacksAndMessages(null); }
    @Override protected void onStopListening(Callback to) { }
}
