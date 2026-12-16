package com.eyeguard.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.eyeguard.app.data.Store;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Parent chooses the apps in which Eye Safe Kids watches the screen distance. */
public final class AppsActivity extends Activity {
    private static final class App { String pkg, name; Drawable icon; }

    private Store st;
    private final List<App> apps = new ArrayList<>();
    private LinearLayout list;
    private TextView count;
    private String filter = "";
    /** true: choosing apps for App Lock; false: choosing apps for eye protection. */
    private boolean lockMode;
    private java.util.Set<String> set;

    // Suggestions for App Lock, by installed package or by words in the app's name.
    static final String[] MONEY = {"com.google.android.apps.nbu.paisa.user", "net.one97.paytm", "com.phonepe.app", "in.org.npci.upiapp",
            "com.dreamplug.androidapp", "com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus", "com.csam.icici.bank.imobile", "com.snapwork.hdfc",
            "com.axis.mobile", "com.msf.kbank.mobile", "com.bankofbaroda.mconnect", "com.pnb.pnbone", "com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge",
            "com.mobikwik_new", "com.amazon.mShop.android.shopping.pay", "com.zerodha.kite3", "com.nextbillion.groww", "com.upstox.pro", "com.paypal.android.p2pmobile"};
    static final String[] MONEY_WORDS = {"bank", "upi", "wallet", "pay ", " pay", "paytm", "phonepe", "demat", "trading"};
    static final String[] SHOP = {"com.grofers.customerapp", "com.zeptoconsumerapp", "in.swiggy.android", "com.application.zomato",
            "in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping", "com.flipkart.android", "com.myntra.android",
            "com.bigbasket.mobileapp", "com.jpl.jiomart", "com.meesho.supply", "com.dunzo.user", "com.ajio.android", "com.nykaa.app",
            "com.olacabs.customer", "com.ubercab", "com.rapido.passenger", "com.makemytrip", "in.bookmyshow.android"};
    static final String[] DATING = {"com.tinder", "com.bumble.app", "co.hinge.app", "com.aisle.app", "com.trulymadly.android.app",
            "com.okcupid.okcupid", "com.happn.app", "com.badoo.mobile", "com.taimi.android", "com.grindrapp.android"};
    static final String[] DATING_WORDS = {"dating", "tinder", "bumble", "hinge"};
    static final String[] PHOTOS = {"com.google.android.apps.photos", "com.sec.android.gallery3d", "com.miui.gallery",
            "com.coloros.gallery3d", "com.oneplus.gallery", "com.vivo.gallery", "com.android.gallery3d"};
    static final String[] PHOTOS_WORDS = {"gallery", "photos"};

    /** Locks every installed app of a group (used by the setup questions). Returns how many. */
    static int lockGroup(android.content.Context c, Store st, String[] pkgs, String[] words) {
        int n = 0;
        android.content.pm.PackageManager pm = c.getPackageManager();
        java.util.Set<String> want = new java.util.HashSet<>(java.util.Arrays.asList(pkgs));
        for (android.content.pm.ResolveInfo r : pm.queryIntentActivities(
                new android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_LAUNCHER), 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(c.getPackageName())) continue;
            String label = String.valueOf(r.loadLabel(pm)).toLowerCase(java.util.Locale.ROOT);
            boolean hit = want.contains(pkg);
            for (String w : words) if (label.contains(w)) hit = true;
            if (hit && st.lockedApps.add(pkg)) n++;
        }
        return n;
    }
    static final String[] SYSTEM = {"com.android.settings", "com.android.vending", "com.sec.android.app.samsungapps", "com.google.android.packageinstaller"};

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        st = Store.get(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!st.parentActive()) { finish(); return; }
        lockMode = getIntent().getBooleanExtra("lock", false);
        set = lockMode ? st.lockedApps : st.apps;
        build();
    }

    private static boolean matches(App a, String[] pkgs, String[] words) {
        for (String p : pkgs) if (p.equals(a.pkg)) return true;
        if (words != null) {
            String n = " " + a.name.toLowerCase(Locale.ROOT) + " ";
            for (String w : words) if (n.contains(w)) return true;
        }
        return false;
    }

    private void addGroup(String[] pkgs, String[] words) {
        int n = 0;
        for (App a : apps) if (matches(a, pkgs, words) && set.add(a.pkg)) n++;
        st.save();
        fill();
        android.widget.Toast.makeText(this, n == 0 ? L.t("None of these apps are installed") : L.f("%d apps added", n), android.widget.Toast.LENGTH_SHORT).show();
    }

    private void build() {
        if (lockMode) { buildLock(); return; }
        LinearLayout body = Ui.screen(this, "Apps to protect", "The camera works only while one of these apps is open.", true);

        LinearLayout top = Ui.card(this, body);
        Ui.switchRow(this, top, "📱", Ui.PRIMARY_SOFT, "Only in the chosen apps",
                st.onlyChosenApps ? "Camera stays off in Maps, Camera, Settings and every other app · saves battery"
                        : "Off: protects in every app (uses more battery)",
                st.onlyChosenApps, (s, on) -> { st.onlyChosenApps = on; st.save(); build(); });
        if (st.onlyChosenApps && !Perms.ok(this, Perms.USAGE)) {
            Ui.divider(this, top);
            TextView fix = Ui.text(this, null, "Turn on", 14, Ui.WARN, true);
            Ui.row(this, top, Ui.icon(this, "⚠️", Ui.WARN_SOFT, 40), "Allow 'Usage access'",
                    "Needed to know which app is open. Until then protection waits.", fix,
                    v -> Perms.request(this, Perms.USAGE));
        }
        if (!st.onlyChosenApps) return;
        Ui.divider(this, top);
        Ui.switchRow(this, top, "✨", Ui.BLUE_SOFT, "Add apps used a lot automatically",
                st.autoAddApps ? L.f("On · an app used over %d minutes in a day is added (never ones you switched off)", st.autoAddMinutes)
                        : L.t("Off · only the apps you chose"),
                st.autoAddApps, (s, on) -> { st.autoAddApps = on; st.save(); build(); });

        listCard(body);
    }

    private void buildLock() {
        LinearLayout body = Ui.screen(this, "Locked apps", "These apps go dark for everyone until a parent unlocks them.", true);
        Ui.section(this, body, "Quick add");
        LinearLayout q = Ui.card(this, body);
        Ui.row(this, q, Ui.icon(this, "🏦", Ui.PRIMARY_SOFT, 40), "Banking & payments", "UPI, bank, wallet and trading apps", null, v -> addGroup(MONEY, MONEY_WORDS));
        Ui.divider(this, q);
        Ui.row(this, q, Ui.icon(this, "🛒", Ui.WARN_SOFT, 40), "Shopping & food delivery", "Blinkit, Zepto, Swiggy, Zomato, Amazon, Flipkart…", null, v -> addGroup(SHOP, null));
        Ui.divider(this, q);
        Ui.row(this, q, Ui.icon(this, "💬", Ui.PINK_SOFT, 40), "Dating apps", "Tinder, Bumble, Hinge, Aisle…", null, v -> addGroup(DATING, DATING_WORDS));
        Ui.divider(this, q);
        Ui.row(this, q, Ui.icon(this, "⚙️", Ui.BLUE_SOFT, 40), "Settings & app stores", "Stops children changing settings or installing apps", null, v -> addGroup(SYSTEM, null));
        listCard(body);
    }

    private void listCard(LinearLayout body) {
        Ui.section(this, body, "Installed apps");
        LinearLayout card = Ui.card(this, body);
        count = Ui.note(this, card, "");
        EditText search = new EditText(this);
        search.setHint(L.t("Search apps"));
        search.setSingleLine(true);
        search.setText(filter);
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable e) { filter = e.toString(); fill(); }
        });
        card.addView(search);
        LinearLayout quick = new LinearLayout(this);
        quick.setOrientation(LinearLayout.HORIZONTAL);
        card.addView(quick);
        TextView b1 = lockMode ? null : Ui.button(this, quick, "Popular apps", false, v -> {
            for (App a : apps) for (String p : Store.POPULAR_APPS) if (p.equals(a.pkg)) set.add(a.pkg);
            st.save(); fill();
        });
        TextView b2 = Ui.button(this, quick, "Clear all", false, v -> { set.clear(); st.save(); fill(); });
        for (TextView b : new TextView[]{b1, b2}) {
            if (b == null) continue;
            LinearLayout.LayoutParams lp = (LinearLayout.LayoutParams) b.getLayoutParams();
            lp.width = 0; lp.weight = 1; lp.rightMargin = Ui.dp(this, 6);
            b.setLayoutParams(lp);
        }
        list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        card.addView(list);

        if (apps.isEmpty()) {
            Ui.note(this, list, "Loading apps…");
            new Thread(this::load, "apps").start();
        } else fill();
    }

    private void load() {
        PackageManager pm = getPackageManager();
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        List<App> out = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (ResolveInfo r : pm.queryIntentActivities(i, 0)) {
            String pkg = r.activityInfo.packageName;
            if (pkg.equals(getPackageName()) || !seen.add(pkg)) continue;
            App a = new App();
            a.pkg = pkg;
            a.name = String.valueOf(r.loadLabel(pm));
            try { a.icon = r.loadIcon(pm); } catch (Exception ignored) {}
            out.add(a);
        }
        Collections.sort(out, (x, y) -> x.name.toLowerCase(Locale.ROOT).compareTo(y.name.toLowerCase(Locale.ROOT)));
        runOnUiThread(() -> { apps.clear(); apps.addAll(out); if (list != null) fill(); });
    }

    private void fill() {
        if (list == null) return;
        list.removeAllViews();
        int on = 0;
        for (App a : apps) if (set.contains(a.pkg)) on++;
        count.setText((lockMode ? L.f("%d apps locked", on) : L.f("%d apps chosen. Eye Safe Kids works only while one of them is open.", on)));
        String f = filter.trim().toLowerCase(Locale.ROOT);
        // chosen apps first
        List<App> sorted = new ArrayList<>();
        for (App a : apps) if (set.contains(a.pkg)) sorted.add(a);
        for (App a : apps) if (!set.contains(a.pkg)) sorted.add(a);
        boolean first = true;
        for (final App a : sorted) {
            if (!f.isEmpty() && !a.name.toLowerCase(Locale.ROOT).contains(f)) continue;
            if (!first) Ui.divider(this, list);
            first = false;
            ImageView iv = new ImageView(this);
            if (a.icon != null) iv.setImageDrawable(a.icon);
            iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
            final Switch sw = Ui.toggle(this, set.contains(a.pkg), (s, v) -> {
                if (v) set.add(a.pkg); else set.remove(a.pkg);
                if (!lockMode) { if (v) st.removedApps.remove(a.pkg); else st.removedApps.add(a.pkg); }
                st.save();
                int n = 0;
                for (App x : apps) if (set.contains(x.pkg)) n++;
                count.setText((lockMode ? L.f("%d apps locked", n) : L.f("%d apps chosen. Eye Safe Kids works only while one of them is open.", n)));
            });
            Ui.row(this, list, iv, a.name, null, sw, v -> sw.toggle());
        }
    }
}
