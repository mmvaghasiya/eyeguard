package com.eyeguard.app.data;

import android.content.Context;
import android.content.SharedPreferences;
import android.provider.Settings;

import java.util.Locale;

/**
 * Free trial and paid plans. One licence belongs to one phone (identified by this app's device ID).
 * The server decides (see Cloud); while payments are switched off there, everything stays free.
 */
public final class License {
    /** Switch on once the Razorpay licence server is running. */
    public static final int TRIAL_DAYS = 30;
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

    private static final long DAY_MS = DAY;

    /** The server's licence answer, or null before the first contact. */
    private static org.json.JSONObject lic(Context c) { return Cloud.licence(c); }

    public static boolean paymentsLive(Context c) {
        org.json.JSONObject l = lic(c);
        return l != null && l.optBoolean("paymentsLive");
    }

    public static int trialDaysLeft(Context c) {
        org.json.JSONObject l = lic(c);
        return l == null ? TRIAL_DAYS : l.optInt("trialDaysLeft", TRIAL_DAYS);
    }

    /** Paid until (ms since epoch), 0 = not paid. */
    public static long paidUntil(Context c) {
        org.json.JSONObject l = lic(c);
        return l != null && "paid".equals(l.optString("kind")) ? l.optLong("until") : 0;
    }

    public static boolean paid(Context c) { return paidUntil(c) > System.currentTimeMillis(); }

    /**
     * May protection run? Yes while payments are off, during the trial, paid or free days, and for a few
     * days more when the phone is offline (so a child can't stop it by switching the internet off, and a
     * parent isn't cut off by a missed check). The server decides; this only reads its last answer.
     */
    public static boolean allowed(Context c) {
        org.json.JSONObject l = lic(c);
        if (l == null || !l.optBoolean("paymentsLive")) return true;
        if (l.optBoolean("banned")) return false;
        if (l.optBoolean("active")) {
            long until = l.optLong("until");
            return until == 0 || System.currentTimeMillis() < until + l.optInt("graceDays", 3) * DAY_MS;
        }
        return false;
    }

    public static String statusLine(Context c) {
        org.json.JSONObject l = lic(c);
        java.text.DateFormat df = java.text.DateFormat.getDateInstance();
        if (l == null || !l.optBoolean("paymentsLive"))
            return com.eyeguard.app.L.f("Early access · free for now · %d days free after launch", trialDaysLeft(c));
        String kind = l.optString("kind");
        String until = df.format(new java.util.Date(l.optLong("until")));
        switch (kind) {
            case "paid": return com.eyeguard.app.L.t("Premium active until") + " " + until;
            case "bonus": return com.eyeguard.app.L.f("Free until %s", until);
            case "trial": return com.eyeguard.app.L.f("Free trial · %d days left", l.optInt("trialDaysLeft"));
            default: return com.eyeguard.app.L.t("Trial ended · choose a plan");
        }
    }

    /** Short ID shown to the parent; a licence is tied to this phone. */
    public static String deviceId(Context c) {
        String id = Settings.Secure.getString(c.getContentResolver(), Settings.Secure.ANDROID_ID);
        if (id == null) id = "unknown";
        String up = id.toUpperCase(Locale.US);
        return up.length() >= 12 ? up.substring(0, 4) + "-" + up.substring(4, 8) + "-" + up.substring(8, 12) : up;
    }
}
