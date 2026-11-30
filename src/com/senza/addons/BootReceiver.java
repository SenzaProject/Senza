package com.senza.addons;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Menerima BOOT_COMPLETED lalu memulihkan pengaturan di thread terpisah (tidak memblok sistem). */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) return;
        final Context app = context.getApplicationContext();
        if (!Restore.enabled(app)) return;
        final PendingResult pr = goAsync();
        final Thread worker = new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Restore.run(app, true);
                } catch (Throwable ignored) {
                }
            }
        });
        worker.start();
        // Lepaskan broadcast maksimal 8 dtk; worker tetap lanjut di latar belakang.
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    worker.join(8000);
                } catch (InterruptedException ignored) {
                }
                pr.finish();
            }
        }).start();
    }
}
