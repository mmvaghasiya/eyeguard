package com.eyeguard.app.guard;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.eyeguard.app.L;
import com.eyeguard.app.Ui;
import com.eyeguard.app.data.LockLog;
import com.eyeguard.app.data.Person;
import com.eyeguard.app.data.Store;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * App Lock: apps the parent locked go dark the moment they open, for everyone, until the parent PIN
 * is entered (or, if allowed, a parent's face is seen). An unlock lasts until the phone is locked, or
 * until the app has been left for more than {@link #AWAY_MS} (so a quick switch to messages for an OTP
 * does not ask again). Every attempt is written to the report. Runs on the main thread.
 */
final class AppLock {
    static final long AWAY_MS = 3 * 60 * 1000L;

    private final Context c;
    private final Store st;
    private final WindowManager wm;
    private final Set<String> unlocked = new HashSet<>();
    private final Map<String, Long> lastInFront = new HashMap<>();
    private View view;
    private String shownPkg;
    private String shownName;
    private TextView dots, status;
    private final StringBuilder pin = new StringBuilder();
    private boolean whoLogged, wrongLogged;

    AppLock(Context c, Store st) {
        this.c = c;
        this.st = st;
        wm = (WindowManager) c.getSystemService(Context.WINDOW_SERVICE);
    }

    private int shownMode;
    // "My face only" apps keep checking who is there while open (a few seconds every ~20 s)
    private static final long RECHECK_EVERY_MS = 20_000L, RECHECK_WINDOW_MS = 3_500L;
    private String recheckPkg;
    private long recheckUntil, nextRecheckAt;
    private int strangerStrikes;
    private boolean parentSeenThisCheck, otherSeenThisCheck;

    boolean showing() { return view != null; }

    /** The camera is needed while a lock screen that a face can open is up, or during a face-only check. */
    boolean wantsCamera() {
        if (view != null) return shownMode != Store.LOCK_PIN;
        return recheckPkg != null && SystemClock.elapsedRealtime() < recheckUntil;
    }

    /** Is this person allowed to keep the face-only app that is open now? */
    boolean allowedNow(com.eyeguard.app.data.Person p) { return st.canOpen(recheckPkg, p); }

    boolean rechecking() { return view == null && recheckPkg != null && SystemClock.elapsedRealtime() < recheckUntil; }

    /** During a face-only check: what the camera saw in one picture. */
    void recheckSeen(boolean parent, boolean other) {
        if (parent) parentSeenThisCheck = true;
        if (other) otherSeenThisCheck = true;
    }

    private void recheckTick(String pkg, long now) {
        boolean faceOnlyOpen = pkg != null && unlocked.contains(pkg) && st.lockModeFor(pkg) == Store.LOCK_FACE_ONLY && st.appLockOn;
        if (!faceOnlyOpen) { recheckPkg = null; strangerStrikes = 0; return; }
        if (!pkg.equals(recheckPkg)) { recheckPkg = pkg; nextRecheckAt = now + RECHECK_EVERY_MS; strangerStrikes = 0; return; }
        if (recheckUntil > 0 && now >= recheckUntil) {           // a check just ended
            recheckUntil = 0;
            if (otherSeenThisCheck && !parentSeenThisCheck) strangerStrikes++; else if (parentSeenThisCheck) strangerStrikes = 0;
            if (strangerStrikes >= 2) {                           // someone else is using it: lock again
                unlocked.remove(pkg);
                strangerStrikes = 0;
                recheckPkg = null;
                return;
            }
        }
        if (now >= nextRecheckAt && recheckUntil == 0) {
            parentSeenThisCheck = otherSeenThisCheck = false;
            recheckUntil = now + RECHECK_WINDOW_MS;
            nextRecheckAt = now + RECHECK_EVERY_MS;
        }
    }

    /** Called with the app in front, a few times a second. Returns true while a lock screen is up. */
    boolean onForeground(String pkg) {
        long now = SystemClock.elapsedRealtime();
        if (pkg != null && unlocked.contains(pkg)) lastInFront.put(pkg, now);
        // an unlock ends when the app has been left for a while
        java.util.Iterator<String> it = unlocked.iterator();
        while (it.hasNext()) {
            String p = it.next();
            Long t = lastInFront.get(p);
            if (!p.equals(pkg) && (t == null || now - t > AWAY_MS)) it.remove();
        }
        recheckTick(pkg, now);
        boolean need = st.appLockOn && pkg != null && !pkg.isEmpty() && st.lockedApps.contains(pkg) && !unlocked.contains(pkg);
        if (need) {
            if (!pkg.equals(shownPkg)) show(pkg);
            return true;
        }
        hide();
        return false;
    }

    /** Phone locked or screen off: every app locks again. */
    void relockAll() {
        unlocked.clear();
        hide();
    }

    /** A face was recognised while the lock screen is up. */
    void faceSeen(Person p) {
        if (view == null || p == null) return;
        if (st.canOpen(shownPkg, p) && shownMode != Store.LOCK_PIN) {
            LockLog.add(c, shownPkg, shownName, p.name, LockLog.PARENT_FACE);
            open();
        } else if (!whoLogged) {
            whoLogged = true;
            LockLog.setWhoOfLast(c, shownPkg, p.name);
        }
    }

    // ------------------------------------------------------------------ lock screen

    private void show(String pkg) {
        hide();
        shownPkg = pkg;
        shownName = label(pkg);
        shownMode = st.lockModeFor(pkg);
        whoLogged = wrongLogged = false;
        pin.setLength(0);
        LockLog.add(c, pkg, shownName, "", LockLog.BLOCKED);

        LinearLayout box = new LinearLayout(c);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setGravity(Gravity.CENTER);
        box.setBackgroundColor(0xFF0B1A1C);
        int pad = Ui.dp(c, 28);
        box.setPadding(pad, pad, pad, pad);

        text(box, "🔒", 54, Color.WHITE, false);
        text(box, L.f("%s is locked", shownName), 24, Color.WHITE, true);
        text(box, shownMode == Store.LOCK_FACE_ONLY ? L.t("Only a parent can open it, by looking at the camera.")
                : shownMode == Store.LOCK_FACE_OR_PIN ? L.t("A parent can open it by looking at the camera, or with the parent PIN.")
                : L.t("Ask a parent to enter the PIN."), 15, 0xFFB8CCCF, false);
        dots = text(box, "", 30, Color.WHITE, true);
        dots.setLetterSpacing(0.4f);
        status = text(box, "", 14, 0xFFFFB4A8, false);

        String[] keys = {"1", "2", "3", "4", "5", "6", "7", "8", "9", "⌫", "0", "✓"};
        for (int r = 0; r < (shownMode == Store.LOCK_FACE_ONLY ? 0 : 4); r++) {
            LinearLayout row = new LinearLayout(c);
            row.setGravity(Gravity.CENTER);
            for (int k = 0; k < 3; k++) {
                final String key = keys[r * 3 + k];
                TextView b = new TextView(c);
                b.setText(key);
                b.setTextSize(24);
                b.setTextColor(Color.WHITE);
                b.setGravity(Gravity.CENTER);
                GradientDrawable bg = new GradientDrawable();
                bg.setShape(GradientDrawable.OVAL);
                bg.setColor(key.equals("✓") ? Ui.PRIMARY : 0x22FFFFFF);
                b.setBackground(bg);
                int s = Ui.dp(c, 68), m = Ui.dp(c, 8);
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(s, s);
                lp.setMargins(m, m, m, m);
                b.setOnClickListener(v -> key(key));
                row.addView(b, lp);
            }
            box.addView(row);
        }
        TextView home = text(box, L.t("Go to home screen"), 16, 0xFF8FE3CF, true);
        home.setPadding(0, Ui.dp(c, 18), 0, 0);
        home.setOnClickListener(v -> goHome());

        WindowManager.LayoutParams lp = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN | WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.OPAQUE);
        if (Build.VERSION.SDK_INT >= 28)
            lp.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        // scrolls on small screens and in landscape, so the PIN keys are always reachable
        android.widget.ScrollView sv = new android.widget.ScrollView(c);
        sv.setFillViewport(true);
        sv.addView(box, new android.widget.FrameLayout.LayoutParams(-1, -1));
        try {
            wm.addView(sv, lp);
            view = sv;
        } catch (Exception e) {
            view = null;
            shownPkg = null;
        }
    }

    private void key(String k) {
        if (status != null) status.setText("");
        if (k.equals("⌫")) { if (pin.length() > 0) pin.setLength(pin.length() - 1); }
        else if (k.equals("✓")) { check(); return; }
        else if (pin.length() < 8) pin.append(k);
        StringBuilder d = new StringBuilder();
        for (int i = 0; i < pin.length(); i++) d.append('•');
        dots.setText(d);   // confirmed with ✓, so wrong guesses are counted
    }

    private void check() {
        int r = st.hasPin() ? st.tryPin(pin.toString()) : 0;
        if (r == 1) {
            LockLog.add(c, shownPkg, shownName, L.t("Parent"), LockLog.PIN);
            open();
            return;
        }
        if (pin.length() > 0 || r < 0) {
            status.setText(Store.pinRefused(r));
            if (!wrongLogged) { wrongLogged = true; LockLog.add(c, shownPkg, shownName, "", LockLog.WRONG_PIN); }
        }
        pin.setLength(0);
        dots.setText("");
    }

    private void open() {
        if (shownPkg != null) {
            unlocked.add(shownPkg);
            lastInFront.put(shownPkg, SystemClock.elapsedRealtime());
        }
        hide();
    }

    void hide() {
        if (view != null) {
            try { wm.removeView(view); } catch (Exception ignored) {}
        }
        view = null;
        shownPkg = null;
        pin.setLength(0);
    }

    private void goHome() {
        try {
            c.startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } catch (Exception ignored) {}
    }

    private TextView text(LinearLayout parent, String s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setGravity(Gravity.CENTER);
        if (bold) t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setPadding(0, Ui.dp(c, 6), 0, Ui.dp(c, 6));
        parent.addView(t);
        return t;
    }

    String label(String pkg) {
        try {
            return String.valueOf(c.getPackageManager().getApplicationLabel(c.getPackageManager().getApplicationInfo(pkg, 0)));
        } catch (Exception e) {
            return pkg;
        }
    }
}
