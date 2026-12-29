package com.vud.standalone;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.TimeUnit;

/**
 * 通过 su 执行命令/脚本，并收集标准输出/错误输出。
 * 脚本内容通过 stdin 传给 `su -c sh`，不落地到应用私有目录，避免 SELinux 读取问题。
 */
public class RootShell {
    public static class Result {
        public final int code;
        public final String output;

        public Result(int code, String output) {
            this.code = code;
            this.output = output == null ? "" : output;
        }

        public boolean ok() {
            return code == 0;
        }
    }

    public Result exec(String command, int timeoutSeconds) {
        Process process;
        try {
            process = new ProcessBuilder("su", "-c", command)
                    .redirectErrorStream(true)
                    .start();
        } catch (IOException e) {
            return new Result(-1, "无法执行 su: " + e.getMessage());
        }
        return collect(process, timeoutSeconds);
    }

    public Result runScriptFile(final String scriptText, int timeoutSeconds) {
        Process process;
        try {
            process = new ProcessBuilder("su", "-c", "sh")
                    .redirectErrorStream(true)
                    .start();
        } catch (IOException e) {
            return new Result(-1, "无法执行 su: " + e.getMessage());
        }

        Thread writer = new Thread(new Runnable() {
            @Override
            public void run() {
                OutputStream os = process.getOutputStream();
                try {
                    os.write(scriptText.getBytes(StandardCharsets.UTF_8));
                    os.flush();
                } catch (IOException ignored) {
                } finally {
                    try { os.close(); } catch (IOException ignored) { }
                }
            }
        });
        writer.setDaemon(true);
        writer.start();

        Result r = collect(process, timeoutSeconds);
        try { writer.join(1000); } catch (InterruptedException ignored) { }
        return r;
    }

    private Result collect(final Process process, int timeoutSeconds) {
        final StringBuilder sb = new StringBuilder();
        Thread reader = new Thread(new Runnable() {
            @Override
            public void run() {
                BufferedReader br = null;
                try {
                    br = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
                    String line;
                    while ((line = br.readLine()) != null) {
                        sb.append(line).append('\n');
                    }
                } catch (IOException ignored) {
                } finally {
                    if (br != null) {
                        try { br.close(); } catch (IOException ignored) { }
                    }
                }
            }
        });
        reader.setDaemon(true);
        reader.start();

        boolean finished = false;
        try {
            finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        if (!finished) {
            process.destroy();
            try { process.waitFor(2, TimeUnit.SECONDS); } catch (InterruptedException ignored) { }
            try { process.destroyForcibly(); } catch (Exception ignored) { }
        }
        try { reader.join(2000); } catch (InterruptedException ignored) { }

        int code;
        try {
            code = process.exitValue();
        } catch (IllegalThreadStateException e) {
            code = -1;
        }
        String out = sb.toString().trim();
        if (!finished) {
            out = (out.isEmpty() ? "" : out + "\n") + "[执行超时]";
        }
        return new Result(code, out);
    }

    public static String shellQuote(String s) {
        if (s == null) return "''";
        return "'" + s.replace("'", "'\\''") + "'";
    }
}
