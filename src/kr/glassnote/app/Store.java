package kr.glassnote.app;

import android.content.Context;
import android.content.SharedPreferences;

/** 폰 안에만 저장하는 설정. */
final class Store {
    private final SharedPreferences p;

    Store(Context c) {
        p = c.getSharedPreferences("app", Context.MODE_PRIVATE);
    }

    boolean flag(String key) {
        return p.getBoolean(key, false);
    }

    void flag(String key, boolean on) {
        p.edit().putBoolean(key, on).apply();
    }

    long number(String key, long def) {
        return p.getLong(key, def);
    }

    void saveNumber(String key, long v) {
        p.edit().putLong(key, v).apply();
    }

    String note(String key) {
        return p.getString(key, "");
    }

    void note(String key, String v) {
        p.edit().putString(key, v).apply();
    }
}
