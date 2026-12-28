package com.shsp.samajikboard;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int REQ_STORAGE = 41;

    private WebView web;
    private TextToSpeech tts;
    private volatile boolean ttsReady = false;
    private volatile boolean hindiOk = false;
    private boolean immersive = true;
    private long lastBack = 0;
    private boolean noVoiceShown = false;

    private byte[] pendingData;
    private String pendingName;
    private String pendingMime;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        web = new WebView(this);
        web.setBackgroundColor(Color.rgb(19, 36, 28));
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowFileAccessFromFileURLs(true);
        s.setAllowUniversalAccessFromFileURLs(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);

        web.setWebChromeClient(new WebChromeClient());
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return openExternal(url);
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return openExternal(request.getUrl().toString());
            }
        });
        web.addJavascriptInterface(new Bridge(), "AndroidApp");

        tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status == TextToSpeech.SUCCESS) {
                    int r = tts.setLanguage(new Locale("hi", "IN"));
                    hindiOk = r >= TextToSpeech.LANG_AVAILABLE;
                }
                ttsReady = true;
                js("window.__ttsReady&&window.__ttsReady()");
            }
        });
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) { ttsEvent(id, "start"); }

            @Override
            public void onDone(String id) { ttsEvent(id, "end"); }

            @Override
            @SuppressWarnings("deprecation")
            public void onError(String id) { ttsEvent(id, "error"); }

            @Override
            public void onStop(String id, boolean interrupted) { ttsEvent(id, "end"); }
        });

        web.loadUrl("file:///android_asset/www/index.html");
        applyImmersive();
    }

    private boolean openExternal(String url) {
        if (url == null || url.startsWith("file:") || url.startsWith("data:") || url.startsWith("blob:")
                || url.startsWith("about:") || url.startsWith("javascript:")) {
            return false;
        }
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Exception ignored) {
        }
        return true;
    }

    private void ttsEvent(String id, String type) {
        if (id == null) return;
        js("window.__ttsEv&&window.__ttsEv('" + id.replace("'", "") + "','" + type + "')");
    }

    private void js(final String code) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                if (web != null) web.evaluateJavascript(code, null);
            }
        });
    }

    private void toast(final String msg) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                Toast.makeText(MainActivity.this, msg, Toast.LENGTH_LONG).show();
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void applyImmersive() {
        View d = getWindow().getDecorView();
        if (immersive) {
            d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN);
        } else {
            d.setSystemUiVisibility(View.SYSTEM_UI_FLAG_VISIBLE);
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) applyImmersive();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web == null) {
            super.onBackPressed();
            return;
        }
        web.evaluateJavascript("window.__androidBack?window.__androidBack():'exit'", new android.webkit.ValueCallback<String>() {
            @Override
            public void onReceiveValue(String v) {
                if (v != null && v.contains("exit")) {
                    long now = System.currentTimeMillis();
                    if (now - lastBack < 2200) {
                        finish();
                    } else {
                        lastBack = now;
                        Toast.makeText(MainActivity.this, "बाहर निकलने के लिए Back फिर से दबाएं", Toast.LENGTH_SHORT).show();
                    }
                }
            }
        });
    }

    @Override
    protected void onPause() {
        if (tts != null) tts.stop();
        if (web != null) web.onPause();
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
        applyImmersive();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) tts.shutdown();
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }

    /* ---------- saving PDFs ---------- */

    private String writeFile(String name, String mime, byte[] data) {
        try {
            Uri openUri = null;
            if (Build.VERSION.SDK_INT >= 29) {
                ContentResolver cr = getContentResolver();
                ContentValues cv = new ContentValues();
                cv.put(MediaStore.MediaColumns.DISPLAY_NAME, name);
                cv.put(MediaStore.MediaColumns.MIME_TYPE, mime);
                cv.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                Uri uri = cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                if (uri == null) return "error";
                OutputStream os = cr.openOutputStream(uri);
                if (os == null) return "error";
                os.write(data);
                os.close();
                openUri = uri;
            } else {
                File dir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!dir.exists()) dir.mkdirs();
                File f = new File(dir, name);
                int i = 1;
                String base = name.endsWith(".pdf") ? name.substring(0, name.length() - 4) : name;
                while (f.exists()) {
                    f = new File(dir, base + " (" + (i++) + ").pdf");
                }
                FileOutputStream fo = new FileOutputStream(f);
                fo.write(data);
                fo.close();
            }
            toast("PDF Download फ़ोल्डर में सेव हो गई: " + name);
            if (openUri != null) {
                final Uri u = openUri;
                final String m = mime;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Intent it = new Intent(Intent.ACTION_VIEW);
                            it.setDataAndType(u, m);
                            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                            startActivity(it);
                        } catch (Exception ignored) {
                        }
                    }
                });
            }
            return "ok";
        } catch (Exception e) {
            toast("PDF सेव नहीं हो पाई");
            return "error";
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_STORAGE) return;
        final byte[] d = pendingData;
        final String n = pendingName, m = pendingMime;
        pendingData = null;
        if (d == null) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            new Thread(new Runnable() {
                @Override
                public void run() {
                    writeFile(n, m, d);
                }
            }).start();
        } else {
            toast("PDF सेव करने के लिए Storage की अनुमति दें");
        }
    }

    /* ---------- JS bridge ---------- */

    private class Bridge {
        @JavascriptInterface
        public String voices() {
            if (!ttsReady) return "pending";
            return hindiOk ? "hi" : "none";
        }

        @JavascriptInterface
        public void noVoice() {
            if (noVoiceShown) return;
            noVoiceShown = true;
            toast("हिंदी आवाज़ नहीं मिली। Settings → Text-to-speech में Google की Hindi आवाज़ डाउनलोड करें।");
        }

        @JavascriptInterface
        public void speak(String id, String text, float rate, float pitch) {
            if (tts == null || !ttsReady) {
                ttsEvent(id, "end");
                return;
            }
            tts.setSpeechRate(rate);
            tts.setPitch(pitch);
            Bundle params = new Bundle();
            int r = tts.speak(text, TextToSpeech.QUEUE_ADD, params, id);
            if (r != TextToSpeech.SUCCESS) ttsEvent(id, "error");
        }

        @JavascriptInterface
        public void stop() {
            if (tts != null) tts.stop();
        }

        @JavascriptInterface
        public String saveFile(String name, String mime, String b64) {
            byte[] data;
            try {
                data = Base64.decode(b64, Base64.DEFAULT);
            } catch (Exception e) {
                return "error";
            }
            String safe = name.replaceAll("[\\\\/:*?\"<>|]", "_");
            if (Build.VERSION.SDK_INT < 29 && Build.VERSION.SDK_INT >= 23
                    && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
                pendingData = data;
                pendingName = safe;
                pendingMime = mime;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        requestPermissions(new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_STORAGE);
                    }
                });
                return "pending";
            }
            return writeFile(safe, mime, data);
        }

        @JavascriptInterface
        public void fullscreen(final boolean on) {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    immersive = on;
                    applyImmersive();
                }
            });
        }

        @JavascriptInterface
        public void exitApp() {
            runOnUiThread(new Runnable() {
                @Override
                public void run() {
                    finish();
                }
            });
        }
    }
}
