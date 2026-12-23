package com.cc.fnplot;

import android.app.Activity;
import android.content.ContentValues;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.provider.Settings;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * 函数图像：单页 HTML 应用的外壳。
 * 页面全部打包在 assets/index.html 里，离线可用，不联网。
 *
 * 另外提供一个原生桥 FnPlot：把页面里的 canvas 截图（dataURL）
 * 交给 Java 写进系统相册，解决 WebView 中 <a download> 点了没反应的问题。
 */
public class MainActivity extends Activity {

    /** 自动更新：从 GitHub Release 拉最新安装包 */
    private static final String REPO = "C33laichi/fnplot";
    private static final String LATEST_API =
            "https://api.github.com/repos/" + REPO + "/releases/latest";
    private static final String UA = "FnPlot-Android";

    private WebView web;

    /** 暴露给 JS：window.FnPlot.xxx */
    public class Bridge {

        @JavascriptInterface
        public boolean available() {
            return true;
        }

        @JavascriptInterface
        public void toast(final String msg) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    Toast.makeText(MainActivity.this, msg, Toast.LENGTH_SHORT).show();
                }
            });
        }

        @JavascriptInterface
        public String versionName() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Exception e) {
                return "";
            }
        }

        /** 检查 GitHub 最新 Release，结果回调 window.onUpdateInfo(json) */
        @JavascriptInterface
        public void checkUpdate() {
            new Thread(new Runnable() {
                @Override public void run() {
                    HttpURLConnection c = null;
                    try {
                        URL u = new URL(LATEST_API);
                        c = (HttpURLConnection) u.openConnection();
                        c.setRequestProperty("User-Agent", UA);
                        c.setRequestProperty("Accept", "application/vnd.github+json");
                        c.setConnectTimeout(8000);
                        c.setReadTimeout(8000);
                        int code = c.getResponseCode();
                        if (code == 404) { callback("window.onUpdateError&&window.onUpdateError('还没有发布版本')"); return; }
                        if (code != 200) { callback("window.onUpdateError&&window.onUpdateError('检查更新失败（HTTP " + code + "）')"); return; }

                        StringBuilder sb = new StringBuilder();
                        BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
                        String line;
                        while ((line = r.readLine()) != null) sb.append(line);
                        r.close();

                        JSONObject o = new JSONObject(sb.toString());
                        JSONArray assets = o.optJSONArray("assets");
                        String apkUrl = "";
                        long size = 0;
                        for (int i = 0; assets != null && i < assets.length(); i++) {
                            JSONObject a = assets.getJSONObject(i);
                            String name = a.optString("name", "");
                            if (name.toLowerCase().endsWith(".apk")) {
                                apkUrl = a.optString("browser_download_url", "");
                                size = a.optLong("size", 0);
                                break;
                            }
                        }
                        JSONObject res = new JSONObject();
                        res.put("tag", o.optString("tag_name", ""));
                        res.put("url", apkUrl);
                        res.put("size", size);
                        res.put("notes", o.optString("body", ""));
                        res.put("current", versionName());
                        callback("window.onUpdateInfo&&window.onUpdateInfo(" + res.toString() + ")");
                    } catch (Exception e) {
                        callback("window.onUpdateError&&window.onUpdateError('检查更新失败：网络不可用')");
                    } finally {
                        if (c != null) c.disconnect();
                    }
                }
            }).start();
        }

        /** 下载新安装包（进度回调 window.onUpdateProgress(0~100)），完成后调起系统安装器 */
        @JavascriptInterface
        public void downloadUpdate(final String url) {
            if (url == null || url.trim().isEmpty()) { toast("没有可用的下载地址"); return; }
            toast("开始下载更新包");
            new Thread(new Runnable() {
                @Override public void run() {
                    HttpURLConnection c = null;
                    File apkFile = new File(getCacheDir(), ApkProvider.FILE_NAME);
                    try {
                        c = (HttpURLConnection) new URL(url).openConnection();
                        c.setRequestProperty("User-Agent", UA);
                        c.setInstanceFollowRedirects(true);
                        c.setConnectTimeout(10000);
                        c.setReadTimeout(20000);
                        int code = c.getResponseCode();
                        if (code != 200) { callback("window.onUpdateError&&window.onUpdateError('下载失败（HTTP " + code + "）')"); return; }
                        long total = c.getContentLength();
                        InputStream in = c.getInputStream();
                        FileOutputStream out = new FileOutputStream(apkFile);
                        byte[] buf = new byte[32 * 1024];
                        long got = 0;
                        int lastPct = -1, n;
                        while ((n = in.read(buf)) > 0) {
                            out.write(buf, 0, n);
                            got += n;
                            if (total > 0) {
                                int pct = (int) (got * 100 / total);
                                if (pct != lastPct) {
                                    lastPct = pct;
                                    callback("window.onUpdateProgress&&window.onUpdateProgress(" + pct + ")");
                                }
                            }
                        }
                        out.flush();
                        out.close();
                        in.close();
                        callback("window.onUpdateProgress&&window.onUpdateProgress(100)");
                        installApk();
                    } catch (Exception e) {
                        callback("window.onUpdateError&&window.onUpdateError('下载失败：" + esc(e.getMessage()) + "')");
                    } finally {
                        if (c != null) c.disconnect();
                    }
                }
            }).start();
        }

        /** 让状态栏/导航栏颜色跟随页面主题；lightIcons=浅色主题时要深色图标 */
        @JavascriptInterface
        public void setSystemBars(final String colorHex, final boolean lightIcons) {
            runOnUiThread(new Runnable() {
                @Override public void run() {
                    int c;
                    try { c = Color.parseColor(colorHex); } catch (Exception e) { return; }
                    applySystemBars(c, lightIcons);
                }
            });
        }

        /** dataUrl: "data:image/png;base64,..."；name: 不带扩展名的文件名 */
        @JavascriptInterface
        public void saveImage(String dataUrl, String name) {
            try {
                String b64 = dataUrl == null ? "" : dataUrl;
                int comma = b64.indexOf(',');
                if (comma >= 0) b64 = b64.substring(comma + 1);
                byte[] bytes = Base64.decode(b64, Base64.DEFAULT);
                Bitmap bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bmp == null) throw new Exception("图片解码失败");

                String fileName = (name == null || name.trim().isEmpty()) ? "函数图像" : name.trim();
                if (!fileName.toLowerCase().endsWith(".png")) fileName += ".png";

                if (Build.VERSION.SDK_INT >= 29) {
                    // Android 10+：走 MediaStore 直接进相册，无需申请存储权限
                    ContentValues v = new ContentValues();
                    v.put(MediaStore.Images.Media.DISPLAY_NAME, fileName);
                    v.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                    v.put(MediaStore.Images.Media.RELATIVE_PATH,
                            Environment.DIRECTORY_PICTURES + "/FnPlot");
                    v.put(MediaStore.Images.Media.IS_PENDING, 1);

                    Uri uri = getContentResolver()
                            .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, v);
                    if (uri == null) throw new Exception("无法写入相册");

                    OutputStream os = getContentResolver().openOutputStream(uri);
                    if (os == null) throw new Exception("无法打开输出流");
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, os);
                    os.flush();
                    os.close();

                    ContentValues done = new ContentValues();
                    done.put(MediaStore.Images.Media.IS_PENDING, 0);
                    getContentResolver().update(uri, done, null, null);
                } else {
                    // Android 5~9：写到应用私有图片目录并让相册扫到，同样不需要权限
                    File dir = new File(getExternalFilesDir(Environment.DIRECTORY_PICTURES), "FnPlot");
                    if (!dir.exists() && !dir.mkdirs()) throw new Exception("无法创建目录");
                    File f = new File(dir, fileName);
                    FileOutputStream fos = new FileOutputStream(f);
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
                    fos.flush();
                    fos.close();
                    MediaScannerConnection.scanFile(MainActivity.this,
                            new String[]{f.getAbsolutePath()},
                            new String[]{"image/png"}, null);
                }
                toast("已保存到相册 · Pictures/FnPlot");
            } catch (final Exception e) {
                toast("保存失败：" + e.getMessage());
            }
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        applySystemBars(Color.parseColor("#0f1420"), false);

        web = new WebView(this);
        web.setBackgroundColor(Color.parseColor("#0f1420"));

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);          // localStorage：记住函数、视图、主题
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        s.setBuiltInZoomControls(false);
        s.setDisplayZoomControls(false);
        s.setTextZoom(100);
        s.setMediaPlaybackRequiresUserGesture(false);

        // 关掉滚动到边缘时的蓝色光晕，更像原生
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);

        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient());
        web.addJavascriptInterface(new Bridge(), "FnPlot");
        web.loadUrl("file:///android_asset/index.html");

        setContentView(web);
    }

    @Override
    public void onBackPressed() {
        if (web == null) { super.onBackPressed(); return; }
        // 交给页面：面板/浮层打开时先收起，页面返回 false 才真正退出
        web.evaluateJavascript(
                "(function(){try{return !!(window.handleAndroidBack&&window.handleAndroidBack());}catch(e){return false;}})()",
                new ValueCallback<String>() {
                    @Override public void onReceiveValue(String v) {
                        if ("true".equals(v)) return;
                        if (web != null && web.canGoBack()) web.goBack();
                        else MainActivity.super.onBackPressed();
                    }
                });
    }

    /** 在页面里执行一段 JS（切到主线程） */
    private void callback(final String js) {
        runOnUiThread(new Runnable() {
            @Override public void run() {
                if (web != null) web.evaluateJavascript(js, null);
            }
        });
    }

    private static String esc(String s) {
        if (s == null) return "";
        return s.replace("\\", " ").replace("'", " ").replace("\n", " ");
    }

    /** 调起系统安装器；Android 8+ 需要「允许安装未知应用」 */
    private void installApk() {
        File apk = new File(getCacheDir(), ApkProvider.FILE_NAME);
        if (!apk.exists() || apk.length() < 1024) { callback("window.onUpdateError&&window.onUpdateError('更新包不完整')"); return; }
        runOnUiThread(new Runnable() {
            @Override public void run() {
                try {
                    if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                        Toast.makeText(MainActivity.this,
                                "请先允许「函数图像」安装未知应用，返回后再点一次安装", Toast.LENGTH_LONG).show();
                        Intent s = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                Uri.parse("package:" + getPackageName()));
                        startActivity(s);
                        return;
                    }
                    Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(ApkProvider.uriFor(), "application/vnd.android.package-archive");
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "无法启动安装器：" + e.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    /** 状态栏 / 导航栏配色，并切换图标明暗 */
    private void applySystemBars(int color, boolean lightIcons) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return;
        Window w = getWindow();
        w.setStatusBarColor(color);
        w.setNavigationBarColor(color);
        View dv = w.getDecorView();
        int flags = dv.getSystemUiVisibility();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            if (lightIcons) flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (lightIcons) flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            else flags &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        dv.setSystemUiVisibility(flags);
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (web != null) web.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override
    protected void onDestroy() {
        if (web != null) {
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}