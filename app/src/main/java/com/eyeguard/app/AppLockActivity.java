package com.eyeguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.Toast;
import android.content.Intent;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.widget.LinearLayout;

import com.eyeguard.app.data.LockLog;
import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Store;

import java.util.Date;
import java.util.List;

/** App Lock: lock private apps (banking, shopping, dating…) for everyone except a parent. */
public final class AppLockActivity extends Activity {
    private Store st;
    private boolean showAll;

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

    private int parentsWithFace() {
        int n = 0;
        for (Person p : st.people) if (p.parent && !p.faces.isEmpty()) n++;
        return n;
    }

    private void build() {
        LinearLayout body = Ui.screen(this, "App Lock",
                "Keep children out of banking, shopping, food delivery, dating or any other app. Only a parent can open them.", true);

        // ---- needed first
        if (!st.hasPin() || !Perms.ok(this, Perms.USAGE)) {
            LinearLayout w = Ui.card(this, body);
            w.setBackground(Ui.round(Ui.WARN_SOFT, Ui.dp(this, 22)));
            Ui.title(this, w, "Before you start");
            if (!st.hasPin())
                Ui.row(this, w, Ui.icon(this, "🔢", android.graphics.Color.WHITE, 40), "Set a parent PIN",
                        "Required · the PIN opens locked apps", null, v -> setPin());
            if (!Perms.ok(this, Perms.USAGE))
                Ui.row(this, w, Ui.icon(this, "📱", android.graphics.Color.WHITE, 40), "Allow 'Usage access'",
                        "Required · so Eye Safe Kids knows when a locked app opens", null, v -> Perms.request(this, Perms.USAGE));
        }

        // ---- on / off
        Ui.space(this, body, 6);
        LinearLayout on = Ui.card(this, body);
        Ui.switchRow(this, on, st.appLockOn ? "🔒" : "🔓", Ui.PRIMARY_SOFT, "App Lock",
                st.appLockOn ? L.f("On · %d apps locked", st.lockedApps.size()) : L.t("Off · eye protection works as usual"),
                st.appLockOn, (s, v) -> {
                    if (v && !st.hasPin()) { s.setChecked(false); setPin(); return; }
                    st.appLockOn = v;
                    st.save();
                    if (v && st.lockedApps.isEmpty()) startActivity(new Intent(this, AppsActivity.class).putExtra("lock", true));
                    build();
                });

        // ---- which apps
        Ui.section(this, body, "Locked apps");
        LinearLayout la = Ui.card(this, body);
        Ui.row(this, la, Ui.icon(this, "📋", Ui.BLUE_SOFT, 44), "Choose apps to lock",
                st.lockedApps.isEmpty() ? L.t("None yet · banking, shopping, dating… in one tap") : L.f("%d apps locked", st.lockedApps.size()), null,
                v -> startActivity(new Intent(this, AppsActivity.class).putExtra("lock", true)));

        // ---- who can open
        Ui.section(this, body, "Who can open a locked app");
        LinearLayout who = Ui.card(this, body);
        String[] opts = {"Parent PIN", "Parent's face or PIN"};
        Ui.choices(this, who, opts, st.lockParentFace ? 1 : 0, i -> { st.lockParentFace = i == 1; st.save(); build(); });
        Ui.note(this, who, st.lockParentFace
                ? L.t("When a locked app opens, the camera looks for a parent's face for a moment. Anyone else sees the lock screen and needs the PIN.")
                : L.t("Everyone sees the lock screen. Type the parent PIN to open the app."));
        boolean anyFace = st.lockParentFace;
        for (String pk : st.lockedApps) if (st.lockModeFor(pk) != Store.LOCK_PIN) anyFace = true;
        if (anyFace) {
            int n = parentsWithFace();
            Ui.divider(this, who);
            Ui.row(this, who, Ui.icon(this, n > 0 ? "✅" : "⚠️", Ui.WARN_SOFT, 40),
                    n > 0 ? L.f("%d parents can open by face", n) : L.t("Add a parent's face"),
                    n > 0 ? L.t("Add another parent") : L.t("Required for opening by face"), null, v -> addParent());
        }
        // ---- each app can have its own rule
        if (!st.lockedApps.isEmpty()) {
            Ui.section(this, body, "Each app");
            LinearLayout ea = Ui.card(this, body);
            Ui.note(this, ea, "Tap an app to choose how it opens. 'My face only' suits banking and payment apps: no PIN can open it, "
                    + "and if someone else is using it, it locks again.");
            android.content.pm.PackageManager pm = getPackageManager();
            for (String pkg : st.lockedApps) {
                String name;
                android.graphics.drawable.Drawable icon = null;
                try {
                    android.content.pm.ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                    name = String.valueOf(pm.getApplicationLabel(ai));
                    icon = pm.getApplicationIcon(ai);
                } catch (Exception e) { continue; }   // uninstalled
                Ui.divider(this, ea);
                android.widget.ImageView iv = new android.widget.ImageView(this);
                if (icon != null) iv.setImageDrawable(icon);
                iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 36), Ui.dp(this, 36)));
                final String p = pkg, n = name;
                Ui.row(this, ea, iv, name, modeLabel(st.lockModeFor(pkg)) + whoLabel(pkg), null, v -> pickMode(p, n));
            }
        }
        Ui.note(this, body, "An unlocked app stays open until the phone is locked, or until it has been left for more than 3 minutes "
                + "(a quick switch to messages for an OTP does not ask again).");

        // ---- report
        Ui.section(this, body, "Report");
        LinearLayout rep = Ui.card(this, body);
        List<LockLog.Entry> log = LockLog.all(this);
        if (log.isEmpty()) {
            Ui.note(this, rep, "Nothing yet. Every time someone opens a locked app it is listed here: which app, when, who and what happened.");
        } else {
            int shown = 0;
            for (LockLog.Entry e : log) {
                if (!showAll && shown >= 15) break;
                if (shown > 0) Ui.divider(this, rep);
                shown++;
                String icon = LockLog.BLOCKED.equals(e.result) ? "⛔" : LockLog.WRONG_PIN.equals(e.result) ? "❗" : "✅";
                String what = LockLog.BLOCKED.equals(e.result) ? L.t("Tried to open · blocked")
                        : LockLog.WRONG_PIN.equals(e.result) ? L.t("Wrong PIN entered")
                        : LockLog.PIN.equals(e.result) ? L.t("Opened with parent PIN") : L.t("Opened by parent's face");
                String when = DateFormat.getMediumDateFormat(this).format(new Date(e.time)) + " · " + DateFormat.getTimeFormat(this).format(new Date(e.time));
                String who2 = e.who == null || e.who.isEmpty() ? "" : " · " + e.who;
                Ui.row(this, rep, Ui.icon(this, icon, Ui.BG, 40), e.app, what + who2 + "\n" + when, null, null);
            }
            Ui.divider(this, rep);
            LinearLayout btns = new LinearLayout(this);
            rep.addView(btns);
            if (!showAll && log.size() > 15) Ui.button(this, btns, L.f("Show all (%d)", log.size()), false, v -> { showAll = true; build(); });
            Ui.button(this, btns, "Clear report", false, v -> new AlertDialog.Builder(this).setMessage(L.t("Clear the App Lock report?"))
                    .setPositiveButton(L.t("Clear"), (d, w) -> { LockLog.clear(this); build(); })
                    .setNegativeButton(L.t("Cancel"), null).show());
        }
    }

    private String whoLabel(String pkg) {
        if (st.lockModeFor(pkg) == Store.LOCK_PIN) return "";
        java.util.Set<String> who = st.lockWho.get(pkg);
        if (who == null || who.isEmpty()) return "";
        StringBuilder b = new StringBuilder();
        for (Person p : st.people) if (who.contains(p.id)) b.append(b.length() == 0 ? "" : ", ").append(p.name);
        return b.length() == 0 ? "" : " · " + b;
    }

    private static String modeLabel(int m) {
        return m == Store.LOCK_FACE_ONLY ? L.t("🔐 My face only") : m == Store.LOCK_FACE_OR_PIN ? L.t("🙂 Face or PIN") : L.t("🔢 PIN");
    }

    private void pickMode(String pkg, String name) {
        String[] opts = {L.t("🔢 Parent PIN"), L.t("🙂 Parent's face or PIN"), L.t("🔐 My face only (no PIN; locks again if someone else uses it)")};
        new AlertDialog.Builder(this).setTitle(name).setItems(opts, (d, i) -> {
            st.lockModes.put(pkg, i);
            st.save();
            if (i != Store.LOCK_PIN && parentsWithFace() == 0) {
                new AlertDialog.Builder(this).setMessage(L.t("Add your face first: tap 'Add a parent's face', then scan your face."))
                        .setPositiveButton(L.t("Add now"), (d2, w) -> addParent()).setNegativeButton(L.t("Later"), null).show();
            } else if (i != Store.LOCK_PIN) {
                pickWho(pkg, name);
            }
            build();
        }).setNegativeButton(L.t("Cancel"), null).show();
    }

    /** Which saved faces may open this app (bank, dating, private apps). Default: every parent. */
    private void pickWho(String pkg, String name) {
        java.util.List<Person> withFace = new java.util.ArrayList<>();
        for (Person p : st.people) if (!p.faces.isEmpty()) withFace.add(p);
        if (withFace.size() < 2) return;   // only one face: nothing to choose
        String[] names = new String[withFace.size()];
        boolean[] on = new boolean[withFace.size()];
        java.util.Set<String> cur = st.lockWho.get(pkg);
        for (int k = 0; k < names.length; k++) {
            Person p = withFace.get(k);
            names[k] = p.name + (p.parent ? " · " + L.t("parent") : "");
            on[k] = cur == null || cur.isEmpty() ? p.parent : cur.contains(p.id);
        }
        new AlertDialog.Builder(this).setTitle(L.f("Who can open %s?", name))
                .setMultiChoiceItems(names, on, (d, w, checked) -> on[w] = checked)
                .setPositiveButton(L.t("Save"), (d, w) -> {
                    java.util.Set<String> set = new java.util.LinkedHashSet<>();
                    for (int k = 0; k < on.length; k++) if (on[k]) set.add(withFace.get(k).id);
                    if (set.isEmpty()) { Toast.makeText(this, L.t("Choose at least one person"), Toast.LENGTH_SHORT).show(); return; }
                    st.lockWho.put(pkg, set);
                    st.save();
                    build();
                })
                .setNegativeButton(L.t("Cancel"), null).show();
    }

    private void addParent() {
        Person p = st.newPerson();
        p.name = L.t("Parent");
        p.parent = true;
        p.rules.enabled = false;
        st.save();
        startActivity(new Intent(this, PersonActivity.class).putExtra("id", p.id).putExtra("new", true));
    }

    private void setPin() {
        Ui.askText(this, L.t("Choose a parent PIN (4–8 digits)"), "", true, a -> {
            if (a.length() < 4) return;
            Ui.askText(this, L.t("Type the PIN again"), "", true, b -> {
                if (a.equals(b)) { st.setPin(a); Store.parentUnlocked(10 * 60 * 1000L); build(); }
                else android.widget.Toast.makeText(this, L.t("The PINs don't match"), android.widget.Toast.LENGTH_SHORT).show();
            });
        });
    }
}
