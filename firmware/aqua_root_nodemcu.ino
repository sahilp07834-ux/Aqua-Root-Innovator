/*
 * AQUA ROOT INNOVATOR - NodeMCU ESP8266 Firmware v4.0
 * Class 11 NEEEV Smart Drip Irrigation Kit (6-8 Balcony/Indoor Plants)
 * WiFiManager ("AquaRoot-Setup" @ http://192.168.4.1/wifisave)
 * + Blynk Cloud REST Sync (Virtual Pins V0-V7) every 1.5s
 * + 0.96" I2C OLED (SDA=D2, SCL=D1, 0x3C) with Mini AI Robot Eyes
 *
 * Safe NodeMCU ESP8266 Pinout (zero boot-pin conflicts):
 *   A0      = Capacitive Soil Moisture Sensor v1.2 (Dry ~780, Wet ~320)
 *   D2/D1   = 0.96" I2C OLED Display (SDA = D2 / GPIO4, SCL = D1 / GPIO5, 0x3C)
 *   D5      = 5V Relay Module (Submersible Drip Pump trigger)
 *   D6      = Water Level / Float Sensor (INPUT_PULLUP low-water safety cutoff)
 *   D7      = DHT11 / DHT22 Sensor (Temperature C & Humidity %)
 *   VIN/GND = Dual 18650 Rechargeable Battery + 5V Wall Adapter dual power
 *
 * Blynk Virtual Pins:
 *   V0 = Soil Moisture %      | V4 = Pump Switch (0/1)
 *   V1 = Water Level %        | V5 = Auto-Moisture Mode (0/1)
 *   V2 = Temperature C        | V6 = Min Moisture Threshold %
 *   V3 = Humidity %           | V7 = Heartbeat Counter
 *
 * Required Libraries (Arduino Library Manager):
 *   - WiFiManager (tzapu)
 *   - DHT sensor library (Adafruit)
 *   - Adafruit GFX Library
 *   - Adafruit SSD1306
 */

#include <ESP8266WiFi.h>
#include <ESP8266HTTPClient.h>
#include <WiFiClientSecure.h>
#include <WiFiManager.h>
#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <DHT.h>

#define SOIL_PIN         A0
#define OLED_SDA         D2
#define OLED_SCL         D1
#define PUMP_RELAY       D5
#define WATER_LEVEL_PIN  D6
#define DHT_PIN          D7
#define DHT_TYPE         DHT22   // Change to DHT11 if using DHT11 module

#define SCREEN_WIDTH     128
#define SCREEN_HEIGHT    64
#define OLED_ADDR        0x3C

// Configure your Blynk Auth Token (or update inside the AquaRoot-Setup portal)
char blynkAuthToken[48] = "YOUR_BLYNK_AUTH_TOKEN";

DHT dht(DHT_PIN, DHT_TYPE);
Adafruit_SSD1306 display(SCREEN_WIDTH, SCREEN_HEIGHT, &Wire, -1);

bool oledReady = false;
bool pumpState = false;
bool autoMode = true;
int minThreshold = 30;
int maxThreshold = 70;
unsigned long heartbeat = 0;
unsigned long lastSyncMs = 0;
unsigned long lastBlinkMs = 0;
bool isBlinking = false;

int lastMoisture = 45;
int lastWaterLevel = 80;
float lastTempC = 26.0f;
int lastHumidity = 60;

int readMoisturePercent() {
  int raw = analogRead(SOIL_PIN);
  // Calibrate values for your capacitive sensor v1.2:
  // Dry in air ~780, Submersed in water ~320
  int pct = map(raw, 780, 320, 0, 100);
  return constrain(pct, 0, 100);
}

int readWaterLevelPercent() {
  // Standard float switch on D6 (INPUT_PULLUP):
  // LOW  = Water present (reservoir healthy)
  // HIGH = Low water / empty (safety cutoff triggers at <20%)
  int state = digitalRead(WATER_LEVEL_PIN);
  return (state == LOW) ? 80 : 12;
}

void drawRobotEyes(int moisture, int waterLevel, bool pumping, bool blink) {
  if (!oledReady) return;
  display.clearDisplay();

  const int leftX = 32;
  const int rightX = 80;
  const int eyeY = 12;
  const int eyeW = 24;
  const int eyeH = 22;

  if (blink) {
    // Blinking line eyes
    display.fillRoundRect(leftX, eyeY + 9, eyeW, 4, 2, SSD1306_WHITE);
    display.fillRoundRect(rightX, eyeY + 9, eyeW, 4, 2, SSD1306_WHITE);
  } else if (pumping) {
    // Active pumping energetic eyes
    display.fillRoundRect(leftX, eyeY + 2, eyeW, eyeH - 4, 6, SSD1306_WHITE);
    display.fillRoundRect(rightX, eyeY + 2, eyeW, eyeH - 4, 6, SSD1306_WHITE);
    display.fillCircle(leftX + 12, eyeY + 11, 4, SSD1306_BLACK);
    display.fillCircle(rightX + 12, eyeY + 11, 4, SSD1306_BLACK);
  } else if (waterLevel < 20 || moisture < minThreshold) {
    // Thirsty / Low-water alert eyes
    display.fillRoundRect(leftX, eyeY + 5, eyeW, 13, 3, SSD1306_WHITE);
    display.fillRoundRect(rightX, eyeY + 5, eyeW, 13, 3, SSD1306_WHITE);
    display.fillTriangle(leftX, eyeY + 5, leftX + eyeW, eyeY + 5, leftX + eyeW, eyeY + 10, SSD1306_BLACK);
    display.fillTriangle(rightX, eyeY + 5, rightX + eyeW, eyeY + 5, rightX, eyeY + 10, SSD1306_BLACK);
  } else if (moisture >= minThreshold && moisture <= maxThreshold) {
    // Happy / Optimal curved eyes
    display.fillCircle(leftX + 12, eyeY + 14, 11, SSD1306_WHITE);
    display.fillCircle(rightX + 12, eyeY + 14, 11, SSD1306_WHITE);
    display.fillRect(leftX, eyeY + 16, eyeW + 1, 12, SSD1306_BLACK);
    display.fillRect(rightX, eyeY + 16, eyeW + 1, 12, SSD1306_BLACK);
    display.fillCircle(leftX + 12, eyeY + 17, 7, SSD1306_BLACK);
    display.fillCircle(rightX + 12, eyeY + 17, 7, SSD1306_BLACK);
  } else {
    // Idle neutral eyes
    display.fillRoundRect(leftX, eyeY, eyeW, eyeH, 6, SSD1306_WHITE);
    display.fillRoundRect(rightX, eyeY, eyeW, eyeH, 6, SSD1306_WHITE);
  }

  // Telemetry status strip
  display.setTextSize(1);
  display.setTextColor(SSD1306_WHITE);
  display.setCursor(0, 48);
  display.print("M:");
  display.print(moisture);
  display.print("% W:");
  display.print(waterLevel);
  display.print("% ");
  if (pumping) {
    display.print("PUMP");
  } else if (waterLevel < 20) {
    display.print("LOW!");
  } else if (moisture < minThreshold) {
    display.print("DRY");
  } else {
    display.print("OK");
  }

  display.setCursor(0, 56);
  display.print("T:");
  display.print(lastTempC, 1);
  display.print("C H:");
  display.print(lastHumidity);
  display.print("% #");
  display.print(heartbeat);

  display.display();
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
  int waterLevel,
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
    + "&V1=" + String(waterLevel)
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
  pinMode(WATER_LEVEL_PIN, INPUT_PULLUP);
  digitalWrite(PUMP_RELAY, LOW);

  Wire.begin(OLED_SDA, OLED_SCL);
  if (display.begin(SSD1306_SWITCHCAPVCC, OLED_ADDR)) {
    oledReady = true;
    display.clearDisplay();
    display.setTextSize(1);
    display.setTextColor(SSD1306_WHITE);
    display.setCursor(8, 18);
    display.println("AQUA ROOT INNOVATOR");
    display.setCursor(14, 34);
    display.println("AP: AquaRoot-Setup");
    display.setCursor(18, 46);
    display.println("http://192.168.4.1");
    display.display();
  }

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
  drawRobotEyes(lastMoisture, lastWaterLevel, false, false);
}

void loop() {
  unsigned long now = millis();

  // Gentle periodic OLED blink pulse every 4.5s
  if (!isBlinking && now - lastBlinkMs >= 4500) {
    isBlinking = true;
    lastBlinkMs = now;
    drawRobotEyes(lastMoisture, lastWaterLevel, pumpState, true);
  } else if (isBlinking && now - lastBlinkMs >= 160) {
    isBlinking = false;
    drawRobotEyes(lastMoisture, lastWaterLevel, pumpState, false);
  }

  if (now - lastSyncMs >= 1500) {
    lastSyncMs = now;
    heartbeat++;

    lastMoisture = readMoisturePercent();
    lastWaterLevel = readWaterLevelPercent();
    float temp = dht.readTemperature();
    float hum = dht.readHumidity();
    if (!isnan(temp)) lastTempC = temp;
    if (!isnan(hum)) lastHumidity = (int)hum;

    // Pull control commands from Blynk Cloud
    String v4 = blynkGetPin("V4");
    if (v4 == "1") pumpState = true;
    else if (v4 == "0") pumpState = false;

    String v5 = blynkGetPin("V5");
    if (v5 == "1") autoMode = true;
    else if (v5 == "0") autoMode = false;

    String v6 = blynkGetPin("V6");
    if (v6.length() > 0) minThreshold = constrain(v6.toInt(), 5, 90);

    // Dry-run safety cutoff (<20%) + Auto-Moisture hysteresis
    if (lastWaterLevel < 20) {
      pumpState = false;
    } else if (autoMode) {
      if (lastMoisture < minThreshold) pumpState = true;
      else if (lastMoisture >= maxThreshold) pumpState = false;
    }

    digitalWrite(PUMP_RELAY, pumpState ? HIGH : LOW);
    drawRobotEyes(lastMoisture, lastWaterLevel, pumpState, false);

    // Push live sensor telemetry + V7 heartbeat
    blynkBatchPush(
      lastMoisture,
      lastWaterLevel,
      lastTempC,
      lastHumidity,
      pumpState ? 1 : 0,
      autoMode ? 1 : 0,
      minThreshold,
      heartbeat
    );
  }
}
