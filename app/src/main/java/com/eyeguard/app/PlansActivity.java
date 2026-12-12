package com.eyeguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.eyeguard.app.data.Cloud;
import com.eyeguard.app.data.License;

import org.json.JSONArray;
import org.json.JSONObject;

/** Trial status, plans and "invite a friend". Each plan covers this one phone. */
public final class PlansActivity extends Activity {
    private int selected = 3;
    private boolean busy;

    @Override
    protected void onResume() {
        super.onResume();
        build();
        Cloud.maybeSync(this, 0, this::build);
        if (Pay.viaPlay()) Pay.restore(this, () -> Cloud.maybeSync(this, 0, this::build));
    }

    private JSONArray plans() {
        JSONObject last = Cloud.last(this);
        JSONArray a = last == null ? null : last.optJSONArray("plans");
        if (a != null && a.length() > 0) return a;
        a = new JSONArray();
        String[] ids = {"m1", "m3", "m6", "m12"};
        int[] months = {1, 3, 6, 12}, rupees = {25, 65, 115, 199};
        try {
            for (int i = 0; i < 4; i++) {
                JSONObject o = new JSONObject();
                o.put("id", ids[i]); o.put("months", months[i]); o.put("rupees", rupees[i]); o.put("play", "esk_" + ids[i]);
                a.put(o);
            }
        } catch (Exception ignored) {}
        return a;
    }

    private static String planName(int months) {
        return months == 12 ? L.t("1 year") : months == 1 ? L.t("1 month") : L.f("%d months", months);
    }

    private void build() {
        LinearLayout body = Ui.screen(this, null, null, true);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER_HORIZONTAL);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{0xFF0E7C66, 0xFF19A88B});
        g.setCornerRadius(Ui.dp(this, 26));
        hero.setBackground(g);
        int p = Ui.dp(this, 22);
        hero.setPadding(p, p, p, p);
        hero.addView(Ui.icon(this, "👑", 0x33FFFFFF, 64));
        Ui.space(this, hero, 10);
        Ui.text(this, hero, "Eye Safe Kids Premium", 24, Color.WHITE, true).setGravity(Gravity.CENTER);
        Ui.text(this, hero, License.statusLine(this), 15, 0xEEFFFFFF, false).setGravity(Gravity.CENTER);
        body.addView(hero);
        Ui.space(this, body, 14);

        LinearLayout f = Ui.card(this, body);
        Ui.title(this, f, "Everything included");
        Ui.note(this, f, "✓ Unlimited children with their own rules\n✓ Darken, lock, beep or voice warnings\n✓ Eye breaks (20-20-20)\n"
                + "✓ Bedtime and daily screen time\n✓ App Lock for private apps\n✓ Manage from a parent's phone\n✓ Free updates");

        JSONArray plans = plans();
        selected = Math.max(0, Math.min(plans.length() - 1, selected));
        Ui.section(this, body, "Choose a plan");
        int perMonthBase = 0;
        for (int i = 0; i < plans.length(); i++) {
            JSONObject pl = plans.optJSONObject(i);
            if (pl.optInt("months") == 1) perMonthBase = pl.optInt("rupees");
        }
        for (int i = 0; i < plans.length(); i++) {
            final int idx = i;
            JSONObject pl = plans.optJSONObject(i);
            int months = Math.max(1, pl.optInt("months")), rupees = pl.optInt("rupees");
            LinearLayout c = new LinearLayout(this);
            c.setGravity(Gravity.CENTER_VERTICAL);
            int pad = Ui.dp(this, 16);
            c.setPadding(pad, pad, pad, pad);
            GradientDrawable bg = Ui.round(i == selected ? 0xFFF1FAF7 : Color.WHITE, Ui.dp(this, 18));
            bg.setStroke(Ui.dp(this, i == selected ? 2 : 1), i == selected ? Ui.PRIMARY : 0xFFDCE4E6);
            c.setBackground(bg);
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            Ui.text(this, t, planName(months), 17, Ui.INK, true);
            String per = L.f("₹%d / month", Math.round(rupees / (float) months));
            if (perMonthBase > 0 && months > 1) {
                int save = Math.round(100 - 100f * rupees / (perMonthBase * months));
                if (save > 0) per += " · " + L.f("save %d%%", save);
            }
            Ui.note(this, t, per);
            c.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            c.addView(Ui.text(this, null, "₹" + rupees, 22, Ui.PRIMARY_DARK, true));
            c.setOnClickListener(v -> { selected = idx; build(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(this, 10);
            body.addView(c, lp);
        }
        final JSONObject pl = plans.optJSONObject(selected);
        Ui.button(this, body, busy ? L.t("Please wait…") : L.f("Pay ₹%d", pl.optInt("rupees")), true, v -> buy(pl));
        Ui.space(this, body, 6);
        Ui.note(this, body, Pay.viaPlay()
                ? L.t("Paid with Google Play. Renews automatically; cancel any time in Google Play → Subscriptions.")
                : L.t("One-time payment with UPI, card or net banking (Razorpay). No auto-renew.")).setGravity(Gravity.CENTER);
        Ui.note(this, body, L.t("One plan covers this phone only. Time you buy is added after any free days you still have."))
                .setGravity(Gravity.CENTER);

        referral(body);
    }

    private void buy(JSONObject plan) {
        if (busy) return;
        if (!License.paymentsLive(this)) {
            new AlertDialog.Builder(this).setTitle(L.t("Early access"))
                    .setMessage(L.t("Payments open soon. Until then Eye Safe Kids is free to use on this phone."))
                    .setPositiveButton(L.t("OK"), null).show();
            return;
        }
        busy = true;
        build();
        Pay.buy(this, plan, () -> {
            busy = false;
            Toast.makeText(this, L.t("Thank you! Your plan is active."), Toast.LENGTH_LONG).show();
            build();
        }, msg -> {
            busy = false;
            build();
            new AlertDialog.Builder(this).setMessage(msg).setPositiveButton(L.t("OK"), null).show();
        });
        if (!Pay.viaPlay()) getWindow().getDecorView().postDelayed(() -> { busy = false; build(); }, 4000);
    }

    // ------------------------------------------------------------------ invite a friend
    private void referral(LinearLayout body) {
        JSONObject last = Cloud.last(this);
        JSONObject ref = last == null ? null : last.optJSONObject("referral");
        Ui.section(this, body, "Invite friends");
        LinearLayout c = Ui.card(this, body);
        int days = ref == null ? 30 : ref.optInt("days", 30), minDays = ref == null ? 3 : ref.optInt("minDays", 3);
        String reward = days % 30 == 0 ? (days == 30 ? L.t("1 month") : L.f("%d months", days / 30)) : L.f("%d days", days);
        Ui.title(this, c, L.f("You both get %s free", reward));
        Ui.note(this, c, L.f("Share your code. When a friend adds it in a new install and uses Eye Safe Kids on %d days, you both get %s free.", minDays, reward));
        String code = ref == null ? "" : ref.optString("code");
        if (code.isEmpty()) {
            Ui.note(this, c, "Connect to the internet to get your code.");
        } else {
            TextView big = Ui.text(this, c, code, 30, Ui.PRIMARY_DARK, true);
            big.setGravity(Gravity.CENTER);
            big.setLetterSpacing(0.15f);
            big.setTextIsSelectable(true);
            Ui.button(this, c, "Share my code", true, v -> {
                String text = L.f("I use Eye Safe Kids to protect my child's eyes: the screen goes dark when they hold the phone too close. "
                        + "Use my code %1$s and we both get %2$s free.", code, reward)
                        + "\nhttps://play.google.com/store/apps/details?id=com.eyesafekids.app&referrer=" + code;
                startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), null));
            });
        }
        String used = ref == null ? "" : ref.optString("usedCode");
        if (!used.isEmpty()) {
            Ui.note(this, c, ref.optBoolean("rewarded") ? L.f("Friend's code %s used · reward added ✓", used)
                    : L.f("Friend's code %1$s used · reward after %2$d days of use", used, minDays));
        } else {
            Ui.button(this, c, "I have a friend's code", Ui.PRIMARY_SOFT, Ui.PRIMARY_DARK, v ->
                    Ui.askText(this, "Friend's code", "", false, t -> {
                        JSONObject x = new JSONObject();
                        try { x.put("code", t.trim()); } catch (Exception ignored) {}
                        Cloud.postAsync(this, "referral", x, (r, e) -> {
                            if (e != null) new AlertDialog.Builder(this).setMessage(L.t(e)).setPositiveButton(L.t("OK"), null).show();
                            else Toast.makeText(this, L.t("Code added ✓"), Toast.LENGTH_LONG).show();
                            build();
                        });
                    }));
        }
    }
}
