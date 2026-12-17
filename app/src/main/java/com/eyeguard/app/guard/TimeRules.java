package com.eyeguard.app.guard;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.eyeguard.app.L;
import com.eyeguard.app.Ui;
import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Rules;
import com.eyeguard.app.data.Stats;
import com.eyeguard.app.data.Store;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

/**
 * Bedtime and daily screen time, the simple way:
 * - time is counted while one of the kids' apps is open with the screen on, for the child the camera last
 *   recognised (or the only child, or "everyone else");
 * - 5 minutes before the limit a short note, at the limit a "Time's up" screen over kids' apps;
 * - at bedtime the same screen with a moon; phone calls, home screen and Eye Safe Kids itself always work;
 * - a parent can give more time with the PIN (or from their own phone when linked).
 * Runs on the main thread, called from the protection loop about once a second.
 */
public final class TimeRules {
    public interface WhoSource { String current(); }

    /** Opens the parent "Pause protection" screen (set by the protection service). */
    Runnable askPause;

    private final Context c;
    private final Store st;
    private final WindowManager wm;
    private final SharedPreferences sp;
    private View view;
    private String shownKey;
    private TextView dots, status;
    private LinearLayout grantRow;
    private final StringBuilder pin = new StringBuilder();
    private long lastTick;
    private String lastWho;

    public TimeRules(Context c, Store st) {
        this.c = c;
        this.st = st;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
        sp = c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE);
    }

    boolean showing() { return view != null; }

    // ------------------------------------------------------------------ rules

    static String today() { return new SimpleDateFormat("yyyyMMdd", Locale.US).format(new Date()); }

    private static boolean weekend() {
        int d = Calendar.getInstance().get(Calendar.DAY_OF_WEEK);
        return d == Calendar.SATURDAY || d == Calendar.SUNDAY;
    }

    /** Today's limit in minutes for this person (0 = no limit). */
    public static int limitMin(Rules r) {
        if (r == null || r.dailyLimitMin <= 0) return 0;
        return weekend() && r.weekendLimitMin > 0 ? r.weekendLimitMin : r.dailyLimitMin;
    }

    public static long extraMin(Context c, String who) {
        return c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE).getLong("extra_" + today() + "_" + who, 0);
    }

    /** Minutes left today, or -1 when there is no limit. */
    public static long minutesLeft(Context c, Store st, String who) {
        Rules r = rules(st, who);
        int lim = limitMin(r);
        if (lim <= 0 || c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE).getBoolean("nolimit_" + today() + "_" + who, false)) return -1;
        long used = st.stats.get(who)[3] / 60000;
        return Math.max(0, lim + extraMin(c, who) - used);
    }

    static Rules rules(Store st, String who) {
        Person p = st.find(who);
        return p != null ? p.rules : st.everyone;
    }

    /** Minutes since midnight. */
    private static int nowMin() {
        Calendar k = Calendar.getInstance();
        return k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE);
    }

    /** True during bedtime (handles times past midnight), unless a parent allowed more time tonight. */
    public static boolean bedtimeNow(Context c, Store st) {
        if (!st.bedtimeOn || st.bedStartMin == st.bedEndMin) return false;
        int n = nowMin(), s = st.bedStartMin, e = st.bedEndMin;
        boolean in = s < e ? (n >= s && n < e) : (n >= s || n < e);
        if (!in) return false;
        long until = c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE).getLong("bedAllowUntil", 0);
        return System.currentTimeMillis() >= until;
    }

    private String homePkg = "", dialerPkg = "";
    private long systemAppsAt;

    /** Phone, home screen, messages for emergencies and Eye Safe Kids are never blocked. */
    private boolean alwaysAllowed(String pkg) {
        if (pkg == null || pkg.isEmpty() || pkg.equals(c.getPackageName())) return true;
        if (pkg.contains("dialer") || pkg.contains("telecom") || pkg.contains("incallui") || pkg.equals("com.android.systemui")
                || pkg.contains("launcher") || pkg.equals("com.android.settings") || pkg.endsWith(".settings")
                || pkg.contains("deskclock") || pkg.contains("clockpackage") || pkg.endsWith(".clock") || pkg.endsWith(".alarm")) return true;
        long now = System.currentTimeMillis();
        if (now - systemAppsAt > 10 * 60_000L) {   // looked up every 10 minutes, not every second
            systemAppsAt = now;
            try {
                android.content.pm.ResolveInfo home = c.getPackageManager().resolveActivity(
                        new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0);
                homePkg = home != null ? home.activityInfo.packageName : "";
                android.telecom.TelecomManager tm = (android.telecom.TelecomManager) c.getSystemService(Context.TELECOM_SERVICE);
                dialerPkg = tm != null && tm.getDefaultDialerPackage() != null ? tm.getDefaultDialerPackage() : "";
            } catch (Exception ignored) {}
        }
        return pkg.equals(homePkg) || pkg.equals(dialerPkg);
    }

    /** Is this an app the rules apply to? Kids' apps when "chosen apps only", otherwise every app. */
    private boolean kidsApp(String pkg) {
        if (alwaysAllowed(pkg)) return false;
        return !st.onlyChosenApps || st.apps.contains(pkg);
    }

    // ------------------------------------------------------------------ loop

    /**
     * Called about once a second while the screen is on. {@code pkg} is the app in front ("" if unknown).
     * Returns true while a bedtime / time's-up screen is up.
     */
    boolean tick(java.util.List<String> onScreen, WhoSource whoSource, boolean parentInFront) {
        long now = System.currentTimeMillis();
        long dt = lastTick == 0 ? 0 : Math.min(5000, Math.max(0, now - lastTick));
        lastTick = now;
        String day = today();
        if (!day.equals(cleanedDay)) { cleanedDay = day; dropOldDays(day); }
        // any kids' app on screen counts, also in split screen, a pop-up window or picture-in-picture
        boolean kids = false;
        for (String pkg : onScreen) if (kidsApp(pkg)) { kids = true; break; }
        if (!kids || parentInFront) { hide(); return false; }

        String who = whoSource.current();
        lastWho = who;
        if (view == null) st.stats.screenMs(who, dt);   // time behind the block screen doesn't count

        if (st.remotePause) { show("pause", who); return true; }
        if (bedtimeNow(c, st)) { show("bed", who); return true; }
        long left = minutesLeft(c, st, who);
        if (left == 0) { show("time", who); return true; }
        if (left > 0 && left <= 5) {
            String k = "warn5_" + today() + "_" + who;
            if (!sp.getBoolean(k, false)) {
                sp.edit().putBoolean(k, true).apply();
                Person p = st.find(who);
                Toast.makeText(c, p != null ? L.f("%s: 5 minutes of screen time left today", p.name)
                        : L.t("5 minutes of screen time left today"), Toast.LENGTH_LONG).show();
            }
        }
        hide();
        return false;
    }

    private String cleanedDay;

    /** Extra minutes, "no limit today" and the 5-minute notes are kept per day: older days are removed. */
    private void dropOldDays(String day) {
        try {
            SharedPreferences.Editor ed = null;
            for (String k : sp.getAll().keySet())
                if ((k.startsWith("extra_") || k.startsWith("nolimit_") || k.startsWith("warn5_")) && !k.contains("_" + day + "_")) {
                    if (ed == null) ed = sp.edit();
                    ed.remove(k);
                }
            if (ed != null) ed.apply();
        } catch (Exception ignored) {}
    }

    /** Screen off / phone locked. */
    void pause() { lastTick = 0; hide(); }

    // ------------------------------------------------------------------ parent actions (PIN here, or the parent's phone)

    public static void addMinutes(Context c, String who, int min) {
        SharedPreferences s = c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE);
        String k = "extra_" + today() + "_" + who;
        s.edit().putLong(k, s.getLong(k, 0) + min).apply();
    }

    public static void noLimitToday(Context c, String who) {
        c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE).edit().putBoolean("nolimit_" + today() + "_" + who, true).apply();
    }

    public static void allowBedtimeFor(Context c, int min) {
        long until = min < 0 ? endOfBedtime(c) : System.currentTimeMillis() + min * 60000L;
        c.getSharedPreferences("eyeguard", Context.MODE_PRIVATE).edit().putLong("bedAllowUntil", until).apply();
    }

    /** Wall-clock time when the current (or next) bedtime ends. */
    private static long endOfBedtime(Context c) {
        Store st = Store.get(c);
        Calendar k = Calendar.getInstance();
        int n = k.get(Calendar.HOUR_OF_DAY) * 60 + k.get(Calendar.MINUTE);
        k.set(Calendar.HOUR_OF_DAY, st.bedEndMin / 60);
        k.set(Calendar.MINUTE, st.bedEndMin % 60);
        k.set(Calendar.SECOND, 0);
        if (n >= st.bedEndMin) k.add(Calendar.DAY_OF_MONTH, 1);
        return k.getTimeInMillis();
    }

    // ------------------------------------------------------------------ block screen

    private void show(String kind, String who) {
        String key = kind + "|" + who;
        if (key.equals(shownKey) && view != null) return;
        hide();
        shownKey = key;
        pin.setLength(0);
        Person p = st.find(who);
        boolean bed = kind.equals("bed"), paused = kind.equals("pause");

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(bed ? 0xFF0A1030 : 0xFF0B1A1C);
        int pad = Ui.dp(c, 28);
        box.setPadding(pad, pad, pad, pad);

        text(box, paused ? "⏸️" : bed ? "🌙" : "⏰", 58, Color.WHITE, false);
        text(box, paused ? L.t("Paused by a parent") : bed ? L.t("Bedtime")
                : (p != null ? L.f("Time's up for today, %s", p.name) : L.t("Screen time is up for today")), 24, Color.WHITE, true);
        text(box, paused ? L.t("Kids' apps are paused for now. Calls and the home screen still work.")
                : bed ? L.t("Time to rest your eyes. See you in the morning!")
                : L.t("Great job today. Rest your eyes and play outside!"), 15, 0xFFB8CCCF, false);
        if (paused) {
            text(box, L.t("A parent can resume from their phone, or with the PIN here."), 13, 0xFF8FA7AB, false);
        }
        if (st.hasPin()) {
            text(box, L.t("Parent: enter the PIN to give more time"), 13, 0xFF8FA7AB, false);
            dots = text(box, "", 28, Color.WHITE, true);
            dots.setLetterSpacing(0.4f);
            status = text(box, "", 14, 0xFFFFB4A8, false);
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
                    int s = Ui.dp(c, 62), m = Ui.dp(c, 7);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
                    lp.setMargins(m, m, m, m);
                    b.setOnClickListener(v -> key(kk, paused ? null : bed, who));
                    row.addView(b, lp);
                }
                box.addView(row);
            }
        } else {
            text(box, L.t("Ask a parent to give more time in Eye Safe Kids"), 13, 0xFF8FA7AB, false);
        }
        grantRow = new LinearLayout(c);
        grantRow.setOrientation(LinearLayout.VERTICAL);
        grantRow.setGravity(Gravity.CENTER);
        box.addView(grantRow);
        if (st.hasPin() && askPause != null) {
            TextView pz = text(box, "⏸  " + L.t("Pause protection (parent)"), 15, 0xFF8FE3CF, false);
            pz.setOnClickListener(v -> askPause.run());
        }
        TextView home = text(box, L.t("Go to home screen"), 16, 0xFF8FE3CF, true);
        home.setPadding(0, Ui.dp(c, 16), 0, 0);
        home.setOnClickListener(v -> goHome());

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        if (Build.VERSION.SDK_INT >= 28)
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        // scrolls on small screens and in landscape, so the PIN keys are always reachable
        android.widget.ScrollView sv = new android.widget.ScrollView(c);
        sv.setFillViewport(true);
        sv.addView(box, new android.widget.FrameLayout.LayoutParams(-1, -1));
        try {
            wm.addView(sv, lp);
            view = sv;
        } catch (Exception e) {
            view = null;
            shownKey = null;
        }
    }

    /** bed: true = bedtime, false = daily limit, null = paused by a parent. */
    private void key(String k, Boolean bed, String who) {
        if (status != null) status.setText("");
        if (k.equals("⌫")) { if (pin.length() > 0) pin.setLength(pin.length() - 1); }
        else if (k.equals("✓")) { check(bed, who); return; }
        else if (pin.length() < 8) pin.append(k);
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < pin.length(); i++) d.append('•');
        if (dots != null) dots.setText(d);   // confirmed with ✓, so wrong guesses are counted
    }

    private void check(Boolean bed, String who) {
        int r = st.hasPin() ? st.tryPin(pin.toString()) : 0;
        if (r == 1) {
            pin.setLength(0);
            if (dots != null) dots.setText("");
            showGrants(bed, who);
            return;
        }
        if ((pin.length() > 0 || r < 0) && status != null) status.setText(Store.pinRefused(r));
        pin.setLength(0);
        if (dots != null) dots.setText("");
    }

    private void showGrants(Boolean bedOrNull, String who) {
        grantRow.removeAllViews();
        if (bedOrNull == null) {               // paused by a parent: the PIN resumes
            st.remotePause = false;
            st.save();
            hide();
            return;
        }
        final boolean bed = bedOrNull;
        text(grantRow, L.t("Give more time:"), 15, Color.WHITE, true);
        LinearLayout row = new LinearLayout(c);
        row.setGravity(Gravity.CENTER);
        grantRow.addView(row);
        int[] mins = {15, 30, 60};
        for (int m : mins) chip(row, L.f("+%d min", m), v -> {
            if (bed) allowBedtimeFor(c, m); else addMinutes(c, who, m);
            hide();
        });
        chip(row, bed ? L.t("Off tonight") : L.t("No limit today"), v -> {
            if (bed) allowBedtimeFor(c, -1); else noLimitToday(c, who);
            hide();
        });
    }

    private void chip(LinearLayout row, String s, View.OnClickListener l) {
        TextView b = new TextView(c);
        b.setText(s);
        b.setTextSize(14);
        b.setTextColor(Color.WHITE);
        b.setGravity(Gravity.CENTER);
        int p = Ui.dp(c, 10);
        b.setPadding(p + p / 2, p, p + p / 2, p);
        b.setBackground(Ui.round(Ui.PRIMARY, Ui.dp(c, 20)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(Ui.dp(c, 4), Ui.dp(c, 8), Ui.dp(c, 4), 0);
        b.setOnClickListener(l);
        row.addView(b, lp);
    }

    void hide() {
        if (view != null) {
            try { wm.removeView(view); } catch (Exception ignored) {}
        }
        view = null;
        shownKey = null;
        pin.setLength(0);
    }

    private void goHome() {
        try {
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {}
    }

    private TextView text(LinearLayout parent, String s, float size, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(0, Ui.dp(c, 5), 0, Ui.dp(c, 5));
        parent.addView(t);
        return t;
    }
}
