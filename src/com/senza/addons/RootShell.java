package com.senza.addons;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;

/** Eksekusi perintah lewat su (KernelSU Next / Magisk). Tidak pernah mengasumsikan root tersedia. */
final class RootShell {
    private RootShell() {}

    static final class Result {
        final int code;
        final String out;
        final String err;

        Result(int code, String out, String err) {
            this.code = code;
            this.out = out;
            this.err = err;
        }

        boolean ok() {
            return code == 0;
        }

        boolean denied() {
            String e = (err == null ? "" : err).toLowerCase();
            return code == -1 || e.contains("denied") || e.contains("not allowed") || e.contains("not found");
        }
    }

    private static volatile boolean rootOk = false;

    static Result run(String command) {
        return run(command, 10);
    }

    static Result run(String command, int timeoutSec) {
        Process p = null;
        try {
            p = new ProcessBuilder("su", "-c", command).start();
            final InputStream so = p.getInputStream();
            final InputStream se = p.getErrorStream();
            final ByteArrayOutputStream bo = new ByteArrayOutputStream();
            final ByteArrayOutputStream be = new ByteArrayOutputStream();
            Thread t1 = pump(so, bo);
            Thread t2 = pump(se, be);
            boolean done = p.waitFor(timeoutSec, TimeUnit.SECONDS);
            if (!done) {
                p.destroyForcibly();
                return new Result(-2, "", "Timeout menjalankan perintah");
            }
            t1.join(1000);
            t2.join(1000);
            return new Result(p.exitValue(), bo.toString("UTF-8"), be.toString("UTF-8"));
        } catch (Exception e) {
            return new Result(-1, "", String.valueOf(e.getMessage()));
        } finally {
            if (p != null) p.destroy();
        }
    }

    private static Thread pump(final InputStream in, final ByteArrayOutputStream out) {
        Thread t = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    byte[] buf = new byte[4096];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                } catch (Exception ignored) {
                }
            }
        });
        t.start();
        return t;
    }

    /** true hanya jika su benar-benar mengembalikan uid 0. */
    static boolean isRootAvailable() {
        if (rootOk) return true;
        Result r = run("id -u");
        rootOk = r.ok() && r.out.trim().equals("0");
        return rootOk;
    }

    static String lastError() {
        Result r = run("id -u");
        return r.ok() ? "" : r.err.trim();
    }
}
