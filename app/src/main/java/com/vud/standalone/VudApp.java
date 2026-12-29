package com.vud.standalone;

import android.app.Application;

import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.util.Date;

/**
 * 捕获未处理异常并写入日志，便于排查闪退。
 */
public class VudApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        final Thread.UncaughtExceptionHandler def = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread t, Throwable e) {
                try {
                    File dir = getExternalFilesDir(null);
                    if (dir != null) {
                        if (!dir.exists()) dir.mkdirs();
                        File f = new File(dir, "crash.log");
                        PrintWriter pw = new PrintWriter(new FileWriter(f, true));
                        pw.println("==== " + new Date() + " thread=" + t.getName());
                        e.printStackTrace(pw);
                        pw.close();
                    }
                } catch (Throwable ignored) {
                }
                if (def != null) {
                    def.uncaughtException(t, e);
                }
            }
        });
    }
}
