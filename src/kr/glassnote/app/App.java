package kr.glassnote.app;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;

/** 보이는 화면 수를 센다. 쓰는 중에는 업데이트를 설치하지 않는다. */
public class App extends Application implements Application.ActivityLifecycleCallbacks {
    @Override
    public void onCreate() {
        super.onCreate();
        registerActivityLifecycleCallbacks(this);
    }

    @Override
    public void onActivityStarted(Activity a) {
        Updater.visible++;
    }

    @Override
    public void onActivityStopped(Activity a) {
        Updater.visible--;
    }

    @Override
    public void onActivityCreated(Activity a, Bundle b) {
    }

    @Override
    public void onActivityResumed(Activity a) {
    }

    @Override
    public void onActivityPaused(Activity a) {
    }

    @Override
    public void onActivitySaveInstanceState(Activity a, Bundle b) {
    }

    @Override
    public void onActivityDestroyed(Activity a) {
    }
}
