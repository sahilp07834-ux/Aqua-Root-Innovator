package com.example.model

import androidx.annotation.DrawableRes
import com.example.R

enum class PowerSource(val label: String, val detail: String) {
    DUAL_18650("Dual 18650", "Li-Ion Pack • 7.4V"),
    ADAPTER_5V("5V Adapter", "USB-C Regulated")
}

enum class MoistureStatus(val label: String) {
    DRY("Dry"),
    OPTIMAL("Optimal"),
    WET("Wet")
}

enum class PaymentMethod(val label: String, val description: String) {
    UPI("UPI Instant Pay", "GPay / PhonePe / Paytm / BHIM"),
    COD("Cash on Delivery", "Pay via cash or UPI at doorstep")
}

data class PlantProfile(
    val id: String,
    val name: String,
    val minMoisture: Int,
    val maxMoisture: Int,
    val idealTempRange: String,
    val summary: String
)

val DefaultPlantProfiles = listOf(
    PlantProfile(
        id = "monstera",
        name = "Monstera & Tropical",
        minMoisture = 35,
        maxMoisture = 70,
        idealTempRange = "20–29°C",
        summary = "Balanced drip bursts; let top 2 cm breathe between cycles."
    ),
    PlantProfile(
        id = "tomato_herbs",
        name = "Tomato & Kitchen Herbs",
        minMoisture = 45,
        maxMoisture = 75,
        idealTempRange = "22–30°C",
        summary = "Consistent root hydration prevents blossom-end stress."
    ),
    PlantProfile(
        id = "succulent",
        name = "Succulent & Cacti",
        minMoisture = 15,
        maxMoisture = 38,
        idealTempRange = "18–34°C",
        summary = "Deep infrequent pulses only when soil drops below 18%."
    ),
    PlantProfile(
        id = "orchid",
        name = "Orchid & Bonsai",
        minMoisture = 30,
        maxMoisture = 60,
        idealTempRange = "19–27°C",
        summary = "Gentle short-duration pulses with high ambient humidity."
    )
)

enum class CloudProvider(val label: String) {
    SIMULATION("Simulation Mode"),
    BLYNK("Blynk Cloud IoT"),
    FIREBASE_RTDB("Firebase RTDB")
}

enum class DeviceConnectionState(val badgeLabel: String) {
    LIVE_CONNECTED("LIVE CONNECTED"),
    DEVICE_OFFLINE("DEVICE OFFLINE"),
    SIMULATION("DEVICE OFFLINE (SIM)")
}

data class SensorTelemetry(
    val moisture: Int = 42,
    val tankLevel: Int = 75,
    val temperatureC: Float = 26.4f,
    val humidity: Int = 61,
    val isOnline: Boolean = false,
    val connectionState: DeviceConnectionState = DeviceConnectionState.SIMULATION,
    val heartbeatCounter: Long = 0L,
    val lastHeartbeatUpdatedAtMs: Long = 0L,
    val powerSource: PowerSource = PowerSource.DUAL_18650,
    val batteryPercent: Int = 86,
    val isPumpOn: Boolean = false,
    val isPumpSyncing: Boolean = false,
    val pumpStartTimeMs: Long? = null,
    val autoMode: Boolean = true,
    val minThreshold: Int = 30,
    val maxThreshold: Int = 70,
    val isSimulationMode: Boolean = true,
    val lastSyncedAtMs: Long = System.currentTimeMillis()
) {
    val moistureStatus: MoistureStatus
        get() = when {
            moisture < minThreshold -> MoistureStatus.DRY
            moisture > maxThreshold -> MoistureStatus.WET
            else -> MoistureStatus.OPTIMAL
        }
}

data class StoreProduct(
    val id: String,
    val name: String,
    val subtitle: String,
    val priceInr: Int,
    @param:DrawableRes val imageRes: Int,
    val badge: String,
    val specs: List<String>
)

val StoreCatalog = listOf(
    StoreProduct(
        id = "ari_pro_kit",
        name = "AQUA ROOT INNOVATOR Pro Kit",
        subtitle = "NodeMCU + Capacitive Soil Sensor + Tank Sensor + OLED + IP65 Box",
        priceInr = 1499,
        imageRes = R.drawable.img_pro_kit,
        badge = "Bestseller",
        specs = listOf(
            "NodeMCU ESP8266 Wi-Fi Core",
            "0.96\" OLED Live Telemetry Display",
            "Corrosion-Proof Capacitive Sensor + Tank Sonar",
            "IP65 Weatherproof Enclosure + Dual 18650 Support"
        )
    ),
    StoreProduct(
        id = "ari_soil_sensor",
        name = "Extra Capacitive Soil Moisture Sensor v1.2",
        subtitle = "Anti-corrosion PCB probe with waterproof silicone lead",
        priceInr = 199,
        imageRes = R.drawable.img_soil_sensor,
        badge = "Expansion",
        specs = listOf(
            "3.3V–5.5V Operating Range",
            "Analog Output (A0 Compatible)",
            "Zero Electrolysis Corrosion"
        )
    ),
    StoreProduct(
        id = "ari_drip_pipe",
        name = "5-Meter Micro Drip Irrigation Pipe & Nozzle Set",
        subtitle = "UV-stabilized 4/7mm line with adjustable brass emitters & tees",
        priceInr = 249,
        imageRes = R.drawable.img_drip_pipe,
        badge = "Accessory",
        specs = listOf(
            "5m Flexible Micro Tubing",
            "8x Adjustable Brass Drip Nozzles",
            "8x T-Connectors & End Caps"
        )
    )
)

data class CartItem(
    val product: StoreProduct,
    val quantity: Int
)

data class ChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isDeepThinking: Boolean = false,
    val isSampleNotice: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AiInsightResult(
    val headline: String,
    val recommendation: String,
    val irrigationWindow: String,
    val isDeepThinking: Boolean,
    val isSampleResponse: Boolean = true
)

object NodeMcuFirmware {
    val arduinoCode: String = """
/*
 * AQUA ROOT INNOVATOR - NodeMCU ESP8266 Firmware v3.0
 * WiFiManager ("AquaRoot-Setup" @ 192.168.4.1/wifisave) + Blynk Cloud HTTP Sync (V0-V7)
 * Virtual Pins:
 *   V0 = Soil Moisture %      V1 = Water Tank Level %
 *   V2 = Temperature °C       V3 = Humidity %
 *   V4 = Pump Switch (0/1)    V5 = Auto Mode (0/1)
 *   V6 = Moisture Threshold % V7 = Device Heartbeat Counter
 */

#include <ESP8266WiFi.h>
#include <ESP8266HTTPClient.h>
#include <WiFiClientSecure.h>
#include <WiFiManager.h> // Install tzapu/WiFiManager from Library Manager
#include <DHT.h>

#define SOIL_PIN      A0
#define PUMP_RELAY    D1
#define TRIG_PIN      D5
#define ECHO_PIN      D6
#define DHT_PIN       D4
#define DHT_TYPE      DHT22

// Paste your Blynk Auth Token (or configure via WiFiManager portal)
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
  // Calibrate: Dry Air ~780, Submersed Water ~320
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
  float distCm = (duration * 0.0343f) / 2.0f;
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
    if (http.GET() == 200) val = http.getString();
    http.end();
  }
  return val;
}

void blynkBatchPush(int moisture, int tank, float temp, int hum, int pump, int autoM, int thresh, unsigned long hb) {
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
  // Starts captive portal "AquaRoot-Setup" at http://192.168.4.1/wifisave
  wm.autoConnect("AquaRoot-Setup");
  strncpy(blynkAuthToken, customToken.getValue(), sizeof(blynkAuthToken));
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

    // Pull remote pump, autoMode, and threshold from Blynk V4, V5, V6
    String v4 = blynkGetPin("V4");
    if (v4 == "1") pumpState = true;
    else if (v4 == "0") pumpState = false;

    String v5 = blynkGetPin("V5");
    if (v5 == "1") autoMode = true;
    else if (v5 == "0") autoMode = false;

    String v6 = blynkGetPin("V6");
    if (v6.length() > 0) minThreshold = constrain(v6.toInt(), 5, 90);

    // Dry-run pump safety cutoff + Auto-Irrigation hysteresis
    if (tank < 15) {
      pumpState = false;
    } else if (autoMode) {
      if (moisture < minThreshold) pumpState = true;
      else if (moisture >= maxThreshold) pumpState = false;
    }

    digitalWrite(PUMP_RELAY, pumpState ? HIGH : LOW);

    // Push live V0-V7 telemetry & heartbeat to Blynk Cloud
    blynkBatchPush(moisture, tank, temp, (int)hum, pumpState ? 1 : 0, autoMode ? 1 : 0, minThreshold, heartbeat);
  }
}
""".trimIndent()
}

