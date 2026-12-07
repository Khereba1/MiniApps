package com.miniapps.app;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.Window;
import android.webkit.CookieManager;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.webkit.WebViewAssetLoader;
import androidx.webkit.WebViewClientCompat;
import androidx.webkit.WebViewFeature;
import androidx.webkit.WebViewCompat;

import java.io.File;
import java.io.FileInputStream;

public class ViewerActivity extends Activity {
    private static final int REQ_FILE_CHOOSER = 51;
    private static final int APP_DARK = 0xFF0B0C10;
    private static final String JS_THEME_COLOR =
            "(function(){try{var m=document.querySelector('meta[name=\"theme-color\"]');"
            + "if(m&&m.content)return m.content;}catch(e){}return '';})()";

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private Item item;
    private boolean onceMode;
    private int statusColor = APP_DARK, navColor = APP_DARK;
    private final Runnable scrollSettle = this::syncBars;

    private int dp(float val) { return (int) (val * getResources().getDisplayMetrics().density + .5f); }

    // WebView subclass so we can resample bar colors when scrolling settles.
    private class MyWebView extends WebView {
        MyWebView(Context c) { super(c); }
        @Override
        protected void onScrollChanged(int l, int t, int oldl, int oldt) {
            super.onScrollChanged(l, t, oldl, oldt);
            try {
                removeCallbacks(scrollSettle);
                postDelayed(scrollSettle, 450);
            } catch (Throwable ignored) {}
        }
    }

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        Window w = getWindow();
        w.setStatusBarColor(APP_DARK);
        w.setNavigationBarColor(APP_DARK);

        boolean once = getIntent().getBooleanExtra("once", false);
        String id = getIntent().getStringExtra("id");
        item = once ? null : new ItemStore(this).get(id);
        if (!once && item == null) { finish(); return; }
        onceMode = once;

        // A local file item is only loadable if its page is really on disk. Checking
        // here means a missing or empty file shows the in-app message instead of the
        // WebView's raw error page, and never reaches the internal file server.
        if (once || "file".equals(item.type)) {
            File dir0 = once ? new File(getCacheDir(), "once") : new ItemStore(this).itemDir(item.id);
            File page0 = new File(dir0, "index.html");
            if (!page0.isFile() || page0.length() == 0) { showFileMissing(); return; }
        }

        FrameLayout rootLayout = new FrameLayout(this);
        rootLayout.setBackgroundColor(APP_DARK);

        web = new MyWebView(this);
        rootLayout.addView(web, new FrameLayout.LayoutParams(-1, -1));
        setContentView(rootLayout);

        // Per-instance isolation: own WebView profile per item when supported.
        boolean multiProfile = !once && WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE);
        if (multiProfile) {
            try { WebViewCompat.setProfile(web, "item_" + item.id); } catch (Throwable ignored) {}
        }

        web.addJavascriptInterface(new BlobSaver(), "MiniAppsDl");

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(false);
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);

        if (once || "file".equals(item.type)) {
            File dir = once ? new File(getCacheDir(), "once") : new ItemStore(this).itemDir(item.id);
            String domain = once ? "once.miniapps.local" : "item-" + item.id.toLowerCase() + ".miniapps.local";
            final File serveDir = dir;
            WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                    .setDomain(domain)
                    .addPathHandler("/", path -> serveLocal(serveDir, path))
                    .build();
            web.setWebViewClient(new WebViewClientCompat() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    scheduleColorSync();
                }
                @Override
                public void onReceivedError(WebView view, WebResourceRequest request,
                                            androidx.webkit.WebResourceErrorCompat error) {
                    super.onReceivedError(view, request, error);
                    if (request != null && request.isForMainFrame())
                        onLoadFailed(error == null ? 0 : error.getErrorCode());
                }
                @Override
                public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                    WebResourceResponse r = loader.shouldInterceptRequest(request.getUrl());
                    return r != null ? r : super.shouldInterceptRequest(view, request);
                }
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    return handleExternal(request.getUrl());
                }
            });
            web.setWebChromeClient(new ChooserChromeClient());
            web.loadUrl("https://" + domain + "/index.html");
        } else {
            web.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    super.onPageFinished(view, url);
                    scheduleColorSync();
                }
                @Override
                public void onReceivedError(WebView view, WebResourceRequest request,
                                            android.webkit.WebResourceError error) {
                    super.onReceivedError(view, request, error);
                    if (request != null && request.isForMainFrame())
                        onLoadFailed(error == null ? 0 : error.getErrorCode());
                }
                @Override
                public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                    return handleExternal(request.getUrl());
                }
            });
            web.setWebChromeClient(new ChooserChromeClient());
            web.loadUrl(item.url);
        }

        web.setDownloadListener((url, ua, cd, mime, len) -> {
            String name = guessName(url, cd);
            if (url.startsWith("blob:")) { fetchBlob(url, name, mime); return; }
            if (url.startsWith("data:")) {
                String mime2 = (mime == null || mime.isEmpty()) ? guessMime(name) : mime;
                saveDataUri(url, name, mime2);
                return;
            }
            try {
                DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
                req.addRequestHeader("User-Agent", ua);
                if (cd != null) req.addRequestHeader("Cookie", CookieManager.getInstance().getCookie(url));
                req.setTitle(name);
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "MiniApps/" + name);
                } else {
                    req.setDestinationInExternalFilesDir(this, Environment.DIRECTORY_DOWNLOADS, name);
                }
                DownloadManager dm = (DownloadManager) getSystemService(Context.DOWNLOAD_SERVICE);
                if (dm != null) dm.enqueue(req);
                toast("بيحمل «" + name + "» — هيتحفظ في التنزيلات");
            } catch (Exception e) {
                toast("التحميل مش مدعوم هنا");
            }
        });
    }

    // ---------- Chrome-style bar coloring ----------
    // Mirrors Chromium: TabThemeColorHelper.calculateThemeColor() (theme-color meta,
    // validated, alpha forced opaque, transparent -> default) with the renderer-reported
    // page background color (WebContents background, default white) as the no-theme-color
    // case, and ChromeActivity.setStatusBarColor()'s WCAG contrast rule for icons.
    private static final String JS_PAGE_COLORS =
            "(function(){try{"
            + "function ok(c){if(!c)return false;c=(''+c).trim().toLowerCase();"
            + "if(c==='transparent')return false;"
            + "var m=c.match(/rgba\\(([^)]*)\\)/);"
            + "if(m){var p=m[1].split(',');if(p.length===4&&parseFloat(p[3])===0)return false;}"
            + "return true;}"
            + "var t='';try{var ms=document.querySelectorAll('meta[name=\"theme-color\"]');"
            + "var f='';for(var i=0;i<ms.length;i++){var mm=ms[i].getAttribute('media');"
            + "if(!mm){if(!f)f=ms[i].content;continue;}"
            + "try{if(window.matchMedia(mm).matches)t=ms[i].content;}catch(e){}}"
            + "if(!t)t=f;}catch(e){}"
            + "var el='';try{var x=Math.round((window.innerWidth||1)/2);"
            + "var y=2;var n=document.elementFromPoint(x,y);var guard=0;"
            + "while(n&&guard<40){var c=getComputedStyle(n).backgroundColor;"
            + "if(ok(c)){el=c;break;}n=n.parentElement;guard++;}}catch(e){}"
            + "return JSON.stringify({t:t,e:el});"
            + "}catch(e){return '';}})()";

    // Rendered-pixel sampling: PixelCopy of a thin strip of the window where the
    // WebView's top (status bar) or bottom (nav bar) edge sits, averaged. Falls back to
    // drawing the view into a bitmap on API < 26.
    private void sampleEdge(final boolean top, final int seq, final java.util.function.Consumer<Integer> cb) {
        try {
            if (web == null || web.getWidth() < 16 || web.getHeight() < 16) { cb.accept(null); return; }
            final int w = web.getWidth();
            final int stripH = Math.max(2, Math.min(dp(6), web.getHeight() / 16));
            final int[] loc = new int[2];
            web.getLocationInWindow(loc);
            int y = top ? loc[1] : loc[1] + web.getHeight() - stripH;
            if (y < 0) y = 0;
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                try {
                    final Bitmap bmp = Bitmap.createBitmap(w, stripH, Bitmap.Config.ARGB_8888);
                    android.graphics.Rect rect = new android.graphics.Rect(loc[0], y, loc[0] + w, y + stripH);
                    android.view.PixelCopy.request(getWindow(), rect, bmp, result -> {
                        Integer c = null;
                        try {
                            if (result == android.view.PixelCopy.SUCCESS) c = averageBitmap(bmp);
                        } catch (Throwable ignored) {}
                        cb.accept(c);
                    }, new android.os.Handler(android.os.Looper.getMainLooper()));
                    return;
                } catch (Throwable ignored) {}
            }
            Integer c = null;
            try {
                int sw = Math.max(4, w / 8);
                int sh = Math.max(4, web.getHeight() / 8);
                Bitmap bmp = Bitmap.createBitmap(sw, sh, Bitmap.Config.ARGB_8888);
                Canvas canvas = new Canvas(bmp);
                canvas.scale((float) sw / w, (float) sh / web.getHeight());
                web.draw(canvas);
                int rows = Math.max(1, sh / 20);
                int y0 = top ? 0 : sh - rows;
                int y1 = top ? rows : sh;
                long r = 0, g = 0, b = 0, a = 0;
                int n = 0;
                for (int yy = y0; yy < y1; yy++) {
                    for (int x = 0; x < sw; x++) {
                        int px = bmp.getPixel(x, yy);
                        a += Color.alpha(px); r += Color.red(px); g += Color.green(px); b += Color.blue(px); n++;
                    }
                }
                bmp.recycle();
                if (n > 0 && a / n >= 240) c = Color.rgb((int) (r / n), (int) (g / n), (int) (b / n));
            } catch (Throwable ignored) {}
            cb.accept(c);
        } catch (Throwable t) {
            cb.accept(null);
        }
    }

    private Integer averageBitmap(Bitmap bmp) {
        try {
            int w = bmp.getWidth(), h = bmp.getHeight();
            long r = 0, g = 0, b = 0, a = 0;
            int n = 0;
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int px = bmp.getPixel(x, y);
                    a += Color.alpha(px); r += Color.red(px); g += Color.green(px); b += Color.blue(px); n++;
                }
            }
            if (n == 0) return null;
            if (a / n < 240) return null; // nothing painted yet
            return Color.rgb((int) (r / n), (int) (g / n), (int) (b / n));
        } catch (Throwable t) {
            return null;
        }
    }

    private void scheduleColorSync() {
        try {
            if (web == null) return;
            web.postDelayed(this::syncBars, 350);
            web.postDelayed(this::syncBars, 1200);
            web.postDelayed(this::syncBars, 2500);
        } catch (Throwable ignored) {}
    }

    private int colorSeq = 0;

    private void syncBars() {
        try {
            if (web == null) return;
            final int seq = ++colorSeq;
            web.evaluateJavascript(JS_PAGE_COLORS, val -> {
                try {
                    Integer themed = null;
                    Integer elem = null;
                    String json = null;
                    if (val != null && val.length() > 2) {
                        Object parsed = new org.json.JSONTokener(val).nextValue();
                        if (parsed instanceof String) json = (String) parsed;
                    }
                    if (json != null && !json.isEmpty()) {
                        org.json.JSONObject o = new org.json.JSONObject(json);
                        themed = parseWebColor(o.optString("t", ""));
                        elem = parseWebColor(o.optString("e", ""));
                    }
                    if (isValidThemeColor(themed)) {
                        if (seq == colorSeq) animateBars(themed, themed);
                        return;
                    }
                    final int fallback = elem != null ? elem : APP_DARK;
                    sampleEdge(true, seq, top -> {
                        if (seq != colorSeq) return;
                        sampleEdge(false, seq, bottom -> {
                            if (seq != colorSeq) return;
                            int status = top != null ? top : fallback;
                            int nav = bottom != null ? bottom : fallback;
                            animateBars(status, nav);
                        });
                    });
                } catch (Throwable ignored) {}
            });
        } catch (Throwable ignored) {}
    }

    // Chromium discards a theme color of 0/transparent and forces it opaque.
    private boolean isValidThemeColor(Integer c) {
        if (c == null) return false;
        if (c == Color.TRANSPARENT) return false;
        return Color.alpha(c) == 255;
    }

    private Integer parseWebColor(String raw) {
        try {
            if (raw == null) return null;
            String c = raw.trim().toLowerCase();
            if (c.isEmpty()) return null;
            if (c.equals("transparent")) return null;
            if (c.startsWith("#")) {
                String h = c.substring(1);
                if (h.length() == 3) {
                    int r = Integer.parseInt("" + h.charAt(0) + h.charAt(0), 16);
                    int g = Integer.parseInt("" + h.charAt(1) + h.charAt(1), 16);
                    int b = Integer.parseInt("" + h.charAt(2) + h.charAt(2), 16);
                    return Color.rgb(r, g, b);
                }
                if (h.length() == 6) return Color.parseColor("#" + h);
                if (h.length() == 8) {
                    int a = Integer.parseInt(h.substring(6, 8), 16);
                    if (a == 0) return null;
                    return Color.parseColor("#" + h.substring(0, 6));
                }
                return null;
            }
            if (c.startsWith("rgb")) {
                int l = c.indexOf('('), r = c.indexOf(')');
                if (l < 0 || r < l) return null;
                String[] p = c.substring(l + 1, r).split(",");
                if (p.length < 3) return null;
                int rr = (int) Float.parseFloat(p[0].trim());
                int gg = (int) Float.parseFloat(p[1].trim());
                int bb = (int) Float.parseFloat(p[2].trim());
                if (p.length >= 4) {
                    float a = Float.parseFloat(p[3].trim());
                    if (a <= 0.02f) return null;
                }
                return Color.rgb(clamp255(rr), clamp255(gg), clamp255(bb));
            }
            if (c.equals("white")) return Color.WHITE;
            if (c.equals("black")) return Color.BLACK;
            if (c.equals("red")) return Color.rgb(255, 0, 0);
            if (c.equals("green")) return Color.rgb(0, 128, 0);
            if (c.equals("blue")) return Color.rgb(0, 0, 255);
            if (c.equals("gray") || c.equals("grey")) return Color.rgb(128, 128, 128);
            if (c.equals("silver")) return Color.rgb(192, 192, 192);
            if (c.equals("yellow")) return Color.rgb(255, 255, 0);
            if (c.equals("orange")) return Color.rgb(255, 165, 0);
            if (c.equals("purple")) return Color.rgb(128, 0, 128);
            if (c.equals("navy")) return Color.rgb(0, 0, 128);
            if (c.equals("teal")) return Color.rgb(0, 128, 128);
            if (c.equals("maroon")) return Color.rgb(128, 0, 0);
            if (c.equals("olive")) return Color.rgb(128, 128, 0);
            if (c.equals("lime")) return Color.rgb(0, 255, 0);
            if (c.equals("aqua") || c.equals("cyan")) return Color.rgb(0, 255, 255);
            if (c.equals("fuchsia") || c.equals("magenta")) return Color.rgb(255, 0, 255);
        } catch (Throwable ignored) {}
        return null;
    }

    private int clamp255(int v) { return v < 0 ? 0 : (v > 255 ? 255 : v); }

    private void animateBars(int newStatus, int newNav) {
        try {
            if (newStatus == statusColor && newNav == navColor) {
                applyBars(newStatus, newNav);
                return;
            }
            final int fromS = statusColor, fromN = navColor;
            statusColor = newStatus;
            navColor = newNav;
            android.animation.ValueAnimator anim = android.animation.ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(280);
            anim.addUpdateListener(a -> {
                try {
                    float f = (float) a.getAnimatedValue();
                    android.animation.ArgbEvaluator ev = new android.animation.ArgbEvaluator();
                    applyBars((Integer) ev.evaluate(f, fromS, newStatus), (Integer) ev.evaluate(f, fromN, newNav));
                } catch (Throwable ignored) {}
            });
            anim.start();
        } catch (Throwable ignored) {
            applyBars(newStatus, newNav);
        }
    }

    private void applyBars(int status, int nav) {
        try {
            Window w = getWindow();
            w.setStatusBarColor(status);
            w.setNavigationBarColor(nav);
            setStatusIcons(status);
            setNavIcons(nav);
        } catch (Throwable ignored) {}
    }

    // Chromium: ColorUtils.shouldUseLightForegroundOnBackground -> WCAG contrast vs white >= 3.
    private boolean useLightForeground(int color) {
        float r = Color.red(color) / 255f, g = Color.green(color) / 255f, b = Color.blue(color) / 255f;
        r = (r < 0.03928f) ? r / 12.92f : (float) Math.pow((r + 0.055f) / 1.055f, 2.4f);
        g = (g < 0.03928f) ? g / 12.92f : (float) Math.pow((g + 0.055f) / 1.055f, 2.4f);
        b = (b < 0.03928f) ? b / 12.92f : (float) Math.pow((b + 0.055f) / 1.055f, 2.4f);
        float lum = 0.2126f * r + 0.7152f * g + 0.0722f * b;
        return Math.abs(1.05f / (lum + 0.05f)) >= 3f;
    }

    private void setStatusIcons(int color) {
        try {
            boolean darkIcons = !useLightForeground(color);
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsetsController ic = getWindow().getInsetsController();
                if (ic != null) {
                    ic.setSystemBarsAppearance(
                            darkIcons ? android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS : 0,
                            android.view.WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS);
                }
            } else if (android.os.Build.VERSION.SDK_INT >= 23) {
                View dv = getWindow().getDecorView();
                int flags = dv.getSystemUiVisibility();
                flags = darkIcons ? (flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR)
                                  : (flags & ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
                dv.setSystemUiVisibility(flags);
            }
        } catch (Throwable ignored) {}
    }

    private void setNavIcons(int color) {
        try {
            boolean darkIcons = !useLightForeground(color);
            if (android.os.Build.VERSION.SDK_INT >= 30) {
                android.view.WindowInsetsController ic = getWindow().getInsetsController();
                if (ic != null) {
                    ic.setSystemBarsAppearance(
                            darkIcons ? android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : 0,
                            android.view.WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
                }
            } else if (android.os.Build.VERSION.SDK_INT >= 26) {
                View dv = getWindow().getDecorView();
                int flags = dv.getSystemUiVisibility();
                flags = darkIcons ? (flags | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR)
                                  : (flags & ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
                dv.setSystemUiVisibility(flags);
            }
        } catch (Throwable ignored) {}
    }

    // ---------- local file states ----------
    // The WebView's own error page ("Webpage not available / net::ERR_...") is never
    // shown for a local item: a missing or unreadable page gets an Arabic screen with
    // a re-import action, and every served path gets a real status code.
    private static final int REQ_REIMPORT = 52;
    private static final int COL_TEXT = 0xFFF4F5F8, COL_MUTED = 0xFF8F96A3,
            COL_GOLD = 0xFFE9B44C, COL_BG = 0xFF0B0C10, COL_CARD = 0xFF151821;

    private WebResourceResponse serveLocal(File dir, String path) {
        try {
            String p = path == null ? "" : path;
            while (p.startsWith("/")) p = p.substring(1);
            if (p.isEmpty()) p = "index.html";
            File f = new File(dir, p);
            String root = dir.getCanonicalPath();
            String target = f.getCanonicalPath();
            if (!target.equals(root) && !target.startsWith(root + File.separator)) return notFoundPage();
            if (!f.isFile() || f.length() == 0) return notFoundPage();
            FileInputStream in = new FileInputStream(f);
            java.util.HashMap<String, String> h = new java.util.HashMap<>();
            h.put("Cache-Control", "no-cache");
            return new WebResourceResponse(mimeFor(p), null, 200, "OK", h, in);
        } catch (Throwable t) {
            return notFoundPage();
        }
    }

    private String mimeFor(String p) {
        String m = null;
        try { m = java.net.URLConnection.guessContentTypeFromName(p); } catch (Throwable ignored) {}
        if (m == null || m.isEmpty()) m = "text/plain";
        return m;
    }

    // A valid 200 page, so a path that isn't in the item never becomes a network error.
    private WebResourceResponse notFoundPage() {
        String html = "<!DOCTYPE html><html lang=\"ar\" dir=\"rtl\"><head><meta charset=\"utf-8\">"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<style>html,body{margin:0;background:#0b0c10;color:#f4f5f8;"
                + "font-family:sans-serif}div{padding:48px 24px;text-align:center;line-height:1.9}"
                + "h1{font-size:16px;color:#e9b44c;font-weight:700;margin:0 0 10px}"
                + "p{color:#8f96a3;font-size:13px;margin:0}</style></head><body><div>"
                + "<h1>الصفحة دي مش موجودة جوه العنصر</h1>"
                + "<p>الملف اللي الصفحة بتطلبه مش موجود في مساحة العنصر ده. ارجع للعنصر وجرّب تستورد الملف تاني.</p>"
                + "</div></body></html>";
        try {
            java.util.HashMap<String, String> h = new java.util.HashMap<>();
            h.put("Cache-Control", "no-cache");
            return new WebResourceResponse("text/html", "UTF-8", 200, "OK", h,
                    new java.io.ByteArrayInputStream(html.getBytes("UTF-8")));
        } catch (Throwable t) {
            return new WebResourceResponse("text/plain", "UTF-8", 200, "OK",
                    new java.util.HashMap<String, String>(),
                    new java.io.ByteArrayInputStream(new byte[0]));
        }
    }

    private android.graphics.Typeface uiFont(boolean bold) {
        try {
            return android.graphics.Typeface.createFromAsset(getAssets(),
                    bold ? "fonts/cairo-bold.ttf" : "fonts/cairo-regular.ttf");
        } catch (Throwable t) { return null; }
    }

    private android.widget.TextView stateButton(String label, boolean primary, Runnable action) {
        android.widget.TextView b = new android.widget.TextView(this);
        b.setText(label);
        b.setTextSize(14);
        b.setGravity(android.view.Gravity.CENTER);
        b.setTypeface(uiFont(true));
        b.setTextColor(primary ? 0xFF15120A : COL_TEXT);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setCornerRadius(dp(15));
        if (primary) {
            g.setColor(COL_GOLD);
        } else {
            g.setColor(COL_CARD);
            g.setStroke(dp(1), 0x22FFFFFF);
        }
        b.setBackground(g);
        b.setClickable(true);
        b.setOnClickListener(v -> action.run());
        return b;
    }

    private void buildStateScreen(String title, String body, String primaryLabel, Runnable primaryAction) {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(COL_BG);
        android.widget.LinearLayout col = new android.widget.LinearLayout(this);
        col.setOrientation(android.widget.LinearLayout.VERTICAL);
        col.setGravity(android.view.Gravity.CENTER);
        col.setPadding(dp(30), dp(30), dp(30), dp(30));

        android.widget.ImageView ic = new android.widget.ImageView(this);
        ic.setImageResource(R.drawable.ic_file);
        ic.setColorFilter(COL_GOLD);
        android.graphics.drawable.GradientDrawable ib = new android.graphics.drawable.GradientDrawable();
        ib.setColor(0x1AE9B44C);
        ib.setCornerRadius(dp(20));
        ib.setStroke(dp(1), 0x3DE9B44C);
        ic.setBackground(ib);
        ic.setPadding(dp(16), dp(16), dp(16), dp(16));
        android.widget.LinearLayout.LayoutParams ilp =
                new android.widget.LinearLayout.LayoutParams(dp(64), dp(64));
        ilp.gravity = android.view.Gravity.CENTER_HORIZONTAL;
        col.addView(ic, ilp);

        android.widget.TextView t = new android.widget.TextView(this);
        t.setText(title);
        t.setTextSize(17);
        t.setTextColor(COL_TEXT);
        t.setTypeface(uiFont(true));
        t.setGravity(android.view.Gravity.CENTER);
        android.widget.LinearLayout.LayoutParams tlp =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        tlp.topMargin = dp(18);
        col.addView(t, tlp);

        android.widget.TextView d = new android.widget.TextView(this);
        d.setText(body);
        d.setTextSize(13);
        d.setTextColor(COL_MUTED);
        d.setTypeface(uiFont(false));
        d.setGravity(android.view.Gravity.CENTER);
        d.setLineSpacing(0, 1.5f);
        android.widget.LinearLayout.LayoutParams dlp =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        dlp.topMargin = dp(10);
        col.addView(d, dlp);

        if (primaryLabel != null && primaryAction != null) {
            android.widget.TextView b = stateButton(primaryLabel, true, primaryAction);
            android.widget.LinearLayout.LayoutParams blp =
                    new android.widget.LinearLayout.LayoutParams(-1, dp(48));
            blp.topMargin = dp(24);
            col.addView(b, blp);
        }
        android.widget.TextView back = stateButton("رجوع", false, this::finish);
        android.widget.LinearLayout.LayoutParams blp2 =
                new android.widget.LinearLayout.LayoutParams(-1, dp(46));
        blp2.topMargin = dp(10);
        col.addView(back, blp2);

        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        setContentView(root);
    }

    private void showFileMissing() {
        if (onceMode) {
            buildStateScreen("الملف مش موجود",
                    "الصفحة اللي في الملف ده مش موجودة على الموبايل. الملف ده بيتفتح مرة واحدة بس ومش بيتحفظ، فجرّب تفتحه من مكانه تاني.",
                    null, null);
            return;
        }
        buildStateScreen("الملف مش موجود",
                "الصفحة اللي جوه العنصر ده مش موجودة على الموبايل — غالباً الحفظ اتقطع قبل ما يكتمل. تقدر تستورد الملف تاني، والعنصر وبياناته هيفضلوا زي ما هما.",
                "إعادة استيراد الملف", this::startReimport);
    }

    private void showLoadFailed() {
        buildStateScreen("الصفحة مش راجعة",
                "الصفحة دي مش قادرة تتحمل دلوقتي. جرّب تاني، ولو المشكلة فضلت استنى شوية وجرّب بعدين.",
                "إعادة المحاولة", () -> {
                    try {
                        if (web != null) web.reload();
                    } catch (Throwable ignored) {}
                });
    }

    private void onLoadFailed(int errorCode) {
        if (isFinishing() || errorCode == -3) return; // -3 = net::ERR_ABORTED (cancelled load)
        // If the page itself disappeared, the re-import path is the useful one.
        try {
            if (onceMode || (item != null && "file".equals(item.type))) {
                File dir = onceMode ? new File(getCacheDir(), "once") : new ItemStore(this).itemDir(item.id);
                File page = new File(dir, "index.html");
                if (!page.isFile() || page.length() == 0) { showFileMissing(); return; }
            }
        } catch (Throwable ignored) {}
        showLoadFailed();
    }

    private void startReimport() {
        try {
            Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            i.addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("*/*");
            i.putExtra(Intent.EXTRA_MIME_TYPES,
                    new String[]{"text/html", "application/xhtml+xml", "text/plain"});
            startActivityForResult(i, REQ_REIMPORT);
        } catch (Throwable t) {
            try {
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                startActivityForResult(i, REQ_REIMPORT);
            } catch (Throwable t2) {
                toast("مش قادر أفتح مدير الملفات");
            }
        }
    }

    private void reimportFrom(Uri uri) {
        if (item == null || uri == null) return;
        File dir = new ItemStore(this).itemDir(item.id);
        if (!dir.isDirectory() && !dir.mkdirs()) { toast("مش قادر أحفظ الملف"); return; }
        File tmp = new File(dir, "index.import.tmp");
        try {
            java.io.InputStream in = getContentResolver().openInputStream(uri);
            if (in == null) throw new Exception("no stream");
            java.io.FileOutputStream fos = new java.io.FileOutputStream(tmp);
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) fos.write(buf, 0, n);
            in.close();
            fos.close();
            if (tmp.length() == 0) throw new Exception("empty");
            File page = new File(dir, "index.html");
            if (!tmp.renameTo(page) || !page.isFile() || page.length() == 0) throw new Exception("rename");
            toast("الملف اترجع");
            recreate();
        } catch (Throwable t) {
            try { tmp.delete(); } catch (Throwable ignored) {}
            toast("الاستيراد فشل — جرّب تاني");
        }
    }

    // ---------- links, files, downloads ----------
    private boolean handleExternal(Uri uri) {
        try {
            if (uri == null) return false;
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
            if (scheme.equals("http") || scheme.equals("https")) {
                // Everything web stays inside MiniApps, other domains included.
                // Only messaging deep links leave for their own app.
                if (host.equals("wa.me") || host.equals("api.whatsapp.com")
                        || host.equals("t.me") || host.equals("telegram.me")
                        || host.equals("telegram.dog")) {
                    openOutside(uri);
                    return true;
                }
                return false;
            }
            if (scheme.equals("mailto") || scheme.equals("tel") || scheme.equals("sms")
                    || scheme.equals("smsto") || scheme.equals("whatsapp")
                    || scheme.equals("tg") || scheme.equals("intent")
                    || scheme.equals("market")) {
                openOutside(uri);
                return true;
            }
            // Unknown scheme: let the WebView decide rather than leaving the app.
            return false;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void loadInThis(final Uri uri) {
        try {
            if (uri == null || web == null) return;
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
            if (!(scheme.equals("http") || scheme.equals("https") || scheme.equals("about")
                    || scheme.equals("file") || scheme.equals("data"))) {
                handleExternal(uri);
                return;
            }
            web.post(() -> {
                try {
                    if (web != null) web.loadUrl(uri.toString());
                } catch (Throwable ignored) {}
            });
        } catch (Throwable ignored) {}
    }

    private void openOutside(Uri uri) {
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, uri);
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable e) {
            try {
                toast("مفيش تطبيق يفتح الرابط ده");
            } catch (Throwable ignored) {}
        }
    }

    private String guessName(String url, String contentDisposition) {
        try {
            if (contentDisposition != null) {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("filename\\*?=(?:UTF-8'')?\"?([^\";]+)\"?", java.util.regex.Pattern.CASE_INSENSITIVE)
                        .matcher(contentDisposition);
                if (m.find()) {
                    String n = Uri.decode(m.group(1)).trim();
                    if (!n.isEmpty()) return n;
                }
            }
            if (url != null && !url.startsWith("blob:") && !url.startsWith("data:")) {
                String path = Uri.parse(url).getLastPathSegment();
                if (path != null && !path.isEmpty()) return path;
            }
        } catch (Throwable ignored) {}
        return "download-" + System.currentTimeMillis();
    }

    private String guessMime(String name) {
        String n = name == null ? "" : name.toLowerCase();
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".zip")) return "application/zip";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".webp")) return "image/webp";
        if (n.endsWith(".mp4")) return "video/mp4";
        if (n.endsWith(".mp3")) return "audio/mpeg";
        if (n.endsWith(".txt")) return "text/plain";
        return "application/octet-stream";
    }

    private void fetchBlob(String blobUrl, String name, String mime) {
        try {
            String js = "(function(){var u=" + org.json.JSONObject.quote(blobUrl) + ";"
                    + "fetch(u).then(function(r){return r.blob();}).then(function(b){"
                    + "var fr=new FileReader();fr.onload=function(){"
                    + "var s=''+fr.result;var i=s.indexOf(',');"
                    + "MiniAppsDl.save(" + org.json.JSONObject.quote(name) + ","
                    + org.json.JSONObject.quote(mime == null ? "" : mime) + ",s.substring(i+1));"
                    + "};fr.readAsDataURL(b);}).catch(function(e){});})()";
            web.evaluateJavascript(js, null);
            toast("بيحمل «" + name + "» — هيتحفظ في التنزيلات");
        } catch (Throwable ignored) {}
    }

    private void saveDataUri(String dataUri, String name, String mime) {
        try {
            int comma = dataUri.indexOf(',');
            if (comma < 0) { toast("التحميل مش مدعوم هنا"); return; }
            String b64 = dataUri.substring(comma + 1);
            new BlobSaver().save(name, mime, b64);
        } catch (Throwable ignored) {}
    }

    public class BlobSaver {
        @android.webkit.JavascriptInterface
        public void save(String name, String mime, String base64) {
            try {
                byte[] bytes = android.util.Base64.decode(base64, android.util.Base64.DEFAULT);
                String type = (mime == null || mime.isEmpty()) ? guessMime(name) : mime;
                if (android.os.Build.VERSION.SDK_INT >= 29) {
                    android.content.ContentValues cv = new android.content.ContentValues();
                    cv.put(android.provider.MediaStore.Downloads.DISPLAY_NAME, name);
                    cv.put(android.provider.MediaStore.Downloads.MIME_TYPE, type);
                    cv.put(android.provider.MediaStore.Downloads.RELATIVE_PATH,
                            Environment.DIRECTORY_DOWNLOADS + "/MiniApps");
                    Uri uri = getContentResolver().insert(
                            android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI, cv);
                    if (uri != null) {
                        java.io.OutputStream os = getContentResolver().openOutputStream(uri);
                        if (os != null) { os.write(bytes); os.close(); }
                        toast("اتحفظ «" + name + "» في التنزيلات");
                        return;
                    }
                }
                File dir = getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS);
                if (dir != null) {
                    File out = new File(dir, name);
                    java.io.FileOutputStream fos = new java.io.FileOutputStream(out);
                    fos.write(bytes);
                    fos.close();
                    toast("اتحفظ «" + name + "»");
                }
            } catch (Throwable t) {
                toast("التحميل مش مدعوم هنا");
            }
        }
    }

    private class ChooserChromeClient extends WebChromeClient {
        @Override
        public boolean onCreateWindow(WebView view, boolean isDialog, boolean isUserGesture,
                                      android.os.Message resultMsg) {
            try {
                final WebView opener = view;
                final WebView probe = new WebView(opener.getContext());
                probe.getSettings().setJavaScriptEnabled(true);
                probe.setWebViewClient(new WebViewClient() {
                    @Override
                    public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest request) {
                        loadInThis(request.getUrl());
                        v.post(v::destroy);
                        return true;
                    }
                    @Override
                    public void onPageStarted(WebView v, String url, android.graphics.Bitmap favicon) {
                        if (url != null && !url.startsWith("about:")) {
                            loadInThis(Uri.parse(url));
                            v.post(v::destroy);
                        }
                    }
                });
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(probe);
                resultMsg.sendToTarget();
                return true;
            } catch (Throwable t) {
                return false;
            }
        }

        @Override
        public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
            try {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                Intent intent = params.createIntent();
                startActivityForResult(intent, REQ_FILE_CHOOSER);
                return true;
            } catch (Throwable t) {
                fileCallback = null;
                return false;
            }
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_REIMPORT) {
            if (res == RESULT_OK && data != null && data.getData() != null) reimportFrom(data.getData());
            return;
        }
        if (req == REQ_FILE_CHOOSER && fileCallback != null) {
            Uri[] result = null;
            try {
                if (res == RESULT_OK && data != null) {
                    if (data.getClipData() != null) {
                        int n = data.getClipData().getItemCount();
                        result = new Uri[n];
                        for (int i = 0; i < n; i++) result[i] = data.getClipData().getItemAt(i).getUri();
                    } else if (data.getData() != null) {
                        result = new Uri[]{data.getData()};
                    }
                }
            } catch (Throwable ignored) {}
            fileCallback.onReceiveValue(result);
            fileCallback = null;
        }
    }

    @Override
    public void onBackPressed() {
        try {
            if (web != null && web.canGoBack()) { web.goBack(); return; }
        } catch (Throwable ignored) {}
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        try {
            if (web != null) {
                web.stopLoading();
                web.destroy();
                web = null;
            }
        } catch (Throwable ignored) {}
        super.onDestroy();
    }

    private void toast(String s) {
        try { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); } catch (Throwable ignored) {}
    }
}
