# Jaagrit v8.2 - "Stay awake. Stay alive."

Android app for the Jaagrit anti-sleep glasses. It works in the background

Keeps protecting the driver when the app is closed or the phone is locked.
A notification ("Jaagrit is protecting you") shows while it is running.

## What it does

- Connects to the Jaagrit glasses over Bluetooth and reconnects by itself.
- Shows the live fatigue score with 5 colours, the stats and a 10-minute graph.
- Early warning: predicts how many minutes until the driver becomes unsafe.
- Voice warnings: "You seem tired" (score 50+), "You are very drowsy" (70+) and early warnings.
- On an emergency alert from the glasses:
  1. sends an SMS with the driver's location to all emergency contacts (up to 5),
  2. shows a big I'M OKAY button and counts down 10 seconds out loud,
  3. if nobody taps it, phones the first contact on speaker.
  Pressing snooze on the glasses also cancels the call.
- Trips: start/end, full-screen summary with a rating, graph and map links; past trips in History.
- Indian mobile number check, with a confirmation step before saving.
- A "Please fix" list warns about anything that would stop alerts working.

All data stays on the phone. The app needs no extra libraries.

## Build the app (Android Studio)

1. Install **Android Studio** (free) from developer.android.com/studio.
2. Unzip this folder. In Android Studio choose **File > Open** and pick the `JaagritAndroid` folder.
3. Wait for "Gradle sync" to finish (first time: 5-15 minutes, it downloads tools).
   If it asks to install **Android SDK 35** or to accept licences, click Install / Accept.
   If it offers an "AGP upgrade", you can skip it.
4. Build the phone app: **Build > Build App Bundle(s) / APK(s) > Build APK(s)**.
5. Click **locate** in the pop-up. The file is `app/build/outputs/apk/debug/app-debug.apk`.
6. Copy it to the phone (WhatsApp to yourself, USB or Google Drive) and open it.
   Allow "Install unknown apps" when asked.

Or plug the phone in with USB debugging on and press the green **Run** button.

## Glasses code

Upload `glasses/Jaagrit_ESP32_v3_4.ino` to the ESP32. Changes since v3:
- bigger Bluetooth packets, so long status lines are never cut off;
- it sends "SNOOZE" when the snooze button is pressed, so the app cancels the auto-call;
- two buzzers: a tiny one at the ear (GPIO 32) and a loud one in the box (GPIO 25), each through a 2N2222;
- the glasses now appear as "Jaagrit" (the app still finds older "DriveAwake" glasses);
- v3.4: head-nod detection removed. Only one MPU6050 is needed (in the pocket box, for "is the vehicle moving").
  The fatigue score now uses 3 eye signals: eyes-closed % (max 45), blink length (max 30), microsleeps (max 25).

## First-time setup on the phone

1. Open Jaagrit > **Setup**: save the driver name and add emergency contacts.
2. **Live** > **Start protection** and allow every permission it asks for
   (Nearby devices, Location, SMS, Phone, Notifications).
3. Tap **Allow background running** (important on Xiaomi, Vivo, Oppo, Realme, Samsung).
4. Switch on the glasses. The status turns green: "Glasses connected".

## Test checklist

- [ ] Glasses connect and the score updates every 2 seconds.
- [ ] Close the app (swipe it away). The notification stays and the score still updates in it.
- [ ] Lock the phone, keep your eyes closed 6 s: voice alert, SMS arrives, countdown, call.
- [ ] Tap I'M OKAY during the countdown: the call is cancelled.
- [ ] Press snooze on the glasses during the countdown: the call is cancelled.
- [ ] Turn Bluetooth off and on: the app says so and reconnects by itself.
- [ ] Start and end a trip: the summary opens; X closes it; it appears in History.
- [ ] Try adding 12345 67890 (rejected) and a real number (confirm step appears).
