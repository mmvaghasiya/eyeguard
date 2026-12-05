# EyeGuard: screen-distance protection for Android

EyeGuard watches the front camera in the background while any app is open (YouTube, Netflix, games, WhatsApp and so on). When a protected face comes closer than its safe distance, it darkens the screen or locks the phone.

* **Eye protection for everyone:** any face closer than the "Anyone else" distance is blocked.
* **Child protection:** add each child's face and give them their own distance, for example 1.8 ft or 2.5 ft. Their face is recognised automatically.
* **Actions:** darken the screen (it comes back when they move back), lock the phone right away, or darken first and lock after 5 seconds. Videos and music pause while the screen is dark.
* **Parent PIN** protects the settings and the Stop button.
* **Battery:** the camera checks about twice a second when nobody is near and speeds up only when a face is close. It stops completely while the screen is off.
* **Private:** everything runs on the phone. No photos are saved or uploaded, only face "fingerprints" (numbers).

## Build the APK (choose one)

**A. GitHub (no software to install)**
1. Create a new **private** repository on github.com and upload this whole folder, including the hidden `.github` folder.
2. Open the **Actions** tab. The "Build APK" run starts by itself and takes about 5 minutes.
3. Open the finished run and download **EyeGuard-apk** (a zip with `EyeGuard.apk` inside).

**B. Android Studio**
Open this folder in Android Studio, wait for the Gradle sync to finish, then choose
**Build → Build App Bundle(s) / APK(s) → Build APK(s)**. You can also press ▶ with the phone connected.

## First-time setup on the phone
1. Install `EyeGuard.apk` and allow "install unknown apps" when asked.
2. Open EyeGuard and tap through **Finish setup**: Camera, Display over other apps, Notifications, Lock screen (only for the lock modes) and Battery.
3. **+ Add person**: enter the name and safe distance, then **Scan face with camera** and/or **Add face photos**.
4. **Calibrate distance** for each person. Use a tape measure: hold the phone exactly 1 ft from their eyes and tap Measure. This makes the distance accurate for that person. Without calibration, EyeGuard uses an average face size, which can be off by about 10–20% for small children.
5. Tap **Test distance live** to check the numbers, then **Start protection**.

## How it works
* **Face and eye detection:** MediaPipe BlazeFace (short-range) finds faces and the position of both eyes.
* **Recognition:** MobileFaceNet compares a face with the saved people.
* **Distance:** the eye spacing and face width in the image are compared with the camera's real focal length. Calibration replaces the average face size with each person's own. The closer of the two estimates is used, so turning the head can't hide closeness.
* Both networks run on a small built-in engine (`nn/NnModel.java`) with no external libraries. They were checked against TensorFlow Lite and give the same output.

## Limits to know
* **iPhone:** iOS doesn't let any app use the camera in the background or lock the phone, so this can't be built for iPhone. iPhones with Face ID have Apple's own **Screen Distance** feature (Settings → Screen Time → Screen Distance, iOS 17+), which does the same job.
* Android shows a green camera dot while protection is on. That is normal and can't be hidden.
* Distance comes from one camera, not a depth sensor. Expect about ±10% after calibration and more in very dim light.
* Faces farther than about 3 ft may not be detected. That is fine, because those are beyond any limit you would set.
* When the phone is so close that the face fills or leaves the frame, the block stays on until a face is seen at a safe distance again.
* If another app takes the camera (a video call, the Camera app), protection pauses and resumes by itself afterwards.
* After a restart EyeGuard tries to start by itself. If the notification says it is waiting, open EyeGuard once.
* A determined child could still uninstall the app or force-stop it from Settings. Use Android's Family Link if you need that locked down too.

Models: BlazeFace © Google (Apache 2.0). MobileFaceNet weights from github.com/estebanuri/face_recognition.
