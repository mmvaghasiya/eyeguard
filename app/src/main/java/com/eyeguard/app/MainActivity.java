package com.eyeguard.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.eyeguard.app.data.License;
import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Stats;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.guard.GuardService;

/** Home: protection status, today's numbers, children and "everyone else". Parent PIN guards changes. */
public final class MainActivity extends Activity {
    private Store st;
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView statusLine;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        st = Store.get(this);
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (i != null && i.getData() != null && "eyesafekids".equals(i.getData().getScheme()))
            com.eyeguard.app.data.Cloud.maybeSync(this, 0, () -> {
                build();
                android.widget.Toast.makeText(this, L.t("Thank you! Your plan is active."), android.widget.Toast.LENGTH_LONG).show();
            });
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!st.setupDone) {
            startActivity(new Intent(this, SetupActivity.class));
            finish();
            return;
        }
        // always on: if it should run and isn't, start it again
        if (st.wantRunning && Perms.ok(this, Perms.CAMERA)) GuardService.start(this);   // also renews camera access
        Updater.maybeCheck(this);
        UpdateJob.schedule(this);
        android.content.SharedPreferences usp = getSharedPreferences("eyeguard", MODE_PRIVATE);
        if (System.currentTimeMillis() - usp.getLong("latestCheckedAt", 0) > 3 * 3600_000L) {
            usp.edit().putLong("latestCheckedAt", System.currentTimeMillis()).apply();
            new Thread(() -> { Updater.refreshLatest(this); runOnUiThread(this::build); }, "latest").start();
        }
        if (getIntent() != null && getIntent().getBooleanExtra("update", false)) {
            getIntent().removeExtra("update");
            Updater.openUpdate(this, m -> runOnUiThread(() -> android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_LONG).show()));
        }
        com.eyeguard.app.data.Cloud.maybeSync(this, 60_000L, this::build);
        build();
        h.postDelayed(this::build, 700); // pick up the service status
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacksAndMessages(null);
    }

    private String appLabel(String pkg) {
        try { return String.valueOf(getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0))); }
        catch (Exception e) { return pkg; }
    }

    /** Pause protection for a while (parent PIN), or resume. Needs a parent PIN so children can't use it. */
    private void pauseRow(LinearLayout card) {
        boolean pausedNow = st.pausedUntil > System.currentTimeMillis();
        if (pausedNow) {
            String t = android.text.format.DateFormat.getTimeFormat(this).format(new java.util.Date(st.pausedUntil));
            String where = st.pausedPkg.isEmpty() ? "" : appLabel(st.pausedPkg);
            Ui.row(this, card, Ui.icon(this, "▶️", Ui.WARN_SOFT, 44), "Paused",
                    where.isEmpty() ? L.f("Protection is paused until %s · tap to resume now", t)
                            : L.f("Paused in %1$s until %2$s · tap to resume now", where, t), null, v -> {
                        startService(new Intent(this, com.eyeguard.app.guard.GuardService.class)
                                .setAction(com.eyeguard.app.guard.GuardService.ACTION_RESUME_NOW));
                        v.postDelayed(this::build, 400);
                    });
        } else if (st.hasPin()) {
            Ui.row(this, card, Ui.icon(this, "⏸️", Ui.BLUE_SOFT, 44), "Pause protection",
                    L.t("For a while, with the parent PIN (15 min to tomorrow)"), null, v ->
                            startService(new Intent(this, com.eyeguard.app.guard.GuardService.class)
                                    .setAction(com.eyeguard.app.guard.GuardService.ACTION_ASK_PAUSE)));
        } else {
            Ui.row(this, card, Ui.icon(this, "⏸️", Ui.BLUE_SOFT, 44), "Pause protection",
                    L.t("Set a parent PIN first, so children can't pause it"), null, v -> open(SettingsActivity.class));
        }
        Ui.divider(this, card);
    }

    /** "Update available" card, always one tap away. */
    private void updateCard(LinearLayout body) {
        if (!Updater.updateAvailable(this)) return;
        LinearLayout c = Ui.card(this, body);
        c.setBackground(Ui.round(Ui.PRIMARY_SOFT, Ui.dp(this, 22)));
        final TextView[] msg = new TextView[1];
        Ui.row(this, c, Ui.icon(this, "⬆️", Color.WHITE, 44), "Update available",
                L.f("Version %s is ready · tap to update", Updater.latestName(this)), null,
                v -> Updater.openUpdate(this, m -> runOnUiThread(() -> android.widget.Toast.makeText(this, m, android.widget.Toast.LENGTH_LONG).show())));
    }

    /** Message from us (admin panel) and "please update" when this version is too old. */
    private void serverNotes(LinearLayout body) {
        org.json.JSONObject last = com.eyeguard.app.data.Cloud.last(this);
        if (last == null) return;
        String msg = last.optString("announcement");
        if (!msg.isEmpty()) {
            LinearLayout c = Ui.card(this, body);
            c.setBackground(Ui.round(Ui.BLUE_SOFT, Ui.dp(this, 22)));
            Ui.row(this, c, Ui.icon(this, "📣", Color.WHITE, 40), "Eye Safe Kids", msg, null, null);
        }
        int min = last.optInt("minVersion");
        int mine = 0;
        try { mine = getPackageManager().getPackageInfo(getPackageName(), 0).versionCode; } catch (Exception ignored) {}
        if (min > 0 && mine > 0 && mine < min) {
            LinearLayout c = Ui.card(this, body);
            c.setBackground(Ui.round(Ui.WARN_SOFT, Ui.dp(this, 22)));
            Ui.row(this, c, Ui.icon(this, "⬆️", Color.WHITE, 40), "Please update Eye Safe Kids",
                    "A newer version fixes problems on some phones.", null, v -> {
                        if (Updater.enabled(this)) Updater.maybeCheck(this);
                        else try {
                            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse("market://details?id=" + getPackageName())));
                        } catch (Exception ignored) {}
                    });
        }
    }

    private void build() {
        h.removeCallbacksAndMessages(null);
        boolean parent = st.parentActive();
        LinearLayout body = Ui.screen(this, null, null, false);

        // header
        LinearLayout head = new LinearLayout(this);
        head.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        Ui.text(this, ht, "Eye Safe Kids", 28, Ui.INK, true);
        Ui.note(this, ht, "Healthy screen distance for kids");
        head.addView(ht, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        TextView help = Ui.icon(this, "?", Color.WHITE, 46);
        help.setTextColor(Ui.PRIMARY_DARK);
        help.setElevation(Ui.dp(this, 2));
        help.setOnClickListener(v -> startActivity(new Intent(this, HelpActivity.class)));
        head.addView(help);
        ((LinearLayout.LayoutParams) help.getLayoutParams()).rightMargin = Ui.dp(this, 10);
        TextView gear = Ui.icon(this, parent ? "⚙️" : "🔒", Color.WHITE, 46);
        gear.setElevation(Ui.dp(this, 2));
        gear.setOnClickListener(v -> { if (st.parentActive()) open(SettingsActivity.class); else askPin(); });
        head.addView(gear);
        body.addView(head);
        Ui.space(this, body, 18);

        hero(body);
        updateCard(body);
        serverNotes(body);

        if (parent) {
            LinearLayout lc = Ui.card(this, body);
            Ui.row(this, lc, Ui.icon(this, "\uD83D\uDC51", Ui.WARN_SOFT, 44), License.paid(this) ? "Premium" : "Eye Safe Kids Premium",
                    License.statusLine(this), null, v -> startActivity(new Intent(this, PlansActivity.class)));
            Ui.divider(this, lc);
            pauseRow(lc);
            boolean pp = com.eyeguard.app.data.Cloud.isParentPhone(this), cp = com.eyeguard.app.data.Cloud.isChildPhone(this);
            Ui.row(this, lc, Ui.icon(this, "👨‍👩‍👧", Ui.PURPLE_SOFT, 44), "Family link",
                    pp ? L.t("Manage your children's phones") : cp ? L.t("Linked to a parent's phone ✓")
                            : L.t("Control your child's phone from your phone"), null, v -> open(FamilyActivity.class));
        }

        if (!parent) {
            Ui.space(this, body, 6);
            LinearLayout c = Ui.card(this, body);
            Ui.row(this, c, Ui.icon(this, "👨‍👧", Ui.PURPLE_SOFT, 44), "Parent controls",
                    "Enter your PIN to change settings", null, v -> askPin());
            today(body);
            return;
        }

        checklist(body);
        appLockCard(body);
        if (!Perms.allEssential(this)) {
            LinearLayout w = Ui.card(this, body);
            w.setBackground(Ui.round(Ui.WARN_SOFT, Ui.dp(this, 22)));
            Ui.row(this, w, Ui.icon(this, "⚠️", Color.WHITE, 44), "Finish setup",
                    "Some permissions are missing, so protection may not work everywhere.", null,
                    v -> startActivity(new Intent(this, SetupActivity.class).putExtra("step", 3)));
        }

        today(body);

        Ui.section(this, body, "Children");
        LinearLayout pc = Ui.card(this, body);
        if (st.people.isEmpty()) Ui.note(this, pc, "No children added yet. Add each child with their own safe distance and rules.");
        for (int i = 0; i < st.people.size(); i++) {
            final Person p = st.people.get(i);
            if (i > 0) Ui.divider(this, pc);
            String sub = p.rules.summary();
            if (p.faces.isEmpty()) sub += "\n⚠ Face not added yet";
            else if (!p.calibrated()) sub += "\nTip: calibrate distance for best accuracy";
            if (!p.parent) {
                long used = st.stats.get(p.id)[3];
                long left = com.eyeguard.app.guard.TimeRules.minutesLeft(this, st, p.id);
                if (left >= 0) sub += "\n⏱ " + L.f("Today %1$s · %2$d min left", com.eyeguard.app.data.Stats.minutes(used), left);
                else if (used > 60000) sub += "\n⏱ " + L.f("Today %s in kids' apps", com.eyeguard.app.data.Stats.minutes(used));
            }
            Ui.row(this, pc, Ui.avatar(this, p.name, 46), p.name, sub, null, v -> openPerson(p.id));
        }
        Ui.button(this, pc, "+  Add a child", true, v -> {
            Person p = st.newPerson();
            st.save();
            startActivity(new Intent(this, PersonActivity.class).putExtra("id", p.id).putExtra("new", true));
        });

        Ui.section(this, body, "Everyone else");
        LinearLayout ec = Ui.card(this, body);
        Ui.row(this, ec, Ui.icon(this, "👥", Ui.BLUE_SOFT, 46), "Any other face",
                st.everyone.enabled ? st.everyone.summary() : "Off — only the children above are protected", null,
                v -> openPerson(PersonActivity.EVERYONE));

        Ui.section(this, body, "Tools");
        LinearLayout tc = Ui.card(this, body);
        Ui.row(this, tc, Ui.icon(this, "📏", Ui.PRIMARY_SOFT, 44), "Test distance live",
                "See names and distances exactly as Eye Safe Kids sees them", null,
                v -> startActivity(new Intent(this, CameraActivity.class).putExtra("mode", CameraActivity.MODE_TEST)));
        Ui.divider(this, tc);
        Ui.row(this, tc, Ui.icon(this, "⚙️", Ui.BLUE_SOFT, 44), "Settings", "Speed, strict mode, PIN, updates", null,
                v -> open(SettingsActivity.class));
        if (st.hasPin()) {
            Ui.divider(this, tc);
            Ui.row(this, tc, Ui.icon(this, "🔒", Ui.PURPLE_SOFT, 44), "Lock parent controls",
                    "Hand the phone back to your child", null, v -> { Store.parentUntil = 0; build(); });
        }
        Ui.space(this, body, 10);
        Ui.note(this, body, L.f("Version %s", Updater.installedName(this)) + (Updater.enabled(this) ? " · " + L.t("updates install automatically") : "")).setGravity(Gravity.CENTER);
        refreshLater();
    }

    /** Protection setup at a glance; anything that still needs the parent is orange with a ⚠. */
    private void checklist(LinearLayout body) {
        boolean usage = !st.onlyChosenApps || Perms.ok(this, Perms.USAGE);
        boolean apps = !st.onlyChosenApps || !st.apps.isEmpty();
        int children = 0;
        for (com.eyeguard.app.data.Person pp : st.people) if (!pp.parent) children++;
        boolean kids = children > 0 || st.everyone.enabled;
        boolean done = usage && apps && kids && Perms.ok(this, Perms.BATTERY);
        Ui.section(this, body, done ? "Protection setup" : "Finish protection setup");
        LinearLayout c = Ui.card(this, body);
        // highlighted: green when everything is set, orange while something still needs the parent
        c.setBackground(Ui.round(done ? Ui.PRIMARY_SOFT : Ui.WARN_SOFT, Ui.dp(this, 22)));
        Ui.row(this, c, Ui.icon(this, usage ? "✅" : "⚠️", Color.WHITE, 40), "Know which app is open",
                usage ? (st.onlyChosenApps ? "Allowed" : "Not needed: protecting in every app")
                        : "Required · tap and switch on 'Permit usage access' for Eye Safe Kids. Until then protection waits. "
                        + "Switch greyed out? Long-press here for the fix.",
                null, v -> { if (!usage) Perms.request(this, Perms.USAGE); });
        if (!usage) {
            View last = c.getChildAt(c.getChildCount() - 1);
            last.setOnLongClickListener(v -> {
                new android.app.AlertDialog.Builder(this)
                        .setTitle(L.t("Switch greyed out?"))
                        .setMessage(L.t("Android locks this for apps installed from a file. Try the switch once and tap Close. Then open App info, "
                                + "tap ⋮ (top right) → 'Allow restricted settings' and confirm. Come back and switch it on."))
                        .setPositiveButton(L.t("Open App info"), (d, w) -> Perms.openAppInfo(this))
                        .setNegativeButton(L.t("Close"), null).show();
                return true;
            });
        }
        Ui.divider(this, c);
        Ui.row(this, c, Ui.icon(this, apps ? "📱" : "⚠️", Color.WHITE, 40), "Apps to protect",
                st.onlyChosenApps ? (apps ? L.f("%d apps · camera is off in every other app", st.apps.size()) : L.t("Required · choose at least one app"))
                        : L.t("Every app (uses more battery)"),
                null, v -> startActivity(new Intent(this, AppsActivity.class)));
        Ui.divider(this, c);
        Ui.row(this, c, Ui.icon(this, "📏", Color.WHITE, 40), "Safe distance",
                L.f("%s ft for children · tap to change", trim(st.childFt)), null, v -> pickDistance());
        Ui.divider(this, c);
        Ui.row(this, c, Ui.icon(this, "⏱️", Color.WHITE, 40), "How often to check",
                st.checkEverySec <= 0 ? L.t("Always · safest, uses the most battery")
                        : L.f("Every %s · watches non-stop when a face is near the limit", GuardService.spotLabel(st.checkEverySec)),
                null, v -> pickFrequency());
        boolean bg = Perms.ok(this, Perms.BATTERY);
        if (!bg) {
            Ui.divider(this, c);
            Ui.row(this, c, Ui.icon(this, "⚠️", Color.WHITE, 40), "Run in background",
                    "Recommended · otherwise the phone's battery saver can stop protection", null, v -> Perms.request(this, Perms.BATTERY));
        }
        Ui.divider(this, c);
        Ui.row(this, c, Ui.icon(this, kids ? "🧒" : "⚠️", Color.WHITE, 40), "Who is protected",
                kids ? L.f("%d children", children) + (st.everyone.enabled ? " · " + L.t("everyone else too") : "")
                        : L.t("Required · add a child or turn on 'Everyone else'"),
                null, v -> {
                    if (!st.people.isEmpty()) return;
                    Person p = st.newPerson();
                    st.save();
                    startActivity(new Intent(this, PersonActivity.class).putExtra("id", p.id).putExtra("new", true));
                });
        Ui.divider(this, c);
        Ui.row(this, c, Ui.icon(this, "🧭", Color.WHITE, 40), "Run setup again",
                "Step by step: permissions, apps, distance, PIN and children", null,
                v -> startActivity(new Intent(this, SetupActivity.class).putExtra("step", 3)));
    }

    private static String trim(float f) {
        return f == Math.round(f) ? String.valueOf(Math.round(f)) : String.format(java.util.Locale.US, "%.1f", f);
    }

    private void pickDistance() {
        final float[] ft = {1.0f, 1.5f, 2.0f, 2.5f};
        String[] labels = {L.t("1 ft (30 cm)"), L.t("1.5 ft (45 cm) · recommended"), L.t("2 ft (60 cm) · strict"), L.t("2.5 ft (75 cm) · very strict")};
        new android.app.AlertDialog.Builder(this).setTitle(L.t("Safe distance for all children"))
                .setItems(labels, (d, i) -> {
                    st.childFt = ft[i];
                    st.everyone.limitFt = ft[i];
                    for (Person p : st.people) if (!p.parent) p.rules.limitFt = ft[i];
                    st.save();
                    build();
                }).setNegativeButton(L.t("Cancel"), null).show();
    }

    private void pickFrequency() {
        final int[] secs = {0, 15, 30, 60, 120, 300};
        String[] labels = {L.t("Always (safest, most battery)"), L.t("Every 15 s (recommended)"), L.t("Every 30 s"), L.t("Every 1 min"), L.t("Every 2 min"), L.t("Every 5 min")};
        new android.app.AlertDialog.Builder(this).setTitle(L.t("How often to check"))
                .setItems(labels, (d, i) -> { st.checkEverySec = secs[i]; st.save(); build(); })
                .setNegativeButton(L.t("Cancel"), null).show();
    }

    /** App Lock: an optional extra, one tap away from the home screen. */
    private void appLockCard(LinearLayout body) {
        LinearLayout c = Ui.card(this, body);
        int blocked = com.eyeguard.app.data.LockLog.countToday(this);
        Ui.row(this, c, Ui.icon(this, st.appLockOn ? "🔒" : "🔓", Ui.PURPLE_SOFT, 44), "App Lock",
                st.appLockOn ? L.f("On · %d apps locked", st.lockedApps.size()) + (blocked > 0 ? " · " + L.f("%d tries blocked today", blocked) : "")
                        : L.t("Off · lock banking, shopping or dating apps for children"),
                null, v -> open(AppLockActivity.class));
    }

    private void hero(LinearLayout body) {
        boolean on = GuardService.isRunning();
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                on ? new int[]{0xFF0E7C66, 0xFF19A88B} : new int[]{0xFF6B7B80, 0xFF8C9BA0});
        g.setCornerRadius(Ui.dp(this, 26));
        hero.setBackground(g);
        hero.setElevation(Ui.dp(this, 3));
        int p = Ui.dp(this, 22);
        hero.setPadding(p, p, p, p);
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.addView(Ui.icon(this, on ? "🛡️" : "⏸️", 0x33FFFFFF, 58));
        LinearLayout tt = new LinearLayout(this);
        tt.setOrientation(LinearLayout.VERTICAL);
        tt.setPadding(Ui.dp(this, 14), 0, 0, 0);
        Ui.text(this, tt, on ? "Protection is on" : "Protection is off", 22, Color.WHITE, true);
        statusLine = Ui.text(this, tt, on ? GuardService.status() : (st.wantRunning ? "Starting…" : "Turned off in settings"), 14, 0xDDFFFFFF, false);
        top.addView(tt, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        hero.addView(top);
        int kids = 0;
        for (Person q : st.people) if (q.rules.enabled) kids++;
        String line = L.f(kids == 1 ? "%d child protected" : "%d children protected", kids) + (st.everyone.enabled ? " + " + L.t("everyone else") : "");
        TextView l = Ui.text(this, hero, line, 14, Color.WHITE, false);
        l.setPadding(0, Ui.dp(this, 14), 0, 0);
        if (!on && st.parentActive()) {
            Ui.button(this, hero, "Turn on", Color.WHITE, Ui.PRIMARY_DARK, v -> {
                st.wantRunning = true;
                st.save();
                if (!Perms.ok(this, Perms.CAMERA)) { Perms.request(this, Perms.CAMERA); return; }
                GuardService.start(this);
                h.postDelayed(this::build, 600);
            });
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 14);
        body.addView(hero, lp);
    }

    private void today(LinearLayout body) {
        Ui.section(this, body, "Today");
        LinearLayout c = Ui.card(this, body);
        boolean any = false;
        for (Person p : st.people) any |= todayRow(c, Ui.avatar(this, p.name, 40), p.name, p.id, any);
        any |= todayRow(c, Ui.icon(this, "👥", Ui.BLUE_SOFT, 40), "Others", Stats.EVERYONE, any);
        if (!any) Ui.note(this, c, "Nothing yet today. Numbers appear here as the phone is used.");
    }

    private boolean todayRow(LinearLayout c, TextView icon, String name, String id, boolean divider) {
        long[] s = st.stats.get(id);
        if (s[0] == 0 && s[2] < 60000) return false;
        if (divider) Ui.divider(this, c);
        String sub = (s[0] == 0 ? L.t("Never too close 🎉") : L.f(s[0] == 1 ? "%d time too close" : "%d times too close", s[0]))
                + (s[2] >= 60000 ? "  ·  " + L.f("%s looking at the screen", Stats.minutes(s[2])) : "");
        Ui.row(this, c, icon, name, sub, null, null);
        return true;
    }

    private void refreshLater() {
        h.postDelayed(() -> {
            if (statusLine != null && GuardService.isRunning()) statusLine.setText(GuardService.status());
            refreshLater();
        }, 1500);
    }

    private void askPin() {
        Ui.askText(this, "Parent PIN", "", true, pin -> {
            int r = st.tryPin(pin);
            if (r == 1) { Store.parentUnlocked(10 * 60 * 1000L); build(); }
            else Toast.makeText(this, Store.pinRefused(r), Toast.LENGTH_SHORT).show();
        });
    }

    private void open(Class<?> c) {
        if (!st.parentActive()) { askPin(); return; }
        startActivity(new Intent(this, c));
    }

    private void openPerson(String id) {
        if (!st.parentActive()) { askPin(); return; }
        startActivity(new Intent(this, PersonActivity.class).putExtra("id", id));
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        if (Perms.ok(this, Perms.CAMERA) && st.wantRunning) GuardService.start(this);
        build();
    }
}
