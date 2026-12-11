package com.eyeguard.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;

import com.eyeguard.app.data.Store;
import com.eyeguard.app.guard.GuardService;

/** "Report a problem": an email to support with the details needed to fix it (no photos, no faces). */
public final class Support {
    private Support() {}

    public static String details(Activity a) {
        Store st = Store.get(a);
        StringBuilder b = new StringBuilder();
        b.append("App version: ").append(Updater.installedName(a)).append('\n');
        b.append("Phone: ").append(Build.MANUFACTURER).append(' ').append(Build.MODEL).append(" · Android ").append(Build.VERSION.RELEASE)
                .append(" (API ").append(Build.VERSION.SDK_INT).append(")\n");
        b.append("Protection: ").append(st.wantRunning ? "on" : "off").append(" · running: ").append(GuardService.isRunning())
                .append(" · status: ").append(GuardService.status()).append('\n');
        String[] names = {"camera", "overlay", "notifications", "tamper", "battery", "updates", "usage access"};
        b.append("Permissions:");
        for (int i = 0; i < Perms.COUNT && i < names.length; i++)
            if (Perms.available(a, i)) b.append(' ').append(names[i]).append('=').append(Perms.ok(a, i) ? "yes" : "NO");
        b.append('\n');
        b.append("Chosen apps only: ").append(st.onlyChosenApps).append(" (").append(st.apps.size()).append(" apps) · check every ")
                .append(st.checkEverySec).append(" s · auto-add: ").append(st.autoAddApps).append('\n');
        int kids = 0, faces = 0;
        for (com.eyeguard.app.data.Person p : st.people) { if (!p.parent) kids++; faces += p.faces.size(); }
        b.append("Children: ").append(kids).append(" · face samples: ").append(faces).append(" · everyone else: ")
                .append(st.everyone.enabled ? st.everyone.limitFt + " ft" : "off").append('\n');
        b.append("App Lock: ").append(st.appLockOn).append(" · strict: ").append(st.strict).append(" · sensitivity: ").append(st.sensitivity).append('\n');
        return b.toString();
    }

    public static void report(Activity a) {
        String body = L.t("What happened? (for example: no warning while watching YouTube)") + "\n\n\n\n---\n" + details(a)
                + "\n--- Recent errors ---\n" + com.eyeguard.app.data.ErrorLog.text(8);
        try {
            a.startActivity(new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:support.scankar@gmail.com"))
                    .putExtra(Intent.EXTRA_SUBJECT, "Eye Safe Kids problem report (" + Updater.installedName(a) + ")")
                    .putExtra(Intent.EXTRA_TEXT, body));
        } catch (Exception e) {
            android.widget.Toast.makeText(a, "support.scankar@gmail.com", android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
