package com.eyeguard.app.guard;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.eyeguard.app.L;
import com.eyeguard.app.Ui;
import com.eyeguard.app.data.Store;

import java.util.Calendar;

/**
 * "Pause protection" in two quick steps, on top of everything (also over a warning):
 * 1) parent PIN, 2) how long (15 min … until tomorrow morning). Only offered when a parent PIN is set,
 * so a child can't use it. Eye warnings, bedtime and screen time stop for that time; App Lock stays on.
 */
final class PauseOverlay {
    /** onlyPkg: "" = everything, else pause only while that app is on screen. */
    interface Done { void paused(long untilMs, String onlyPkg); }

    private static final int[] MINUTES = {15, 30, 60, 120, 240};

    private final Context c;
    private final Store st;
    private final WindowManager wm;
    private View view;
    private final StringBuilder pin = new StringBuilder();
    private TextView dots, msg;
    private LinearLayout body;
    private int wrong;
    private long lockedUntil;

    PauseOverlay(Context c, Store st) {
        this.c = c;
        this.st = st;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }

    boolean showing() { return view != null; }

    private String appPkg = "", appName = "";
    private boolean onlyApp;

    /** appPkg/appName: the app on screen when the parent asked (offered as "only this app"), or "". */
    void show(String appPkg, String appName, Done done) {
        if (view != null || !st.hasPin()) return;
        this.appPkg = appPkg == null ? "" : appPkg;
        this.appName = appName == null ? "" : appName;
        onlyApp = !this.appPkg.isEmpty();
        pin.setLength(0);
        LinearLayout root = new LinearLayout(c);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(0xF20B1A1C);
        int pad = Ui.dp(c, 24);
        root.setPadding(pad, pad, pad, pad);
        root.setOnTouchListener((v, e) -> true);
        body = new LinearLayout(c);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        ScrollView sv = new ScrollView(c);
        sv.setFillViewport(true);
        sv.addView(body);
        root.addView(sv, new LinearLayout.LayoutParams(-1, -1));
        pinStep(done);

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT);
        if (Build.VERSION.SDK_INT >= 28)
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        try {
            wm.addView(root, lp);
            view = root;
        } catch (Exception e) {
            view = null;
        }
    }

    void hide() {
        if (view != null) try { wm.removeView(view); } catch (Exception ignored) {}
        view = null;
        pin.setLength(0);
    }

    // ------------------------------------------------------------------ step 1: PIN
    private void pinStep(Done done) {
        body.removeAllViews();
        text("⏸️", 48, Color.WHITE, false);
        text(L.t("Pause protection"), 24, Color.WHITE, true);
        text(L.t("Enter the parent PIN, then tap ✓"), 15, 0xFFB8CCCF, false);
        dots = text("", 30, Color.WHITE, true);
        dots.setLetterSpacing(0.4f);
        msg = text("", 14, 0xFFFFB4A8, false);
        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "✓"};
        for (int r = 0; r < 4; r++) {
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER);
            for (int k = 0; k < 3; k++) {
                final String kk = keys[r * 3 + k];
                TextView b = new TextView(c);
                b.setText(kk);
                b.setTextSize(22);
                b.setTextColor(Color.WHITE);
                b.setGravity(Gravity.CENTER);
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.OVAL);
                bg.setColor(kk.equals("✓") ? Ui.PRIMARY : 0x22FFFFFF);
                b.setBackground(bg);
                int s = Ui.dp(c, 64), m = Ui.dp(c, 7);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
                lp.setMargins(m, m, m, m);
                b.setOnClickListener(v -> key(kk, done));
                row.addView(b, lp);
            }
            body.addView(row);
        }
        TextView cancel = text(L.t("Cancel"), 16, 0xFF8FE3CF, true);
        cancel.setPadding(0, Ui.dp(c, 18), 0, Ui.dp(c, 8));
        cancel.setOnClickListener(v -> hide());
    }

    private void key(String k, Done done) {
        if (SystemClock.elapsedRealtime() < lockedUntil) {
            msg.setText(L.t("Too many wrong tries. Wait a moment."));
            return;
        }
        msg.setText("");
        if (k.equals("⌫")) { if (pin.length() > 0) pin.setLength(pin.length() - 1); }
        else if (k.equals("✓")) { check(done, true); return; }
        else if (pin.length() < 8) pin.append(k);
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < pin.length(); i++) d.append('•');
        dots.setText(d);   // the parent confirms with ✓
    }

    private void check(Done done, boolean pressedOk) {
        if (st.checkPin(pin.toString())) {
            wrong = 0;
            pin.setLength(0);
            timeStep(done);
            return;
        }
        if (pressedOk || pin.length() >= 8) {
            if (++wrong >= 5) { lockedUntil = SystemClock.elapsedRealtime() + 30_000; wrong = 0; }
            msg.setText(L.t("Wrong PIN"));
            pin.setLength(0);
            dots.setText("");
        }
    }

    // ------------------------------------------------------------------ step 2: how long
    private void timeStep(Done done) {
        body.removeAllViews();
        text("⏸️", 48, Color.WHITE, false);
        text(L.t("Pause for how long?"), 24, Color.WHITE, true);
        if (!appPkg.isEmpty()) {
            // what to pause: just this app (default) or everything
            LinearLayout seg = new LinearLayout(c);
            seg.setGravity(Gravity.CENTER);
            seg.setPadding(0, Ui.dp(c, 8), 0, Ui.dp(c, 4));
            body.addView(seg);
            segButton(seg, L.f("Only %s", appName), onlyApp, () -> { onlyApp = true; timeStep(done); });
            segButton(seg, L.t("Everything"), !onlyApp, () -> { onlyApp = false; timeStep(done); });
        }
        text(onlyApp ? L.f("Warnings stop in %s only. Other apps stay protected.", appName)
                : L.t("Warnings, bedtime and screen time stop. App Lock stays on."), 14, 0xFFB8CCCF, false);
        for (int m : MINUTES) {
            String label = m < 60 ? L.f("%d minutes", m) : m == 60 ? L.t("1 hour") : L.f("%d hours", m / 60);
            button(label, () -> finish(done, System.currentTimeMillis() + m * 60_000L));
        }
        button(L.t("Until tomorrow morning"), () -> finish(done, tomorrowMorning()));
        TextView cancel = text(L.t("Cancel"), 16, 0xFF8FE3CF, true);
        cancel.setPadding(0, Ui.dp(c, 14), 0, Ui.dp(c, 8));
        cancel.setOnClickListener(v -> hide());
    }

    private void finish(Done done, long until) {
        String only = onlyApp ? appPkg : "";
        hide();
        done.paused(until, only);
    }

    private void segButton(LinearLayout row, String s, boolean on, Runnable r) {
        TextView b = new TextView(c);
        b.setText(s);
        b.setTextSize(15);
        b.setTextColor(on ? Color.WHITE : 0xFFB8CCCF);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(on ? android.graphics.Typeface.DEFAULT_BOLD : android.graphics.Typeface.DEFAULT);
        int p = Ui.dp(c, 10);
        b.setPadding(p + p, p, p + p, p);
        b.setBackground(Ui.round(on ? Ui.PRIMARY : 0x22FFFFFF, Ui.dp(c, 20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(Ui.dp(c, 4), 0, Ui.dp(c, 4), 0);
        b.setOnClickListener(v -> r.run());
        row.addView(b, lp);
    }

    /** 6 am tomorrow (or today, if it is before 6 am now). */
    static long tomorrowMorning() {
        Calendar k = Calendar.getInstance();
        boolean early = k.get(Calendar.HOUR_OF_DAY) < 6;
        k.set(Calendar.HOUR_OF_DAY, 6);
        k.set(Calendar.MINUTE, 0);
        k.set(Calendar.SECOND, 0);
        k.set(Calendar.MILLISECOND, 0);
        if (!early) k.add(Calendar.DAY_OF_MONTH, 1);
        return k.getTimeInMillis();
    }

    private void button(String s, Runnable r) {
        TextView b = new TextView(c);
        b.setText(s);
        b.setTextSize(18);
        b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER);
        b.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        int p = Ui.dp(c, 14);
        b.setPadding(p, p, p, p);
        b.setBackground(Ui.round(0x33FFFFFF, Ui.dp(c, 16)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(Ui.dp(c, 280), -2);
        lp.topMargin = Ui.dp(c, 10);
        b.setOnClickListener(v -> r.run());
        body.addView(b, lp);
    }

    private TextView text(String s, float size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(0, Ui.dp(c, 4), 0, Ui.dp(c, 4));
        body.addView(t, new LinearLayout.LayoutParams(-1, -2));
        return t;
    }
}
