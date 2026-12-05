package com.eyeguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.eyeguard.app.data.Distance;

import java.util.Locale;

/** Small helpers to build clean screens in code. */
public final class Ui {
    public static final int BG = 0xFFF4F7F6, CARD = Color.WHITE, INK = 0xFF15302B, MUTED = 0xFF5F7470,
            ACCENT = 0xFF0F8A75, ACCENT_SOFT = 0xFFE0F2EE, DANGER = 0xFFC62828, WARN_SOFT = 0xFFFFF3E0;

    public interface FloatSink { void set(float v); }

    private Ui() {}

    public static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    public static LinearLayout page(Activity a, LinearLayout[] outBody) {
        ScrollView sv = new ScrollView(a);
        sv.setBackgroundColor(BG);
        sv.setFillViewport(true);
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(LinearLayout.VERTICAL);
        int p = dp(a, 16);
        body.setPadding(p, dp(a, 28), p, dp(a, 32));
        sv.addView(body);
        a.setContentView(sv);
        a.getWindow().setStatusBarColor(BG);
        a.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        outBody[0] = body;
        return body;
    }

    public static LinearLayout card(Context c, LinearLayout parent) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD);
        g.setCornerRadius(dp(c, 18));
        g.setStroke(dp(c, 1), 0xFFE3EAE8);
        l.setBackground(g);
        int p = dp(c, 16);
        l.setPadding(p, p, p, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = dp(c, 12);
        parent.addView(l, lp);
        return l;
    }

    public static TextView text(Context c, ViewGroup parent, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        t.setLineSpacing(0, 1.15f);
        if (parent != null) parent.addView(t);
        return t;
    }

    public static TextView title(Context c, ViewGroup parent, String s) {
        TextView t = text(c, parent, s, 17, INK, true);
        t.setPadding(0, 0, 0, dp(c, 6));
        return t;
    }

    public static TextView note(Context c, ViewGroup parent, String s) {
        return text(c, parent, s, 13.5f, MUTED, false);
    }

    public static Button button(Context c, ViewGroup parent, String s, boolean primary, View.OnClickListener l) {
        Button b = new Button(c);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        b.setTextColor(primary ? Color.WHITE : ACCENT);
        GradientDrawable g = new GradientDrawable();
        g.setColor(primary ? ACCENT : ACCENT_SOFT);
        g.setCornerRadius(dp(c, 14));
        b.setBackground(g);
        b.setStateListAnimator(null);
        b.setOnClickListener(l);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 50));
        lp.topMargin = dp(c, 8);
        if (parent != null) parent.addView(b, lp);
        return b;
    }

    public static void tint(Button b, int bg, int fg) {
        ((GradientDrawable) b.getBackground()).setColor(bg);
        b.setTextColor(fg);
    }

    public static String ft(float v) {
        return String.format(Locale.US, "%.1f", v);
    }

    /** "−  1.5 ft (46 cm)  +" control; tapping the value lets you type any number like 1.8 or 2.5. */
    public static View feetStepper(final Activity a, ViewGroup parent, float initial, final FloatSink sink) {
        final float[] val = {initial};
        LinearLayout row = new LinearLayout(a);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        final TextView value = text(a, null, "", 18, INK, true);
        value.setGravity(Gravity.CENTER);
        Runnable refresh = () -> value.setText(Distance.format(val[0]));
        refresh.run();
        Button minus = button(a, null, "−", false, v -> { val[0] = clamp(val[0] - 0.1f); refresh.run(); sink.set(val[0]); });
        Button plus = button(a, null, "+", false, v -> { val[0] = clamp(val[0] + 0.1f); refresh.run(); sink.set(val[0]); });
        minus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        plus.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        value.setOnClickListener(v -> askNumber(a, "Safe distance in feet", "e.g. 1, 1.8, 2.5", val[0], x -> {
            val[0] = clamp(x);
            refresh.run();
            sink.set(val[0]);
        }));
        row.addView(minus, new LinearLayout.LayoutParams(dp(a, 56), dp(a, 50)));
        row.addView(value, new LinearLayout.LayoutParams(0, dp(a, 50), 1));
        row.addView(plus, new LinearLayout.LayoutParams(dp(a, 56), dp(a, 50)));
        parent.addView(row);
        note(a, parent, "Tap the number to type an exact value.").setGravity(Gravity.CENTER);
        return row;
    }

    private static float clamp(float v) {
        v = Math.round(v * 10) / 10f;
        return Math.max(0.3f, Math.min(6f, v));
    }

    public static void askNumber(Activity a, String title, String hint, float initial, FloatSink sink) {
        final EditText e = new EditText(a);
        e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        e.setHint(hint);
        e.setText(ft(initial));
        e.setSelectAllOnFocus(true);
        FrameWrap w = new FrameWrap(a, e);
        new AlertDialog.Builder(a).setTitle(title).setView(w)
                .setPositiveButton("OK", (d, which) -> {
                    try { sink.set(Float.parseFloat(e.getText().toString().trim().replace(',', '.'))); } catch (Exception ignored) {}
                })
                .setNegativeButton("Cancel", null).show();
    }

    public static void askText(Activity a, String title, String initial, boolean pin, java.util.function.Consumer<String> sink) {
        final EditText e = new EditText(a);
        if (pin) e.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        e.setText(initial);
        new AlertDialog.Builder(a).setTitle(title).setView(new FrameWrap(a, e))
                .setPositiveButton("OK", (d, w) -> sink.accept(e.getText().toString().trim()))
                .setNegativeButton("Cancel", null).show();
    }

    /** Pads a dialog's input field. */
    static final class FrameWrap extends LinearLayout {
        FrameWrap(Context c, View v) {
            super(c);
            int p = dp(c, 20);
            setPadding(p, dp(c, 8), p, 0);
            addView(v, new LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }
    }

    public static View divider(Context c, ViewGroup parent) {
        View v = new View(c);
        v.setBackgroundColor(0xFFE8EEEC);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1));
        lp.topMargin = dp(c, 10);
        lp.bottomMargin = dp(c, 10);
        parent.addView(v, lp);
        return v;
    }
}
