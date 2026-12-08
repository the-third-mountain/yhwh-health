package com.thedynamiclinker.yhwh.health;

import android.content.Context;
import android.content.SharedPreferences;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

final class WalkStore {
    private static final String DAY = "day";
    private static final String STEPS = "steps";
    private static final String STEP_DAY_PREFIX = "steps.on.";
    private static final Object STEP_COUNTS = new Object();
    private static final String ENABLED = "enabled";
    private static final String FAILED = "failed";
    private static final String MESSAGE = "message";
    private static final String LEAVE_NEXT = "leave_next";
    private static final String GET_UP_COUNT = "get_up_count";
    private static final double METERS_PER_STEP = 0.75;

    record Day(LocalDate date, int steps) {
        boolean recorded() { return steps >= 0; }
    }

    final SharedPreferences preferences;

    WalkStore(Context context) {
        this(context.getSharedPreferences("walking", Context.MODE_PRIVATE));
    }

    WalkStore(SharedPreferences preferences) {
        this.preferences = preferences;
        synchronized (STEP_COUNTS) {
            if (!preferences.contains(DAY)) return;
            long oldDay = preferences.getLong(DAY, Long.MIN_VALUE);
            int oldCount = preferences.getInt(STEPS, 0);
            SharedPreferences.Editor edit = preferences.edit().remove(DAY).remove(STEPS);
            if (oldCount > 0 && oldDay >= LocalDate.MIN.toEpochDay() && oldDay <= LocalDate.MAX.toEpochDay()) {
                String key = stepKey(oldDay);
                if (!preferences.contains(key)) edit.putInt(key, oldCount);
            }
            edit.apply();
        }
    }

    int stepsToday() {
        return preferences.getInt(stepKey(LocalDate.now().toEpochDay()), 0);
    }

    List<Day> recentDays(LocalDate through, int dayCount) {
        List<Day> days = new ArrayList<>(dayCount);
        synchronized (STEP_COUNTS) {
            for (int daysAgo = dayCount - 1; daysAgo >= 0; daysAgo--) {
                LocalDate day = through.minusDays(daysAgo);
                days.add(new Day(day, preferences.getInt(stepKey(day.toEpochDay()), -1)));
            }
        }
        return days;
    }

    List<Day> stepHistory() {
        List<Day> days = new ArrayList<>();
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
            if (!entry.getKey().startsWith(STEP_DAY_PREFIX) || !(entry.getValue() instanceof Integer count)) continue;
            try {
                long day = Long.parseLong(entry.getKey().substring(STEP_DAY_PREFIX.length()));
                if (count >= 0) days.add(new Day(LocalDate.ofEpochDay(day), count));
            } catch (java.time.DateTimeException | NumberFormatException ignored) {
                // History entries from this app always use a valid epoch day.
            }
        }
        days.sort(Comparator.comparing(Day::date).reversed());
        return days;
    }

    void addSteps(int steps, long lastStepMillis) {
        if (steps <= 0) return;
        long day = Instant.ofEpochMilli(lastStepMillis).atZone(ZoneId.systemDefault())
                .toLocalDate().toEpochDay();
        String key = stepKey(day);
        synchronized (STEP_COUNTS) {
            long total = (long) preferences.getInt(key, 0) + steps;
            preferences.edit().putInt(key, (int) Math.min(Integer.MAX_VALUE, total)).apply();
        }
    }

    private static String stepKey(long day) { return STEP_DAY_PREFIX + day; }

    static double distance(int steps, boolean miles) {
        return steps * METERS_PER_STEP / (miles ? 1_609.344 : 1_000.0);
    }

    boolean enabled() {
        return preferences.getBoolean(ENABLED, false);
    }

    void enableTracking() {
        if (!enabled()) preferences.edit().putBoolean(ENABLED, true).apply();
    }

    void markTrackingFailed() {
        preferences.edit().putBoolean(FAILED, true).apply();
    }

    void clearTrackingFailed() {
        if (trackingFailed()) preferences.edit().remove(FAILED).apply();
    }

    boolean trackingFailed() {
        return preferences.getBoolean(FAILED, false);
    }

    String message(String initial) {
        return preferences.getString(MESSAGE, initial);
    }

    String getUpMessage(String[] messages) {
        return messages[Math.floorMod(preferences.getInt(GET_UP_COUNT, 0), messages.length)];
    }

    void remember(String message, WalkingCadence.Line line) {
        SharedPreferences.Editor edit = preferences.edit().putString(MESSAGE, message);
        if (line == WalkingCadence.Line.GET_UP || line == WalkingCadence.Line.LEAVE_HOME) {
            edit.putBoolean(LEAVE_NEXT, line == WalkingCadence.Line.GET_UP);
        }
        if (line == WalkingCadence.Line.GET_UP) {
            edit.putInt(GET_UP_COUNT, preferences.getInt(GET_UP_COUNT, 0) + 1);
        }
        edit.apply();
    }

    WalkingCadence.Line nextIdleLine() {
        return preferences.getBoolean(LEAVE_NEXT, false)
                ? WalkingCadence.Line.LEAVE_HOME : WalkingCadence.Line.GET_UP;
    }
}
