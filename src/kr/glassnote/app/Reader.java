package kr.glassnote.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;

/**
 * 사진에서 글자를 읽는다. 앱에 든 인식 모델을 보이지 않는 웹 화면 안에서 돌린다.
 * 모든 주소를 가로채 앱 안의 파일만 내주므로 사진과 글자는 폰 밖으로 나가지 않는다.
 */
final class Reader {
    interface Result {
        void progress(int done, int all);

        /** 읽었으면 problem이 null이다. */
        void done(String text, String layout, String problem);
    }

    private static final String HOME = "https://note.invalid/";
    private static final long LIMIT_MS = 180_000;
    private final Activity a;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable late = () -> end(null, null, "글자를 읽는 데 너무 오래 걸립니다");
    private WebView web;
    private boolean loaded;
    private volatile File photo;
    private Result result;
    private int job;

    Reader(Activity a) {
        this.a = a;
    }

    void read(File f, Result r) {
        photo = f;
        result = r;
        job++;
        handler.removeCallbacks(late);
        handler.postDelayed(late, LIMIT_MS);
        try {
            if (web == null) open();
            else if (loaded) go();
        } catch (RuntimeException e) { // 웹 화면 부품이 업데이트 중이거나 꺼진 폰
            Log.w("GlassNote", "reader", e);
            handler.post(() -> end(null, null, "폰의 웹 화면 부품(Android System WebView)을 열지 못했습니다"));
        }
    }

    private void go() {
        web.evaluateJavascript("go(" + job + ")", null);
    }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    private void open() {
        loaded = false;
        web = new WebView(a);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.addJavascriptInterface(new Phone(), "Phone");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest q) {
                return serve(q.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, String url) {
                return true;
            }

            @Override
            public void onPageFinished(WebView v, String url) {
                if (loaded || web == null) return;
                loaded = true;
                go();
            }

            /** 메모리가 모자라 웹 화면이 죽어도 앱은 살린다. (안드로이드 8 이상에서 불린다) */
            public boolean onRenderProcessGone(WebView v, RenderProcessGoneDetail d) {
                close();
                end(null, null, "메모리가 모자라 글자를 읽지 못했습니다");
                return true;
            }
        });
        // 화면에 붙어 있어야 멈추지 않는다. 한 점 크기라 보이지 않는다.
        a.addContentView(web, new ViewGroup.LayoutParams(1, 1));
        web.loadUrl(HOME + "reader.html");
    }

    private WebResourceResponse serve(Uri u) {
        String name = u.getLastPathSegment();
        InputStream in = null;
        try {
            if ("note.invalid".equals(u.getHost()) && name != null) {
                in = name.equals("photo") ? new FileInputStream(photo) : a.getAssets().open("ocr/" + name);
            }
        } catch (IOException e) {
            Log.w("GlassNote", "reader " + name);
        }
        if (in == null) {
            WebResourceResponse none = new WebResourceResponse("text/plain", "utf-8", new ByteArrayInputStream(new byte[0]));
            none.setStatusCodeAndReasonPhrase(404, "Not Found");
            return none;
        }
        String type = name.endsWith(".html") ? "text/html" : name.endsWith("js") ? "text/javascript"
                : name.endsWith(".wasm") ? "application/wasm" : name.equals("photo") ? "image/jpeg"
                : name.endsWith(".txt") ? "text/plain" : "application/octet-stream";
        return new WebResourceResponse(type, type.startsWith("text") ? "utf-8" : null, in);
    }

    private final class Phone {
        @JavascriptInterface
        public void progress(int id, int done, int all) {
            handler.post(() -> {
                if (id == job && result != null) result.progress(done, all);
            });
        }

        @JavascriptInterface
        public void done(int id, String text, String layout) {
            handler.post(() -> {
                if (id == job) end(text, layout, null);
            });
        }

        @JavascriptInterface
        public void failed(int id, String why) {
            Log.w("GlassNote", "reader " + why);
            handler.post(() -> {
                if (id == job) end(null, null, "글자를 읽지 못했습니다");
            });
        }
    }

    private void end(String text, String layout, String problem) {
        handler.removeCallbacks(late);
        Result r = result;
        result = null;
        if (r != null) r.done(text, layout, problem);
    }

    /** 화면을 다시 그리면 웹 화면이 떨어져 나가므로 다시 붙인다. */
    void attach() {
        if (web == null) return;
        if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web);
        a.addContentView(web, new ViewGroup.LayoutParams(1, 1));
    }

    void close() {
        handler.removeCallbacks(late);
        if (web == null) return;
        if (web.getParent() != null) ((ViewGroup) web.getParent()).removeView(web);
        web.destroy();
        web = null;
    }
}
