/*
 * AQUA ROOT INNOVATOR - NodeMCU ESP8266 Firmware v3.0
 * WiFiManager ("AquaRoot-Setup" @ http://192.168.4.1/wifisave)
 * + Blynk Cloud REST Sync (Virtual Pins V0-V7) every 1.5s
 *
 * Pin Mapping:
 *   V0 = Soil Moisture %      (Analog A0 Capacitive Sensor)
 *   V1 = Water Tank Level %   (Ultrasonic HC-SR04 D5/D6)
 *   V2 = Temperature C        (DHT22 on D4)
 *   V3 = Humidity %           (DHT22 on D4)
 *   V4 = Pump Switch (0/1)    (5V Relay on D1)
 *   V5 = Auto Mode (0/1)
 *   V6 = Moisture Threshold %
 *   V7 = Device Heartbeat Counter
 */

#include <ESP8266WiFi.h>
#include <ESP8266HTTPClient.h>
#include <WiFiClientSecure.h>
#include <WiFiManager.h> // Install tzapu/WiFiManager from Arduino Library Manager
#include <DHT.h>         // Install Adafruit DHT sensor library

#define SOIL_PIN      A0
#define PUMP_RELAY    D1
#define TRIG_PIN      D5
#define ECHO_PIN      D6
#define DHT_PIN       D4
#define DHT_TYPE      DHT22

// Configure your Blynk Auth Token (or update it inside the AquaRoot-Setup portal)
char blynkAuthToken[48] = "YOUR_BLYNK_AUTH_TOKEN";

DHT dht(DHT_PIN, DHT_TYPE);

bool pumpState = false;
bool autoMode = true;
int minThreshold = 30;
int maxThreshold = 70;
unsigned long heartbeat = 0;
unsigned long lastSyncMs = 0;

int readMoisturePercent() {
  int raw = analogRead(SOIL_PIN);
  // Calibrate values for your capacitive sensor v1.2:
  // Dry in air ~780, Submersed in water ~320
  int pct = map(raw, 780, 320, 0, 100);
  return constrain(pct, 0, 100);
}

int readTankPercent() {
  digitalWrite(TRIG_PIN, LOW);
  delayMicroseconds(2);
  digitalWrite(TRIG_PIN, HIGH);
  delayMicroseconds(10);
  digitalWrite(TRIG_PIN, LOW);

  long duration = pulseIn(ECHO_PIN, HIGH, 25000);
  if (duration <= 0) return 50;
  float distCm = (duration * 0.0343f) / 2.0f;
  // Tank empty at 25 cm, full at 3 cm
  int pct = map((int)distCm, 25, 3, 0, 100);
  return constrain(pct, 0, 100);
}

String blynkGetPin(const String& pin) {
  if (WiFi.status() != WL_CONNECTED) return "";
  WiFiClientSecure client;
  client.setInsecure();
  HTTPClient http;
  String url = "https://blynk.cloud/external/api/get?token=" + String(blynkAuthToken) + "&" + pin;
  String val = "";
  if (http.begin(client, url)) {
    if (http.GET() == 200) {
      val = http.getString();
      val.trim();
    }
    http.end();
  }
  return val;
}

void blynkBatchPush(
  int moisture,
  int tank,
  float temp,
  int hum,
  int pump,
  int autoM,
  int thresh,
  unsigned long hb
) {
  if (WiFi.status() != WL_CONNECTED) return;
  WiFiClientSecure client;
  client.setInsecure();
  HTTPClient http;
  String url = "https://blynk.cloud/external/api/batch/update?token=" + String(blynkAuthToken)
    + "&V0=" + String(moisture)
    + "&V1=" + String(tank)
    + "&V2=" + String(temp, 1)
    + "&V3=" + String(hum)
    + "&V4=" + String(pump)
    + "&V5=" + String(autoM)
    + "&V6=" + String(thresh)
    + "&V7=" + String(hb);

  if (http.begin(client, url)) {
    http.GET();
    http.end();
  }
}

void setup() {
  Serial.begin(115200);
  pinMode(PUMP_RELAY, OUTPUT);
  pinMode(TRIG_PIN, OUTPUT);
  pinMode(ECHO_PIN, INPUT);
  digitalWrite(PUMP_RELAY, LOW);
  dht.begin();

  WiFiManager wm;
  WiFiManagerParameter customToken("blynk", "Blynk Auth Token", blynkAuthToken, 48);
  wm.addParameter(&customToken);

  // Opens captive portal "AquaRoot-Setup" at http://192.168.4.1/wifisave
  if (!wm.autoConnect("AquaRoot-Setup")) {
    Serial.println("WiFi provisioning timed out, restarting...");
    delay(2000);
    ESP.restart();
  }

  strncpy(blynkAuthToken, customToken.getValue(), sizeof(blynkAuthToken) - 1);
  blynkAuthToken[sizeof(blynkAuthToken) - 1] = '\0';
  Serial.println("Connected! IP: " + WiFi.localIP().toString());
}

void loop() {
  if (millis() - lastSyncMs >= 1500) {
    lastSyncMs = millis();
    heartbeat++;

    int moisture = readMoisturePercent();
    int tank = readTankPercent();
    float temp = dht.readTemperature();
    float hum = dht.readHumidity();
    if (isnan(temp)) temp = 26.0f;
    if (isnan(hum)) hum = 60.0f;

    // Pull control commands from Blynk Cloud
    String v4 = blynkGetPin("V4");
    if (v4 == "1") pumpState = true;
    else if (v4 == "0") pumpState = false;

    String v5 = blynkGetPin("V5");
    if (v5 == "1") autoMode = true;
    else if (v5 == "0") autoMode = false;

    String v6 = blynkGetPin("V6");
    if (v6.length() > 0) minThreshold = constrain(v6.toInt(), 5, 90);

    // Dry-run safety cutoff + Auto-Irrigation hysteresis
    if (tank < 15) {
      pumpState = false;
    } else if (autoMode) {
      if (moisture < minThreshold) pumpState = true;
      else if (moisture >= maxThreshold) pumpState = false;
    }

    digitalWrite(PUMP_RELAY, pumpState ? HIGH : LOW);

    // Push live sensor telemetry + V7 heartbeat
    blynkBatchPush(
      moisture,
      tank,
      temp,
      (int)hum,
      pumpState ? 1 : 0,
      autoMode ? 1 : 0,
      minThreshold,
      heartbeat
    );
  }
}
