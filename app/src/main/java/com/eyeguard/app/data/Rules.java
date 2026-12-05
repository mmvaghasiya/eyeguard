package com.eyeguard.app.data;

import org.json.JSONObject;

/** What happens for one person (or for everyone else): distance, action and eye breaks. */
public final class Rules {
    public static final int DARK = 0, LOCK = 1, DARK_THEN_LOCK = 2;

    public boolean enabled = true;
    /** Minimum allowed distance in feet. */
    public float limitFt = 1.5f;
    public int action = DARK;
    public int lockDelaySec = 5;
    public boolean pauseMedia = true;
    /** 20-20-20 style break: after this many minutes of looking at the screen, a short forced break (0 = off). */
    public int breakEveryMin = 0;
    public int breakSec = 20;

    public JSONObject toJson() throws Exception {
        JSONObject o = new JSONObject();
        o.put("on", enabled);
        o.put("limit", limitFt);
        o.put("action", action);
        o.put("lockDelay", lockDelaySec);
        o.put("pause", pauseMedia);
        o.put("breakEvery", breakEveryMin);
        o.put("breakSec", breakSec);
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
        return r;
    }

    public String summary() {
        String a = action == DARK ? "darken" : action == LOCK ? "lock" : "darken, then lock";
        String s = (enabled ? "" : "OFF · ") + String.format(java.util.Locale.US, "%.1f ft · %s", limitFt, a);
        if (breakEveryMin > 0) s += " · break every " + breakEveryMin + " min";
        return s;
    }
}
