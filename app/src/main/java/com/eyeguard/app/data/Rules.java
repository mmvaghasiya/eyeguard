package com.eyeguard.app.data;

import org.json.JSONObject;

/** What happens for one person (or for everyone else): distance, action and eye breaks. */
public final class Rules {
    public static final int DARK = 0, LOCK = 1, DARK_THEN_LOCK = 2, SOUND = 3, VOICE = 4, SILENT = 5;

    public boolean blocksScreen() { return action <= DARK_THEN_LOCK; }

    public boolean enabled = true;
    /** Minimum allowed distance in feet. */
    public float limitFt = 1.5f;
    public int action = DARK;
    public int lockDelaySec = 5;
    public boolean pauseMedia = true;
    /** 20-20-20 style break: after this many minutes of looking at the screen, a short forced break (0 = off). */
    public int breakEveryMin = 0;
    public int breakSec = 20;
    /** Remind to switch on a light when the room is too dark for healthy viewing. */
    public boolean darkRoom = true;
    /** Daily screen time in kids' apps, minutes (0 = no limit). Weekends can be different (0 = same as weekdays). */
    public int dailyLimitMin = 0;
    public int weekendLimitMin = 0;

    public JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        o.put("on", enabled);
        o.put("limit", limitFt);
        o.put("action", action);
        o.put("lockDelay", lockDelaySec);
        o.put("pause", pauseMedia);
        o.put("breakEvery", breakEveryMin);
        o.put("breakSec", breakSec);
        o.put("dark", darkRoom);
        o.put("daily", dailyLimitMin);
        o.put("weekend", weekendLimitMin);
        return o;
    }

    public static Rules fromJson(JSONObject o, Rules def) {
        Rules r = new Rules();
        if (o == null) o = new JSONObject();
        r.enabled = o.optBoolean("on", def.enabled);
        r.limitFt = (float) o.optDouble("limit", def.limitFt);
        r.action = o.optInt("action", def.action);
        r.lockDelaySec = o.optInt("lockDelay", def.lockDelaySec);
        r.pauseMedia = o.optBoolean("pause", def.pauseMedia);
        r.breakEveryMin = o.optInt("breakEvery", def.breakEveryMin);
        r.breakSec = o.optInt("breakSec", def.breakSec);
        r.darkRoom = o.optBoolean("dark", def.darkRoom);
        r.dailyLimitMin = o.optInt("daily", 0);
        r.weekendLimitMin = o.optInt("weekend", 0);
        return r;
    }

    public String summary() {
        String[] names = {"darken screen", "lock phone", "darken, then lock", "beep", "voice warning", "silent (log only)"};
        String a = com.eyeguard.app.L.t(names[Math.max(0, Math.min(names.length - 1, action))]);
        String s = (enabled ? "" : com.eyeguard.app.L.t("OFF") + " · ") + String.format(java.util.Locale.US, "%.1f ", limitFt)
                + com.eyeguard.app.L.t("ft") + " · " + a;
        if (breakEveryMin > 0) s += " · " + com.eyeguard.app.L.f("break every %d min", breakEveryMin);
        return s;
    }
}
