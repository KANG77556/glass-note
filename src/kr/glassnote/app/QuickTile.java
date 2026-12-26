package kr.glassnote.app;

import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.TileService;

/** 빠른 설정에서 바로 말해 기록한다. */
public class QuickTile extends TileService {
    @Override
    public void onClick() {
        Intent talk = SpeakActivity.intent(this);
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 1, talk,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(talk);
        }
    }
}
