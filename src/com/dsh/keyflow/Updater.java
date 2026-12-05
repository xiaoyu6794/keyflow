package com.dsh.keyflow;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/** 检查 GitHub 上有没有新版本，以及版本列表 / 更新公告。 */
public final class Updater {
    private static final String API =
            "https://api.github.com/repos/xiaoyu6794/keyflow/releases/latest";
    private static final String LIST =
            "https://api.github.com/repos/xiaoyu6794/keyflow/releases?per_page=30";
    private static final String WEB =
            "https://github.com/xiaoyu6794/keyflow/releases";

    private Updater() {}

    /** 一次检查的结果；网络失败时 info 为 null。 */
    public static final class Info {
        public String tag;      // v7.4
        public String apkUrl;   // release 里第一个 .apk
        public String pageUrl;  // release 网页
        public String notes;    // 发布说明
    }

    /** 更新日志里的一版。 */
    public static final class Release {
        public String tag;
        public String name;
        public String body;
        public String url;
    }

    public interface Cb {
        void onResult(Info info);
    }

    public interface ListCb {
        void onResult(List<Release> list);
    }

    private static String get(String url) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(8000);
            c.setRequestProperty("Accept", "application/vnd.github+json");
            c.setRequestProperty("User-Agent", "KeyFlow-Android");
            if (c.getResponseCode() != 200) return null;
            StringBuilder sb = new StringBuilder();
            BufferedReader r = new BufferedReader(new InputStreamReader(c.getInputStream(), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) sb.append(line);
            r.close();
            return sb.toString();
        } catch (Throwable t) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    public static void check(final Activity a, final Cb cb) {
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                Info result = null;
                try {
                    String body = get(API);
                    if (body != null) {
                        JSONObject o = new JSONObject(body);
                        Info info = new Info();
                        info.tag = o.optString("tag_name", "").trim();
                        info.notes = o.optString("body", "");
                        info.pageUrl = o.optString("html_url", "");
                        JSONArray assets = o.optJSONArray("assets");
                        if (assets != null) {
                            for (int i = 0; i < assets.length(); i++) {
                                JSONObject one = assets.optJSONObject(i);
                                if (one == null) continue;
                                String u = one.optString("browser_download_url", "");
                                if (u.endsWith(".apk")) { info.apkUrl = u; break; }
                            }
                        }
                        result = info;
                    }
                } catch (Throwable ignored) {
                }
                final Info fi = result;
                h.post(new Runnable() {
                    @Override public void run() { cb.onResult(fi); }
                });
            }
        }).start();
    }

    /** 历代版本列表（GitHub releases 从新到旧），失败时给 null。 */
    public static void releases(final Activity a, final ListCb cb) {
        final Handler h = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() {
            @Override public void run() {
                List<Release> out = null;
                try {
                    String body = get(LIST);
                    if (body != null) {
                        JSONArray arr = new JSONArray(body);
                        out = new ArrayList<>();
                        for (int i = 0; i < arr.length(); i++) {
                            JSONObject o = arr.optJSONObject(i);
                            if (o == null || o.optBoolean("draft", false)) continue;
                            Release r = new Release();
                            r.tag = o.optString("tag_name", "").trim();
                            r.name = o.optString("name", "").trim();
                            r.body = o.optString("body", "");
                            r.url = o.optString("html_url", "");
                            if (r.tag.length() > 0) out.add(r);
                        }
                    }
                } catch (Throwable ignored) {
                }
                final List<Release> fl = out;
                h.post(new Runnable() {
                    @Override public void run() { cb.onResult(fl); }
                });
            }
        }).start();
    }

    /** 打不开列表时的兜底：直接去 GitHub 的 releases 页。 */
    public static void openReleasesPage(Activity a) {
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(WEB)));
        } catch (Throwable t) {
            Notif.toast(a, "打不开 GitHub");
        }
    }

    public static void openUrl(Activity a, String url) {
        if (url == null || url.length() == 0) {
            openReleasesPage(a);
            return;
        }
        try {
            a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (Throwable t) {
            Notif.toast(a, "打不开下载链接");
        }
    }

    /** v7.4 / 7.4.1 → 数字，方便比大小；认不出来返回 -1。 */
    public static int ver(String tag) {
        if (tag == null) return -1;
        String s = tag.trim();
        int i = 0;
        while (i < s.length() && !Character.isDigit(s.charAt(i))) i++;
        s = s.substring(i).replaceAll("[^0-9.]", "");
        if (s.length() == 0) return -1;
        String[] p = s.split("\\.");
        int v = 0;
        for (int k = 0; k < 3; k++) {
            int n = 0;
            if (k < p.length && p[k].length() > 0) {
                try { n = Integer.parseInt(p[k].substring(0, Math.min(3, p[k].length()))); }
                catch (Throwable ignored) { n = 0; }
            }
            v = v * 1000 + Math.min(n, 999);
        }
        return v;
    }

    /** 本机装的版本号，比如 7.4。 */
    public static String installed(Activity a) {
        try {
            PackageInfo pi = a.getPackageManager().getPackageInfo(a.getPackageName(), 0);
            return pi.versionName == null ? "" : pi.versionName;
        } catch (Throwable t) {
            return "";
        }
    }

    /** 有新版才弹：标题写版本，正文带发布说明，「去更新」直接打开 APK 下载。 */
    public static void showDialog(final Activity a, final Info info, final String cur) {
        final String url = info.apkUrl != null && info.apkUrl.length() > 0
                ? info.apkUrl : info.pageUrl;
        String notes = info.notes == null ? "" : info.notes.trim();
        if (notes.length() > 500) notes = notes.substring(0, 500) + "…";
        String msg = "当前版本 v" + cur + "，GitHub 上是 " + info.tag + "。";
        if (notes.length() > 0) msg += "\n\n" + notes;
        msg += "\n\n点「去更新」打开下载页，下载安装包后覆盖安装即可，键位配置不会丢。";
        new AlertDialog.Builder(a)
                .setTitle("发现新版本 " + info.tag)
                .setMessage(msg)
                .setPositiveButton("去更新", new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface d, int w) { openUrl(a, url); }
                })
                .setNegativeButton("以后再说", null)
                .show();
    }
}
