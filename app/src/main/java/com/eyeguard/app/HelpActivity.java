package com.eyeguard.app;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Help & guide: what every screen, button and setting does. Tap a topic to open it. */
public final class HelpActivity extends Activity {
    static final String[][] TOPICS = {
            {"👀", "How Eye Safe Kids works",
                    "The front camera looks for faces a few times a second. It measures the space between the eyes, eyes to mouth and the face width, and works out how far the face is from the screen. If a face is closer than its safe distance, Eye Safe Kids reacts in the way you chose (darken, lock, beep, voice or silent).\n\nPictures are checked on the phone and thrown away at once. Nothing is saved or sent."},
            {"🏠", "Home screen",
                    "• Green card: shows if protection is on. 'Turn on' starts it.\n• Premium: your trial or plan.\n• Today: how often each child was too close and their screen time.\n• Children: tap a child to change their rules.\n• Everyone else: rules for faces that are not one of your children.\n• Test distance live: see what the camera sees, with names and distances.\n• ⚙ Settings: speed, sensitivity, PIN, language and more.\n• 🔒 Lock parent controls: hand the phone back to your child."},
            {"🧒", "Adding a child",
                    "1. Tap '+ Add a child' and type their name.\n2. Set their safe distance (1–1.5 ft is good for phones).\n3. Scan their face: only them in front of the camera, good light, slowly turn the head a little.\n4. Calibrate distance: hold the phone exactly 1 ft (30 cm) from their eyes with a tape measure and tap Measure.\n\nTip: scan again with and without glasses, in day and evening light."},
            {"🔒", "App Lock",
                    "Home → App Lock. Turn it on and choose apps to lock (one tap adds all banking & payment, shopping & food delivery, or dating apps). "
                            + "A locked app goes dark the moment it opens, for everyone, until the parent PIN is typed. With 'Parent's face or PIN', a parent "
                            + "added with the 'This is a parent' switch can open it just by looking at the camera. An unlocked app stays open until the phone "
                            + "is locked or the app has been left for over 3 minutes. The Report lists every try: app, time, who and what happened. "
                            + "App Lock is separate from eye protection; both can be on together."},
            {"📱", "Apps to protect and battery",
                    "Settings → When to protect. Choose the apps (YouTube, Netflix, Instagram, games…) in which Eye Safe Kids should watch the distance; "
                            + "in every other app, such as Maps, the camera stays off. 'How often to check': Always watches all the time; "
                            + "15 s to 10 min turns the camera on for a few seconds at slightly random times, and keeps watching while a face is near the limit. "
                            + "Longer gaps save more battery. Android's 'Usage access' is needed so Eye Safe Kids knows which app is open."},
            {"📏", "Safe distance",
                    "Drag the slider, tap − / +, or tap the big number to type any value such as 1.8 or 2.5. Closer than this and the screen reacts. Eye doctors suggest at least 30–40 cm (1–1.3 ft) for phones and more for tablets."},
            {"🌙", "When too close (alert styles)",
                    "• Darken the screen: covers the screen and pauses videos; it comes back as soon as they move back.\n• Lock the phone: locks right away; they must unlock again.\n• Darken, then lock: darkens first, locks if they stay too close for the time you pick.\n• Beep: a warning sound, screen stays on.\n• Voice warning: says 'Too close! Please hold the phone farther away.'\n• Silent: nothing happens, it is only counted in today's report."},
            {"⏸️", "Pause protection for a while",
                    "In a hurry and need the phone close? Tap 'Pause protection (parent)' on the warning screen, 'Pause (parent)' in the notification, or 'Pause protection' on the home screen. Type the parent PIN, tap ✓, then choose: only the app you are in, or everything, and for how long (15 minutes to tomorrow morning). App Lock stays on. Protection comes back by itself. Needs a parent PIN, so children can't use it."},
            {"🌙", "Bedtime and daily screen time",
                    "Settings → Bedtime: between the times you set, kids' apps show a moon screen. Each child's page → Daily screen time: choose how long kids' apps may be used per day (more at weekends if you like). Calls and the home screen always work. With the parent PIN you can give +15, +30 or +60 minutes, or no limit today."},
            {"👨‍👩‍👧", "Family link: control from your own phone",
                    "Install Eye Safe Kids on your own phone too. On your phone: Settings → Family link → 'This is a parent's phone' shows a 6-digit code. On your child's phone: Settings → Family link → 'This is my child's phone', enter the code. Now your phone shows today's screen time and lets you give more time, change limits and bedtime, or pause kids' apps. Changes arrive within about 2 minutes."},
            {"🪟", "Split screen, pop-up windows and foldables",
                    "If a protected app is anywhere on screen, even in half of a split screen or a small window, it is protected. The warning then suggests making the video full screen instead of leaning closer. On foldables, Eye Safe Kids uses the front camera of the screen you are using."},
            {"📍", "Lost or stolen phone",
                    "Settings → Lost or stolen phone opens your phone's own anti-theft tools: Google Find Hub (map, ring, lock, erase) and Theft protection. On Samsung, also turn on 'Lock network and security' so the phone can't be switched off without your PIN. No app can block switching the phone off; only the phone's own settings can."},
            {"⬆️", "Updates",
                    "When a new version is out, a card on the home screen and a reminder say so. Tap to update. Settings → Updates → 'Check for updates now' checks at any time."},
            {"🌳", "Eye breaks (20-20-20)",
                    "After the chosen screen time (for example every 20 minutes), the screen shows an eye break for the chosen length (for example 20 seconds): look at something about 20 ft (6 m) away. Pick a preset or 'Custom' to type your own minutes and seconds. A natural break of 3 minutes or more resets the timer."},
            {"💡", "Dark-room reminder",
                    "If someone watches in a very dark room for a while, a small banner asks them to switch on a light. It does not block the screen and shows at most once every 10 minutes."},
            {"🧠", "Sensitivity and strict mode",
                    "• Sensitivity: Normal reacts at the limit; High (recommended) and Maximum react a little earlier and on the first frame, which makes it very hard to sneak closer.\n• Strict mode: darkens the screen if the camera is covered, and if a face that was nearly too close slips out of view.\n• Only when looking at the screen: ignores faces turned fully sideways (off = safer)."},
            {"⚡", "Response speed and battery",
                    "Battery saver, Balanced and Fastest change how often the camera checks. In every mode the camera sleeps when the screen is off, checks slowly when nobody is near, and only speeds up when a face is close. Balanced is recommended."},
            {"🔐", "Parent PIN",
                    "With a PIN set, settings, switching off and (in the Play Store version) uninstalling need the PIN. After you enter it, settings stay open for 10 minutes. Tap 'Lock parent controls' to lock them straight away."},
            {"✅", "Permissions and why they are needed",
                    "• Camera (required): to measure face distance.\n• Display over other apps (required): to darken the screen over YouTube, games and chats.\n• Notifications (required on Android 13+): Android shows a small notification while protection runs.\n• Run in background (recommended): stops the phone's battery saver from closing Eye Safe Kids.\n• Tamper protection (Play Store version): keeps protection on and stops children switching it off.\n• Lock the screen (only if you choose a lock action)."},
            {"🛠️", "Not working well? Quick fixes",
                    "• Distance looks wrong: calibrate the child again with a tape measure.\n• Child not recognised: add more face samples in different light.\n• Stops after a while (Samsung, Xiaomi, Oppo, Vivo): allow 'Run in background' and set battery use to 'Unrestricted' for Eye Safe Kids.\n• 'Waiting for camera': another app (video call, camera) is using it; protection returns when it is closed.\n• Green camera dot: normal while protection is on."},
            {"🔒", "Privacy",
                    "Everything runs on this phone. No photos or videos are stored or uploaded. Faces are kept only as number codes on the phone. You can delete everything in Settings → Delete all data, or by uninstalling the app."},
    };

    @Override
    protected void onResume() {
        super.onResume();
        LinearLayout body = Ui.screen(this, "Help & guide", "Tap a topic to read more.", true);
        for (String[] t : TOPICS) {
            LinearLayout c = Ui.card(this, body);
            final TextView answer = Ui.text(this, null, t[2], 15, Ui.MUTED, false);
            answer.setPadding(0, Ui.dp(this, 8), 0, 0);
            answer.setVisibility(View.GONE);
            Ui.row(this, c, Ui.icon(this, t[0], Ui.PRIMARY_SOFT, 42), t[1], null, null,
                    v -> answer.setVisibility(answer.getVisibility() == View.GONE ? View.VISIBLE : View.GONE));
            c.addView(answer);
        }
        Ui.button(this, body, "Report a problem", true, v -> Support.report(this));
        Ui.button(this, body, "Privacy policy", false, v -> openUrl(this, Legal.PRIVACY_URL));
        Ui.button(this, body, "Terms of use", false, v -> openUrl(this, Legal.TERMS_URL));
    }

    static void openUrl(Activity a, String url) {
        try { a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url))); } catch (Exception ignored) {}
    }
}
