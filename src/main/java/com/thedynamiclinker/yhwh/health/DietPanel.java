package com.thedynamiclinker.yhwh.health;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.NumberFormat;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.StringJoiner;
import java.util.stream.Collectors;

final class DietPanel extends ScrollView {
    private record Seed(String key, int label) {}

    // Keep both existing preference keys so earlier totals remain on their original dates.
    private static final Seed[] SEEDS = {
        new Seed("eaten", R.string.diet_tasting),
        new Seed("gotten", R.string.diet_seed_swap),
        new Seed("third_seed", R.string.diet_third_seed),
        new Seed("back_bed", R.string.diet_back_bed),
        new Seed("deep_sowing", R.string.diet_deep_sowing),
        new Seed("solo_sowing", R.string.diet_solo_sowing)
    };

    private final SharedPreferences entries;
    private final LinearLayout history;
    private final List<Counter> counters = new ArrayList<>();
    private final NumberFormat number;
    private final DateTimeFormatter date;

    DietPanel(Context context) {
        super(context);
        entries = context.getSharedPreferences("diet", Context.MODE_PRIVATE);
        var locale = getResources().getConfiguration().getLocales().get(0);
        number = NumberFormat.getIntegerInstance(locale);
        date = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale);
        setFillViewport(true);

        LinearLayout page = column();
        page.setPadding(dp(20), dp(22), dp(20), dp(22));
        LayoutParams pageLayout = new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL);
        addView(page, pageLayout);
        addOnLayoutChangeListener((view, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom) -> {
            int width = Math.min(dp(528), right - left);
            if (width > 0 && pageLayout.width != width) {
                pageLayout.width = width;
                page.setLayoutParams(pageLayout);
            }
        });

        page.addView(heading(R.string.diet_tab, 24));
        LinearLayout message = card();
        message.addView(text(R.string.yhwh, 12, R.color.accent));
        TextView quote = text(R.string.diet_quote, 19, R.color.text);
        quote.setPadding(0, dp(6), 0, 0);
        message.addView(quote);
        page.addView(message, spaced(16));

        LinearLayout totals = card();
        totals.addView(heading(R.string.diet_title, 19));
        totals.addView(text(R.string.diet_today, 14, R.color.muted));
        for (Seed seed : SEEDS) counters.add(new Counter(seed, totals));
        page.addView(totals, spaced(12));

        history = card();
        page.addView(history, spaced(12));
        refresh();
    }

    void refresh() {
        long today = LocalDate.now().toEpochDay();
        for (Counter counter : counters) counter.refresh(today);
        history.removeAllViews();
        history.addView(heading(R.string.diet_history, 18));
        List<Long> days = entries.getAll().keySet().stream()
            .map(DietPanel::entryDay)
            .filter(Objects::nonNull)
            .distinct()
            .sorted(Comparator.reverseOrder())
            .limit(14)
            .collect(Collectors.toList());
        if (days.isEmpty()) {
            history.addView(text(R.string.diet_history_empty, 14, R.color.muted), spaced(8));
            return;
        }
        for (long day : days) {
            StringJoiner dailyCounts = new StringJoiner(" · ");
            for (Seed seed : SEEDS) {
                int value = count(seed.key(), day);
                if (value > 0) dailyCounts.add(countLabel(seed, value));
            }
            if (dailyCounts.length() == 0) continue;
            TextView row = text(0, 14, R.color.text);
            row.setText(date.format(LocalDate.ofEpochDay(day)) + "\n" + dailyCounts);
            history.addView(row, spaced(10));
        }
    }

    private static Long entryDay(String key) {
        int separator = key.indexOf('.');
        if (separator < 0) return null;
        String category = key.substring(0, separator);
        if (Arrays.stream(SEEDS).noneMatch(seed -> seed.key().equals(category))) return null;
        try {
            long day = Long.parseLong(key.substring(separator + 1));
            LocalDate.ofEpochDay(day);
            return day;
        } catch (NumberFormatException | DateTimeException invalid) {
            return null;
        }
    }

    private int count(String key, long day) {
        return entries.getInt(key + "." + day, 0);
    }

    private String countLabel(Seed seed, int value) {
        return getContext().getString(R.string.diet_count, getContext().getString(seed.label()), number.format(value));
    }

    private final class Counter {
        private final Seed seed;
        private final TextView amount;
        private final Button minus;

        Counter(Seed seed, LinearLayout parent) {
            this.seed = seed;
            LinearLayout row = new LinearLayout(getContext());
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(text(seed.label(), 16, R.color.text), new LinearLayout.LayoutParams(0, -2, 1));
            String group = getContext().getString(seed.label());
            minus = action("−", R.string.diet_subtract, group, -1);
            row.addView(minus, new LinearLayout.LayoutParams(dp(48), dp(48)));
            amount = text(0, 17, R.color.accent);
            amount.setGravity(Gravity.CENTER);
            amount.setMinWidth(dp(40));
            amount.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
            row.addView(amount, new LinearLayout.LayoutParams(-2, -2));
            row.addView(action("+", R.string.diet_add, group, 1), new LinearLayout.LayoutParams(dp(48), dp(48)));
            parent.addView(row, spaced(4));
        }

        Button action(String glyph, int description, String group, int increment) {
            Button button = new Button(getContext(), null, android.R.attr.borderlessButtonStyle);
            button.setText(glyph);
            button.setTextSize(23);
            button.setTextColor(getContext().getColor(R.color.accent));
            button.setPadding(0, 0, 0, 0);
            button.setContentDescription(getContext().getString(description, group));
            button.setOnClickListener(view -> {
                long today = LocalDate.now().toEpochDay();
                int value = (int) Math.min(Integer.MAX_VALUE,
                    Math.max(0L, (long) count(seed.key(), today) + increment));
                SharedPreferences.Editor edit = entries.edit();
                String preference = seed.key() + "." + today;
                if (value == 0) edit.remove(preference);
                else edit.putInt(preference, value);
                edit.apply();
                DietPanel.this.refresh();
            });
            return button;
        }

        void refresh(long day) {
            int value = count(seed.key(), day);
            amount.setText(number.format(value));
            amount.setContentDescription(countLabel(seed, value));
            minus.setEnabled(value > 0);
            minus.setAlpha(value > 0 ? 1f : 0.45f);
        }
    }

    private LinearLayout column() {
        LinearLayout box = new LinearLayout(getContext());
        box.setOrientation(LinearLayout.VERTICAL);
        return box;
    }

    private LinearLayout card() {
        LinearLayout card = column();
        card.setBackgroundResource(R.drawable.message_panel);
        card.setPadding(dp(16), dp(12), dp(16), dp(12));
        return card;
    }

    private LinearLayout.LayoutParams spaced(int top) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.topMargin = dp(top);
        return params;
    }

    private TextView heading(int label, int size) {
        TextView heading = text(label, size, R.color.text);
        heading.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        if (android.os.Build.VERSION.SDK_INT >= 28) heading.setAccessibilityHeading(true);
        return heading;
    }

    private TextView text(int label, int size, int color) {
        TextView view = new TextView(getContext());
        if (label != 0) view.setText(label);
        view.setTextSize(size);
        view.setTextColor(getContext().getColor(color));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
