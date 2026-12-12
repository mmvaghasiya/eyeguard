# Eye Safe Kids – Privacy Policy

_Last updated: 13 December 2026_

Eye Safe Kids ("the app", "we") helps families protect children's eyes and keep private apps private: it darkens the screen when a face is too close, and it can lock apps such as banking, shopping or dating apps so only a parent can open them. This policy explains every kind of information the app handles.

**In short:** everything about faces and which apps are used stays **on the phone**. No photos or videos are ever saved or uploaded. Our server only knows an anonymous phone ID, the plan, and – only if you link a child's phone to your own phone – your children's first names and today's minutes, so you can see them. We do not sell or share personal data, and the app has no advertising or analytics.

## 1. Camera
- While protection is on, the app uses the front camera to find faces and measure how far they are from the screen, and (if a parent chooses) to recognise a parent's face to open a locked app.
- The camera runs only while one of the apps the parent chose is open (or in every app, if the parent chooses that), and not when the screen is off. In a dark room the picture is brightened in the phone's memory to see the face better.
- Each camera frame is analysed in the phone's memory and discarded immediately. Frames are **never saved, recorded or sent** anywhere. Android shows its camera indicator while the camera is in use.

## 2. Face codes and family profiles
- When a parent adds a person (a child, or a parent for App Lock), the app stores a small set of numbers ("face codes") calculated from that face, so it can recognise who is using the phone. Photos chosen from the gallery are used only to calculate these numbers and are not kept or copied.
- A parent may also do a distance check (holding the phone at a known distance, e.g. the length of an A4 sheet); the app stores the resulting measurement numbers.
- Face codes, names, distance settings and daily counts (times too close, minutes watching, minutes blocked) are stored **only on the phone**, in the app's private storage.

## 3. Which app is open (Usage access)
- With the parent's permission ("Usage access"), the app checks which app is in front, so it watches only in the apps the parent chose and can lock the apps the parent locked.
- It also reads Android's own daily screen-time totals on the phone to add apps used a lot (over 30 minutes a day) to the protected apps, if the parent leaves this switched on. Apps the parent switched off are never added again.
- This information is used only on the phone and is never sent anywhere.

## 4. App Lock (optional)
- If a parent turns on App Lock, the apps the parent chose are covered until the parent PIN is entered or (if chosen) a parent's face is recognised. For "My face only" apps, the app checks every ~20 seconds while the app is open whether a parent is still the one using it.
- The app keeps a report on the phone of attempts to open locked apps: the app's name, time, who (if recognised) and the result (blocked, opened with PIN, opened by face, wrong PIN). Parents can clear it at any time. It is never sent anywhere.
- The PIN is stored only as a one-way hash on the phone.

## 5. Notifications and summaries
- A notification shows while protection runs (required by Android). Other notifications: weekly summary for parents (only when children are added; counts from the phone), apps added to protection, "tap to turn protection back on", and app updates. All are created on the phone from data on the phone.

## 6. Other permissions
- **Display over other apps** – to show the warning, the dimmed "move back" countdown and the App Lock screen over other apps.
- **Audio** – while a warning is shown, playing videos or music are paused (and resumed after) and sound is briefly muted; no audio is recorded.
- **Run in background / battery** – so protection keeps working when the app is not open.
- **Proximity and light sensors** – to tell a covered camera from a dark room. Values are used instantly and not stored.
- **Device admin (optional, direct-download edition)** – lets the app lock the screen and prevents uninstalling without switching it off first.
- **Text-to-speech** – speaks a voice warning on the phone, if chosen.
- **Internet** – used only to download app updates (direct-download edition), and, once paid plans start, to confirm a subscription.

## 7. Error log and problem reports
- The app keeps a short error log on the phone (technical messages from crashes or errors, with app version). It contains no photos, faces, names or app-use data.
- If you tap **Report a problem**, your email app opens with your phone model, Android version, the app's permission status and settings, and the recent error log. **Nothing is sent unless you send that email.** We use it only to fix the problem and reply.
- For the Google Play edition, Google Play may share anonymous crash and "app not responding" reports with us (stack traces, phone model, Android version) under Google's own privacy policy, if you allowed this in your Android settings. We use them only to fix bugs.

## 8. App updates
The direct-download edition checks our public update file on GitHub every few hours and installs new versions. Only a normal web request is made (which, like any web request, includes your IP address to GitHub); no personal data is sent. The Google Play edition is updated by Google Play.

## 9. Payments, free trial, referrals and licence
- During early access the app is free. When paid plans start, every phone first gets a **free trial (currently 30 days)**, once per phone.
- Payments in the Google Play edition are handled by **Google Play Billing**; in the direct-download edition by **Razorpay**. Each handles payment details under its own privacy policy; we never see card or UPI details. We receive the plan, amount, date and the payment reference to add the time to the right phone.
- The app checks in with our server (Google Firebase, region Mumbai, India) every few hours. It sends: a random ID made by the app, a one-way hash of Android's device ID (so the free trial is once per phone, even after reinstalling), the app version, edition, phone model, Android version and language. The server answers with the plan and trial status. No face data, names, app-use data or reports are sent for this.
- **Referrals:** your invite code, and which phone used it, are stored to give both of you the free days.

## 10. Family link (optional)
- If you link a child's phone to your own phone, the child's phone sends our server, every few minutes while it is in use: the children's first names as entered in the app, their daily limits, minutes used today in kids' apps, the number of too-close warnings today, bedtime settings and whether kids' apps are paused.
- Your phone reads this to show it to you, and sends back your changes (more time, limits, bedtime, pause). Nothing else is shared: never faces, photos, which apps or videos are used, messages or location.
- Linking uses a 6-digit code that expires after 30 minutes. Either phone can unlink at any time; the link and the child's state are then removed.

## 11. Children
The app is installed and set up by a parent or guardian on the phone a child uses, and the parent gives consent during setup. Children's face codes and app use never leave the phone; only if the parent links the child's phone to their own phone are first names and today's minutes shared with the parent's phone (section 10). The app is not directed at children as users and contains no ads.

## 12. Sharing and selling
We do not sell, rent or share personal data with anyone. No advertising or analytics SDKs are used. The only third parties involved are Google Play (store, updates, billing, crash reports), Google Firebase (our server, hosted in India), Razorpay (payments, direct edition) and GitHub (update downloads), each only as described above.

## 13. Keeping and deleting data
- Server records (phone ID, plan, payments, referral, family link) are kept while the app is used and deleted on request by email; family-link state is removed when the phones are unlinked. Payment records are kept as long as tax law requires.
- Data on the phone stays until you delete it: delete a person or their face codes in the app, clear the App Lock report, or use **Settings → Delete all data**. Uninstalling the app also deletes everything.
- Problem-report emails you send us are kept only as long as needed to help you, then deleted on request.

## 14. Your rights (India, EU/UK, USA and elsewhere)
- **India – Digital Personal Data Protection Act, 2023:** the parent or guardian gives verifiable consent during setup for processing of the child's data on the device and can withdraw it at any time by deleting the data or uninstalling the app.
- **EU / UK – GDPR:** legal basis is consent (Art. 6(1)(a), Art. 8; for face codes, explicit consent under Art. 9(2)(a)). Processing happens only on the device. You can access, correct and erase the data directly in the app, and complain to your data-protection authority.
- **USA – COPPA and state privacy laws (e.g. California CCPA/CPRA):** the app is used by parents; we do not collect personal information from children, and we do not sell or share personal information.
- **Other countries:** the same protections apply everywhere the app is offered.
Because face codes, names, reports and app-use data never reach us, we cannot see, sell or share them.

## 15. Security
Data is kept in the app's private storage, which other apps cannot read. The PIN is stored as a hash. Camera frames are never written to storage.

## 16. Changes
We update this policy whenever the app starts handling information in a new way, and change the date at the top. Important changes are announced in the app's release notes.

## 17. Contact
Questions, requests or complaints: **support.scankar@gmail.com**
