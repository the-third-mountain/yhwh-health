package com.thedynamiclinker.yhwh.health;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import com.google.android.gms.tasks.Task;

public final class SleepReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        SleepTracking tracking = SleepTracking.get(context);
        if (SleepTracking.SEGMENTS.equals(action)) {
            tracking.receive(intent);
        } else if (Intent.ACTION_BOOT_COMPLETED.equals(action) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            Task<Void> subscription = tracking.refresh();
            if (subscription != null) finishAfter(subscription);
        }
    }

    private void finishAfter(Task<Void> task) {
        PendingResult result = goAsync();
        Handler main = new Handler(Looper.getMainLooper());
        boolean[] finished = {false};
        Runnable finish = () -> {
            if (finished[0]) return;
            finished[0] = true;
            result.finish();
        };
        main.postDelayed(finish, 8_000);
        task.addOnCompleteListener(ignored -> {
            main.removeCallbacks(finish);
            finish.run();
        });
    }
}
