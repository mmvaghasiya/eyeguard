package com.eyeguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import java.util.Locale;

/** Design system: calm teal "safe" palette, rounded cards, big friendly controls. */
public final class Ui {
    public static final int BG = 0xFFF2F5F7, CARD = Color.WHITE, INK = 0xFF102A2E, MUTED = 0xFF5D7177, LINE = 0xFFE6ECEE,
            PRIMARY = 0xFF0E7C66, PRIMARY_DARK = 0xFF0A5C4C, PRIMARY_SOFT = 0xFFDFF3EC,
            WARN = 0xFFB26A00, WARN_SOFT = 0xFFFFF3E0, DANGER = 0xFFD13C3C, DANGER_SOFT = 0xFFFDECEC,
            BLUE_SOFT = 0xFFE5F0FF, PURPLE_SOFT = 0xFFEFE8FF, PINK_SOFT = 0xFFFFE8EF;
    private static final int[] AVATARS = {0xFF0E7C66, 0xFF3B6FE0, 0xFF8E59D8, 0xFFE0567A, 0xFFE58A1F, 0xFF1F9AB0};

    public interface FloatSink { void set(float v); }
    public interface IntSink { void set(int v); }
    public interface TextSink { void set(String v); }

    private Ui() {}

    public static int dp(Context c, float v) { return Math.round(v * c.getResources().getDisplayMetrics().density); }

    // ---------------------------------------------------------------- page structure

    /** Scrollable page with an optional back arrow, a big title and a subtitle. Returns the body. */
    public static LinearLayout screen(final Activity a, String title, String subtitle, boolean back) {
        ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 18);
        body.setPadding(p, dp(a, back ? 10 : 26), p, dp(a, 40));
        sv.addView(body);
        // Android 15+ draws apps edge to edge: keep content clear of the status and navigation bars.
        FrameLayout root = new FrameLayout(a);
        root.setBackgroundColor(BG);
        root.setFitsSystemWindows(true);
        root.addView(sv);
        L.init(a);
        L.applyDirection(root);
        a.setContentView(root);
        lightBars(a, BG);
        if (back) {
            TextView b = text(a, body, "‹  Back", 16, PRIMARY, true);
            b.setPadding(0, dp(a, 10), dp(a, 20), dp(a, 10));
            b.setOnClickListener(v -> a.finish());
        }
        if (title != null) {
            TextView t = text(a, body, title, 28, INK, true);
            t.setPadding(0, dp(a, back ? 4 : 0), 0, dp(a, 2));
        }
        if (subtitle != null) {
            TextView s = text(a, body, subtitle, 15, MUTED, false);
            s.setPadding(0, 0, 0, dp(a, 16));
        }
        return body;
    }

    @SuppressWarnings("deprecation")
    public static void lightBars(Activity a, int color) {
        a.getWindow().setStatusBarColor(color);
        a.getWindow().setNavigationBarColor(color);
        a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
    }

    public static GradientDrawable round(int color, float radiusPx) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radiusPx);
        return g;
    }

    public static LinearLayout card(Context c, ViewGroup parent) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(round(CARD, dp(c, 22)));
        l.setElevation(dp(c, 1.5f));
        int p = dp(c, 18);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 14);
        parent.addView(l, lp);
        return l;
    }

    /** Small grey heading above a group of cards. */
    public static TextView section(Context c, ViewGroup parent, String s) {
        final String info = Info.TEXT.get(s);
        if (info == null || parent == null) {
            TextView t = text(c, parent, s.toUpperCase(Locale.US), 12.5f, MUTED, true);
            t.setLetterSpacing(0.08f);
            t.setPadding(dp(c, 6), dp(c, 10), 0, dp(c, 8));
            return t;
        }
        // title with an ⓘ that explains what the section is for
        android.widget.LinearLayout row = new android.widget.LinearLayout(c);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
        parent.addView(row);
        TextView t = text(c, row, L.t(s).toUpperCase(), 12.5f, MUTED, true);
        t.setLetterSpacing(0.08f);
        t.setPadding(dp(c, 6), dp(c, 10), 0, dp(c, 8));
        TextView i = text(c, row, "ⓘ", 17, PRIMARY, true);
        i.setPadding(dp(c, 10), dp(c, 6), dp(c, 10), dp(c, 4));
        i.setContentDescription(L.t("What is this?"));
        View.OnClickListener show = v -> new android.app.AlertDialog.Builder(c).setTitle(L.t(s)).setMessage(L.t(info))
                .setPositiveButton(L.t("OK"), null).show();
        i.setOnClickListener(show);
        t.setOnClickListener(show);
        return t;
    }

    public static TextView text(Context c, ViewGroup parent, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(L.t(s));
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        t.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        t.setLineSpacing(0, 1.15f);
        if (parent != null) parent.addView(t);
        return t;
    }

    public static TextView title(Context c, ViewGroup parent, String s) {
        TextView t = text(c, parent, s, 17.5f, INK, true);
        t.setPadding(0, 0, 0, dp(c, 4));
        return t;
    }

    public static TextView note(Context c, ViewGroup parent, String s) { return text(c, parent, s, 14, MUTED, false); }

    public static View space(Context c, ViewGroup parent, int dpH) {
        View v = new View(c);
        parent.addView(v, new LinearLayout.LayoutParams(1, dp(c, dpH)));
        return v;
    }

    public static View divider(Context c, ViewGroup parent) {
        View v = new View(c);
        v.setBackgroundColor(LINE);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1));
        lp.topMargin = dp(c, 12);
        lp.bottomMargin = dp(c, 12);
        parent.addView(v, lp);
        return v;
    }

    // ---------------------------------------------------------------- buttons & icons

    public static TextView button(Context c, ViewGroup parent, String s, boolean primary, View.OnClickListener l) {
        return button(c, parent, s, primary ? PRIMARY : PRIMARY_SOFT, primary ? Color.WHITE : PRIMARY_DARK, l);
    }

    public static TextView button(Context c, ViewGroup parent, String s, int bg, int fg, View.OnClickListener l) {
        TextView b = text(c, null, s, 16, fg, true);
        b.setGravity(Gravity.CENTER);
        b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22000000), round(bg, dp(c, 16)), null));
        b.setPadding(dp(c, 16), 0, dp(c, 16), 0);
        b.setOnClickListener(l);
        b.setClickable(true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 54));
        lp.topMargin = dp(c, 10);
        if (parent != null) parent.addView(b, lp);
        return b;
    }

    /** Emoji inside a soft coloured circle. */
    public static TextView icon(Context c, String emoji, int bg, int sizeDp) {
        TextView t = new TextView(c);
        t.setText(emoji);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeDp * 0.45f);
        t.setGravity(Gravity.CENTER);
        GradientDrawable g = new GradientDrawable();
        g.setShape(GradientDrawable.OVAL);
        g.setColor(bg);
        t.setBackground(g);
        t.setLayoutParams(new LinearLayout.LayoutParams(dp(c, sizeDp), dp(c, sizeDp)));
        return t;
    }

    public static TextView avatar(Context c, String name, int sizeDp) {
        String initial = name == null || name.trim().isEmpty() ? "?" : name.trim().substring(0, 1).toUpperCase(Locale.ROOT);
        int col = AVATARS[Math.abs((name == null ? 0 : name.hashCode())) % AVATARS.length];
        TextView t = icon(c, initial, col, sizeDp);
        t.setTextColor(Color.WHITE);
        t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    /** Tappable row: icon, title + subtitle, and an optional view on the right (default: chevron). */
    public static LinearLayout row(Context c, ViewGroup parent, View icon, String title, String sub, View trailing, View.OnClickListener l) {
        LinearLayout r = new LinearLayout(c);
        r.setOrientation(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(0, dp(c, 8), 0, dp(c, 8));
        if (icon != null) {
            r.addView(icon);
            ((LinearLayout.LayoutParams) icon.getLayoutParams()).rightMargin = dp(c, 14);
        }
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        text(c, texts, title, 16, INK, true);
        if (sub != null && !sub.isEmpty()) text(c, texts, sub, 13.5f, MUTED, false);
        r.addView(texts, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        if (trailing == null && l != null) trailing = text(c, null, "›", 26, 0xFFA9B6BA, false);
        if (trailing != null) r.addView(trailing);
        if (l != null) {
            r.setOnClickListener(l);
            r.setBackground(new RippleDrawable(ColorStateList.valueOf(0x14000000), null, round(Color.WHITE, dp(c, 12))));
        }
        parent.addView(r);
        return r;
    }

    public static Switch toggle(Context c, boolean on, android.widget.CompoundButton.OnCheckedChangeListener l) {
        Switch s = new Switch(c);
        s.setChecked(on);
        s.setThumbTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{PRIMARY, 0xFFF5F5F5}));
        s.setTrackTintList(new ColorStateList(new int[][]{{android.R.attr.state_checked}, {}}, new int[]{0xFF7CC9B6, 0xFFC9D2D5}));
        s.setOnCheckedChangeListener(l);
        return s;
    }

    public static Switch switchRow(Context c, ViewGroup parent, String emoji, int iconBg, String title, String sub, boolean on,
                                   android.widget.CompoundButton.OnCheckedChangeListener l) {
        Switch s = toggle(c, on, l);
        row(c, parent, emoji == null ? null : icon(c, emoji, iconBg, 40), title, sub, s, v -> s.toggle());
        return s;
    }

    /** Row of pill choices; exactly one selected. */
    public static void choices(final Context c, ViewGroup parent, String[] labels, int selected, final IntSink sink) {
        HorizontalScrollView hs = new HorizontalScrollView(c);
        hs.setHorizontalScrollBarEnabled(false);
        final LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        hs.addView(row);
        final TextView[] pills = new TextView[labels.length];
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView p = text(c, null, labels[i], 14.5f, INK, true);
            p.setGravity(Gravity.CENTER);
            p.setPadding(dp(c, 16), 0, dp(c, 16), 0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(c, 42));
            lp.rightMargin = dp(c, 8);
            row.addView(p, lp);
            pills[i] = p;
            p.setOnClickListener(v -> {
                for (int k = 0; k < pills.length; k++) stylePill(c, pills[k], k == idx);
                sink.set(idx);
            });
            stylePill(c, p, i == selected);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, 6);
        lp.bottomMargin = dp(c, 6);
        parent.addView(hs, lp);
    }

    private static void stylePill(Context c, TextView p, boolean on) {
        GradientDrawable g = round(on ? PRIMARY : Color.WHITE, dp(c, 21));
        if (!on) g.setStroke(dp(c, 1), 0xFFD5DEE0);
        p.setBackground(g);
        p.setTextColor(on ? Color.WHITE : INK);
    }

    /** Vertical list of big option cards with a title and a line of explanation; one selected. */
    public static void options(final Context c, ViewGroup parent, String[][] items, int selected, final IntSink sink) {
        final LinearLayout[] boxes = new LinearLayout[items.length];
        for (int i = 0; i < items.length; i++) {
            final int idx = i;
            LinearLayout b = new LinearLayout(c);
            b.setOrientation(LinearLayout.HORIZONTAL);
            b.setGravity(Gravity.CENTER_VERTICAL);
            int p = dp(c, 14);
            b.setPadding(p, p, p, p);
            b.addView(icon(c, items[i][0], PRIMARY_SOFT, 40));
            ((LinearLayout.LayoutParams) b.getChildAt(0).getLayoutParams()).rightMargin = dp(c, 12);
            LinearLayout t = new LinearLayout(c);
            t.setOrientation(LinearLayout.VERTICAL);
            text(c, t, items[i][1], 15.5f, INK, true);
            if (items[i].length > 2) text(c, t, items[i][2], 13, MUTED, false);
            b.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(c, 8);
            parent.addView(b, lp);
            boxes[i] = b;
            b.setOnClickListener(v -> {
                for (int k = 0; k < boxes.length; k++) styleOption(c, boxes[k], k == idx);
                sink.set(idx);
            });
            styleOption(c, b, i == selected);
        }
    }

    private static void styleOption(Context c, LinearLayout b, boolean on) {
        GradientDrawable g = round(on ? 0xFFF1FAF7 : Color.WHITE, dp(c, 16));
        g.setStroke(dp(c, on ? 2 : 1), on ? PRIMARY : 0xFFDCE4E6);
        b.setBackground(g);
    }

    // ---------------------------------------------------------------- distance control

    public static String ft(float v) { return String.format(Locale.US, "%.1f", v); }

    /** Big distance read-out with a slider and − / + buttons; tap the number to type any value. */
    public static void distanceControl(final Activity a, ViewGroup parent, float initial, final FloatSink sink) {
        final float[] val = {initial};
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER_HORIZONTAL);
        box.setBackground(round(0xFFF4FAF8, dp(a, 18)));
        box.setPadding(dp(a, 12), dp(a, 14), dp(a, 12), dp(a, 10));
        parent.addView(box);

        LinearLayout top = new LinearLayout(a);
        top.setGravity(Gravity.CENTER_VERTICAL);
        final TextView big = text(a, null, "", 40, PRIMARY_DARK, true);
        big.setGravity(Gravity.CENTER);
        final TextView cm = text(a, null, "", 14, MUTED, false);
        cm.setGravity(Gravity.CENTER);
        LinearLayout mid = new LinearLayout(a);
        mid.setOrientation(LinearLayout.VERTICAL);
        mid.setGravity(Gravity.CENTER);
        mid.addView(big);
        mid.addView(cm);
        final SeekBar bar = new SeekBar(a);
        bar.setMax(55); // 0.5 .. 6.0 ft
        bar.setProgressTintList(ColorStateList.valueOf(PRIMARY));
        bar.setThumbTintList(ColorStateList.valueOf(PRIMARY));
        final Runnable refresh = () -> {
            big.setText(ft(val[0]) + " " + L.t("ft"));
            cm.setText(Math.round(val[0] * 30.48f) + " cm  ·  " + L.t("tap to type"));
            bar.setProgress(Math.round((val[0] - 0.5f) * 10));
        };
        TextView minus = roundButton(a, "−", v -> { val[0] = clamp(val[0] - 0.1f); refresh.run(); sink.set(val[0]); });
        TextView plus = roundButton(a, "+", v -> { val[0] = clamp(val[0] + 0.1f); refresh.run(); sink.set(val[0]); });
        top.addView(minus);
        top.addView(mid, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        top.addView(plus);
        box.addView(top, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(bar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(a, 40)));
        bar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean user) {
                if (!user) return;
                val[0] = clamp(0.5f + p / 10f);
                big.setText(ft(val[0]) + " ft");
                cm.setText(Math.round(val[0] * 30.48f) + " cm  ·  " + L.t("tap to type"));
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) { sink.set(val[0]); }
        });
        mid.setOnClickListener(v -> askNumber(a, "Safe distance (feet)", "e.g. 1, 1.8 or 2.5", val[0], x -> {
            val[0] = clamp(x);
            refresh.run();
            sink.set(val[0]);
        }));
        refresh.run();
    }

    private static TextView roundButton(Context c, String s, View.OnClickListener l) {
        TextView t = icon(c, s, Color.WHITE, 52);
        t.setTextColor(PRIMARY_DARK);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 26);
        t.setElevation(dp(c, 2));
        t.setOnClickListener(l);
        return t;
    }

    private static float clamp(float v) {
        v = Math.round(v * 10) / 10f;
        return Math.max(0.5f, Math.min(6f, v));
    }

    // ---------------------------------------------------------------- dialogs

    public static void askNumber(Activity a, String title, String hint, float initial, FloatSink sink) {
        final EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setHint(L.t(hint));
        e.setText(ft(initial));
        e.setSelectAllOnFocus(true);
        new AlertDialog.Builder(a).setTitle(L.t(title)).setView(pad(a, e))
                .setPositiveButton(L.t("OK"), (d, w) -> {
                    try { sink.set(Float.parseFloat(e.getText().toString().trim().replace(',', '.'))); } catch (Exception ignored) {}
                })
                .setNegativeButton(L.t("Cancel"), null).show();
    }

    public static void askText(Activity a, String title, String initial, boolean pin, TextSink sink) {
        final EditText e = new EditText(a);
        if (pin) e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        else e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        e.setText(initial);
        e.setSelectAllOnFocus(true);
        AlertDialog d = new AlertDialog.Builder(a).setTitle(L.t(title)).setView(pad(a, e))
                .setPositiveButton(L.t("OK"), (dd, w) -> sink.set(e.getText().toString().trim()))
                .setNegativeButton(L.t("Cancel"), null).create();
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
    }

    private static View pad(Context c, View v) {
        FrameLayout f = new FrameLayout(c);
        int p = dp(c, 22);
        f.setPadding(p, dp(c, 8), p, 0);
        f.addView(v);
        return f;
    }
}
