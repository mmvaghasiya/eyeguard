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
                        new AlertDialog.Builder(this).setTitle("Turn off protection?")
                                .setMessage("The screen will no longer react to faces being too close until you turn it on again.")
                                .setPositiveButton("Turn off", (d, w) -> { st.wantRunning = false; st.save(); GuardService.stop(this); build(); })
                                .setNegativeButton("Cancel", (d, w) -> build())
                                .setOnCancelListener(d -> build()).show();
                    }
                });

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

        Ui.section(this, body, "Parent PIN");
        LinearLayout pin = Ui.card(this, body);
        Ui.row(this, pin, Ui.icon(this, "🔐", Ui.PURPLE_SOFT, 44), st.hasPin() ? "Change PIN" : "Set a PIN",
                st.hasPin() ? "Protects settings, switching off and uninstalling" : "Recommended — children can change settings without it",
                null, v -> Ui.askText(this, "New PIN (4–8 digits)", "", true, a -> {
                    if (a.length() < 4) { Toast.makeText(this, "Use at least 4 digits", Toast.LENGTH_SHORT).show(); return; }
                    Ui.askText(this, "Type the PIN again", "", true, b -> {
                        if (!a.equals(b)) { Toast.makeText(this, "PINs didn't match", Toast.LENGTH_SHORT).show(); return; }
                        st.setPin(a);
                        Store.parentUnlocked(10 * 60 * 1000L);
                        Toast.makeText(this, "PIN saved", Toast.LENGTH_SHORT).show();
                        build();
                    });
                }));
        if (st.hasPin()) {
            Ui.divider(this, pin);
            Ui.row(this, pin, Ui.icon(this, "🗑️", Ui.DANGER_SOFT, 44), "Remove PIN", "Anyone could change settings", null,
                    v -> new AlertDialog.Builder(this).setMessage("Remove the parent PIN?")
                            .setPositiveButton("Remove", (d, w) -> { st.setPin(""); build(); })
                            .setNegativeButton("Cancel", null).show());
        }

        Ui.section(this, body, "Permissions");
        LinearLayout pm = Ui.card(this, body);
        String[][] items = {
                {"📷", "Camera"}, {"🌙", "Darken over other apps"}, {"🔔", "Notification"},
                {"🧰", "Always on + tamper protection"}, {"🔒", "Block uninstalling"},
                {"🔋", "Run in background"}, {"⬆️", "Automatic updates"}};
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
        final TextView msg = Ui.note(this, up, "Version " + Updater.installedName(this) + ". New versions download and install by themselves."
                + (Updater.lastMessage.isEmpty() ? "" : "\n" + Updater.lastMessage));
        Ui.button(this, up, "Check for updates now", false, v -> {
            msg.setText("Checking…");
            Updater.checkNow(this, m -> runOnUiThread(() -> msg.setText(m)));
        });

        Ui.section(this, body, "Privacy");
        LinearLayout pr = Ui.card(this, body);
        Ui.note(this, pr, "Camera pictures are checked on this phone and thrown away straight away. Nothing is uploaded. "
                + "Faces are saved only as anonymous number codes, never as photos.");
        Ui.row(this, pr, Ui.icon(this, "\u2709\uFE0F", Ui.BLUE_SOFT, 40), "Help & support", "support.scankar@gmail.com", null, v -> {
            try {
                startActivity(new android.content.Intent(android.content.Intent.ACTION_SENDTO, android.net.Uri.parse("mailto:support.scankar@gmail.com"))
                        .putExtra(android.content.Intent.EXTRA_SUBJECT, "Eye Safe Kids help (" + Updater.installedName(this) + ")"));
            } catch (Exception ignored) {}
        });
        Ui.space(this, body, 6);
        Ui.button(this, body, "Run setup again", false, v -> startActivity(new Intent(this, SetupActivity.class).putExtra("step", 1)));
    }
}
