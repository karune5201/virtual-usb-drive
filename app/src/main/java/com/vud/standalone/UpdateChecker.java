package com.vud.standalone;

import android.content.Context;
import android.content.pm.PackageInfo;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * GitHub Release 更新检查与安装包下载（无需第三方库）。
 */
public final class UpdateChecker {
    public static final String REPO = "karune5201/virtual-usb-drive";
    public static final String API_LATEST = "https://api.github.com/repos/" + REPO + "/releases/latest";

    public static class Info {
        public String tag = "";
        public String version = "";
        public String notes = "";
        public String apkUrl = "";
        public String htmlUrl = "";
    }

    public interface Callback {
        void onProgress(int percent);
        boolean isCanceled();
    }

    private UpdateChecker() {
    }

    public static String currentVersion(Context ctx) {
        try {
            PackageInfo pi = ctx.getPackageManager().getPackageInfo(ctx.getPackageName(), 0);
            return pi.versionName == null ? "0" : pi.versionName;
        } catch (Exception e) {
            return "0";
        }
    }

    public static Info fetchLatest() throws Exception {
        HttpURLConnection conn = open(API_LATEST);
        try {
            int code = conn.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            String json = readAll(conn.getInputStream());
            JSONObject o = new JSONObject(json);
            Info info = new Info();
            info.tag = o.optString("tag_name", "");
            info.version = info.tag.startsWith("v") || info.tag.startsWith("V")
                    ? info.tag.substring(1) : info.tag;
            info.notes = o.optString("body", "");
            info.htmlUrl = o.optString("html_url", "");
            JSONArray assets = o.optJSONArray("assets");
            if (assets != null) {
                for (int i = 0; i < assets.length(); i++) {
                    JSONObject a = assets.getJSONObject(i);
                    String name = a.optString("name", "");
                    if (name.toLowerCase().endsWith(".apk")) {
                        info.apkUrl = a.optString("browser_download_url", "");
                        break;
                    }
                }
            }
            if (info.version.isEmpty()) throw new IOException("Release 信息无效");
            return info;
        } finally {
            conn.disconnect();
        }
    }

    public static boolean isNewer(String latest, String current) {
        int[] a = parse(latest);
        int[] b = parse(current);
        int n = Math.max(a.length, b.length);
        for (int i = 0; i < n; i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) return x > y;
        }
        return false;
    }

    private static int[] parse(String v) {
        if (v == null) return new int[0];
        String s = v.trim();
        if (s.startsWith("v") || s.startsWith("V")) s = s.substring(1);
        int dash = s.indexOf('-');
        if (dash >= 0) s = s.substring(0, dash);
        String[] parts = s.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i].replaceAll("[^0-9]", ""));
            } catch (Exception e) {
                out[i] = 0;
            }
        }
        return out;
    }

    public static void download(String url, File dest, Callback cb) throws Exception {
        HttpURLConnection conn = open(url);
        try {
            int code = conn.getResponseCode();
            if (code != 200) throw new IOException("HTTP " + code);
            long total = conn.getContentLengthLong();
            InputStream in = conn.getInputStream();
            File tmp = new File(dest.getAbsolutePath() + ".part");
            FileOutputStream out = new FileOutputStream(tmp);
            byte[] buf = new byte[16384];
            long done = 0;
            int last = -1;
            try {
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (cb != null && cb.isCanceled()) throw new IOException("已取消");
                    out.write(buf, 0, n);
                    done += n;
                    if (cb != null && total > 0) {
                        int p = (int) (done * 100 / total);
                        if (p != last) {
                            last = p;
                            cb.onProgress(p);
                        }
                    }
                }
            } finally {
                try { out.close(); } catch (Exception ignored) { }
                try { in.close(); } catch (Exception ignored) { }
            }
            if (dest.exists()) dest.delete();
            if (!tmp.renameTo(dest)) throw new IOException("无法保存安装包");
        } finally {
            conn.disconnect();
        }
    }

    private static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(15000);
        conn.setReadTimeout(30000);
        conn.setInstanceFollowRedirects(true);
        conn.setRequestProperty("User-Agent", "VirtualUsb-Android");
        conn.setRequestProperty("Accept", "application/vnd.github+json");
        return conn;
    }

    private static String readAll(InputStream in) throws IOException {
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toString("UTF-8");
        } finally {
            try { in.close(); } catch (Exception ignored) { }
        }
    }
}
