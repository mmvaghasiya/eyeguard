package com.eyeguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.eyeguard.app.data.Cloud;
import com.eyeguard.app.data.Store;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Family link: a parent's phone sees each linked child phone (today's screen time per child) and can
 * give more time, change the daily limit and bedtime, or pause kids' apps. The child phone gets the
 * change within a couple of minutes. Linking: the parent's phone shows a 6-digit code, the child's
 * phone enters it. No accounts or passwords.
 */
public final class FamilyActivity extends Activity {
    private static final int[] LIMITS = {0, 30, 60, 90, 120, 180};
    private final Handler h = new Handler(Looper.getMainLooper());
    private JSONArray kids;
    private String error;
    private boolean loading;

    private final Runnable refresh = new Runnable() {
        @Override public void run() {
            if (Cloud.isParentPhone(FamilyActivity.this)) load();
            h.postDelayed(this, 30_000);
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (!Store.get(this).parentActive()) { finish(); }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (isFinishing()) return;
        build();
        Cloud.maybeSync(this, 0, () -> { build(); h.removeCallbacks(refresh); h.post(refresh); });
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacks(refresh);
    }

    private void load() {
        loading = true;
        Cloud.postAsync(this, "family/list", null, (r, e) -> {
            loading = false;
            error = e;
            if (r != null) kids = r.optJSONArray("kids");
            build();
        });
    }

    private void build() {
        LinearLayout body = Ui.screen(this, "Family link", "Manage a child's phone from your phone", true);
        if (Cloud.isChildPhone(this)) childPhone(body);
        else if (Cloud.isParentPhone(this)) parentPhone(body);
        else choose(body);
    }

    // ------------------------------------------------------------------ not linked yet
    private void choose(LinearLayout body) {
        LinearLayout c = Ui.card(this, body);
        Ui.note(this, c, "Install Eye Safe Kids on your own phone too. Then you can see your child's screen time and give more time, change limits and bedtime, or pause kids' apps from anywhere.");
        Ui.section(this, body, "Which phone is this?");
        LinearLayout a = Ui.card(this, body);
        Ui.row(this, a, Ui.icon(this, "👨‍👩‍👧", Ui.PRIMARY_SOFT, 48), "This is a parent's phone",
                "Get a code to link your child's phone", null, v -> newCode());
        Ui.divider(this, a);
        Ui.row(this, a, Ui.icon(this, "🧒", Ui.BLUE_SOFT, 48), "This is my child's phone",
                "Enter the code shown on the parent's phone", null, v -> join());
    }

    private void newCode() {
        Cloud.postAsync(this, "family/code", null, (r, e) -> {
            if (e != null) { alert(e); return; }
            String code = r.optString("code");
            TextView t = new TextView(this);
            t.setText(code.substring(0, 3) + " " + code.substring(3));
            t.setTextSize(38);
            t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            t.setGravity(Gravity.CENTER);
            t.setTextColor(Ui.PRIMARY_DARK);
            t.setPadding(0, Ui.dp(this, 16), 0, 0);
            new AlertDialog.Builder(this).setTitle(L.t("Link code"))
                    .setMessage(L.f("On your child's phone: Eye Safe Kids → Settings → Family link → \"This is my child's phone\", and enter this code. It works for %d minutes.", r.optInt("minutes", 30)))
                    .setView(t)
                    .setPositiveButton(L.t("Done"), (d, w) -> { Cloud.maybeSync(this, 0, this::build); load(); })
                    .show();
            Cloud.maybeSync(this, 0, this::build);
        });
    }

    private void join() {
        Ui.askText(this, "Code from the parent's phone", "", true, code -> {
            String name = android.os.Build.MODEL;
            Store st = Store.get(this);
            for (com.eyeguard.app.data.Person p : st.people) if (!p.parent) { name = L.f("%s's phone", p.name); break; }
            JSONObject x = new JSONObject();
            try { x.put("code", code); x.put("name", name); } catch (Exception ignored) {}
            Cloud.postAsync(this, "family/join", x, (r, e) -> {
                if (e != null) { alert(e); return; }
                Toast.makeText(this, L.t("Linked to the parent's phone ✓"), Toast.LENGTH_LONG).show();
                build();
            });
        });
    }

    // ------------------------------------------------------------------ child phone
    private void childPhone(LinearLayout body) {
        LinearLayout c = Ui.card(this, body);
        Ui.row(this, c, Ui.icon(this, "✅", Ui.PRIMARY_SOFT, 48), "Linked to a parent's phone",
                "The parent can see today's screen time and change limits, bedtime and pause from their phone.", null, null);
        Ui.note(this, c, "Shared with the parent's phone: children's first names, limits and minutes used today. Never photos, faces or what is watched.");
        Ui.button(this, body, "Unlink this phone", Ui.DANGER_SOFT, Ui.DANGER, v ->
                new AlertDialog.Builder(this).setMessage(L.t("Unlink this phone from the parent's phone?"))
                        .setPositiveButton(L.t("Unlink"), (d, w) -> Cloud.postAsync(this, "family/leave", null, (r, e) -> {
                            if (e != null) alert(e); else build();
                        }))
                        .setNegativeButton(L.t("Cancel"), null).show());
    }

    // ------------------------------------------------------------------ parent phone
    private void parentPhone(LinearLayout body) {
        if (kids == null) {
            Ui.note(this, body, loading ? "Loading…" : error != null ? error : "Loading…");
            if (!loading && kids == null) load();
        } else if (kids.length() == 0) {
            LinearLayout c = Ui.card(this, body);
            Ui.note(this, c, "No child phone linked yet. Tap below to get a code, then enter it on your child's phone.");
        }
        if (kids != null) for (int i = 0; i < kids.length(); i++) kidPhone(body, kids.optJSONObject(i));
        Ui.button(this, body, "+  Link a child's phone", true, v -> newCode());
        if (error != null && kids != null) Ui.note(this, body, error);
    }

    private void kidPhone(LinearLayout body, JSONObject k) {
        final String child = k.optString("id");
        JSONObject state = k.optJSONObject("state");
        long seen = k.optLong("lastSeen");
        Ui.section(this, body, k.optString("name"));
        LinearLayout c = Ui.card(this, body);
        String sub = seen > 0 ? L.f("Last seen %s", DateUtils.getRelativeTimeSpanString(seen, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
                : L.t("Not seen yet");
        if (k.optInt("pending") > 0) sub += " · " + L.t("changes on the way");
        Ui.row(this, c, Ui.icon(this, "📱", Ui.BLUE_SOFT, 44), k.optString("model", "Phone"), sub, null,
                v -> new AlertDialog.Builder(this).setTitle(k.optString("name"))
                        .setItems(new String[]{L.t("Rename"), L.t("Remove from family")}, (d, w) -> {
                            if (w == 0) Ui.askText(this, "Name", k.optString("name"), false, n -> cmd(child, "rename", "name", n));
                            else new AlertDialog.Builder(this).setMessage(L.t("Remove this phone from your family?"))
                                    .setPositiveButton(L.t("Remove"), (dd, ww) -> {
                                        JSONObject x = new JSONObject();
                                        try { x.put("child", child); } catch (Exception ignored) {}
                                        Cloud.postAsync(this, "family/leave", x, (r, e) -> { if (e != null) alert(e); load(); });
                                    }).setNegativeButton(L.t("Cancel"), null).show();
                        }).show());
        if (state == null) { Ui.note(this, c, "Waiting for the child's phone to check in (open Eye Safe Kids on it once)."); return; }

        JSONArray list = state.optJSONArray("kids");
        if (list != null) for (int i = 0; i < list.length(); i++) {
            JSONObject kid = list.optJSONObject(i);
            Ui.divider(this, c);
            final String pid = kid.optString("id");
            int daily = kid.optInt("daily"), used = kid.optInt("used");
            long left = kid.optLong("left", -1);
            String line = daily > 0 ? L.f("%1$d min today · %2$d min left", used, Math.max(0, left)) : L.f("%d min today · no limit", used);
            if (kid.optInt("close") > 0) line += "\n" + L.f("%d too-close warnings today", kid.optInt("close"));
            Ui.row(this, c, Ui.avatar(this, kid.optString("name"), 44), kid.optString("name"), line, null, null);
            LinearLayout row = new LinearLayout(this);
            row.setGravity(Gravity.CENTER);
            chip(row, "+15 min", () -> cmd(child, "addTime", "pid", pid, "min", 15));
            chip(row, "+30 min", () -> cmd(child, "addTime", "pid", pid, "min", 30));
            chip(row, daily > 0 ? L.f("Limit %s", fmt(daily)) : L.t("Set limit"), () -> pickLimit(child, pid, daily, kid.optInt("weekend")));
            c.addView(row);
        }
        Ui.divider(this, c);
        JSONObject bed = state.optJSONObject("bed");
        boolean bedOn = bed != null && bed.optBoolean("on");
        int bs = bed == null ? 1290 : bed.optInt("start", 1290), be = bed == null ? 390 : bed.optInt("end", 390);
        Ui.row(this, c, Ui.icon(this, "🌙", Ui.PURPLE_SOFT, 40), "Bedtime",
                bedOn ? hhmm(bs) + " – " + hhmm(be) : L.t("Off"), null, v -> pickBedtime(child, bedOn, bs, be));
        boolean paused = state.optBoolean("paused");
        Ui.row(this, c, Ui.icon(this, paused ? "▶️" : "⏸️", Ui.WARN_SOFT, 40), paused ? "Resume kids' apps" : "Pause kids' apps now",
                paused ? L.t("Kids' apps are paused") : L.t("Blocks kids' apps until you resume"), null,
                v -> cmd(child, "pause", "on", !paused));
        if (!state.optBoolean("protecting", true))
            Ui.note(this, c, "⚠ Protection is not active on this phone (plan ended or switched off).");
    }

    private void pickLimit(String child, String pid, int daily, int weekend) {
        String[] lb = new String[LIMITS.length];
        for (int i = 0; i < LIMITS.length; i++) lb[i] = LIMITS[i] == 0 ? L.t("No limit") : fmt(LIMITS[i]);
        new AlertDialog.Builder(this).setTitle(L.t("Daily screen time"))
                .setItems(lb, (d, w) -> {
                    int plus = weekend > 0 && daily > 0 ? weekend - daily : 0;
                    int nd = LIMITS[w];
                    cmd(child, "setLimit", "pid", pid, "daily", nd, "weekend", nd > 0 && plus > 0 ? nd + plus : 0);
                })
                .setNeutralButton(L.t("No limit today only"), (d, w) -> cmd(child, "noLimitToday", "pid", pid))
                .show();
    }

    private void pickBedtime(String child, boolean on, int start, int end) {
        String[] items = {on ? L.t("Turn bedtime off") : L.t("Turn bedtime on"), L.t("Change start time"), L.t("Change end time"), L.t("Allow 30 more minutes tonight")};
        new AlertDialog.Builder(this).setTitle(L.t("Bedtime")).setItems(items, (d, w) -> {
            if (w == 0) cmd(child, "setBedtime", "on", !on, "start", start, "end", end);
            else if (w == 1 || w == 2) {
                int m = w == 1 ? start : end;
                new android.app.TimePickerDialog(this, (tp, hh, mm) -> cmd(child, "setBedtime", "on", true,
                        "start", w == 1 ? hh * 60 + mm : start, "end", w == 2 ? hh * 60 + mm : end), m / 60, m % 60,
                        android.text.format.DateFormat.is24HourFormat(this)).show();
            } else cmd(child, "bedAllow", "min", 30);
        }).show();
    }

    private void cmd(String child, String type, Object... kv) {
        JSONObject x = new JSONObject(), c = new JSONObject(), a = new JSONObject();
        try {
            for (int i = 0; i + 1 < kv.length; i += 2) a.put((String) kv[i], kv[i + 1]);
            c.put("type", type);
            c.put("args", a);
            x.put("child", child);
            x.put("cmd", c);
        } catch (Exception ignored) {}
        Cloud.postAsync(this, "family/cmd", x, (r, e) -> {
            if (e != null) { alert(e); return; }
            Toast.makeText(this, L.t("Sent ✓ The child's phone updates within about 2 minutes."), Toast.LENGTH_LONG).show();
            load();
        });
    }

    private void chip(LinearLayout row, String s, Runnable r) {
        TextView b = new TextView(this);
        b.setText(L.t(s));
        b.setTextSize(14);
        b.setTextColor(Ui.PRIMARY_DARK);
        b.setGravity(Gravity.CENTER);
        int p = Ui.dp(this, 9);
        b.setPadding(p + p / 2, p, p + p / 2, p);
        b.setBackground(Ui.round(Ui.PRIMARY_SOFT, Ui.dp(this, 18)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMargins(Ui.dp(this, 4), Ui.dp(this, 6), Ui.dp(this, 4), Ui.dp(this, 4));
        b.setOnClickListener(v -> r.run());
        row.addView(b, lp);
    }

    private static String fmt(int min) {
        return min % 60 == 0 ? L.f("%d h", min / 60) : min > 60 ? L.f("%d h %d min", min / 60, min % 60) : L.f("%d min", min);
    }

    private String hhmm(int m) {
        java.util.Calendar k = java.util.Calendar.getInstance();
        k.set(java.util.Calendar.HOUR_OF_DAY, m / 60);
        k.set(java.util.Calendar.MINUTE, m % 60);
        return android.text.format.DateFormat.getTimeFormat(this).format(k.getTime());
    }

    private void alert(String msg) {
        new AlertDialog.Builder(this).setMessage(L.t(msg)).setPositiveButton(L.t("OK"), null).show();
    }
}
