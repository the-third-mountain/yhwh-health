package com.thedynamiclinker.yhwh.health;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.location.ActivityRecognition;
import com.google.android.gms.location.SleepSegmentEvent;
import com.google.android.gms.location.SleepSegmentRequest;
import com.google.android.gms.tasks.Task;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class SleepTracking {
    static final String SEGMENTS = "com.thedynamiclinker.yhwh.health.SLEEP_SEGMENTS";
    private static final int CALLBACK_ID = 207;
    @SuppressLint("StaticFieldLeak") // The singleton holds only the application context.
    private static SleepTracking instance;

    // This class is used from the activity, receiver, and Task callbacks on the main thread.
    static SleepTracking get(Context context) {
        if (instance == null) instance = new SleepTracking(context.getApplicationContext());
        return instance;
    }

    private final Context context;
    private final SleepLog log;
    private final Set<Runnable> listeners = new LinkedHashSet<>();
    private Task<Void> pending;
    private boolean registered;
    private boolean failed;
    private boolean removalRequested;

    private SleepTracking(Context context) {
        this.context = context;
        log = new SleepLog(context.getSharedPreferences("sleep_sessions", Context.MODE_PRIVATE));
    }

    boolean available() {
        return !context.getPackageManager().hasSystemFeature(PackageManager.FEATURE_WATCH)
            && GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS;
    }

    boolean allowed() {
        return Build.VERSION.SDK_INT < 29
            || context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED;
    }

    boolean enabled() { return log.enabled(); }
    boolean registered() { return registered; }
    boolean failed() { return failed; }

    void observe(Runnable listener) { listeners.add(listener); }
    void removeObserver(Runnable listener) { listeners.remove(listener); }

    List<SleepLog.Session> sessions() { return log.latest(); }

    void enable() {
        if (!enabled()) log.enable(System.currentTimeMillis());
        retry();
    }

    void disable() {
        log.disable();
        removalRequested = true;
        refresh();
        changed();
    }

    void retry() {
        failed = false;
        refresh();
        changed();
    }

    void clearHistory() {
        log.clear(System.currentTimeMillis());
        changed();
    }

    Task<Void> refresh() {
        if (pending != null) return pending;
        if (removalRequested) {
            removalRequested = false;
            return remove();
        }
        if (!allowed()) {
            registered = false;
            return null;
        }
        if (!enabled() || !available() || registered || failed) return null;
        try {
            PendingIntent callback = callback(PendingIntent.FLAG_UPDATE_CURRENT);
            pending = ActivityRecognition.getClient(context).requestSleepSegmentUpdates(
                callback, new SleepSegmentRequest(SleepSegmentRequest.SEGMENT_EVENTS_ONLY));
            pending.addOnCompleteListener(result -> {
                pending = null;
                registered = result.isSuccessful();
                failed = !registered;
                if (removalRequested) refresh();
                changed();
            });
        } catch (SecurityException | IllegalArgumentException | IllegalStateException unavailable) {
            failed = true;
        }
        changed();
        return pending;
    }

    private Task<Void> remove() {
        registered = false;
        failed = false;
        PendingIntent callback = callback(PendingIntent.FLAG_NO_CREATE);
        if (callback == null) return refresh();
        if (!allowed() || !available()) {
            callback.cancel();
            return refresh();
        }
        try {
            pending = ActivityRecognition.getClient(context).removeSleepSegmentUpdates(callback);
            pending.addOnCompleteListener(result -> {
                callback.cancel();
                pending = null;
                refresh();
                changed();
            });
            return pending;
        } catch (SecurityException | IllegalArgumentException | IllegalStateException unavailable) {
            callback.cancel();
            return refresh();
        }
    }

    private PendingIntent callback(int flags) {
        if (Build.VERSION.SDK_INT >= 31) flags |= PendingIntent.FLAG_MUTABLE;
        Intent intent = new Intent(context, SleepReceiver.class).setAction(SEGMENTS);
        return PendingIntent.getBroadcast(context, CALLBACK_ID, intent, flags);
    }

    void receive(Intent intent) {
        if (!enabled() || !allowed() || !SleepSegmentEvent.hasEvents(intent)) return;
        List<SleepLog.Session> sessions = new ArrayList<>();
        for (SleepSegmentEvent event : SleepSegmentEvent.extractEvents(intent)) {
            if (event.getStatus() == SleepSegmentEvent.STATUS_SUCCESSFUL
                    || event.getStatus() == SleepSegmentEvent.STATUS_MISSING_DATA) {
                sessions.add(new SleepLog.Session(event.getStartTimeMillis(), event.getEndTimeMillis(),
                    event.getStatus() == SleepSegmentEvent.STATUS_MISSING_DATA));
            }
        }
        if (log.record(sessions)) changed();
    }

    private void changed() {
        for (Runnable listener : new ArrayList<>(listeners)) listener.run();
    }
}
