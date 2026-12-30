// =====================================================================
//  Jaagrit v3.4 - FATIGUE PREDICTOR glasses  ("Stay awake. Stay alive.")  (ESP32 + Bluetooth Low Energy)
//  Board: ESP32 Dev Module (ESP32 DevKit V1). Arduino IDE: install
//  "esp32 by Espressif Systems" in Boards Manager. No extra libraries.
//
//  Not just an alarm: it measures HOW the driver blinks and gives a live
//  FATIGUE SCORE (0-100), so it can warn BEFORE the driver falls asleep.
//
//  Score is built from 3 eye signals (last 60 seconds):
//    1. PERCLOS   - % of time eyes are closed       (max 45 points)
//    2. Blink length - tired blinks are slower        (max 30 points)
//    3. Microsleeps - eyes closed 0.5 - 2 s           (max 25 points)
//  v3.4: head-nod detection removed - only ONE motion sensor (in the box).
//
//  WIRING  (ESP32 pins are 3.3 V - never put 5 V on a GPIO pin)
//   IR / eye-blink sensor : VCC -> 3V3, GND -> GND, OUT -> GPIO 27
//   BIG buzzer (pocket box, loud piezo alarm 3-24 V):
//                           GPIO 25 -> 1k -> 2N2222 base; emitter -> GND;
//                           collector -> buzzer(-); buzzer(+) -> VIN (5 V)
//   TINY buzzer (glasses, by the ear, 3 V active 9 mm):
//                           GPIO 32 -> 1k -> 2N2222 base; emitter -> GND;
//                           collector -> buzzer(-); buzzer(+) -> 3V3
//   Vibration motor       : GPIO 26 -> 1k -> 2N2222 base; emitter -> GND;
//                           collector -> motor(-); motor(+) -> 3V3; 1N4007 across motor
//   MPU6050 #1 in BOX     : VCC 3V3, GND, SDA GPIO 21, SCL GPIO 22, AD0 -> GND (addr 0x68)
//   Snooze button         : GPIO 33 and GND
//   Yellow snooze LED     : GPIO 19 -> 220 ohm -> LED -> GND
//   Green ON LED          : 3V3 -> 220 ohm -> LED -> GND
//
//  ALERTS
//   Score 50+            -> one gentle vibration + soft beep at the ear: "take a break soon"
//   Eyes closed 2 s      -> vibration + beeping at the ear
//   Eyes closed 3 s      -> LOUD box buzzer as well (all only while vehicle moves)
//   SMS via app ("ALERT") -> eyes closed 6 s, OR 3 alarms in 2 min, OR score 80+ for 30 s
//   Every 2 s the glasses send "S,score,blinks/min,avg blink ms,PERCLOS %,0,drive min" (0 = old nod slot)
// =====================================================================
#include <Wire.h>
#include <BLEDevice.h>
#include <BLEServer.h>
#include <BLEUtils.h>
#include <BLE2902.h>

const int PIN_SENSOR = 27, PIN_BUZZER = 25, PIN_EAR_BUZZER = 32, PIN_MOTOR = 26, PIN_SNOOZE = 33, PIN_SNOOZE_LED = 19;
const bool EYE_CLOSED = HIGH;                 // change to LOW if your sensor works the other way

const unsigned long VIBRATE_AFTER = 2000, BUZZ_AFTER = 3000, ALERT_AFTER = 6000;
const unsigned long ALARM_WINDOW = 120000, STILL_TIME = 60000, SNOOZE_TIME = 900000;

// ---------------- BLE ----------------
#define SERVICE_UUID "6E400001-B5A3-F393-E0A9-E50E24DCCA9E"
#define TX_UUID      "6E400003-B5A3-F393-E0A9-E50E24DCCA9E"
BLECharacteristic *txChar;
bool phoneConnected = false;
class ServerCallbacks : public BLEServerCallbacks {
  void onConnect(BLEServer *s)    { phoneConnected = true; }
  void onDisconnect(BLEServer *s) { phoneConnected = false; BLEDevice::startAdvertising(); }
};
void bleSend(const String &msg) {
  Serial.println(msg);
  if (phoneConnected) { txChar->setValue(msg.c_str()); txChar->notify(); }
}

// ---------------- MPU6050 helpers ----------------
const int MPU_BOX = 0x68;
bool boxOK = false;
bool mpuWake(int addr) { Wire.beginTransmission(addr); Wire.write(0x6B); Wire.write(0); return Wire.endTransmission() == 0; }
bool mpuAccel(int addr, float &x, float &y, float &z) {
  Wire.beginTransmission(addr); Wire.write(0x3B);
  if (Wire.endTransmission(false) != 0) return false;
  Wire.requestFrom(addr, 6); if (Wire.available() < 6) return false;
  int16_t ax = Wire.read() << 8 | Wire.read(), ay = Wire.read() << 8 | Wire.read(), az = Wire.read() << 8 | Wire.read();
  x = ax / 16384.0; y = ay / 16384.0; z = az / 16384.0; return true;
}

// vehicle movement (box sensor)
unsigned long lastMotion = 0, movingMs = 0, lastTick = 0;
float lastMag = 1.0;
bool vehicleMoving() {
  if (!boxOK) return true;
  float x, y, z;
  if (!mpuAccel(MPU_BOX, x, y, z)) return true;
  float mag = sqrt(x * x + y * y + z * z);
  if (fabs(mag - lastMag) > 0.04) lastMotion = millis();
  lastMag = mag;
  return millis() - lastMotion < STILL_TIME;
}

// ---------------- 60-second fatigue window (60 one-second buckets) ----------------
const int WIN = 60;
uint16_t closedMsB[WIN], blinkCntB[WIN], microB[WIN];
uint32_t blinkDurB[WIN];
int bucket = 0;
unsigned long bucketStart = 0, lastSend = 0;
float score = 0;
unsigned long highScoreSince = 0;
bool gentleWarned = false, scoreAlertSent = false;

void clearBucket(int b) { closedMsB[b] = blinkCntB[b] = microB[b] = 0; blinkDurB[b] = 0; }

void computeScore(int &blinksPerMin, int &avgBlink, int &perclosPct) {
  uint32_t closed = 0, durSum = 0; int blinks = 0, micro = 0;
  for (int i = 0; i < WIN; i++) { closed += closedMsB[i]; blinks += blinkCntB[i]; durSum += blinkDurB[i]; micro += microB[i]; }
  blinksPerMin = blinks;
  avgBlink = blinks ? durSum / blinks : 0;
  perclosPct = closed * 100 / (WIN * 1000UL);
  float s1 = min(45.0f, perclosPct * 2.25f);                       // 20% closed -> 45
  float s2 = blinks ? constrain((avgBlink - 150) / 7.0f, 0, 30) : 0; // 360 ms blinks -> 30
  float s3 = min(25.0f, micro * 12.5f);                              // 2 microsleeps -> 25
  float raw = s1 + s2 + s3;
  score = 0.7 * score + 0.3 * raw;                                   // smooth so it doesn't jump
}

// ---------------- eye state ----------------
bool eyeWasClosed = false;
unsigned long closedSince = 0, snoozeUntil = 0;
bool alarmCounted = false, alertSent = false;
unsigned long alarmTimes[3] = {0, 0, 0};
int alarmIndex = 0;

// Short beeps use the small ear buzzer, so start-up and snooze are not too loud
void beep(int ms) { digitalWrite(PIN_EAR_BUZZER, HIGH); delay(ms); digitalWrite(PIN_EAR_BUZZER, LOW); }
void buzz(int ms) { digitalWrite(PIN_MOTOR, HIGH); delay(ms); digitalWrite(PIN_MOTOR, LOW); }
void sendAlert() { bleSend("ALERT"); for (int i = 0; i < 3; i++) alarmTimes[i] = 0; }

void setup() {
  Serial.begin(115200);
  pinMode(PIN_SENSOR, INPUT); pinMode(PIN_BUZZER, OUTPUT); pinMode(PIN_EAR_BUZZER, OUTPUT); pinMode(PIN_MOTOR, OUTPUT);
  pinMode(PIN_SNOOZE, INPUT_PULLUP); pinMode(PIN_SNOOZE_LED, OUTPUT);
  for (int i = 0; i < WIN; i++) clearBucket(i);

  Wire.begin(21, 22);
  boxOK = mpuWake(MPU_BOX);
  lastMotion = bucketStart = lastTick = millis();

  BLEDevice::init("Jaagrit");
  BLEDevice::setMTU(185);            // v3.1: bigger packets, so long status lines are never cut off
  BLEServer *server = BLEDevice::createServer();
  server->setCallbacks(new ServerCallbacks());
  BLEService *service = server->createService(SERVICE_UUID);
  txChar = service->createCharacteristic(TX_UUID, BLECharacteristic::PROPERTY_NOTIFY | BLECharacteristic::PROPERTY_READ);
  txChar->addDescriptor(new BLE2902());
  service->start();
  BLEAdvertising *adv = BLEDevice::getAdvertising();
  adv->addServiceUUID(SERVICE_UUID); adv->setScanResponse(true);
  BLEDevice::startAdvertising();

  beep(150);
  Serial.printf("Jaagrit v3.4 ready | motion sensor %s\n", boxOK ? "OK" : "missing");
}

void loop() {
  unsigned long now = millis();

  // ---- snooze ----
  if (digitalRead(PIN_SNOOZE) == LOW) {
    snoozeUntil = now + SNOOZE_TIME; beep(60); delay(80); beep(60);
    bleSend("SNOOZE");                 // v3.1: tells the phone app to cancel the auto-call
    while (digitalRead(PIN_SNOOZE) == LOW) delay(10);
  }
  bool snoozed = now < snoozeUntil;
  digitalWrite(PIN_SNOOZE_LED, snoozed && (now / 500) % 2);

  bool moving = vehicleMoving();
  if (moving) movingMs += now - lastTick;
  lastTick = now;

  // ---- new 1-second bucket ----
  if (now - bucketStart >= 1000) {
    bucketStart = now; bucket = (bucket + 1) % WIN; clearBucket(bucket);
  }

  // ---- eye tracking ----
  bool closed = digitalRead(PIN_SENSOR) == EYE_CLOSED;
  if (closed) closedMsB[bucket] += 20;                      // loop runs every ~20 ms
  if (closed && !eyeWasClosed) closedSince = now;
  if (!closed && eyeWasClosed) {                            // eye just opened -> classify
    unsigned long d = now - closedSince;
    if (d >= 60 && d < 500)        { blinkCntB[bucket]++; blinkDurB[bucket] += d; }
    else if (d >= 500 && d < 2000) { microB[bucket]++; }
  }
  eyeWasClosed = closed;

  // ---- emergency alarm (eyes closed too long, vehicle moving) ----
  bool armed = !snoozed && moving;
  if (armed && closed) {
    unsigned long closedFor = now - closedSince;
    if (closedFor > VIBRATE_AFTER) {
      digitalWrite(PIN_MOTOR, HIGH);
      digitalWrite(PIN_EAR_BUZZER, (now / 200) % 2);   // fast beeping at the ear
    }
    if (closedFor > BUZZ_AFTER)    digitalWrite(PIN_BUZZER, HIGH);   // loud box buzzer
    if (closedFor > VIBRATE_AFTER && !alarmCounted) {
      alarmCounted = true;
      alarmTimes[alarmIndex] = now; alarmIndex = (alarmIndex + 1) % 3;
      int recent = 0;
      for (int i = 0; i < 3; i++) if (alarmTimes[i] && now - alarmTimes[i] < ALARM_WINDOW) recent++;
      if (recent >= 3) sendAlert();
    }
    if (closedFor > ALERT_AFTER && !alertSent) { alertSent = true; sendAlert(); }
  } else {
    alarmCounted = false; alertSent = false;
    digitalWrite(PIN_MOTOR, LOW); digitalWrite(PIN_BUZZER, LOW); digitalWrite(PIN_EAR_BUZZER, LOW);
  }

  // ---- every 2 s: fatigue score, early warning, send to app ----
  if (now - lastSend >= 2000) {
    lastSend = now;
    int bpm, avgB, perclos;
    computeScore(bpm, avgB, perclos);
    int s = (int)score;

    if (armed && s >= 50 && !gentleWarned) { gentleWarned = true; buzz(300); beep(120); }   // early "take a break"
    if (s < 35) gentleWarned = false;

    if (armed && s >= 80) {
      if (!highScoreSince) highScoreSince = now;
      if (now - highScoreSince > 30000 && !scoreAlertSent) { scoreAlertSent = true; sendAlert(); }
    } else { highScoreSince = 0; if (s < 60) scoreAlertSent = false; }

    bleSend("S," + String(s) + "," + String(bpm) + "," + String(avgB) + "," +
            String(perclos) + ",0," + String(movingMs / 60000));
  }
  delay(20);
}
