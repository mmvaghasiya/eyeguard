package com.eyeguard.app;

import android.app.Activity;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.guard.GuardService;

/** Step-by-step first-time setup. Each step explains why it is needed; granted steps move on by themselves. */
public final class SetupActivity extends Activity {
    private static final int WELCOME = 0, PERMS_START = 1, PIN = PERMS_START + Perms.COUNT, CHILD = PIN + 1, DONE = CHILD + 1;
    private static final int[] ORDER = {Perms.CAMERA, Perms.OVERLAY, Perms.NOTIFY, Perms.TAMPER, Perms.BATTERY, Perms.UPDATES, Perms.ADMIN};
    private Store st;
    private int step;
    private boolean askedThisStep;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        st = Store.get(this);
        step = b != null ? b.getInt("step") : getIntent().getIntExtra("step", WELCOME);
    }

    @Override protected void onSaveInstanceState(Bundle b) { super.onSaveInstanceState(b); b.putInt("step", step); }

    @Override
    protected void onResume() {
        super.onResume();
        // came back from a system screen: if it was granted, go on
        if (askedThisStep && isPermStep(step) && Perms.ok(this, ORDER[step - PERMS_START])) next();
        else build();
    }

    @Override
    public void onRequestPermissionsResult(int c, String[] p, int[] r) {
        if (isPermStep(step) && Perms.ok(this, ORDER[step - PERMS_START])) next(); else build();
    }

    private static boolean isPermStep(int s) { return s >= PERMS_START && s < PIN; }

    private void next() {
        step++;
        askedThisStep = false;
        while (isPermStep(step) && (Perms.ok(this, ORDER[step - PERMS_START]) || (ORDER[step - PERMS_START] == Perms.NOTIFY && Build.VERSION.SDK_INT < 33))) step++;
        if (step == PIN && st.hasPin()) step++;
        build();
    }

    private void build() {
        if (isPermStep(step) && Perms.ok(this, ORDER[step - PERMS_START])) { next(); return; }
        LinearLayout body = Ui.screen(this, null, null, false);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        int total = DONE;
        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(total);
        bar.setProgress(step);
        bar.setProgressTintList(ColorStateList.valueOf(Ui.PRIMARY));
        body.addView(bar, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, Ui.dp(this, 8)));
        if (step > WELCOME && step < DONE) {
            TextView s = Ui.note(this, body, "Step " + step + " of " + (total - 1));
            s.setPadding(0, Ui.dp(this, 6), 0, 0);
        }
        Ui.space(this, body, 34);

        if (step == WELCOME) {
            page(body, "🛡️", Ui.PRIMARY_SOFT, "Welcome to Eye Safe Kids",
                    "Keeps little eyes at a safe distance from the screen.\n\n"
                            + "• Darkens or locks the phone when a face comes too close\n"
                            + "• Each child gets their own safe distance and rules\n"
                            + "• Timed eye breaks (20-20-20 rule)\n"
                            + "• Works over YouTube, Netflix, games and chats\n"
                            + "• Everything stays on this phone — no photos are stored or sent\n\n"
                            + "Setup takes about 3 minutes.");
            Ui.button(this, body, "Get started", true, v -> next());
            return;
        }
        if (isPermStep(step)) { permPage(body, ORDER[step - PERMS_START]); return; }
        if (step == PIN) {
            page(body, "🔐", Ui.PURPLE_SOFT, "Set a parent PIN",
                    "With a PIN, children can't change settings, switch Eye Safe Kids off, or remove it. "
                            + "Choose 4–8 digits and keep it to yourself.");
            Ui.button(this, body, "Set PIN", true, v -> Ui.askText(this, "New parent PIN", "", true, pin -> {
                if (pin.length() < 4) { Toast.makeText(this, "Use at least 4 digits", Toast.LENGTH_SHORT).show(); return; }
                Ui.askText(this, "Type the PIN again", "", true, again -> {
                    if (!again.equals(pin)) { Toast.makeText(this, "PINs didn't match", Toast.LENGTH_SHORT).show(); return; }
                    st.setPin(pin);
                    Store.parentUnlocked(15 * 60 * 1000L);
                    next();
                });
            }));
            Ui.button(this, body, "Skip for now", false, v -> next());
            return;
        }
        if (step == CHILD) {
            boolean has = !st.people.isEmpty();
            page(body, "🧒", Ui.PINK_SOFT, has ? "Your children" : "Add your first child",
                    has ? "You've added " + st.people.size() + (st.people.size() == 1 ? " person" : " people")
                            + ". You can add more anytime from the home screen."
                            : "Give them a name and a safe distance, then scan their face so Eye Safe Kids knows the rules for them.");
            Ui.button(this, body, has ? "Add another child" : "Add a child", !has, v -> {
                Person p = st.newPerson();
                st.save();
                startActivity(new Intent(this, PersonActivity.class).putExtra("id", p.id).putExtra("new", true));
            });
            Ui.button(this, body, has ? "Continue" : "Skip — protect everyone the same way", has, v -> next());
            return;
        }
        // DONE
        page(body, "✅", Ui.PRIMARY_SOFT, "You're all set",
                "Protection turns on now and stays on — it starts again by itself whenever the phone is unlocked or restarted.\n\n"
                        + "Only a parent can switch it off, from Eye Safe Kids's settings.");
        Ui.button(this, body, "Turn on protection", true, v -> {
            st.setupDone = true;
            st.wantRunning = true;
            st.save();
            GuardService.start(this);
            startActivity(new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP));
            finish();
        });
    }

    private void page(LinearLayout body, String emoji, int bg, String title, String text) {
        body.addView(Ui.icon(this, emoji, bg, 96));
        Ui.space(this, body, 20);
        TextView t = Ui.text(this, body, title, 26, Ui.INK, true);
        t.setGravity(Gravity.CENTER);
        Ui.space(this, body, 10);
        TextView d = Ui.text(this, body, text, 16, Ui.MUTED, false);
        d.setGravity(step == WELCOME ? Gravity.START : Gravity.CENTER);
        Ui.space(this, body, 24);
    }

    private void permPage(LinearLayout body, final int which) {
        String[] info = info(which);
        page(body, info[0], Ui.BLUE_SOFT, info[1], info[2]);
        Ui.button(this, body, info[3], true, v -> { askedThisStep = true; Perms.request(this, which); });
        if (which == Perms.TAMPER && Build.VERSION.SDK_INT >= 33) {
            Ui.space(this, body, 8);
            LinearLayout tip = Ui.card(this, body);
            tip.setBackground(Ui.round(Ui.WARN_SOFT, Ui.dp(this, 18)));
            Ui.title(this, tip, "Switch greyed out?");
            Ui.note(this, tip, "Android blocks this for apps not from the Play Store until you allow it once:\n"
                    + "1. Tap 'Open App info' below\n2. Tap ⋮ (top right) → 'Allow restricted settings'\n3. Come back and tap the button above again");
            Ui.button(this, tip, "Open App info", false, v -> Perms.openAppInfo(this));
        }
        boolean optional = which == Perms.ADMIN || which == Perms.UPDATES || which == Perms.NOTIFY || which == Perms.BATTERY;
        Ui.button(this, body, optional ? "Skip" : "Skip (not recommended)", false, v -> next());
    }

    private static String[] info(int which) {
        switch (which) {
            case Perms.CAMERA: return new String[]{"📷", "Use the front camera",
                    "Eye Safe Kids looks at faces to measure how close they are. Pictures are checked on the phone and thrown away immediately — never saved or sent.",
                    "Allow camera"};
            case Perms.OVERLAY: return new String[]{"🌙", "Darken the screen over other apps",
                    "Needed to cover YouTube, games or chats when someone is too close.\nFind Eye Safe Kids in the list and switch it on.",
                    "Open setting"};
            case Perms.NOTIFY: return new String[]{"🔔", "Show a small notification",
                    "Android requires a notification while protection runs in the background.", "Allow notifications"};
            case Perms.TAMPER: return new String[]{"🧰", "Always on + tamper protection",
                    "Turns protection back on whenever the phone is unlocked, and (with a parent PIN) stops children from "
                            + "force-stopping, restricting or uninstalling Eye Safe Kids.\n\nTap the button, choose 'Installed apps' → Eye Safe Kids → switch on.",
                    "Open Accessibility"};
            case Perms.BATTERY: return new String[]{"🔋", "Keep running in the background",
                    "Stops the phone's battery saver from closing Eye Safe Kids. Eye Safe Kids itself is light on battery: "
                            + "it sleeps when the screen is off and checks slowly when nobody is near.", "Allow"};
            case Perms.UPDATES: return new String[]{"⬆️", "Automatic updates",
                    "Lets Eye Safe Kids install its own new versions, so you never have to download an APK again.\nSwitch on 'Allow from this source'.",
                    "Open setting"};
            default: return new String[]{"🔒", "Block uninstalling",
                    "Makes Eye Safe Kids a device admin so it can't be uninstalled without first being switched off in settings "
                            + "(which the PIN protects). Also lets it lock the screen on older phones.", "Activate"};
        }
    }
}
