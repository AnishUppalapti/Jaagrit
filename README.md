# Jaagrit — Stay awake. Stay alive.

Anti-sleep driver glasses for the Novaris competition (RMK college, Chennai, Junior category).
An IR sensor on the glasses watches how the driver blinks, works out a live **fatigue score (0–100)**,
warns *before* the driver falls asleep, and — through the phone app — sends an SMS with live location
and auto-calls a chosen contact if the driver doesn't respond.

## What's in this repository

| Folder | Contents |
|---|---|
| `app/` | Android app project (Jaagrit v8.2, Java). Open this folder in Android Studio → Build → Generate APKs. |
| `glasses-code/` | `Jaagrit_ESP32_v3_4.ino` — ESP32 code for the glasses (Arduino IDE, board "ESP32 Dev Module", partition "Huge APP"). |
| `3d-prints/` | **All 3D print files.** `pocket-box/`: body, battery door, side panel, ESP32 access hatch and one full plate. `glasses-parts/`: clamps, counterweight and one full plate. Also as one zip: `downloads/Jaagrit_3D_Print_Files.zip`. |
| `3d-prints/glasses-parts/` | Glasses clamps (IR sensor, ear buzzer, vibration motor, cable clip ×3), counterweight, and one full plate. |

## How it works

- **Fatigue score** (last 60 s): eyes-closed % (max 45) + blink length (max 30) + microsleeps (max 25).
- **Alerts:** score 50+ → gentle vibration and beep; eyes closed 2 s → vibration + ear buzzer; 3 s → loud box buzzer.
  Eyes closed 6 s, 3 alarms in 2 min, or score 80+ for 30 s → the app texts every emergency contact
  with live location and starts a 10 s countdown to call the auto-call contact.
- **Motion sensor** (MPU6050 in the box) arms the alarms only while the vehicle is moving.
- The app runs in the background and keeps trip summaries with a fatigue graph.

## Printing

White PLA, 0.2 mm layers, no supports. Box: 20–30% infill. Glasses clamps: 4 walls, 100% infill; tighten their screws gently. Easiest: `3d-prints/Jaagrit_All_Parts_One_Plate.stl` prints all 11 parts at once (21.4 × 13.8 × 5.7 cm, 22 × 22 cm bed). Print only one option: the one-plate file, the two plate files, or the separate parts.
PLA softens around 55 °C — don't leave the parts in a parked car in the sun.

## Status

Working model / prototype. The code is compile-checked and simulated; the 3D parts are software-checked and not yet
test-printed. This is a student project, not a certified safety device.

## Screws to buy

| Screw | Need | Buy | Used for |
|---|---|---|---|
| M3 × 8 mm pan-head self-tapping | 6 | 8 | Battery door, side panel, ESP32 hatch, MPU6050 ×2, IR board |
| M2 × 8 mm pan-head self-tapping | 16 | 20 | All glasses clamps, clips and counterweight |
| M2.5 × 12 mm pan-head + M2.5 nut | 4 + 4 | 5 + 5 | ESP32 only (holes too small for M3) |
| M4 steel hex nut | up to 8 | 8 | Counterweight ballast |
