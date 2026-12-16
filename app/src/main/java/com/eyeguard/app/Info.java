package com.eyeguard.app;

import java.util.HashMap;
import java.util.Map;

/** Short "what is this for?" texts behind the ⓘ next to section titles. Keyed by the section title. */
final class Info {
    private Info() {}

    static final Map<String, String> TEXT = new HashMap<>();
    static {
        TEXT.put("Protection", "The main switch. When on, Eye Safe Kids watches the distance in the apps you chose and reacts when a face comes too close. Only a parent (PIN) can switch it off.");
        TEXT.put("When to protect", "Choose where Eye Safe Kids watches: only in chosen apps (saves battery, recommended) or in every app. The gentle first warning shows a 3-second 'move back' countdown before the screen goes dark. 'During calls' decides whether warnings continue during phone and video calls.");
        TEXT.put("Bedtime", "At night, kids' apps rest: between the start and end time they show a moon screen. Phone calls, the home screen and Eye Safe Kids still work. Use the parent PIN on that screen to allow a little more time.");
        TEXT.put("App Lock", "Keeps private apps private: banking, UPI, dating, photos or any app. A locked app stays dark for everyone until the parent PIN is typed or an allowed face is seen. 'My face only' apps open only for the people you choose, and lock again if someone else picks up the phone.");
        TEXT.put("Parent PIN", "The PIN stops children from changing settings, switching protection off, or giving themselves more time. You also need it to pause protection for a while. Keep it to yourself.");
        TEXT.put("Family link", "Install Eye Safe Kids on your own phone too, and link your child's phone with a 6-digit code. From your phone you can see today's screen time, give more time, change limits and bedtime, or pause kids' apps.");
        TEXT.put("Lost or stolen phone", "Your phone has its own anti-theft features that work even if the phone is switched off or the SIM is removed. These buttons open them. No app can stop a phone from being switched off; Android only lets the phone itself do that.");
        TEXT.put("In a dark room", "In a dark room the camera brightens the picture automatically. Normally nothing needs changing here.");
        TEXT.put("How often to check", "The camera turns on for a few seconds at slightly random times (saves battery) and watches non-stop as soon as a face is near the limit. 'Always' is safest but uses more battery.");
        TEXT.put("Sensitivity", "How early Eye Safe Kids reacts. High (recommended) reacts a little before the limit so children can't sneak closer.");
        TEXT.put("Response speed", "How fast the camera checks while watching. Faster reacts sooner but uses a bit more battery.");
        TEXT.put("No workarounds", "Strict mode darkens the screen when the camera is covered, or when a face that was too close slips out of view.");
        TEXT.put("Permissions", "What Android must allow so Eye Safe Kids can work. Anything not 'On' can be fixed with one tap.");
        TEXT.put("Updates", "New versions fix problems and add features. The APK edition installs them by itself; the Play Store edition updates from the Play Store. You also get a reminder when an update is waiting.");
        TEXT.put("Safe distance", "If a face comes closer than this, the screen reacts. Eye doctors suggest at least 30–40 cm (1–1.3 ft) for phones; use more for small children and tablets.");
        TEXT.put("When too close", "What happens when this person is too close: darken the screen (and pause the video), lock the phone, beep, speak a warning, or only count it in the report.");
        TEXT.put("Eye breaks", "The 20-20-20 rule: after a set time on the screen, a short break reminds the child to look at something far away. A natural break resets the timer.");
        TEXT.put("Daily screen time", "Time allowed per day in kids' apps. When it is used up, those apps show 'Time's up'. Calls and the home screen still work. Give more time with the parent PIN or from your own phone (Family link).");
        TEXT.put("Face", "Scan the face so Eye Safe Kids knows who is using the phone and applies the right rules. Faces are stored only as number codes on this phone; no photos are kept.");
        TEXT.put("Locked apps", "Tap an app to lock or unlock it. One tap adds all banking & payment, shopping, or dating apps.");
        TEXT.put("Who can open a locked app", "Parents (and anyone you allow) can open locked apps with their face; everyone else needs the PIN, or can't open 'My face only' apps at all.");
        TEXT.put("Report", "Every try to open a locked app: which app, when, who (if the face was known) and what happened.");
        TEXT.put("Children", "Each child has their own safe distance, alert, eye breaks and screen time. Tap a child to change their rules.");
        TEXT.put("Everyone else", "Rules for any face that is not one of your saved people, such as visiting friends.");
        TEXT.put("Today", "How many times each child was too close today, and their screen time.");
        TEXT.put("Choose a plan", "One plan covers this phone. Time you buy is added after any free days you still have, so nothing is lost.");
        TEXT.put("Invite friends", "Share your code. When a friend installs Eye Safe Kids, adds your code and uses it on a few different days, you both get free time.");
    }
}
