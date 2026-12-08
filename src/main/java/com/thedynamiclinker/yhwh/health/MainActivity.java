package com.thedynamiclinker.yhwh.health;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.RelativeSizeSpan;
import android.text.style.TypefaceSpan;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.TextView;
import androidx.core.content.ContextCompat;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final int SETUP_PERMISSIONS = 1;
    private static final int NOTIFICATIONS_PERMISSION = 2;
    private static final String ASKED_MOTION = "asked_motion";

    private final SharedPreferences.OnSharedPreferenceChangeListener changes = (prefs, key) -> render();
    private final BroadcastReceiver dateChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (selectedTab == Tab.DIET) diet.refresh();
            if (selectedTab == Tab.SLEEP) sleep.refresh();
            render();
        }
    };

    private static final String SELECTED_TAB = "selected_tab";
    private enum Tab { WALK, DIET, SLEEP }

    private DietPanel diet;
    private SleepPanel sleep;
    private Tab selectedTab;
    private WalkStore store;
    private boolean supportsSteps;
    private TextView distance;
    private TextView steps;
    private StepHistoryView stepHistory;
    private TextView message;
    private TextView status;
    private Button tracking;
    private Button notifications;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = new WalkStore(this);
        supportsSteps = TrackingService.supportsSteps(this);
        setContentView(R.layout.health_tabs);
        diet = new DietPanel(this);
        ((FrameLayout) findViewById(R.id.diet_host)).addView(diet, new FrameLayout.LayoutParams(-1, -1));
        sleep = new SleepPanel(this);
        ((FrameLayout) findViewById(R.id.sleep_host)).addView(sleep, new FrameLayout.LayoutParams(-1, -1));
        findViewById(R.id.walk_tab).setOnClickListener(view -> showTab(Tab.WALK));
        findViewById(R.id.diet_tab).setOnClickListener(view -> showTab(Tab.DIET));
        findViewById(R.id.sleep_tab).setOnClickListener(view -> showTab(Tab.SLEEP));
        showTab(state == null ? Tab.WALK : Tab.valueOf(state.getString(SELECTED_TAB, Tab.WALK.name())));

        distance = findViewById(R.id.distance);
        steps = findViewById(R.id.steps);
        stepHistory = findViewById(R.id.step_history);
        stepHistory.bind(store);
        message = findViewById(R.id.message);
        status = findViewById(R.id.status);
        tracking = findViewById(R.id.tracking);
        notifications = findViewById(R.id.notifications);
        findViewById(R.id.walk_panel).setClipToOutline(true);
        findViewById(R.id.yhwh_avatar).setClipToOutline(true);

        View viewport = findViewById(R.id.viewport);
        View page = findViewById(R.id.page);
        int maxWidth = Math.round(528 * getResources().getDisplayMetrics().density);
        viewport.addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = Math.min(maxWidth, right - left - view.getPaddingLeft() - view.getPaddingRight());
            ViewGroup.LayoutParams params = page.getLayoutParams();
            if (width > 0 && params.width != width) {
                params.width = width;
                page.setLayoutParams(params);
            }
        });

        tracking.setBackgroundResource(R.drawable.start_button);
        tracking.setTextColor(getColor(R.color.background));
        tracking.setOnClickListener(view -> enableTracking());
        notifications.setOnClickListener(view -> openNotificationSettings());
    }

    private void showTab(Tab tab) {
        selectedTab = tab;
        findViewById(R.id.viewport).setVisibility(tab == Tab.WALK ? View.VISIBLE : View.GONE);
        findViewById(R.id.diet_host).setVisibility(tab == Tab.DIET ? View.VISIBLE : View.GONE);
        findViewById(R.id.sleep_host).setVisibility(tab == Tab.SLEEP ? View.VISIBLE : View.GONE);
        selectTab(findViewById(R.id.walk_tab), tab == Tab.WALK);
        selectTab(findViewById(R.id.diet_tab), tab == Tab.DIET);
        selectTab(findViewById(R.id.sleep_tab), tab == Tab.SLEEP);
        if (tab == Tab.DIET) diet.refresh();
        if (tab == Tab.SLEEP) sleep.refresh();
    }

    private void selectTab(Button tab, boolean selected) {
        tab.setSelected(selected);
        tab.setTextColor(getColor(selected ? R.color.background : R.color.muted));
        tab.setBackgroundResource(selected ? R.drawable.start_button : android.R.drawable.list_selector_background);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        state.putString(SELECTED_TAB, selectedTab.name());
        super.onSaveInstanceState(state);
    }

    @Override protected void onStart() {
        super.onStart();
        store.preferences.registerOnSharedPreferenceChangeListener(changes);
        IntentFilter filter = new IntentFilter(Intent.ACTION_DATE_CHANGED);
        filter.addAction(Intent.ACTION_TIME_CHANGED);
        filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        filter.addAction(TrackingService.STATE_CHANGED);
        ContextCompat.registerReceiver(this, dateChanges, filter, ContextCompat.RECEIVER_NOT_EXPORTED);
    }

    @Override protected void onResume() {
        super.onResume();
        if (selectedTab == Tab.DIET) diet.refresh();
        sleep.refresh();
        if (supportsSteps && TrackingService.motionAllowed(this)
                && (store.enabled() || Build.VERSION.SDK_INT >= 29)) {
            beginTracking(false);
        }
        render();
    }

    @Override protected void onStop() {
        unregisterReceiver(dateChanges);
        store.preferences.unregisterOnSharedPreferenceChangeListener(changes);
        super.onStop();
    }

    private void render() {
        int total = store.stepsToday();
        Locale locale = getResources().getConfiguration().getLocales().get(0);
        boolean miles = "US".equals(locale.getCountry()) || "GB".equals(locale.getCountry());
        NumberFormat decimals = NumberFormat.getNumberInstance(locale);
        decimals.setMinimumFractionDigits(2);
        decimals.setMaximumFractionDigits(2);
        SpannableStringBuilder reading = new SpannableStringBuilder(decimals.format(WalkStore.distance(total, miles)));
        int unitStart = reading.length();
        reading.append(' ').append(getString(miles ? R.string.miles : R.string.kilometers));
        reading.setSpan(new RelativeSizeSpan(0.29f), unitStart, reading.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        reading.setSpan(new TypefaceSpan("sans-serif-medium"), unitStart, reading.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        reading.setSpan(new ForegroundColorSpan(getColor(R.color.accent)), unitStart, reading.length(),
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        distance.setText(reading);
        steps.setText(getResources().getQuantityString(R.plurals.steps, total,
                NumberFormat.getIntegerInstance(locale).format(total)));
        stepHistory.update();
        message.setText(store.message(getString(R.string.get_up)));

        boolean motionAllowed = TrackingService.motionAllowed(this);
        TrackingService.State state = TrackingService.state();
        boolean running = state == TrackingService.State.RUNNING && motionAllowed;
        boolean starting = state == TrackingService.State.STARTING && motionAllowed;
        tracking.setVisibility(supportsSteps && !running && !starting ? View.VISIBLE : View.GONE);
        tracking.setText(!motionAllowed ? R.string.allow_activity : store.trackingFailed()
                ? R.string.retry_tracking : R.string.start_tracking);
        notifications.setVisibility(running && !WalkNotifications.messagesEnabled(this) ? View.VISIBLE : View.GONE);
        if (!supportsSteps) status.setText(R.string.sensor_missing);
        else if (running) status.setText(R.string.tracking_active);
        else if (starting) status.setText(R.string.tracking_starting);
        else if (!motionAllowed) status.setText(R.string.tracking_permission_hint);
        else status.setText(R.string.tracking_failed);
        status.setVisibility(!supportsSteps || running || starting || !motionAllowed || store.trackingFailed()
                ? View.VISIBLE : View.GONE);
    }

    private boolean needsActivitySettings() {
        return !TrackingService.motionAllowed(this) && store.preferences.getBoolean(ASKED_MOTION, false)
                && !shouldShowRequestPermissionRationale(Manifest.permission.ACTIVITY_RECOGNITION);
    }

    private void enableTracking() {
        if (needsActivitySettings()) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", getPackageName(), null)));
            return;
        }

        ArrayList<String> permissions = new ArrayList<>();
        if (!TrackingService.motionAllowed(this)) {
            permissions.add(Manifest.permission.ACTIVITY_RECOGNITION);
            store.preferences.edit().putBoolean(ASKED_MOTION, true).apply();
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            permissions.add(Manifest.permission.POST_NOTIFICATIONS);
        }
        if (permissions.isEmpty()) {
            beginTracking(true);
            render();
        }
        else requestPermissions(permissions.toArray(new String[0]), SETUP_PERMISSIONS);
    }

    @Override public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (sleep.onPermissionsResult(requestCode)) return;
        if (requestCode == SETUP_PERMISSIONS && TrackingService.motionAllowed(this)) beginTracking(true);
        render();
    }

    private void beginTracking(boolean announce) {
        store.enableTracking();
        TrackingService.start(this, announce);
    }

    private void openNotificationSettings() {
        if (Build.VERSION.SDK_INT >= 33 && shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS)) {
            requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS }, NOTIFICATIONS_PERMISSION);
            return;
        }
        Intent settings = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        if (getSystemService(NotificationManager.class).areNotificationsEnabled()) {
            settings.setAction(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_CHANNEL_ID, WalkNotifications.MESSAGES_CHANNEL);
        }
        startActivity(settings);
    }
}
