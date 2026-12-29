package com.bushra.welcome;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.util.Base64;
import android.view.View;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.HashSet;
import java.util.Set;

/** شاشة بشرى: تعرض صفحة الترحيب من داخل التطبيق وتفتح تطبيقات التلفزيون. */
public class MainActivity extends Activity {

    private WebView web;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#FFFDF8"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);

        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                // تبقى الصفحة داخل التطبيق؛ أي رابط خارجي لا يُفتح.
                return !"file".equals(request.getUrl().getScheme());
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");

        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
        web.requestFocus();
        hideSystemUi();
    }

    private void hideSystemUi() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemUi();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) {
            web.requestFocus();
            web.evaluateJavascript("window.tvResume&&tvResume()", null);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // زر Home وهو التطبيق الرئيسي: يرجع لشاشة الترحيب.
        if (web != null) web.evaluateJavascript("window.tvHome&&tvHome()", null);
    }

    private boolean isHome() {
        Intent i = getIntent();
        return i != null && i.hasCategory(Intent.CATEGORY_HOME);
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        if (web == null) {
            super.onBackPressed();
            return;
        }
        web.evaluateJavascript("(window.tvBack&&tvBack())?'1':'0'", value -> {
            boolean handled = "\"1\"".equals(value);
            if (!handled && !isHome()) finish();
        });
    }

    private static String toDataUrl(Drawable d, int width) {
        int iw = d.getIntrinsicWidth();
        int ih = d.getIntrinsicHeight();
        if (iw <= 0 || ih <= 0) {
            iw = width;
            ih = width;
        }
        int h = Math.max(1, Math.round((float) ih / iw * width));
        Bitmap bm = Bitmap.createBitmap(width, h, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(bm);
        d.setBounds(0, 0, width, h);
        d.draw(c);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bm.compress(Bitmap.CompressFormat.PNG, 100, out);
        return "data:image/png;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    /** الجسر بين الصفحة والتلفزيون: window.Android في الصفحة. */
    private class Bridge {

        @JavascriptInterface
        public boolean launch(String pkg) {
            PackageManager pm = getPackageManager();
            Intent i = pm.getLeanbackLaunchIntentForPackage(pkg);
            if (i == null) i = pm.getLaunchIntentForPackage(pkg);
            if (i == null) return false;
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            try {
                startActivity(i);
                return true;
            } catch (Exception e) {
                return false;
            }
        }

        @JavascriptInterface
        public String icon(String pkg) {
            try {
                PackageManager pm = getPackageManager();
                if (pm.getLeanbackLaunchIntentForPackage(pkg) == null
                        && pm.getLaunchIntentForPackage(pkg) == null) return "";
                return toDataUrl(pm.getApplicationIcon(pkg), 96);
            } catch (Exception e) {
                return "";
            }
        }

        @JavascriptInterface
        public String apps() {
            PackageManager pm = getPackageManager();
            JSONArray list = new JSONArray();
            Set<String> seen = new HashSet<>();
            String[] cats = {Intent.CATEGORY_LEANBACK_LAUNCHER, Intent.CATEGORY_LAUNCHER};
            for (String cat : cats) {
                Intent q = new Intent(Intent.ACTION_MAIN).addCategory(cat);
                for (ResolveInfo r : pm.queryIntentActivities(q, 0)) {
                    String p = r.activityInfo.packageName;
                    if (seen.contains(p) || p.equals(getPackageName())) continue;
                    seen.add(p);
                    try {
                        Drawable banner = null;
                        try {
                            banner = pm.getApplicationBanner(p);
                        } catch (Exception ignored) {
                        }
                        JSONObject o = new JSONObject();
                        o.put("n", r.loadLabel(pm).toString());
                        o.put("p", p);
                        o.put("b", banner != null);
                        o.put("i", toDataUrl(banner != null ? banner : r.loadIcon(pm), banner != null ? 240 : 96));
                        list.put(o);
                    } catch (Exception ignored) {
                    }
                }
            }
            return list.toString();
        }
    }
}
