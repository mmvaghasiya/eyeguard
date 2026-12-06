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

    private void build() {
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
                    "Needed to know which app is open. Until then Eye Safe Kids protects in every app.", fix,
                    v -> Perms.request(this, Perms.USAGE));
        }
        if (!st.onlyChosenApps) return;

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
        TextView b1 = Ui.button(this, quick, "Popular apps", false, v -> {
            for (App a : apps) for (String p : Store.POPULAR_APPS) if (p.equals(a.pkg)) st.apps.add(a.pkg);
            st.save(); fill();
        });
        TextView b2 = Ui.button(this, quick, "Clear all", false, v -> { st.apps.clear(); st.save(); fill(); });
        for (TextView b : new TextView[]{b1, b2}) {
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
        for (App a : apps) if (st.apps.contains(a.pkg)) on++;
        count.setText(L.f("%d apps chosen. Eye Safe Kids works only while one of them is open.", on));
        String f = filter.trim().toLowerCase(Locale.ROOT);
        // chosen apps first
        List<App> sorted = new ArrayList<>();
        for (App a : apps) if (st.apps.contains(a.pkg)) sorted.add(a);
        for (App a : apps) if (!st.apps.contains(a.pkg)) sorted.add(a);
        boolean first = true;
        for (final App a : sorted) {
            if (!f.isEmpty() && !a.name.toLowerCase(Locale.ROOT).contains(f)) continue;
            if (!first) Ui.divider(this, list);
            first = false;
            ImageView iv = new ImageView(this);
            if (a.icon != null) iv.setImageDrawable(a.icon);
            iv.setLayoutParams(new LinearLayout.LayoutParams(Ui.dp(this, 40), Ui.dp(this, 40)));
            final Switch sw = Ui.toggle(this, st.apps.contains(a.pkg), (s, v) -> {
                if (v) st.apps.add(a.pkg); else st.apps.remove(a.pkg);
                st.save();
                int n = 0;
                for (App x : apps) if (st.apps.contains(x.pkg)) n++;
                count.setText(L.f("%d apps chosen. Eye Safe Kids works only while one of them is open.", n));
            });
            Ui.row(this, list, iv, a.name, null, sw, v -> sw.toggle());
        }
    }
}
