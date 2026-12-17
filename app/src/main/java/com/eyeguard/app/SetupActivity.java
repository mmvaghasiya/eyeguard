package com.eyeguard.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.guard.GuardService;

import java.util.ArrayList;
import java.util.List;

/**
 * First-time setup, one step per screen. Required permissions have no "skip"; optional ones are
 * only asked for when they apply to this edition of the app. Granted steps move on by themselves.
 */
public final class SetupActivity extends Activity {
    private boolean appsCustom;
    private static final int LANGUAGE = -3, WELCOME = -2, CONSENT = -1, PIN = 100, CHILD = 101, DONE = 102, APPS = 103, OFTEN = 104, DIST = 105, QUESTIONS = 106;
    // answers to the quick questions (-1 = not answered yet)
    private int qWho = -1, qAge = -1;
    private boolean qHealthy = true, qMoney, qDating, qPhotos;
    private Store st;
    private final List<Integer> steps = new ArrayList<>();
    private int pos;
    private boolean asked;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        st = Store.get(this);
        registerBack();
        steps.add(LANGUAGE);
        steps.add(WELCOME);
        steps.add(QUESTIONS);
        steps.add(CONSENT);
        steps.add(Perms.CAMERA);
        steps.add(Perms.OVERLAY);
        steps.add(Perms.USAGE);
        if (Build.VERSION.SDK_INT >= 33) steps.add(Perms.NOTIFY);
        if (Perms.available(this, Perms.TAMPER)) steps.add(Perms.TAMPER);
        steps.add(Perms.BATTERY);
        if (Perms.available(this, Perms.UPDATES)) steps.add(Perms.UPDATES);
        steps.add(PIN);
        steps.add(CHILD);
        steps.add(DONE);
        int startAt = getIntent().getIntExtra("step", 0);
        pos = b != null ? b.getInt("pos") : Math.max(0, Math.min(steps.size() - 1, startAt));
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("pos", pos); }

    private int step() { return steps.get(pos); }
    private static boolean isPerm(int s) { return s >= 0 && s < Perms.COUNT; }
    private static boolean required(int s) { return s == Perms.CAMERA || s == Perms.OVERLAY || s == Perms.NOTIFY || s == Perms.USAGE; }

    @Override
    protected void onResume() {
        super.onResume();
        if (asked && isPerm(step()) && Perms.ok(this, step())) next(); else build();
    }

    @Override
    public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (isPerm(step()) && Perms.ok(this, step())) next(); else build();
    }

    private void next() {
        asked = false;
        pos = Math.min(steps.size() - 1, pos + 1);
        // Steps passed over (already allowed, PIN already set) count as reached, so the funnel
        // in the admin panel does not show a false drop at them.
        while (pos < steps.size() - 1 && ((isPerm(step()) && Perms.ok(this, step())) || (step() == PIN && st.hasPin())
                || (step() == CHILD && st.usedBy == 2))) {
            com.eyeguard.app.data.Cloud.event(this, "setup_" + stepName(step()));
            pos++;
        }
        com.eyeguard.app.data.Cloud.event(this, "setup_" + stepName(step()));
        build();
    }

    private void build() {
        if (isPerm(step()) && Perms.ok(this, step())) { next(); return; }
        LinearLayout body = Ui.screen(this, null, null, false);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(steps.size() - 1);
        bar.setProgress(pos);
        bar.setProgressTintList(ColorStateList.valueOf(Ui.PRIMARY));
        body.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 8)));
        Ui.note(this, body, L.f("Step %d of %d", pos + 1, steps.size())).setPadding(0, Ui.dp(this, 6), 0, 0);
        Ui.space(this, body, 26);
        int s = step();

        if (s == LANGUAGE) {
            page(body, "🌐", Ui.BLUE_SOFT, "Choose your language", "You can change it later in Settings.");
            LinearLayout c = Ui.card(this, body);
            String cur = L.chosen(this);
            for (String[] l : L.available(this)) {
                final String code = l[0];
                TextView mark = Ui.text(this, null, code.equals(cur) ? "✓" : "", 20, Ui.PRIMARY, true);
                Ui.row(this, c, null, code.isEmpty() ? L.t(l[1]) : l[1], null, mark, v -> { L.choose(this, code); next(); });
            }
            return;
        }
        if (s == WELCOME) {
            page(body, "🛡️", Ui.PRIMARY_SOFT, "Welcome to Eye Safe Kids",
                    "Keeps little eyes at a safe distance from the screen.\n\n"
                            + "• Darkens, locks or warns when a face comes too close\n"
                            + "• Each child gets their own safe distance and rules\n"
                            + "• Timed eye breaks (20-20-20 rule)\n"
                            + "• Works over YouTube, Netflix, games and chats\n"
                            + "• Everything stays on this phone\n\nSetup takes about 2 minutes.");
            Ui.button(this, body, "Get started", true, v -> next());
            return;
        }
        if (s == CONSENT) {
            page(body, "👨‍👧", Ui.PURPLE_SOFT, "For parents and guardians",
                    "Eye Safe Kids is set up by a parent or guardian on the phone a child uses. It uses the camera on this phone "
                            + "to measure screen distance. Camera pictures are never saved or uploaded; children's faces are kept only "
                            + "as number codes on this phone, and you can delete them at any time.");
            LinearLayout c = Ui.card(this, body);
            final CheckBox ok = new CheckBox(this);
            ok.setText(L.t("I am the parent or legal guardian (18+) of the children who use this phone, and I agree to the Privacy Policy and Terms of Use."));
            ok.setTextColor(Ui.INK);
            ok.setButtonTintList(ColorStateList.valueOf(Ui.PRIMARY));
            c.addView(ok);
            LinearLayout links = new LinearLayout(this);
            TextView pp = Ui.text(this, links, "Privacy Policy", 15, Ui.PRIMARY, true);
            pp.setPadding(0, Ui.dp(this, 10), Ui.dp(this, 24), 0);
            pp.setOnClickListener(v -> HelpActivity.openUrl(this, Legal.PRIVACY_URL));
            TextView tu = Ui.text(this, links, "Terms of Use", 15, Ui.PRIMARY, true);
            tu.setPadding(0, Ui.dp(this, 10), 0, 0);
            tu.setOnClickListener(v -> HelpActivity.openUrl(this, Legal.TERMS_URL));
            c.addView(links);
            Ui.button(this, body, "Agree and continue", true, v -> {
                if (!ok.isChecked()) { Toast.makeText(this, L.t("Please tick the box to continue"), Toast.LENGTH_SHORT).show(); return; }
                getSharedPreferences("eyeguard", MODE_PRIVATE).edit().putLong("consentAt", System.currentTimeMillis()).apply();
                next();
            });
            return;
        }
        if (s == QUESTIONS) { questions(body); return; }
        if (isPerm(s)) { permPage(body, s); return; }
        if (s == APPS) {
            page(body, "📱", Ui.PRIMARY_SOFT, "Where should Eye Safe Kids watch?",
                    "The camera works only in these apps, so it saves battery and stays off in Maps, the camera and everything else.");
            LinearLayout c = Ui.card(this, body);
            int mode = !st.onlyChosenApps ? 1 : appsCustom ? 2 : 0;
            String[][] o = {
                    {"⭐", "Recommended: video, social media, chats & games", "YouTube, Netflix, Instagram, Snapchat, WhatsApp, Hotstar, Free Fire, BGMI, Roblox… (best for most families)"},
                    {"🌐", "Every app", "Safest, but uses more battery"},
                    {"✋", "Let me choose", "Pick apps from the list of installed apps"}};
            for (int i = 0; i < o.length; i++) {
                final int k = i;
                if (i > 0) Ui.divider(this, c);
                TextView mark = Ui.text(this, null, mode == i ? "✓" : "", 22, Ui.PRIMARY, true);
                Ui.row(this, c, Ui.icon(this, o[i][0], Ui.PRIMARY_SOFT, 40), o[i][1], o[i][2], mark, v -> {
                    appsCustom = k == 2;
                    st.onlyChosenApps = k != 1;
                    if (k == 0) { st.apps.clear(); java.util.Collections.addAll(st.apps, Store.POPULAR_APPS); }
                    st.save();
                    if (k == 2) startActivity(new Intent(this, AppsActivity.class));
                    build();
                });
            }
            Ui.button(this, body, "Continue", true, v -> {
                if (st.onlyChosenApps && st.apps.isEmpty()) { Toast.makeText(this, L.t("Choose at least one app"), Toast.LENGTH_SHORT).show(); return; }
                next();
            });
            return;
        }
        if (s == DIST) {
            page(body, "📏", Ui.BLUE_SOFT, "Safe distance from the screen",
                    "If a face comes closer than this, the screen goes dark. You can set a different distance for each child later.");
            LinearLayout c = Ui.card(this, body);
            final float[] ft = {1.0f, 1.5f, 2.0f};
            String[] labels = {"1 ft (30 cm)", "1.5 ft (45 cm) · recommended", "2 ft (60 cm) · strict"};
            String[] notes = {"For older children", "A good everyday distance for phones", "For young children or tablets"};
            for (int i = 0; i < ft.length; i++) {
                final float v = ft[i];
                if (i > 0) Ui.divider(this, c);
                TextView mark = Ui.text(this, null, Math.abs(st.childFt - v) < 0.01f ? "✓" : "", 22, Ui.PRIMARY, true);
                Ui.row(this, c, null, labels[i], notes[i], mark, x -> {
                    st.childFt = v;
                    st.everyone.limitFt = v;
                    for (com.eyeguard.app.data.Person p : st.people) if (!p.parent) p.rules.limitFt = v;
                    st.save();
                    build();
                });
            }
            Ui.button(this, body, "Continue", true, v -> next());
            return;
        }
        if (s == OFTEN) {
            page(body, "⏱️", Ui.BLUE_SOFT, "How often to check",
                    "Recommended: every 15 seconds. The camera turns on for a moment at slightly random times, so it uses little battery. "
                            + "As soon as a face is near the safe limit it watches non-stop until the child moves back.");
            LinearLayout c = Ui.card(this, body);
            final int[] secs = {0, 15, 30, 60};
            String[] labels = {"Always (safest, most battery)", "Every 15 s (recommended)", "Every 30 s", "Every 1 min"};
            for (int i = 0; i < secs.length; i++) {
                final int v = secs[i];
                if (i > 0) Ui.divider(this, c);
                TextView mark = Ui.text(this, null, st.checkEverySec == v ? "✓" : "", 20, Ui.PRIMARY, true);
                Ui.row(this, c, null, labels[i], null, mark, x -> { st.checkEverySec = v; st.save(); build(); });
            }
            Ui.button(this, body, "Continue", true, v -> next());
            return;
        }
        if (s == PIN) {
            page(body, "🔐", Ui.PURPLE_SOFT, "Set a parent PIN",
                    "With a PIN, children can't change settings or switch Eye Safe Kids off. Choose 4–8 digits and keep it to yourself.");
            Ui.button(this, body, "Set PIN", true, v -> Ui.askText(this, "New parent PIN", "", true, pin -> {
                if (pin.length() < 4) { Toast.makeText(this, L.t("Use at least 4 digits"), Toast.LENGTH_SHORT).show(); return; }
                Ui.askText(this, "Type the PIN again", "", true, again -> {
                    if (!again.equals(pin)) { Toast.makeText(this, L.t("PINs didn't match"), Toast.LENGTH_SHORT).show(); return; }
                    st.setPin(pin);
                    Store.parentUnlocked(15 * 60 * 1000L);
                    next();
                });
            }));
            // with children, a PIN is needed so they can't switch things off or give themselves more time
            if (st.usedBy == 2 && !st.appLockOn) Ui.button(this, body, "Later", false, v -> next());
            else Ui.note(this, body, "Needed so children can't change settings or switch protection off.").setGravity(Gravity.CENTER);
            return;
        }
        if (s == CHILD) {
            boolean has = !st.people.isEmpty();
            page(body, "🧒", Ui.PINK_SOFT, has ? "Your children" : "Add your first child",
                    has ? L.f("You've added %d. You can add more anytime from the home screen.", st.people.size())
                            : "Give them a name and a safe distance, then scan their face so Eye Safe Kids knows the rules for them.");
            Ui.button(this, body, has ? "Add another child" : "Add a child", !has, v -> {
                Person p = st.newPerson();
                st.save();
                startActivity(new Intent(this, PersonActivity.class).putExtra("id", p.id).putExtra("new", true));
            });
            Ui.button(this, body, has ? "Continue" : "Later — protect everyone the same way", has, v -> next());
            return;
        }
        page(body, "✅", Ui.PRIMARY_SOFT, "You're all set",
                "Protection turns on now and stays on. It starts again by itself after the phone is unlocked or restarted.\n\n"
                        + "Only a parent can switch it off, in Settings.\n\nNeed help? Tap ? on the home screen.");
        Ui.button(this, body, "Turn on protection", true, v -> {
            st.setupDone = true;
            st.wantRunning = true;
            st.save();
            GuardService.start(this);
            com.eyeguard.app.data.Cloud.event(this, "protection_on");
            com.eyeguard.app.data.Cloud.maybeSync(this, 0, null);
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
            finish();
        });
    }

    // ------------------------------------------------------------------ quick questions
    private static String stepName(int s) {
        switch (s) {
            case LANGUAGE: return "language"; case WELCOME: return "welcome"; case QUESTIONS: return "questions";
            case CONSENT: return "consent"; case PIN: return "pin"; case CHILD: return "child"; case DONE: return "done";
            default: return "perm" + s;
        }
    }

    private void questions(LinearLayout body) {
        page(body, "👋", Ui.PRIMARY_SOFT, "A few quick questions", "Eye Safe Kids sets everything up from your answers. You can change anything later.");
        LinearLayout c = Ui.card(this, body);
        Ui.title(this, c, "Whose eyes are we protecting?");
        chips(c, new String[]{L.t("My child's"), L.t("My child's and mine"), L.t("Only mine")}, qWho, i -> { qWho = i; build(); });
        if (qWho == 0 || qWho == 1) {
            Ui.space(this, c, 10);
            Ui.title(this, c, "How old is your child?");
            Ui.note(this, c, "With more than one child, choose the youngest.");
            chips(c, new String[]{L.t("Under 6"), L.t("6 to 10"), L.t("11 to 17")}, qAge, i -> { qAge = i; build(); });
            Ui.space(this, c, 10);
            toggle(c, L.t("Healthy daily screen time and bedtime (recommended)"), qHealthy, on -> { qHealthy = on; build(); });
        }
        Ui.space(this, c, 10);
        Ui.title(this, c, "Keep private apps locked?");
        Ui.note(this, c, "They stay dark until you open them with your PIN or face. Optional.");
        toggle(c, "🏦  " + L.t("Banking & UPI apps"), qMoney, on -> { qMoney = on; build(); });
        toggle(c, "💬  " + L.t("Dating apps"), qDating, on -> { qDating = on; build(); });
        toggle(c, "🖼️  " + L.t("Photos & gallery"), qPhotos, on -> { qPhotos = on; build(); });
        Ui.button(this, body, "Continue", true, v -> {
            if (qWho < 0) { Toast.makeText(this, L.t("Please choose whose eyes to protect"), Toast.LENGTH_SHORT).show(); return; }
            if (qWho != 2 && qAge < 0) { Toast.makeText(this, L.t("Please choose your child's age"), Toast.LENGTH_SHORT).show(); return; }
            applyAnswers();
            next();
        });
    }

    /** Sets sensible defaults from the answers. Everything can be changed later. */
    private void applyAnswers() {
        st.usedBy = qWho;
        st.onlyChosenApps = true;
        if (st.apps.isEmpty()) java.util.Collections.addAll(st.apps, Store.POPULAR_APPS);
        boolean kids = qWho != 2;
        // safe distance: little arms can't hold a phone far away, so younger children get a reachable limit
        float ft = !kids ? 1.25f : qAge == 0 ? 1.0f : qAge == 1 ? 1.25f : 1.5f;
        st.childFt = ft;
        st.everyone.limitFt = ft;
        for (Person p : st.people) if (!p.parent) p.rules.limitFt = ft;
        st.gentleFirst = true;
        int daily = 0, weekend = 0;
        if (kids && qHealthy) {
            daily = qAge == 0 ? 60 : qAge == 1 ? 120 : 180;
            weekend = daily + (qAge == 0 ? 30 : 60);
            st.bedtimeOn = true;
            st.bedStartMin = qAge == 0 ? 20 * 60 : qAge == 1 ? 21 * 60 : 22 * 60;
            st.bedEndMin = qAge == 0 ? 7 * 60 : 6 * 60 + 30;
        } else {
            st.bedtimeOn = false;
        }
        st.defaultDailyMin = daily;
        st.defaultWeekendMin = weekend;
        // a child's own phone: the limits also apply to faces not added yet
        if (qWho == 0) { st.everyone.dailyLimitMin = daily; st.everyone.weekendLimitMin = weekend; }
        for (Person p : st.people) if (!p.parent) { p.rules.dailyLimitMin = daily; p.rules.weekendLimitMin = weekend; }
        int locked = 0;
        if (qMoney) locked += AppsActivity.lockGroup(this, st, AppsActivity.MONEY, AppsActivity.MONEY_WORDS);
        if (qDating) locked += AppsActivity.lockGroup(this, st, AppsActivity.DATING, AppsActivity.DATING_WORDS);
        if (qPhotos) locked += AppsActivity.lockGroup(this, st, AppsActivity.PHOTOS, AppsActivity.PHOTOS_WORDS);
        if (qMoney || qDating || qPhotos) st.appLockOn = true;
        st.save();
        com.eyeguard.app.data.Cloud.event(this, "answers_who" + qWho + "_age" + qAge + (qHealthy ? "_limits" : "") + (locked > 0 ? "_lock" : ""));
    }

    private interface IntSink { void set(int i); }
    private interface BoolSink { void set(boolean on); }

    private void chips(LinearLayout parent, String[] labels, int selected, IntSink sink) {
        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < labels.length; i++) {
            final int k = i;
            TextView b = new TextView(this);
            b.setText(labels[i]);
            b.setTextSize(16);
            b.setTextColor(i == selected ? android.graphics.Color.WHITE : Ui.INK);
            b.setGravity(Gravity.CENTER_VERTICAL);
            int p = Ui.dp(this, 14);
            b.setPadding(p, p, p, p);
            android.graphics.drawable.GradientDrawable bg = Ui.round(i == selected ? Ui.PRIMARY : 0xFFF3F7F7, Ui.dp(this, 14));
            b.setBackground(bg);
            b.setText((i == selected ? "✓  " : "") + labels[i]);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = Ui.dp(this, 8);
            b.setOnClickListener(v -> sink.set(k));
            wrap.addView(b, lp);
        }
        parent.addView(wrap);
    }

    private void toggle(LinearLayout parent, String label, boolean on, BoolSink sink) {
        TextView b = new TextView(this);
        b.setText((on ? "☑  " : "☐  ") + label);
        b.setTextSize(16);
        b.setTextColor(Ui.INK);
        int p = Ui.dp(this, 12);
        b.setPadding(p, p, p, p);
        b.setBackground(Ui.round(on ? Ui.PRIMARY_SOFT : 0xFFF3F7F7, Ui.dp(this, 14)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = Ui.dp(this, 8);
        b.setOnClickListener(v -> sink.set(!on));
        parent.addView(b, lp);
    }

    private void registerBack() {
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::goBack);
        }
    }

    private void goBack() {
        if (pos > 0) { pos--; asked = false; build(); } else finish();
    }

    @Override
    @android.annotation.SuppressLint("GestureBackNavigation")   // Android 13+ uses the OnBackInvokedCallback above
    public void onBackPressed() {
        if (pos > 0) { pos--; asked = false; build(); } else super.onBackPressed();
    }

    private void page(LinearLayout body, String emoji, int bg, String title, String text) {
        body.addView(Ui.icon(this, emoji, bg, 96));
        Ui.space(this, body, 20);
        Ui.text(this, body, title, 26, Ui.INK, true).setGravity(Gravity.CENTER);
        Ui.space(this, body, 10);
        Ui.text(this, body, text, 16, Ui.MUTED, false).setGravity(step() == WELCOME ? Gravity.START : Gravity.CENTER);
        Ui.space(this, body, 22);
    }

    private void permPage(LinearLayout body, final int which) {
        String[] info = info(which);
        page(body, info[0], Ui.BLUE_SOFT, info[1], info[2]);
        if (required(which)) {
            TextView req = Ui.text(this, body, "Required — Eye Safe Kids can't protect without this.", 14, Ui.WARN, true);
            req.setGravity(Gravity.CENTER);
        }
        Ui.button(this, body, info[3], true, v -> { asked = true; Perms.request(this, which); });
        if ((which == Perms.TAMPER || which == Perms.USAGE) && Build.VERSION.SDK_INT >= 33) {
            Ui.space(this, body, 8);
            LinearLayout tip = Ui.card(this, body);
            tip.setBackground(Ui.round(Ui.WARN_SOFT, Ui.dp(this, 18)));
            Ui.title(this, tip, "Switch is grey or says 'restricted setting'?");
            Ui.note(this, tip, "1. Tap the switch once, then tap Close.\n"
                    + "2. Tap 'Open App info' below.\n"
                    + "3. Tap ⋮ (top right) → 'Allow restricted settings' and confirm.\n"
                    + "4. Come back here and tap 'Open setting' again.");
            Ui.button(this, tip, "Open App info", false, v -> Perms.openAppInfo(this));
        }
        if (which == Perms.BATTERY) {
            // Phones show this setting in many different ways, and some can't be read back. Never block setup here.
            TextView rec = Ui.text(this, body, asked
                    ? "Done it? Tap Continue. Eye Safe Kids will remind you later if the phone still stops it."
                    : "Recommended — keeps protection running all day.", 14, Ui.MUTED, false);
            rec.setGravity(Gravity.CENTER);
            Ui.button(this, body, asked ? "Continue" : "Skip for now", asked, v -> next());
        } else if (!required(which)) Ui.button(this, body, "Not now", false, v -> next());
    }

    private static String[] info(int which) {
        switch (which) {
            case Perms.CAMERA: return new String[]{"📷", "Use the front camera",
                    "Eye Safe Kids looks at faces to measure how close they are. Pictures are checked on the phone and thrown away immediately — never saved or sent.",
                    "Allow camera"};
            case Perms.OVERLAY: return new String[]{"🌙", "Darken the screen over other apps",
                    "Needed to cover YouTube, games or chats when someone is too close. Find Eye Safe Kids in the list and switch it on.",
                    "Open setting"};
            case Perms.USAGE: return new String[]{"📱", "Know which app is open",
                    "So the camera works only in YouTube, games, chats and other kids' apps, and stays off everywhere else to save battery.\n\n"
                            + "Tap the button, choose Eye Safe Kids and switch it on.",
                    "Open setting"};
            case Perms.NOTIFY: return new String[]{"🔔", "Show a small notification",
                    "Android requires a notification while protection runs in the background.", "Allow notifications"};
            case Perms.TAMPER: return new String[]{"🧰", "Always on + tamper protection",
                    "Turns protection back on whenever the phone is unlocked, locks the screen if you choose that, and (with a parent PIN) "
                            + "stops children switching Eye Safe Kids off. Tap the button, choose 'Installed apps' → Eye Safe Kids → switch on.",
                    "Set up"};
            case Perms.BATTERY: return new String[]{"🔋", "Keep running in the background",
                    "Some phones close apps to save battery. Tap the button, open Eye Safe Kids if a list appears, then switch on "
                            + "'Allow background usage' or choose 'Unrestricted' / 'Don't optimise'. Then come back here. "
                            + "Eye Safe Kids itself is light on battery.", "Open setting"};
            case Perms.UPDATES: return new String[]{"⬆️", "Automatic updates",
                    "Lets Eye Safe Kids install its own new versions. Switch on 'Allow from this source'.", "Open setting"};
            default: return new String[]{"🔒", "Allow screen locking",
                    "Needed only if you choose 'Lock the phone'. Also stops the app being uninstalled without switching this off first.", "Allow"};
        }
    }
}
