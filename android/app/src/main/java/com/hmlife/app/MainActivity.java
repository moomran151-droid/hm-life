package com.hmlife.app;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.webkit.*;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private static final String HOST = "moomran151-droid.github.io";
    private static final String HOME = "https://" + HOST + "/hm-life/";
    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest cameraRequest;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(Color.parseColor("#6f4a33"));
        getWindow().setNavigationBarColor(Color.parseColor("#e9d9c3"));
        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#e9d9c3"));
        setContentView(web);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        web.addJavascriptInterface(new Bridge(), "HMAndroid");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                // Only our own site stays inside the app (it can reach the bridge).
                if (HOST.equals(r.getUrl().getHost()) && "https".equals(r.getUrl().getScheme())) return false;
                try { startActivity(new Intent(Intent.ACTION_VIEW, r.getUrl())); } catch (Exception ignored) { }
                return true;
            }
            @Override
            public void onReceivedError(WebView v, WebResourceRequest r, WebResourceError e) {
                if (!r.isForMainFrame()) return;
                v.loadDataWithBaseURL(HOME, "<meta name=viewport content='width=device-width'><body dir=rtl style='background:#e9d9c3;color:#3d2b1f;text-align:center;padding-top:35vh;font-size:20px'>لا يوجد اتصال بالإنترنت<br><br><a href='" + HOME + "'>أعد المحاولة</a>", "text/html", "utf-8", null);
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(PermissionRequest r) {
                // Camera only, and only for our own site.
                if (!HOST.equals(r.getOrigin().getHost()) || !java.util.Arrays.asList(r.getResources()).contains(PermissionRequest.RESOURCE_VIDEO_CAPTURE)) { r.deny(); return; }
                if (checkSelfPermission(android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                    r.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
                } else {
                    cameraRequest = r;
                    requestPermissions(new String[]{android.Manifest.permission.CAMERA}, 2);
                }
            }
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT).addCategory(Intent.CATEGORY_OPENABLE);
                String[] types = p.getAcceptTypes();
                i.setType(types.length > 0 && types[0].startsWith("image") ? "image/*" : "*/*");
                try { startActivityForResult(i, 1); } catch (Exception e) { fileCallback = null; return false; }
                return true;
            }
        });
        if (state == null || web.restoreState(state) == null) web.loadUrl(HOME + hash(getIntent()));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] permissions, int[] results) {
        if (code != 2 || cameraRequest == null) return;
        if (results.length > 0 && results[0] == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            cameraRequest.grant(new String[]{PermissionRequest.RESOURCE_VIDEO_CAPTURE});
        } else cameraRequest.deny();
        cameraRequest = null;
    }

    private static String hash(Intent i) {
        String go = i == null ? null : i.getStringExtra("go");
        return go != null && go.matches("[a-z]+") ? "#go=" + go : "";
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        String h = hash(intent);
        if (!h.isEmpty()) web.evaluateJavascript("location.hash='" + h.substring(1) + "'", null);
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        if (request != 1 || fileCallback == null) return;
        fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(result, data));
        fileCallback = null;
    }

    @Override
    protected void onSaveInstanceState(Bundle out) { super.onSaveInstanceState(out); web.saveState(out); }

    @Override
    public void onBackPressed() { if (web.canGoBack()) web.goBack(); else super.onBackPressed(); }

    private class Bridge {
        @JavascriptInterface
        public void widgets(String json) { Widgets.save(getApplicationContext(), json); }

        @JavascriptInterface
        public boolean save(String name, String data) {
            String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    ContentValues c = new ContentValues();
                    c.put(MediaStore.Downloads.DISPLAY_NAME, safe);
                    c.put(MediaStore.Downloads.MIME_TYPE, "application/json");
                    Uri uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c);
                    try (OutputStream o = getContentResolver().openOutputStream(uri)) { o.write(data.getBytes(StandardCharsets.UTF_8)); }
                } else {
                    try (OutputStream o = new FileOutputStream(new File(getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), safe))) { o.write(data.getBytes(StandardCharsets.UTF_8)); }
                }
                runOnUiThread(() -> Toast.makeText(MainActivity.this, "تم حفظ النسخة في التنزيلات", Toast.LENGTH_LONG).show());
                return true;
            } catch (Exception e) { return false; }
        }
    }
}
