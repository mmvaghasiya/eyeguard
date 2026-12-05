package com.eyeguard.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.eyeguard.app.data.License;

/** Trial status and plans. Each plan covers this one phone. */
public final class PlansActivity extends Activity {
    private int selected = 3;

    @Override
    protected void onResume() {
        super.onResume();
        build();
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
                + "✓ Strict anti-cheat mode and tamper protection\n✓ Daily reports\n✓ Free updates");

        Ui.section(this, body, "Choose a plan");
        for (int i = 0; i < License.PLANS.length; i++) {
            final int idx = i;
            License.Plan pl = License.PLANS[i];
            LinearLayout c = new LinearLayout(this);
            c.setGravity(Gravity.CENTER_VERTICAL);
            int pad = Ui.dp(this, 16);
            c.setPadding(pad, pad, pad, pad);
            GradientDrawable bg = Ui.round(i == selected ? 0xFFF1FAF7 : Color.WHITE, Ui.dp(this, 18));
            bg.setStroke(Ui.dp(this, i == selected ? 2 : 1), i == selected ? Ui.PRIMARY : 0xFFDCE4E6);
            c.setBackground(bg);
            LinearLayout t = new LinearLayout(this);
            t.setOrientation(LinearLayout.VERTICAL);
            Ui.text(this, t, pl.name, 17, Ui.INK, true);
            Ui.note(this, t, pl.perMonth);
            c.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView price = Ui.text(this, null, pl.price, 22, Ui.PRIMARY_DARK, true);
            c.addView(price);
            c.setOnClickListener(v -> { selected = idx; build(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = Ui.dp(this, 10);
            body.addView(c, lp);
        }
        License.Plan pl = License.PLANS[selected];
        Ui.button(this, body, "Pay " + pl.price + " with UPI", true, v -> {
            if (!License.PAYMENTS_LIVE) {
                new AlertDialog.Builder(this).setTitle("Early access")
                        .setMessage("Payments open soon. Until then Eye Safe Kids is free to use on this phone.")
                        .setPositiveButton("OK", null).show();
            }
        });
        Ui.space(this, body, 6);
        Ui.note(this, body, "One plan covers this phone only (ID " + License.deviceId(this) + "). "
                + "Each child's phone needs its own plan. Pay with any UPI app; no auto-renewal surprises — you are reminded before renewal.")
                .setGravity(Gravity.CENTER);
    }
}
