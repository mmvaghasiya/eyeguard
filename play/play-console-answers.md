# Play Console – answers for the policy forms

## App content → Target audience and content
- Target age groups: **18 and over** (the app is used and set up by parents; children don't interact with it beyond seeing the warning screen).
- "Appeals to children": No (no child-directed content, ads or characters).
- Content rating questionnaire (IARC): category **Utility/Productivity/Communication/Other**; answer **No** to violence, sexuality, language, controlled substances, gambling, user interaction / sharing, location sharing, digital purchases = **Yes** (subscriptions, once live).

## App content → Data safety
- Does your app collect or share user data? **No data collected**. Reason: all processing is on-device; face codes and settings never leave the phone ("data processed only on the device is not collected" per Play's definition).
  - When the licence server goes live, update to: **Device or other IDs → collected, not shared, required, purpose: App functionality / Fraud prevention**; **Purchase history → collected, not shared, purpose: App functionality**.
- Data encrypted in transit: Yes (HTTPS only).
- Users can request deletion: Yes (in-app delete + uninstall).

## App content → Sensitive permissions and APIs

### Accessibility API (AccessibilityService)
- Is it an accessibility tool? **No** (do not set isAccessibilityTool).
- Choose the **Parental control** use case if offered.
- Description: "Eye Safe Kids is a parental control app that protects children's eyesight. The Accessibility service is used only to (1) restart eye protection when the phone is unlocked, (2) lock the screen when a child's face is too close, if the parent chose that action, and (3) when a parent PIN is set, close system Settings screens showing the app's name so children can't disable or uninstall the protection. It does not collect, store or share any data. The parent sees a prominent disclosure and must tap 'Agree and continue' before being taken to Accessibility settings."
- Video: record ~30 s showing Setup → 'Always on + tamper protection' → disclosure dialog → Agree → enabling the service → a child trying to open App info being sent back.

### Foreground service type: camera
- Use: "Continuously checks the distance between the user's face and the screen while other apps are in use, to darken the screen when a child is too close. Starts when the parent turns protection on; a persistent notification is shown; stops while the screen is off."
- Video: protection on → open YouTube → bring the phone close → screen darkens → move back → screen returns.

### Display over other apps (SYSTEM_ALERT_WINDOW)
- Used to show the full-screen "Too close" cover over other apps.

### Device admin (force-lock only)
- Optional; used to lock the screen and to prevent uninstalling without first deactivating it. Explained in setup.

## Ads
- Contains ads: **No**.

## Government / financial / health
- Health features: wellness only; not a medical device.

## News, COVID, etc.: No.
