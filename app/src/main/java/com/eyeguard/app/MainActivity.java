package com.eyeguard.app;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Store;
import com.eyeguard.app.guard.GuardService;

public final class MainActivity extends Activity {
    static boolean unlocked;
    private Store st;
    private final Handler h = new Handler(Looper.getMainLooper());
    private TextView statusLine;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        st = Store.get(this);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (st.hasPin() && !unlocked) askPin(); else build();
    }

    @Override
    protected void onPause() {
        super.onPause();
        h.removeCallbacksAndMessages(null);
    }

    private void askPin() {
        LinearLayout[] o = new LinearLayout[1];
        LinearLayout body = Ui.page(this, o);
        body.setGravity(Gravity.CENTER_HORIZONTAL);
        Ui.text(this, body, "🔒", 54, Ui.INK, false).setGravity(Gravity.CENTER);
        Ui.title(this, body, "Parent PIN needed").setGravity(Gravity.CENTER);
        Ui.note(this, body, "EyeGuard settings are protected.").setGravity(Gravity.CENTER);
        Ui.button(this, body, "Enter PIN", true, v -> Ui.askText(this, "Parent PIN", "", true, pin -> {
            if (st.checkPin(pin)) { unlocked = true; build(); }
            else Toast.makeText(this, "Wrong PIN", Toast.LENGTH_SHORT).show();
        }));
    }

    private void build() {
        LinearLayout[] o = new LinearLayout[1];
        LinearLayout body = Ui.page(this, o);

        Ui.text(this, body, "EyeGuard", 30, Ui.INK, true);
        Ui.note(this, body, "Darkens or locks the phone when a face comes too close to the screen.");
        spacer(body, 14);

        // --- protection on/off ---
        LinearLayout c = Ui.card(this, body);
        boolean on = GuardService.isRunning();
        Ui.title(this, c, on ? "🟢  Protection is ON" : "⚪  Protection is OFF");
        statusLine = Ui.note(this, c, on ? GuardService.status() : "Works over YouTube, Netflix, games and chat apps once started.");
        Button toggle = Ui.button(this, c, on ? "Stop protection" : "Start protection", !on, v -> {
            if (GuardService.isRunning()) {
                st.wantRunning = false; st.save();
                GuardService.stop(this);
                h.postDelayed(this::build, 300);
            } else startProtection();
        });
        if (on) Ui.tint(toggle, 0xFFFDECEA, Ui.DANGER);
        Ui.button(this, c, "Test distance live", false, v -> startActivity(new Intent(this, CameraActivity.class).putExtra("mode", CameraActivity.MODE_TEST)));

        // --- setup checklist ---
        buildChecklist(body);

        // --- people ---
        LinearLayout pc = Ui.card(this, body);
        Ui.title(this, pc, "Protected people");
        Ui.note(this, pc, "Add each child (and anyone else) with their own safe distance. Their face is recognised automatically.");
        for (Person p : st.people) {
            Ui.divider(this, pc);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.VERTICAL);
            Ui.text(this, row, p.name, 16, Ui.INK, true);
            String info = "Safe distance " + Ui.ft(p.limitFt) + " ft · " + p.faces.size() + " face samples · "
                    + (p.calibrated() ? "calibrated ✓" : "not calibrated");
            Ui.note(this, row, p.faces.isEmpty() ? info + "\n⚠ No face added yet" : info);
            row.setOnClickListener(v -> openPerson(p.id));
            row.setPadding(0, Ui.dp(this, 2), 0, Ui.dp(this, 2));
            pc.addView(row);
        }
        Ui.button(this, pc, "+ Add person", true, v -> {
            Person p = st.newPerson();
            st.save();
            openPerson(p.id);
        });

        // --- everyone else ---
        LinearLayout uc = Ui.card(this, body);
        Ui.title(this, uc, "Anyone else (eye protection for all)");
        Switch sw = new Switch(this);
        sw.setText("Also protect faces that are not added above");
        sw.setTextColor(Ui.INK);
        sw.setChecked(st.unknownOn);
        uc.addView(sw);
        LinearLayout stepHolder = new LinearLayout(this);
        stepHolder.setOrientation(LinearLayout.VERTICAL);
        uc.addView(stepHolder);
        Ui.feetStepper(this, stepHolder, st.unknownFt, v -> { st.unknownFt = v; st.save(); });
        stepHolder.setVisibility(st.unknownOn ? android.view.View.VISIBLE : android.view.View.GONE);
        sw.setOnCheckedChangeListener((x, isOn) -> {
            st.unknownOn = isOn; st.save();
            stepHolder.setVisibility(isOn ? android.view.View.VISIBLE : android.view.View.GONE);
        });

        // --- action ---
        LinearLayout ac = Ui.card(this, body);
        Ui.title(this, ac, "When someone is too close");
        RadioGroup rg = new RadioGroup(this);
        String[] labels = {"Darken the screen (comes back when they move back)", "Lock the phone right away",
                "Darken first, lock if still too close after " + st.lockDelaySec + " s"};
        for (int i = 0; i < 3; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setId(100 + i);
            rb.setText(labels[i]);
            rb.setTextColor(Ui.INK);
            rb.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
            rg.addView(rb);
        }
        rg.check(100 + st.mode);
        rg.setOnCheckedChangeListener((g, id) -> { st.mode = id - 100; st.save(); build(); });
        ac.addView(rg);
        CheckBox pause = new CheckBox(this);
        pause.setText("Pause videos and music while the screen is dark");
        pause.setTextColor(Ui.INK);
        pause.setChecked(st.pauseMedia);
        pause.setOnCheckedChangeListener((x, v) -> { st.pauseMedia = v; st.save(); });
        ac.addView(pause);
        CheckBox facing = new CheckBox(this);
        facing.setText("Only react when the eyes face the screen");
        facing.setTextColor(Ui.INK);
        facing.setChecked(st.requireFacing);
        facing.setOnCheckedChangeListener((x, v) -> { st.requireFacing = v; st.save(); });
        ac.addView(facing);

        // --- PIN ---
        LinearLayout kc = Ui.card(this, body);
        Ui.title(this, kc, "Parent PIN");
        Ui.note(this, kc, st.hasPin() ? "A PIN is needed to open these settings or stop protection."
                : "Stops children from turning protection off.");
        Ui.button(this, kc, st.hasPin() ? "Change or remove PIN" : "Set a PIN", false, v ->
                Ui.askText(this, "New PIN (leave empty to remove)", "", true, pin -> {
                    st.setPin(pin);
                    Toast.makeText(this, pin.isEmpty() ? "PIN removed" : "PIN saved", Toast.LENGTH_SHORT).show();
                    build();
                }));

        Ui.note(this, body, "\nBattery: the camera checks about twice a second when nobody is near, faster only when a face is close, and stops when the screen is off. Everything stays on this phone; no photos are saved or sent.");

        if (on) refreshStatusLater();
    }

    private void refreshStatusLater() {
        h.postDelayed(() -> {
            if (statusLine != null && GuardService.isRunning()) {
                statusLine.setText(GuardService.status());
                refreshStatusLater();
            }
        }, 1500);
    }

    private void spacer(LinearLayout p, int dp) {
        android.view.View v = new android.view.View(this);
        p.addView(v, new LinearLayout.LayoutParams(1, Ui.dp(this, dp)));
    }

    private void openPerson(String id) {
        startActivity(new Intent(this, PersonActivity.class).putExtra("id", id));
    }

    // ---- permissions ----

    private boolean hasCamera() { return checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED; }
    private boolean hasOverlay() { return Settings.canDrawOverlays(this); }
    private boolean hasNotify() {
        return Build.VERSION.SDK_INT < 33 || checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED;
    }
    private boolean hasAdmin() {
        DevicePolicyManager dpm = (DevicePolicyManager) getSystemService(DEVICE_POLICY_SERVICE);
        return dpm.isAdminActive(new ComponentName(this, AdminReceiver.class));
    }
    private boolean hasBattery() {
        return ((PowerManager) getSystemService(POWER_SERVICE)).isIgnoringBatteryOptimizations(getPackageName());
    }

    private void buildChecklist(LinearLayout body) {
        boolean needAdmin = st.mode != Store.MODE_DARK;
        if (hasCamera() && hasOverlay() && hasNotify() && (!needAdmin || hasAdmin()) && hasBattery()) return;
        LinearLayout c = Ui.card(this, body);
        ((android.graphics.drawable.GradientDrawable) c.getBackground()).setColor(Ui.WARN_SOFT);
        Ui.title(this, c, "Finish setup");
        if (!hasCamera()) Ui.button(this, c, "1. Allow camera", true, v -> requestPermissions(new String[]{Manifest.permission.CAMERA}, 1));
        if (!hasOverlay()) Ui.button(this, c, "2. Allow 'Display over other apps' (to darken the screen)", true, v ->
                startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))));
        if (!hasNotify()) Ui.button(this, c, "3. Allow notifications", false, v -> requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 2));
        if (needAdmin && !hasAdmin()) Ui.button(this, c, "4. Allow EyeGuard to lock the screen", true, v -> {
            Intent i = new Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN);
            i.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, new ComponentName(this, AdminReceiver.class));
            i.putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Needed so EyeGuard can lock the phone when a face is too close.");
            startActivity(i);
        });
        if (!hasBattery()) Ui.button(this, c, "5. Keep running in background (battery setting)", false, v -> {
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
            } catch (Exception e) {
                startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
            }
        });
        Ui.note(this, c, "Step 5 stops the phone from killing EyeGuard in the background. EyeGuard itself uses little power.");
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] p, int[] r) {
        build();
    }

    private void startProtection() {
        if (!hasCamera()) { requestPermissions(new String[]{Manifest.permission.CAMERA}, 1); return; }
        if (!hasOverlay() && st.mode != Store.MODE_LOCK) {
            new AlertDialog.Builder(this).setMessage("To darken the screen over other apps, allow 'Display over other apps' for EyeGuard.")
                    .setPositiveButton("Open setting", (d, w) -> startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton("Cancel", null).show();
            return;
        }
        if (st.people.isEmpty() && !st.unknownOn) {
            Toast.makeText(this, "Add a person or turn on 'Anyone else' first", Toast.LENGTH_LONG).show();
            return;
        }
        st.wantRunning = true;
        st.save();
        GuardService.start(this);
        h.postDelayed(this::build, 400);
    }
}
