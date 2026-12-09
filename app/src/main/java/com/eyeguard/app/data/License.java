package com.eyeguard.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import java.util.Locale;

/**
 * Free trial and paid plans. One licence belongs to one phone (identified by this app's device ID).
 * While {@link #PAYMENTS_LIVE} is false (Razorpay not connected yet) everything stays free.
 */
public final class License {
    /** Switch on once the Razorpay licence server is running. */
    public static final boolean PAYMENTS_LIVE = false;
    public static final int TRIAL_DAYS = 14;
    private static final long DAY = 24L * 3600 * 1000;

    public static final class Plan {
        public final String id, name, price, perMonth;
        public final int months;
        Plan(String id, String name, int months, String price, String perMonth) {
            this.id = id; this.name = name; this.months = months; this.price = price; this.perMonth = perMonth;
        }
    }

    public static final Plan[] PLANS = {
            new Plan("m1", "1 month", 1, "₹25", "₹25 / month"),
            new Plan("m3", "3 months", 3, "₹65", "₹22 / month"),
            new Plan("m6", "6 months", 6, "₹115", "₹19 / month"),
            new Plan("m12", "1 year", 12, "₹199", "₹17 / month · best value"),
    };

    private License() {}

    private static SharedPreferences sp(Context c) {
        return c.getApplicationContext().getSharedPreferences("eyeguard_license", Context.MODE_PRIVATE);
    }

    /** Trial clock: starts at first use; never runs backwards if the phone's date is changed. */
    private static long usedMs(Context c) {
        SharedPreferences sp = sp(c);
        long now = System.currentTimeMillis();
        long start = sp.getLong("trialStart", 0);
        long maxSeen = Math.max(now, sp.getLong("maxSeen", 0));
        if (start == 0) { start = now; sp.edit().putLong("trialStart", start).apply(); }
        sp.edit().putLong("maxSeen", maxSeen).apply();
        return Math.max(0, maxSeen - start);
    }

    public static int trialDaysLeft(Context c) {
        long left = TRIAL_DAYS * DAY - usedMs(c);
        return left <= 0 ? 0 : (int) ((left + DAY - 1) / DAY);
    }

    /** Paid until (ms since epoch), 0 = not paid. Written by the licence server check. */
    public static long paidUntil(Context c) { return sp(c).getLong("paidUntil", 0); }

    public static boolean paid(Context c) { return paidUntil(c) > System.currentTimeMillis(); }

    /** May protection run? */
    public static boolean allowed(Context c) {
        return !PAYMENTS_LIVE || paid(c) || trialDaysLeft(c) > 0;
    }

    public static String statusLine(Context c) {
        if (paid(c)) return com.eyeguard.app.L.t("Premium active until") + " " + java.text.DateFormat.getDateInstance().format(new java.util.Date(paidUntil(c)));
        int d = trialDaysLeft(c);
        if (!PAYMENTS_LIVE) return d > 0 ? com.eyeguard.app.L.f("Free trial · %d days left (early access: free)", d) : com.eyeguard.app.L.t("Early access · free for now");
        return d > 0 ? com.eyeguard.app.L.f("Free trial · %d days left", d) : com.eyeguard.app.L.t("Trial ended · choose a plan");
    }

    /** Short ID shown to the parent; a licence is tied to this phone. */
    public static String deviceId(Context c) {
        String id = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID);
        if (id == null) id = "unknown";
        String up = id.toUpperCase(Locale.US);
        return up.length() >= 12 ? up.substring(0, 4) + "-" + up.substring(4, 8) + "-" + up.substring(8, 12) : up;
    }
}
