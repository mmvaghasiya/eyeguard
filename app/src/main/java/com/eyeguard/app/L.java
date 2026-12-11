package com.eyeguard.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;
import android.view.View;

import org.json.JSONObject;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * App language. English text in the code is the key; translations live in assets/i18n/&lt;code&gt;.json.
 * Missing translations fall back to English, so a partly translated language still works.
 */
public final class L {
    /** {code, name in its own language}. "" = follow the phone's language. */
    public static final String[][] LANGS = {
            {"", "Phone language"}, {"en", "English"}, {"hi", "हिन्दी"}, {"gu", "ગુજરાતી"}, {"mr", "मराठी"},
            {"ta", "தமிழ்"}, {"te", "తెలుగు"}, {"kn", "ಕನ್ನಡ"}, {"bn", "বাংলা"}, {"es", "Español"},
            {"ml", "മലയാളം"}, {"pa", "ਪੰਜਾਬੀ"}, {"ur", "اردو"},
            {"pt", "Português"}, {"fr", "Français"}, {"de", "Deutsch"}, {"id", "Bahasa Indonesia"}, {"ar", "العربية"},
            {"ru", "Русский"}, {"tr", "Türkçe"},
    };

    private static Map<String, String> map = new HashMap<>();
    private static String active = "en";

    private L() {}

    public static synchronized void init(Context c) {
        SharedPreferences sp = c.getApplicationContext().getSharedPreferences("eyeguard", Context.MODE_PRIVATE);
        String chosen = sp.getString("lang", "");
        String code = TextUtils.isEmpty(chosen) ? Locale.getDefault().getLanguage() : chosen;
        if (code.equals(active) && !map.isEmpty()) return;
        active = code;
        map = new HashMap<>();
        if (code.equals("en")) return;
        try (InputStream in = c.getAssets().open("i18n/" + code + ".json")) {
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[8192];
            int n;
            while ((n = in.read(b)) > 0) bo.write(b, 0, n);
            JSONObject o = new JSONObject(bo.toString("UTF-8"));
            for (java.util.Iterator<String> it = o.keys(); it.hasNext(); ) {
                String k = it.next();
                map.put(k, o.getString(k));
            }
        } catch (Exception ignored) {
            // no translation for this language yet: English
        }
    }

    /** Languages that actually have a translation in this build (plus phone language and English). */
    public static java.util.List<String[]> available(Context c) {
        java.util.List<String[]> out = new java.util.ArrayList<>();
        java.util.Set<String> have = new java.util.HashSet<>();
        try {
            for (String f : c.getAssets().list("i18n")) have.add(f.replace(".json", ""));
        } catch (Exception ignored) {}
        for (String[] l : LANGS) if (l[0].isEmpty() || l[0].equals("en") || have.contains(l[0])) out.add(l);
        return out;
    }

    public static String chosen(Context c) {
        return c.getApplicationContext().getSharedPreferences("eyeguard", Context.MODE_PRIVATE).getString("lang", "");
    }

    public static void choose(Context c, String code) {
        c.getApplicationContext().getSharedPreferences("eyeguard", Context.MODE_PRIVATE).edit().putString("lang", code).apply();
        active = "";
        init(c);
    }

    public static String nameOf(String code) {
        for (String[] l : LANGS) if (l[0].equals(code)) return l[1];
        return code;
    }

    /** Translate a fixed English text. */
    public static String t(String english) {
        if (english == null) return null;
        String v = map.get(english);
        return v != null ? v : english;
    }

    /** Translate a template like "Protect %s", then fill it in. */
    public static String f(String english, Object... args) {
        try {
            return String.format(t(english), args);
        } catch (Exception e) {
            return String.format(english, args);
        }
    }

    public static boolean rtl() { return active.equals("ar"); }

    public static void applyDirection(View root) {
        root.setLayoutDirection(rtl() ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
    }
}
