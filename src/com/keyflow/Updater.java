package com.keyflow;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import com.keyflow.KfDialog;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/* loaded from: classes.dex */
public final class Updater {
    private static final String API = "https://api.github.com/repos/xiaoyu6794/keyflow/releases/latest";
    private static final String LIST = "https://api.github.com/repos/xiaoyu6794/keyflow/releases?per_page=30";
    private static final String WEB = "https://github.com/xiaoyu6794/keyflow/releases";

    public interface Cb {
        void onResult(Info info);
    }

    public static final class Info {
        public String apkUrl;
        public String notes;
        public String pageUrl;
        public String tag;
    }

    public interface ListCb {
        void onResult(List<Release> list);
    }

    public static final class Release {
        public String body;
        public String name;
        public String tag;
        public String url;
    }

    private Updater() {
    }

    /* JADX INFO: Access modifiers changed from: private */
    public static String get(String str) {
        HttpURLConnection httpURLConnection;
        try {
            httpURLConnection = (HttpURLConnection) new URL(str).openConnection();
            try {
                httpURLConnection.setConnectTimeout(8000);
                httpURLConnection.setReadTimeout(8000);
                httpURLConnection.setRequestProperty("Accept", "application/vnd.github+json");
                httpURLConnection.setRequestProperty("User-Agent", "KeyFlow-Android");
                if (httpURLConnection.getResponseCode() == 200) {
                    StringBuilder sb = new StringBuilder();
                    BufferedReader bufferedReader = new BufferedReader(new InputStreamReader(httpURLConnection.getInputStream(), "UTF-8"));
                    while (true) {
                        String readLine = bufferedReader.readLine();
                        if (readLine == null) {
                            break;
                        }
                        sb.append(readLine);
                    }
                    bufferedReader.close();
                    String sb2 = sb.toString();
                    if (httpURLConnection != null) {
                        httpURLConnection.disconnect();
                    }
                    return sb2;
                }
                if (httpURLConnection != null) {
                    httpURLConnection.disconnect();
                }
                return null;
            } catch (Throwable th) {
                if (httpURLConnection != null) {
                    httpURLConnection.disconnect();
                }
                return null;
            }
        } catch (Throwable th2) {
            return null;
        }
    }

    public static void check(Activity activity, final Cb cb) {
        final Handler handler = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { // from class: com.keyflow.Updater.1
            @Override // java.lang.Runnable
            public void run() {
                final Info[] out = new Info[1];
                try {
                    String str = Updater.get(Updater.API);
                    if (str != null) {
                        JSONObject jSONObject = new JSONObject(str);
                        Info info2 = new Info();
                        info2.tag = jSONObject.optString("tag_name", "").trim();
                        info2.notes = jSONObject.optString("body", "");
                        info2.pageUrl = jSONObject.optString("html_url", "");
                        JSONArray optJSONArray = jSONObject.optJSONArray("assets");
                        if (optJSONArray != null) {
                            for (int i = 0; i < optJSONArray.length(); i++) {
                                JSONObject optJSONObject = optJSONArray.optJSONObject(i);
                                if (optJSONObject != null) {
                                    String optString = optJSONObject.optString("browser_download_url", "");
                                    if (optString.endsWith(".apk")) {
                                        info2.apkUrl = optString;
                                        break;
                                    }
                                }
                            }
                        }
                        out[0] = info2;
                    }
                } catch (Throwable th) {
                }
                handler.post(new Runnable() { // from class: com.keyflow.Updater.1.1
                    @Override // java.lang.Runnable
                    public void run() {
                        cb.onResult(out[0]);
                    }
                });
            }
        }).start();
    }

    public static void releases(Activity activity, final ListCb listCb) {
        final Handler handler = new Handler(Looper.getMainLooper());
        new Thread(new Runnable() { // from class: com.keyflow.Updater.2
            @Override // java.lang.Runnable
            public void run() {
                final ArrayList[] out = new ArrayList[1];
                try {
                    String str = Updater.get(Updater.LIST);
                    if (str != null) {
                        JSONArray jSONArray = new JSONArray(str);
                        ArrayList arrayList2 = new ArrayList();
                        for (int i = 0; i < jSONArray.length(); i++) {
                            try {
                                JSONObject optJSONObject = jSONArray.optJSONObject(i);
                                if (optJSONObject != null && !optJSONObject.optBoolean("draft", false)) {
                                    Release release = new Release();
                                    release.tag = optJSONObject.optString("tag_name", "").trim();
                                    release.name = optJSONObject.optString("name", "").trim();
                                    release.body = optJSONObject.optString("body", "");
                                    release.url = optJSONObject.optString("html_url", "");
                                    if (release.tag.length() > 0) {
                                        arrayList2.add(release);
                                    }
                                }
                            } catch (Throwable th) {
                            }
                        }
                        out[0] = arrayList2;
                    }
                } catch (Throwable th2) {
                }
                handler.post(new Runnable() { // from class: com.keyflow.Updater.2.1
                    @Override // java.lang.Runnable
                    public void run() {
                        listCb.onResult(out[0]);
                    }
                });
            }
        }).start();
    }

    public static void openReleasesPage(Activity activity) {
        try {
            activity.startActivity(new Intent("android.intent.action.VIEW", Uri.parse(WEB)));
        } catch (Throwable th) {
            Notif.toast(activity, "打不开 GitHub");
        }
    }

    public static void openUrl(Activity activity, String str) {
        if (str == null || str.length() == 0) {
            openReleasesPage(activity);
            return;
        }
        try {
            activity.startActivity(new Intent("android.intent.action.VIEW", Uri.parse(str)));
        } catch (Throwable th) {
            Notif.toast(activity, "打不开下载链接");
        }
    }

    public static int ver(String str) {
        int i;
        if (str == null) {
            return -1;
        }
        String trim = str.trim();
        int i2 = 0;
        while (i2 < trim.length() && !Character.isDigit(trim.charAt(i2))) {
            i2++;
        }
        String replaceAll = trim.substring(i2).replaceAll("[^0-9.]", "");
        if (replaceAll.length() == 0) {
            return -1;
        }
        String[] split = replaceAll.split("\\.");
        int i3 = 0;
        for (int i4 = 0; i4 < 3; i4++) {
            if (i4 < split.length && split[i4].length() > 0) {
                try {
                    i = Integer.parseInt(split[i4].substring(0, Math.min(3, split[i4].length())));
                } catch (Throwable th) {
                    i = 0;
                }
            } else {
                i = 0;
            }
            i3 = (i3 * 1000) + Math.min(i, 999);
        }
        return i3;
    }

    public static String installed(Activity activity) {
        try {
            PackageInfo packageInfo = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0);
            return packageInfo.versionName == null ? "" : packageInfo.versionName;
        } catch (Throwable th) {
            return "";
        }
    }

    public static void showDialog(final Activity activity, Info info, String str) {
        final String str2 = (info.apkUrl == null || info.apkUrl.length() <= 0) ? info.pageUrl : info.apkUrl;
        String trim = info.notes == null ? "" : info.notes.trim();
        if (trim.length() > 500) {
            trim = trim.substring(0, 500) + "…";
        }
        String str3 = "当前版本 v" + str + "，GitHub 上是 " + info.tag + "。";
        if (trim.length() > 0) {
            str3 = str3 + "\n\n" + trim;
        }
        KfDialog.message(activity, false, "发现新版本 " + info.tag, str3 + "\n\n点「去更新」打开下载页，下载安装包后覆盖安装即可，键位配置不会丢。", "去更新", new KfDialog.Action() { // from class: com.keyflow.Updater.3
            @Override // com.keyflow.KfDialog.Action
            public void run() {
                Updater.openUrl(activity, str2);
            }
        }, "以后再说", null, 0.6f);
    }
}
