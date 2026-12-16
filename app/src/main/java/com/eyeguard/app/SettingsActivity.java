package com.eyeguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.eyeguard.app.data.Store;
import com.eyeguard.app.guard.GuardService;

/** Parent settings: on/off, speed, strict mode, PIN, permissions and updates. */
public final class SettingsActivity extends Activity {
    private Store st;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        st = Store.get(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!st.parentActive()) { finish(); return; }
        build();
    }

    private String checkNote() {
        if (st.checkEverySec <= 0)
            return L.t("The camera watches all the time while a chosen app is open. Safest, uses the most battery.");
        return L.f("The camera turns on for a few seconds about every %s (a little random, so children can't time it). "
                + "If a face is near the limit it keeps watching until it is safe again. Saves a lot of battery.", GuardService.spotLabel(st.checkEverySec));
    }

    private boolean advanced;

    private interface MinSink { void set(int minutes); }

    private String hhmm(int m) {
        java.util.Calendar k = java.util.Calendar.getInstance();
        k.set(java.util.Calendar.HOUR_OF_DAY, m / 60);
        k.set(java.util.Calendar.MINUTE, m % 60);
        return android.text.format.DateFormat.getTimeFormat(this).format(k.getTime());
    }

    private void pickTime(int m, MinSink sink) {
        if (!st.parentActive()) return;
        new android.app.TimePickerDialog(this, (tp, h, mi) -> sink.set(h * 60 + mi), m / 60, m % 60,
                android.text.format.DateFormat.is24HourFormat(this)).show();
    }

    private void openFindHub() {
        try {
            android.content.Intent i = getPackageManager().getLaunchIntentForPackage("com.google.android.apps.adm");
            if (i != null) { startActivity(i); return; }
            startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                    android.net.Uri.parse("market://details?id=com.google.android.apps.adm")));
        } catch (Exception e) {
            HelpActivity.openUrl(this, "https://www.google.com/android/find");
        }
    }

    private void openSecurity() {
        try { startActivity(new android.content.Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS)); }
        catch (Exception e) { startActivity(new android.content.Intent(android.provider.Settings.ACTION_SETTINGS)); }
    }

    private void build() {
        LinearLayout body = Ui.screen(this, "Settings", "Only parents can see this page.", true);

        Ui.section(this, body, "Protection");
        LinearLayout p = Ui.card(this, body);
        Ui.switchRow(this, p, "🛡️", Ui.PRIMARY_SOFT, "Eye Safe Kids protection",
                st.wantRunning ? "On — starts again by itself after unlock or restart" : "Off", st.wantRunning, (s, on) -> {
                    if (on) {
                        st.wantRunning = true; st.save();
                        GuardService.start(this);
                        build();
                    } else {
                        new AlertDialog.Builder(this).setTitle(L.t("Turn off protection?"))
                                .setMessage(L.t("The screen will no longer react to faces being too close until you turn it on again."))
                                .setPositiveButton(L.t("Turn off"), (d, w) -> { st.wantRunning = false; st.save(); GuardService.stop(this); build(); })
                                .setNegativeButton(L.t("Cancel"), (d, w) -> build())
                                .setOnCancelListener(d -> build()).show();
                    }
                });

        Ui.section(this, body, "When to protect");
        LinearLayout wp = Ui.card(this, body);
        Ui.row(this, wp, Ui.icon(this, "📱", Ui.PRIMARY_SOFT, 44), "Apps to protect",
                st.onlyChosenApps ? L.f("Only while one of %d chosen apps is open", st.apps.size()) : L.t("In every app"), null,
                v -> startActivity(new Intent(this, AppsActivity.class)));
        Ui.divider(this, wp);
        Ui.switchRow(this, wp, "✋", Ui.BLUE_SOFT, "Gentle first warning",
                st.gentleFirst ? L.t("On · a 3-second 'move back' countdown first, then the screen goes dark")
                        : L.t("Off · the screen goes dark straight away"),
                st.gentleFirst, (sw, on) -> { st.gentleFirst = on; st.save(); build(); });
        Ui.divider(this, wp);
        Ui.switchRow(this, wp, "📞", Ui.BLUE_SOFT, "During calls",
                st.protectInCalls ? L.t("On · keeps protecting during phone and video calls")
                        : L.t("Off · no warnings while a call is on"),
                st.protectInCalls, (sw, on) -> { st.protectInCalls = on; st.save(); build(); });
        Ui.section(this, body, "Bedtime");
        LinearLayout bt = Ui.card(this, body);
        Ui.switchRow(this, bt, "🌙", Ui.PURPLE_SOFT, "Bedtime",
                st.bedtimeOn ? L.f("On · kids' apps blocked %1$s – %2$s", hhmm(st.bedStartMin), hhmm(st.bedEndMin))
                        : L.t("Off · block kids' apps at night"),
                st.bedtimeOn, (sw, on) -> { st.bedtimeOn = on; st.save(); build(); });
        if (st.bedtimeOn) {
            Ui.divider(this, bt);
            Ui.row(this, bt, Ui.icon(this, "😴", Ui.BLUE_SOFT, 40), "Starts", hhmm(st.bedStartMin), null,
                    v -> pickTime(st.bedStartMin, m -> { st.bedStartMin = m; st.save(); build(); }));
            Ui.row(this, bt, Ui.icon(this, "☀️", Ui.WARN_SOFT, 40), "Ends", hhmm(st.bedEndMin), null,
                    v -> pickTime(st.bedEndMin, m -> { st.bedEndMin = m; st.save(); build(); }));
            Ui.note(this, bt, "Phone calls, the home screen and Eye Safe Kids keep working. With the parent PIN you can allow more time tonight.");
        }
        Ui.section(this, body, "App Lock");
        LinearLayout alk = Ui.card(this, body);
        Ui.row(this, alk, Ui.icon(this, st.appLockOn ? "🔒" : "🔓", Ui.PURPLE_SOFT, 44), "App Lock",
                st.appLockOn ? L.f("On · %d apps locked", st.lockedApps.size()) : L.t("Off · lock private apps for everyone except parents"), null,
                v -> startActivity(new Intent(this, AppLockActivity.class)));

        Ui.section(this, body, "Parent PIN");
        LinearLayout pin = Ui.card(this, body);
        Ui.row(this, pin, Ui.icon(this, "🔐", Ui.PURPLE_SOFT, 44), st.hasPin() ? "Change PIN" : "Set a PIN",
                st.hasPin() ? "Protects settings, switching off and uninstalling" : "Recommended — children can change settings without it",
                null, v -> Ui.askText(this, "New PIN (4–8 digits)", "", true, a -> {
                    if (a.length() < 4) { Toast.makeText(this, L.t("Use at least 4 digits"), Toast.LENGTH_SHORT).show(); return; }
                    Ui.askText(this, "Type the PIN again", "", true, b -> {
                        if (!a.equals(b)) { Toast.makeText(this, L.t("PINs didn't match"), Toast.LENGTH_SHORT).show(); return; }
                        st.setPin(a);
                        Store.parentUnlocked(10 * 60 * 1000L);
                        Toast.makeText(this, L.t("PIN saved"), Toast.LENGTH_SHORT).show();
                        build();
                    });
                }));
        if (st.hasPin()) {
            Ui.divider(this, pin);
            Ui.row(this, pin, Ui.icon(this, "🗑️", Ui.DANGER_SOFT, 44), "Remove PIN", "Anyone could change settings", null,
                    v -> new AlertDialog.Builder(this).setMessage(L.t("Remove the parent PIN?"))
                            .setPositiveButton(L.t("Remove"), (d, w) -> { st.setPin(""); build(); })
                            .setNegativeButton(L.t("Cancel"), null).show());
        }

        Ui.section(this, body, "Family link");
        LinearLayout fl = Ui.card(this, body);
        Ui.row(this, fl, Ui.icon(this, "👨‍👩‍👧", Ui.PURPLE_SOFT, 44), "Family link",
                com.eyeguard.app.data.Cloud.isChildPhone(this) ? L.t("Linked to a parent's phone ✓")
                        : com.eyeguard.app.data.Cloud.isParentPhone(this) ? L.t("Manage your children's phones")
                        : L.t("Control your child's phone from your phone"), null,
                v -> startActivity(new Intent(this, FamilyActivity.class)));
        Ui.section(this, body, "Lost or stolen phone");
        LinearLayout lost = Ui.card(this, body);
        Ui.row(this, lost, Ui.icon(this, "📍", Ui.BLUE_SOFT, 44), "Find, lock or erase this phone",
                L.t("Google Find Hub: see it on a map, ring it, lock it, even when it's off on newer phones"), null, v -> openFindHub());
        Ui.divider(this, lost);
        Ui.row(this, lost, Ui.icon(this, "🛡️", Ui.PURPLE_SOFT, 44), "Theft protection and power-off PIN",
                L.t("Settings → Security & privacy → Theft protection (Samsung: Lost device protection, 'Lock network and security'). Turn on all of them."),
                null, v -> openSecurity());
        Ui.section(this, body, "Language");
        LinearLayout lg = Ui.card(this, body);
        String cur = L.chosen(this);
        Ui.row(this, lg, Ui.icon(this, "\uD83C\uDF10", Ui.BLUE_SOFT, 44), "App language",
                cur.isEmpty() ? L.t("Phone language") : L.nameOf(cur), null, v -> {
                    final java.util.List<String[]> langs = L.available(this);
                    String[] names = new String[langs.size()];
                    for (int i = 0; i < names.length; i++) names[i] = langs.get(i)[0].isEmpty() ? L.t(langs.get(i)[1]) : langs.get(i)[1];
                    new AlertDialog.Builder(this).setTitle(L.t("App language")).setItems(names, (d, i) -> {
                        L.choose(this, langs.get(i)[0]);
                        build();
                    }).show();
                });

        Ui.section(this, body, "Help");
        LinearLayout hp = Ui.card(this, body);
        Ui.row(this, hp, Ui.icon(this, "?", Ui.PRIMARY_SOFT, 40), "Help & guide", "What every button and setting does", null,
                v -> startActivity(new Intent(this, HelpActivity.class)));

        Ui.section(this, body, "Privacy");
        LinearLayout pr = Ui.card(this, body);
        Ui.note(this, pr, "Camera pictures are checked on this phone and thrown away straight away. Nothing is uploaded. "
                + "Faces are saved only as anonymous number codes, never as photos.");
        Ui.row(this, pr, Ui.icon(this, "\u2709\uFE0F", Ui.BLUE_SOFT, 40), "Report a problem",
                "Sends us your phone model and settings so we can fix it (no photos)", null, v -> Support.report(this));
        Ui.row(this, pr, Ui.icon(this, "\uD83D\uDCC4", Ui.BLUE_SOFT, 40), "Privacy policy", null, null, v -> HelpActivity.openUrl(this, Legal.PRIVACY_URL));
        Ui.row(this, pr, Ui.icon(this, "\uD83D\uDCDC", Ui.BLUE_SOFT, 40), "Terms of use", null, null, v -> HelpActivity.openUrl(this, Legal.TERMS_URL));
        Ui.row(this, pr, Ui.icon(this, "\uD83D\uDDD1\uFE0F", Ui.DANGER_SOFT, 40), "Delete all data",
                "Children, face codes, settings, reports and PIN", null, v -> new AlertDialog.Builder(this)
                        .setTitle(L.t("Delete all data?"))
                        .setMessage(L.t("This removes every child, all face codes, settings, reports and the PIN from this phone. It can't be undone."))
                        .setPositiveButton(L.t("Delete"), (d, w) -> { st.eraseAll(); Toast.makeText(this, L.t("All data deleted"), Toast.LENGTH_SHORT).show(); build(); })
                        .setNegativeButton(L.t("Cancel"), null).show());
        Ui.section(this, body, "Advanced");
        LinearLayout ad = Ui.card(this, body);
        Ui.switchRow(this, ad, "🔧", Ui.BLUE_SOFT, "Show advanced settings",
                "Not needed for most families: the ready-made settings already protect eyes and save battery",
                advanced, (sw, on) -> { advanced = on; build(); });
        if (advanced) {
        Ui.section(this, body, "In a dark room");
        LinearLayout dk = Ui.card(this, body);
        Ui.choices(this, dk, new String[]{"Like daytime", "Automatic (recommended)", "Pause"}, Math.max(0, Math.min(2, st.darkMode)),
                i -> { st.darkMode = i; st.save(); });
        Ui.note(this, dk, "Automatic: Eye Safe Kids measures how dark it is by itself and adjusts, like auto-brightness: "
                + "it brightens the camera picture, makes sure before warning, and checks less often at night. Nothing to set.");
        Ui.section(this, body, "How often to check");
        LinearLayout wp2 = Ui.card(this, body);
        final int[] secs = {0, 15, 30, 60, 120, 300, 600};
        String[] labels = {"Always", "15 s", "30 s", "1 min", "2 min", "5 min", "10 min", "Custom…"};
        int sel = 7;
        for (int i = 0; i < secs.length; i++) if (secs[i] == st.checkEverySec) sel = i;
        final TextView howNote = Ui.note(this, null, checkNote());
        Ui.choices(this, wp2, labels, sel, i -> {
            if (i < secs.length) { st.checkEverySec = secs[i]; st.save(); howNote.setText(checkNote()); return; }
            Ui.askText(this, "Check every how many minutes? (1–60)", st.checkEverySec >= 60 ? String.valueOf(st.checkEverySec / 60) : "", false, t -> {
                try {
                    int m = Math.max(1, Math.min(60, Integer.parseInt(t.trim())));
                    st.checkEverySec = m * 60; st.save();
                } catch (Exception ignored) {}
                build();
            });
        });
        wp2.addView(howNote);

        Ui.section(this, body, "Sensitivity");
        LinearLayout se = Ui.card(this, body);
        Ui.options(this, se, new String[][]{
                {"\uD83D\uDFE2", "Normal", "Reacts at the safe distance"},
                {"\uD83D\uDFE0", "High (recommended)", "Reacts a little earlier and on the first sign"},
                {"\uD83D\uDD34", "Maximum", "Reacts earliest; strictest for young children"}}, st.sensitivity, i -> { st.sensitivity = i; st.save(); });

        Ui.section(this, body, "Response speed");
        LinearLayout sp = Ui.card(this, body);
        Ui.options(this, sp, new String[][]{
                {"🍃", "Battery saver", "Reacts in about half a second"},
                {"⚖️", "Balanced (recommended)", "Reacts in about a third of a second"},
                {"⚡", "Fastest", "Reacts almost instantly · uses more battery"}}, st.speed, i -> { st.speed = i; st.save(); });

        Ui.section(this, body, "No workarounds");
        LinearLayout sm = Ui.card(this, body);
        Ui.switchRow(this, sm, "🧠", Ui.PURPLE_SOFT, "Strict mode",
                "Darkens the screen if the camera is covered, and if a face that was nearly too close slips out of view",
                st.strict, (s, v) -> { st.strict = v; st.save(); });
        Ui.divider(this, sm);
        Ui.switchRow(this, sm, "👁️", Ui.BLUE_SOFT, "Only when looking at the screen",
                "Ignore faces turned fully sideways. Off = react to every close face (safer)",
                st.requireFacing, (s, v) -> { st.requireFacing = v; st.save(); });

        Ui.section(this, body, "Permissions");
        LinearLayout pm = Ui.card(this, body);
        String[][] items = {
                {"📷", "Camera"}, {"🌙", "Darken over other apps"}, {"🔔", "Notification"},
                {"🧰", "Always on + tamper protection"}, {"🔒", "Block uninstalling"},
                {"🔋", "Run in background"}, {"⬆️", "Automatic updates"}, {"📱", "Know which app is open"}};
        boolean firstRow = true;
        for (int i = 0; i < Perms.COUNT; i++) {
            final int which = i;
            if (!Perms.available(this, i)) continue;
            boolean ok = Perms.ok(this, i);
            if (!firstRow) Ui.divider(this, pm);
            firstRow = false;
            TextView state = Ui.text(this, null, ok ? "On ✓" : "Turn on", 14, ok ? Ui.PRIMARY : Ui.WARN, true);
            Ui.row(this, pm, Ui.icon(this, items[i][0], ok ? Ui.PRIMARY_SOFT : Ui.WARN_SOFT, 40), items[i][1], null, state,
                    ok ? null : v -> Perms.request(this, which));
        }

        Ui.section(this, body, "Updates");
        LinearLayout up = Ui.card(this, body);
        final TextView msg = Ui.note(this, up, L.f("Version %s", Updater.installedName(this)) + ". "
                + (Updater.enabled(this) ? L.t("New versions download and install by themselves.") : L.t("Updates come from the Play Store."))
                + (Updater.lastMessage.isEmpty() ? "" : "\n" + Updater.lastMessage));
        Ui.button(this, up, "Check for updates now", false, v -> {
            msg.setText(L.t("Checking…"));
            if (Updater.enabled(this)) Updater.checkNow(this, m -> runOnUiThread(() -> msg.setText(m)));
            else new Thread(() -> {
                Updater.refreshLatest(this);
                runOnUiThread(() -> {
                    if (Updater.updateAvailable(this)) Updater.openUpdate(this, null);
                    else msg.setText(L.f("Eye Safe Kids is up to date (version %s).", Updater.installedName(this)));
                });
            }, "latest").start();
        });

        }
        Ui.space(this, body, 6);
        Ui.button(this, body, "Run setup again", false, v -> startActivity(new Intent(this, SetupActivity.class).putExtra("step", 3)));
    }
}
