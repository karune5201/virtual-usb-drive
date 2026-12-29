package com.vud.standalone;

import android.content.Context;
import android.content.res.AssetManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/**
 * 虚拟U盘核心逻辑：解压资源、拼装脚本并通过 RootShell 执行。
 */
public class VudManager {
    public static class Status {
        public boolean rootOk;
        public boolean supported;
        public boolean running;
        public String statusText = "当前未启动";
        public String imgFile = "";
        public String mode = "rw";
        public String mountFlag = "";
        public String mountImg = "";
        public String mountInfo = "";
        public String output = "";
    }

    public static class Result {
        public boolean ok;
        public String output = "";
        public Map<String, String> kv = new HashMap<String, String>();
    }

    private final Context ctx;
    private final File filesDir;
    private final File scriptsDir;
    private final File binDir;
    private final RootShell shell;

    public VudManager(Context context) {
        ctx = context.getApplicationContext();
        filesDir = ctx.getFilesDir();
        scriptsDir = new File(filesDir, "scripts");
        binDir = new File(filesDir, "bin");
        shell = new RootShell();
    }

    /** 把 assets 里的脚本和二进制工具解压到应用私有目录。 */
    public void extractAssets() {
        copyAssetDir("scripts", scriptsDir);
        copyAssetDir("bin", binDir);

        File[] bins = binDir.listFiles();
        if (bins != null) {
            for (File b : bins) {
                b.setExecutable(true, false);
                b.setReadable(true, false);
            }
        }
        // 允许 root 进入应用目录读取脚本/工具
        filesDir.setExecutable(true, false);
        filesDir.setReadable(true, false);
        scriptsDir.setExecutable(true, false);
        scriptsDir.setReadable(true, false);
        binDir.setExecutable(true, false);
        binDir.setReadable(true, false);
        File[] scripts = scriptsDir.listFiles();
        if (scripts != null) {
            for (File s : scripts) {
                s.setReadable(true, false);
            }
        }
    }

    private void copyAssetDir(String assetPath, File dest) {
        AssetManager am = ctx.getAssets();
        try {
            String[] names = am.list(assetPath);
            if (names == null || names.length == 0) return;
            if (!dest.exists()) dest.mkdirs();
            for (String name : names) {
                String src = assetPath + "/" + name;
                String[] sub = am.list(src);
                if (sub != null && sub.length > 0) {
                    copyAssetDir(src, new File(dest, name));
                } else {
                    InputStream in = am.open(src);
                    FileOutputStream out = new FileOutputStream(new File(dest, name));
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                    }
                    out.flush();
                    out.close();
                    in.close();
                }
            }
        } catch (IOException ignored) {
        }
    }

    private RootShell.Result runAction(String script, Map<String, String> vars, int timeoutSeconds) {
        StringBuilder sb = new StringBuilder();
        sb.append("#!/system/bin/sh\n");
        sb.append("VUD_HOME=").append(q(filesDir.getAbsolutePath())).append("\n");
        sb.append("VUD_BIN_SRC=").append(q(binDir.getAbsolutePath())).append("\n");
        sb.append("VUD_SDCARD=/sdcard\n");
        sb.append(". ").append(q(new File(scriptsDir, "lib.sh").getAbsolutePath())).append("\n");
        if (vars != null) {
            for (Map.Entry<String, String> e : vars.entrySet()) {
                sb.append("VUD_").append(e.getKey()).append("=").append(q(e.getValue())).append("\n");
            }
        }
        sb.append(". ").append(q(new File(scriptsDir, script).getAbsolutePath())).append("\n");
        return shell.runScriptFile(sb.toString(), timeoutSeconds);
    }

    private static String q(String s) {
        return RootShell.shellQuote(s);
    }

    private static Map<String, String> parseKv(String out) {
        Map<String, String> m = new HashMap<String, String>();
        if (out == null) return m;
        for (String line : out.split("\n")) {
            if (line.startsWith("VUD_")) {
                int i = line.indexOf('=');
                if (i > 0) {
                    m.put(line.substring(0, i), line.substring(i + 1));
                }
            }
        }
        return m;
    }

    private static Result toResult(RootShell.Result r) {
        Result res = new Result();
        res.ok = r.code == 0;
        res.output = r.output;
        res.kv = parseKv(r.output);
        return res;
    }

    public Status getStatus() {
        RootShell.Result r = runAction("status.sh", null, 30);
        Status s = new Status();
        s.output = r.output;
        Map<String, String> m = parseKv(r.output);

        s.rootOk = "0".equals(m.get("VUD_UID"));
        s.supported = "1".equals(m.get("VUD_SUPPORT"));
        s.running = "1".equals(m.get("VUD_SWITCH"));

        String st = m.get("VUD_STATUS");
        if (st != null && !st.isEmpty()) s.statusText = st;
        String img = m.get("VUD_IMGFILE");
        if (img != null) s.imgFile = img;
        String type = m.get("VUD_TYPE");
        if (type != null && !type.isEmpty()) s.mode = type;
        String mf = m.get("VUD_MOUNTFLAG");
        if (mf != null) s.mountFlag = mf;
        String mi = m.get("VUD_MOUNTIMG");
        if (mi != null) s.mountImg = mi;
        String minfo = m.get("VUD_MOUNTINFO");
        if (minfo != null) s.mountInfo = minfo;
        return s;
    }

    public Result createImage(int sizeGb, String fs) {
        Map<String, String> v = new HashMap<String, String>();
        v.put("IMGSIZE", String.valueOf(sizeGb));
        v.put("IMGFS", fs);
        return toResult(runAction("create_img.sh", v, 300));
    }

    public Result setVud(boolean on, String mode, String imgFile) {
        Map<String, String> v = new HashMap<String, String>();
        v.put("SWITCH", on ? "1" : "0");
        v.put("TYPE", mode == null ? "rw" : mode);
        v.put("IMGFILE", imgFile == null ? "" : imgFile);
        return toResult(runAction("vud.sh", v, 60));
    }

    public Result mountImage(boolean on, String imgFile) {
        Map<String, String> v = new HashMap<String, String>();
        v.put("MOUNTFLAG", on ? "1" : "0");
        v.put("IMGFILE", imgFile == null ? "" : imgFile);
        return toResult(runAction("mount_img.sh", v, 60));
    }
}
