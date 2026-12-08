package com.thedynamiclinker.yhwh.health;

import android.content.SharedPreferences;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class WalkStoreTest {
    @Test public void migratesTheLastSavedDayOnceAndAccumulatesNewSteps() {
        LocalDate previousDay = LocalDate.of(2026, 1, 1);
        Map<String, Object> persisted = new HashMap<>();
        persisted.put("day", previousDay.toEpochDay());
        persisted.put("steps", 1207);
        SharedPreferences preferences = MemoryPreferences.create(persisted);

        WalkStore store = new WalkStore(preferences);
        store.addSteps(13, timestamp(previousDay));
        store.addSteps(227, timestamp(previousDay.plusDays(1)));
        WalkStore reopened = new WalkStore(preferences);
        assertEquals(List.of(new WalkStore.Day(previousDay.plusDays(1), 227), new WalkStore.Day(previousDay, 1220)),
            reopened.stepHistory());
    }

    @Test public void storesOutOfOrderSensorBatchesUnderTheirLocalDays() {
        LocalDate day = LocalDate.now();
        WalkStore store = new WalkStore(MemoryPreferences.create(new HashMap<>()));
        store.addSteps(32, timestamp(day));
        store.addSteps(17, timestamp(day.minusDays(2)));
        store.addSteps(5, timestamp(day));
        store.addSteps(0, timestamp(day.minusDays(1)));

        assertEquals(37, store.stepsToday());
        assertEquals(List.of(new WalkStore.Day(day.minusDays(2), 17),
            new WalkStore.Day(day.minusDays(1), -1), new WalkStore.Day(day, 37)), store.recentDays(day, 3));
    }

    @Test public void rotatesGetUpMessagesAcrossRestartsAndOtherReminders() {
        SharedPreferences preferences = MemoryPreferences.create(new HashMap<>());
        WalkStore store = new WalkStore(preferences);
        String[] messages = { "Get up.", "We gotta start somewhere." };

        assertEquals(messages[0], store.getUpMessage(messages));
        store.remember(messages[0], WalkingCadence.Line.GET_UP);
        assertEquals(WalkingCadence.Line.LEAVE_HOME, store.nextIdleLine());
        store.remember("Leave home.", WalkingCadence.Line.LEAVE_HOME);
        store.remember("Look at the stars.", WalkingCadence.Line.STARS);

        WalkStore reopened = new WalkStore(preferences);
        assertEquals(WalkingCadence.Line.GET_UP, reopened.nextIdleLine());
        assertEquals(messages[1], reopened.getUpMessage(messages));
        reopened.remember(messages[1], WalkingCadence.Line.GET_UP);
        assertEquals(messages[1], reopened.message(""));
        assertEquals(messages[0], reopened.getUpMessage(messages));
    }

    private static long timestamp(LocalDate day) {
        return day.atTime(12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
}
