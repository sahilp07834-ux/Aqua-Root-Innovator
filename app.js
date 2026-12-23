(() => {
  "use strict";

  const STORAGE_KEYS = {
    CONFIG: "aqua_root_config_v4",
    ORDERS: "aqua_root_orders_v4",
    LOGS: "aqua_root_logs_v4",
    CART: "aqua_root_cart_v4",
    THEME: "aqua_root_theme_v4"
  };

  const POLL_INTERVAL_MS = 1500;
  const HEARTBEAT_TIMEOUT_MS = 8000;
  const OLED_BLINK_INTERVAL_MS = 4800;

  const PLANT_PROFILES = [
    { id: "monstera", name: "Monstera & Tropical", min: 35, max: 70 },
    { id: "tomato_herbs", name: "Tomato & Herbs", min: 45, max: 75 },
    { id: "succulent", name: "Succulent & Cacti", min: 15, max: 38 },
    { id: "orchid", name: "Orchid & Bonsai", min: 30, max: 60 }
  ];

  const STORE_PRODUCTS = [
    {
      id: "ari_pro_kit",
      name: "AQUA ROOT INNOVATOR Pro Kit",
      subtitle: "NodeMCU ESP8266, Capacitive Soil Sensor v1.2, Water Level Sensor, DHT, 0.96\" OLED, Pump & IP65 Box (6–8 plants)",
      priceInr: 1499,
      badge: "Bestseller"
    },
    {
      id: "ari_soil_sensor",
      name: "Extra Capacitive Soil Moisture Sensor v1.2",
      subtitle: "Corrosion-proof analog probe (A0) with waterproof lead",
      priceInr: 199,
      badge: "Expansion"
    },
    {
      id: "ari_drip_pipe",
      name: "5-Meter Micro Drip Irrigation Pipe & Nozzle Set",
      subtitle: "UV-stabilized 4/7mm tubing with 8 adjustable brass emitters",
      priceInr: 249,
      badge: "Accessory"
    },
    {
      id: "ari_battery_pack",
      name: "Dual 18650 Rechargeable Battery Pack Module",
      subtitle: "Backup power module with 5V wall-adapter dual-power failover",
      priceInr: 349,
      badge: "Power Backup"
    }
  ];

  const FALLBACK_SKETCH = `// Full firmware lives at firmware/aqua_root_nodemcu.ino
#include <ESP8266WiFi.h>
#include <ESP8266HTTPClient.h>
#include <WiFiClientSecure.h>
#include <WiFiManager.h>
#include <Wire.h>
#include <Adafruit_GFX.h>
#include <Adafruit_SSD1306.h>
#include <DHT.h>

// Safe NodeMCU ESP8266 Pinout:
// Soil v1.2 = A0 | OLED I2C = SDA:D2, SCL:D1 (0x3C)
// 5V Relay  = D5 | Water Level/Float = D6 | DHT11/DHT22 = D7
// Blynk Virtual Pins: V0 Moisture, V1 Water Level, V2 Temperature, V3 Humidity,
//                     V4 Pump, V5 Auto Mode, V6 Threshold, V7 Heartbeat
// Hotspot Provisioning: "AquaRoot-Setup" @ http://192.168.4.1/wifisave
`;

  const state = {
    activeTab: "monitor",
    wizardStep: 1,
    oledOverride: "auto", // "auto" | "idle" | "blink" | "happy" | "alert" | "pumping"
    isBlinkPulse: false,
    config: loadJson(STORAGE_KEYS.CONFIG, {
      provider: "simulation", // "blynk" | "firebase" | "simulation"
      wifiSsid: "",
      blynkToken: "",
      rtdbUrl: "",
      rtdbSecret: "",
      selectedPlantId: "monstera",
      powerSource: "DUAL_18650",
      isSimulationMode: true
    }),
    telemetry: {
      moisture: 42,
      tankLevel: 75,
      temperatureC: 26.4,
      humidity: 61,
      isPumpOn: false,
      isPumpSyncing: false,
      pumpStartTimeMs: null,
      autoMode: true,
      minThreshold: 30,
      maxThreshold: 70,
      heartbeatCounter: 0,
      connectionState: "SIMULATION", // "LIVE_CONNECTED" | "DEVICE_OFFLINE" | "SIMULATION"
      batteryPercent: 86
    },
    lastObservedHeartbeat: null,
    lastHeartbeatChangeAtMs: 0,
    cart: loadJson(STORAGE_KEYS.CART, {}),
    orders: loadJson(STORAGE_KEYS.ORDERS, []),
    logs: loadJson(STORAGE_KEYS.LOGS, [
      {
        title: "System Ready",
        detail: "Simulated Mode active • Add Blynk Token or Firebase URL in Connect",
        timeMs: Date.now()
      }
    ]),
    sketchText: ""
  };

  let blinkTimeoutId = null;
  let scenarioTimerId = null;

  // ---------- Helpers ----------
  function loadJson(key, fallback) {
    try {
      const raw = localStorage.getItem(key);
      return raw ? JSON.parse(raw) : fallback;
    } catch {
      return fallback;
    }
  }

  function saveJson(key, value) {
    try {
      localStorage.setItem(key, JSON.stringify(value));
    } catch {
      // Ignore storage quota errors cleanly
    }
  }

  function escapeHtml(str) {
    return String(str)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function $(id) {
    return document.getElementById(id);
  }

  let toastTimer = null;
  function showToast(msg) {
    const el = $("toast");
    if (!el) return;
    el.textContent = msg;
    el.classList.remove("hidden");
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.add("hidden"), 2800);
  }

  function addLog(title, detail) {
    state.logs.unshift({ title, detail, timeMs: Date.now() });
    if (state.logs.length > 25) state.logs.length = 25;
    saveJson(STORAGE_KEYS.LOGS, state.logs);
    renderLogs();
  }

  function formatTimer(startMs) {
    if (!startMs) return "00:00";
    const totalSec = Math.max(0, Math.floor((Date.now() - startMs) / 1000));
    const m = String(Math.floor(totalSec / 60)).padStart(2, "0");
    const s = String(totalSec % 60).padStart(2, "0");
    return `${m}:${s}`;
  }

  function formatTime(ms) {
    return new Date(ms).toLocaleTimeString([], { hour: "2-digit", minute: "2-digit" });
  }

  // ---------- Theme ----------
  function applyTheme(theme) {
    document.documentElement.setAttribute("data-theme", theme);
    const icon = $("themeIcon");
    if (icon) icon.textContent = theme === "dark" ? "☀" : "🌙";
    const metaTheme = document.querySelector('meta[name="theme-color"]');
    if (metaTheme) metaTheme.setAttribute("content", theme === "dark" ? "#044D39" : "#f0fdf8");
    saveJson(STORAGE_KEYS.THEME, theme);
  }

  // ---------- Mini AI Robot OLED Eyes State Machine ----------
  function computeAutoOledState() {
    const t = state.telemetry;
    if (t.isPumpOn) return "pumping";
    if (t.tankLevel < 20 || t.moisture < t.minThreshold) return "alert";
    if (t.moisture >= t.minThreshold && t.moisture <= t.maxThreshold) return "happy";
    return "idle";
  }

  function renderOledEyes() {
    const stage = $("oledEyesStage");
    const badge = $("oledStateBadge");
    const caption = $("oledCaption");
    if (!stage || !badge || !caption) return;

    const t = state.telemetry;
    const baseState = state.oledOverride === "auto" ? computeAutoOledState() : state.oledOverride;
    const shouldBlink =
      state.isBlinkPulse && (baseState === "idle" || baseState === "happy") && state.oledOverride !== "alert";
    const visualState = shouldBlink ? "blink" : baseState;

    stage.className = `oled-stage state-${visualState}`;

    const labels = {
      idle: "Idle",
      blink: "Blink",
      happy: "Happy / Optimal",
      alert: "Thirsty / Alert",
      pumping: "Pumping"
    };
    const captions = {
      idle: "STANDBY",
      blink: "BLINK",
      happy: "OK",
      alert: t.tankLevel < 20 ? "LOW WATER" : "THIRSTY",
      pumping: "WATERING"
    };

    badge.textContent = labels[baseState] || "Happy / Optimal";
    caption.textContent = `MOIST ${t.moisture}% • WATER ${t.tankLevel}% • ${captions[visualState] || "OK"}`;

    document.querySelectorAll(".oled-pill").forEach((pill) => {
      pill.classList.toggle("active", pill.dataset.oled === state.oledOverride);
    });
  }

  function triggerOledBlinkPulse() {
    const baseState = state.oledOverride === "auto" ? computeAutoOledState() : state.oledOverride;
    if (baseState !== "idle" && baseState !== "happy") return;
    state.isBlinkPulse = true;
    renderOledEyes();
    clearTimeout(blinkTimeoutId);
    blinkTimeoutId = setTimeout(() => {
      state.isBlinkPulse = false;
      renderOledEyes();
    }, 180);
  }

  // ---------- Live Telemetry Engine (1.5s Poll + 8s Heartbeat Check) ----------
  function shouldUseSimulation() {
    const c = state.config;
    return c.isSimulationMode || c.provider === "simulation" || (!c.blynkToken.trim() && !c.rtdbUrl.trim());
  }

  function useBlynkPrimary() {
    const c = state.config;
    return (c.provider === "blynk" && c.blynkToken.trim().length > 0) || (!c.rtdbUrl.trim() && c.blynkToken.trim().length > 0);
  }

  async function pollTelemetry() {
    if (shouldUseSimulation()) {
      runSimulationTick();
      return;
    }

    if (useBlynkPrimary()) {
      await pollBlynkCloud(state.config.blynkToken.trim());
    } else {
      await pollFirebaseRtdb(state.config.rtdbUrl.trim(), state.config.rtdbSecret.trim());
    }
  }

  function runSimulationTick() {
    const t = state.telemetry;
    t.connectionState = "SIMULATION";

    if (t.isPumpOn) {
      if (t.tankLevel <= 8) {
        t.isPumpOn = false;
        t.pumpStartTimeMs = null;
        addLog("Pump Safety Cutoff", "Water Level fell below 10% during simulation");
      } else {
        t.moisture = Math.min(96, t.moisture + 3);
        t.tankLevel = Math.max(0, t.tankLevel - 1);
      }
    } else if (Math.random() < 0.3) {
      t.moisture = Math.max(8, t.moisture - 1);
    }

    t.temperatureC = Number(Math.min(34.5, Math.max(21.0, t.temperatureC + (Math.random() * 0.4 - 0.2))).toFixed(1));
    t.humidity = Math.min(84, Math.max(38, t.humidity + (Math.floor(Math.random() * 3) - 1)));

    if (t.autoMode) {
      if (!t.isPumpOn && t.moisture < t.minThreshold && t.tankLevel >= 15) {
        t.isPumpOn = true;
        t.pumpStartTimeMs = Date.now();
        addLog("Auto-Irrigation Started", `Soil Moisture ${t.moisture}% dropped below ${t.minThreshold}%`);
      } else if (t.isPumpOn && t.moisture >= t.maxThreshold) {
        const ran = formatTimer(t.pumpStartTimeMs);
        t.isPumpOn = false;
        t.pumpStartTimeMs = null;
        addLog("Auto-Irrigation Stopped", `Target ${t.moisture}% reached (${ran})`);
      }
    }

    $("syncStatusText").textContent = `Simulated Mode • Heartbeat V7 #${t.heartbeatCounter}`;
    renderDashboard();
  }

  async function pollBlynkCloud(token) {
    try {
      const enc = encodeURIComponent(token);
      const pinsRes = await fetch(
        `https://blynk.cloud/external/api/get?token=${enc}&V0&V1&V2&V3&V4&V5&V6&V7`,
        { cache: "no-store" }
      );
      if (!pinsRes.ok) throw new Error(`Blynk HTTP ${pinsRes.status}`);
      const pins = await pinsRes.json();

      let hwConnected = null;
      try {
        const connRes = await fetch(
          `https://blynk.cloud/external/api/isHardwareConnected?token=${enc}`,
          { cache: "no-store" }
        );
        if (connRes.ok) {
          const text = (await connRes.text()).trim();
          if (text === "true" || text === "false") hwConnected = text === "true";
        }
      } catch {
        // Ignore secondary endpoint error
      }

      applyLiveSnapshot({
        moisture: numOrNull(pins.V0),
        tankLevel: numOrNull(pins.V1),
        temperatureC: floatOrNull(pins.V2),
        humidity: numOrNull(pins.V3),
        pumpOn: boolPinOrNull(pins.V4),
        autoMode: boolPinOrNull(pins.V5),
        minThreshold: numOrNull(pins.V6),
        heartbeat: numOrNull(pins.V7),
        hwConnected
      }, "Blynk Cloud (V0–V7)");
    } catch (err) {
      handlePollError("Blynk Cloud", err);
    }
  }

  async function pollFirebaseRtdb(baseUrl, secret) {
    try {
      const clean = baseUrl.replace(/\/+$/, "");
      const auth = secret ? `?auth=${encodeURIComponent(secret)}` : "";
      const res = await fetch(`${clean}/.json${auth}`, { cache: "no-store" });
      if (!res.ok) throw new Error(`RTDB HTTP ${res.status}`);
      const root = (await res.json()) || {};
      const sensors = root.sensors || {};
      const control = root.control || {};
      const threshObj = control.threshold && typeof control.threshold === "object" ? control.threshold : null;

      applyLiveSnapshot({
        moisture: numOrNull(sensors.moisture),
        tankLevel: numOrNull(sensors.tank),
        temperatureC: floatOrNull(sensors.temp),
        humidity: numOrNull(sensors.humidity),
        pumpOn: typeof control.pump === "boolean" ? control.pump : boolPinOrNull(control.pump),
        autoMode: typeof control.autoMode === "boolean" ? control.autoMode : boolPinOrNull(control.autoMode),
        minThreshold: threshObj ? numOrNull(threshObj.min) : numOrNull(control.threshold),
        maxThreshold: threshObj ? numOrNull(threshObj.max) : null,
        heartbeat: numOrNull(sensors.heartbeat ?? sensors.timestamp ?? root.heartbeat),
        hwConnected: null
      }, "Firebase RTDB");
    } catch (err) {
      handlePollError("Firebase RTDB", err);
    }
  }

  function applyLiveSnapshot(snap, sourceLabel) {
    const now = Date.now();
    const t = state.telemetry;

    if (snap.heartbeat !== null) {
      if (state.lastObservedHeartbeat === null || snap.heartbeat !== state.lastObservedHeartbeat) {
        state.lastObservedHeartbeat = snap.heartbeat;
        state.lastHeartbeatChangeAtMs = now;
      }
      t.heartbeatCounter = snap.heartbeat;
    } else if (snap.hwConnected === true) {
      state.lastHeartbeatChangeAtMs = now;
    }

    const heartbeatFresh =
      state.lastHeartbeatChangeAtMs > 0 && now - state.lastHeartbeatChangeAtMs <= HEARTBEAT_TIMEOUT_MS;
    const isLive = snap.heartbeat === null && snap.hwConnected === false ? false : heartbeatFresh;

    t.connectionState = isLive ? "LIVE_CONNECTED" : "DEVICE_OFFLINE";
    if (snap.moisture !== null) t.moisture = snap.moisture;
    if (snap.tankLevel !== null) t.tankLevel = snap.tankLevel;
    if (snap.temperatureC !== null) t.temperatureC = snap.temperatureC;
    if (snap.humidity !== null) t.humidity = snap.humidity;
    if (snap.autoMode !== null) t.autoMode = snap.autoMode;
    if (snap.minThreshold !== null) t.minThreshold = snap.minThreshold;
    if (snap.maxThreshold !== null) t.maxThreshold = snap.maxThreshold;

    if (!t.isPumpSyncing && snap.pumpOn !== null) {
      if (snap.pumpOn && !t.isPumpOn) t.pumpStartTimeMs = now;
      if (!snap.pumpOn) t.pumpStartTimeMs = null;
      t.isPumpOn = snap.pumpOn;
    }

    $("syncStatusText").textContent = isLive
      ? `${sourceLabel} • Heartbeat V7 #${t.heartbeatCounter}`
      : `${sourceLabel} • Heartbeat timeout (>8s)`;

    renderDashboard();
  }

  function handlePollError(label, err) {
    const now = Date.now();
    const withinGrace =
      state.lastHeartbeatChangeAtMs > 0 && now - state.lastHeartbeatChangeAtMs <= HEARTBEAT_TIMEOUT_MS;
    if (!withinGrace) {
      state.telemetry.connectionState = "DEVICE_OFFLINE";
      $("syncStatusText").textContent = `${label} Offline (${err.message || "Network error"})`;
    } else {
      $("syncStatusText").textContent = `${label} retrying...`;
    }
    renderDashboard();
  }

  function numOrNull(v) {
    if (v === undefined || v === null || v === "") return null;
    const n = Number(v);
    return Number.isFinite(n) ? Math.round(n) : null;
  }

  function floatOrNull(v) {
    if (v === undefined || v === null || v === "") return null;
    const n = Number(v);
    return Number.isFinite(n) ? Number(n.toFixed(1)) : null;
  }

  function boolPinOrNull(v) {
    if (v === undefined || v === null || v === "") return null;
    if (typeof v === "boolean") return v;
    const s = String(v).trim().toLowerCase();
    if (s === "1" || s === "true") return true;
    if (s === "0" || s === "false") return false;
    return null;
  }

  // ---------- Cloud Writes (Blynk V4/V5/V6 + Firebase RTDB) ----------
  async function writeBlynkPin(pin, val) {
    const token = state.config.blynkToken.trim();
    if (!token) return;
    const url = `https://blynk.cloud/external/api/update?token=${encodeURIComponent(token)}&${encodeURIComponent(pin)}=${encodeURIComponent(val)}`;
    const res = await fetch(url, { cache: "no-store" });
    if (!res.ok) throw new Error(`Blynk ${pin} HTTP ${res.status}`);
  }

  async function writeRtdbPath(path, body) {
    const base = state.config.rtdbUrl.trim().replace(/\/+$/, "");
    if (!base) return;
    const auth = state.config.rtdbSecret.trim() ? `?auth=${encodeURIComponent(state.config.rtdbSecret.trim())}` : "";
    const res = await fetch(`${base}${path}.json${auth}`, {
      method: "PUT",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify(body)
    });
    if (!res.ok) throw new Error(`RTDB ${path} HTTP ${res.status}`);
  }

  async function togglePump() {
    const t = state.telemetry;
    if (t.isPumpSyncing) return;

    const nextPump = !t.isPumpOn;
    if (nextPump && t.tankLevel < 10) {
      showToast(`Water Level critically low (${t.tankLevel}%). Refill reservoir first.`);
      return;
    }

    const prevPump = t.isPumpOn;
    const prevStart = t.pumpStartTimeMs;
    const liveCloud = !shouldUseSimulation();

    t.isPumpOn = nextPump;
    t.pumpStartTimeMs = nextPump ? Date.now() : null;
    t.isPumpSyncing = liveCloud;
    renderDashboard();

    try {
      if (liveCloud) {
        if (state.config.blynkToken.trim()) {
          await writeBlynkPin("V4", nextPump ? "1" : "0");
        }
        if (state.config.rtdbUrl.trim()) {
          await writeRtdbPath("/control/pump", nextPump);
        }
      }
      addLog(
        nextPump ? "Manual Pump ON" : "Manual Pump OFF",
        nextPump
          ? `Watering started at ${t.moisture}% (V4=1)`
          : `Stopped after ${formatTimer(prevStart)} • Soil ${t.moisture}% (V4=0)`
      );
    } catch (err) {
      t.isPumpOn = prevPump;
      t.pumpStartTimeMs = prevStart;
      showToast(`Pump sync failed: ${err.message}`);
    } finally {
      t.isPumpSyncing = false;
      renderDashboard();
    }
  }

  async function pushAutoModeAndThresholds() {
    const t = state.telemetry;
    if (shouldUseSimulation()) return;
    try {
      if (state.config.blynkToken.trim()) {
        await writeBlynkPin("V5", t.autoMode ? "1" : "0");
        await writeBlynkPin("V6", String(t.minThreshold));
      }
      if (state.config.rtdbUrl.trim()) {
        await writeRtdbPath("/control/autoMode", t.autoMode);
        await writeRtdbPath("/control/threshold", { min: t.minThreshold, max: t.maxThreshold });
      }
    } catch (err) {
      showToast(`Cloud threshold sync failed: ${err.message}`);
    }
  }

  // ---------- WiFiManager 192.168.4.1/wifisave Provisioning ----------
  async function provisionHotspot() {
    const ssid = $("wifiSsidInput").value.trim();
    const pass = $("wifiPassInput").value;
    const statusBox = $("provisionStatusBox");

    if (!ssid) {
      showToast("Enter your Home 2.4 GHz Wi-Fi SSID first.");
      return;
    }

    state.config.wifiSsid = ssid;
    saveJson(STORAGE_KEYS.CONFIG, state.config);

    statusBox.className = "info-box";
    statusBox.textContent = "Sending credentials to http://192.168.4.1/wifisave ...";
    statusBox.classList.remove("hidden");

    const params = new URLSearchParams({
      s: ssid,
      p: pass,
      ssid,
      password: pass,
      blynk: state.config.blynkToken.trim(),
      rtdbUrl: state.config.rtdbUrl.trim(),
      apiKey: state.config.rtdbSecret.trim()
    });

    try {
      await fetch("http://192.168.4.1/wifisave", {
        method: "POST",
        mode: "no-cors",
        headers: { "Content-Type": "application/x-www-form-urlencoded" },
        body: params.toString()
      });
      statusBox.className = "info-box ok";
      statusBox.textContent = `Provisioning sent to http://192.168.4.1/wifisave for "${ssid}". Switch back to Home Wi-Fi and open Step 3.`;
      addLog("ESP8266 Provisioning", `Sent Wi-Fi "${ssid}" to AquaRoot-Setup`);
    } catch {
      statusBox.className = "info-box";
      statusBox.textContent = "Browser blocked local HTTP from HTTPS, or phone is not on 'AquaRoot-Setup'. Tap 'Open 192.168.4.1' directly.";
    }
  }

  // ---------- Interactive Leaf Demo Scenarios ----------
  function ensureSimulationForDemo() {
    if (!shouldUseSimulation()) {
      state.config.isSimulationMode = true;
      state.config.provider = "simulation";
      saveJson(STORAGE_KEYS.CONFIG, state.config);
      renderConnectInputs();
    }
  }

  function runDemoScenario(scenario) {
    const t = state.telemetry;
    clearTimeout(scenarioTimerId);
    ensureSimulationForDemo();

    switch (scenario) {
      case "dry":
        t.moisture = 22;
        t.tankLevel = Math.max(t.tankLevel, 55);
        t.autoMode = true;
        t.isPumpOn = true;
        t.pumpStartTimeMs = Date.now();
        state.oledOverride = "auto";
        addLog("Demo: Dry Soil Auto-Start", "Moisture dropped to 22% • Pump started (V4=1)");
        showToast("Dry soil simulated — pump started & Thirsty/Pumping eyes active");
        break;
      case "pumping":
        t.tankLevel = Math.max(t.tankLevel, 60);
        t.isPumpOn = true;
        t.pumpStartTimeMs = Date.now();
        state.oledOverride = "auto";
        addLog("Demo: Active Drip Pumping", "Relay active (V4=1) • OLED Pumping eyes");
        showToast("Active drip pumping simulation running");
        break;
      case "optimal":
        t.moisture = 54;
        t.tankLevel = 82;
        t.temperatureC = 25.8;
        t.humidity = 58;
        t.isPumpOn = false;
        t.pumpStartTimeMs = null;
        state.oledOverride = "auto";
        addLog("Demo: Optimal Garden", "Moisture 54% • Water Level 82% • Temp 25.8°C");
        showToast("Optimal balanced garden restored — Happy eyes active");
        break;
      case "low_water":
        t.tankLevel = 12;
        t.isPumpOn = false;
        t.pumpStartTimeMs = null;
        state.oledOverride = "auto";
        addLog("Demo: Low Water Cutoff", "Water Level 12% (<20%) • Pump stopped for safety");
        showToast("Low Water Level alert triggered (12%)");
        break;
      case "blink":
        state.oledOverride = "blink";
        addLog("Demo: OLED Blink Check", "Previewing Blink → Idle eye animation cycle");
        showToast("Previewing OLED Blink & Idle cycle");
        scenarioTimerId = setTimeout(() => {
          state.oledOverride = "idle";
          renderOledEyes();
        }, 700);
        break;
      default:
        return;
    }

    $("demoModal").classList.add("hidden");
    switchTab("monitor");
    renderDashboard();
    const oledCard = $("oledPreviewCard");
    if (oledCard && scenario === "blink") {
      oledCard.scrollIntoView({ behavior: "smooth", block: "center" });
    }
  }

  // ---------- Renderers ----------
  function renderDashboard() {
    const t = state.telemetry;
    const badge = $("connectionBadge");
    const badgeText = $("connectionBadgeText");

    badge.classList.remove("live", "offline", "sim");
    if (t.connectionState === "LIVE_CONNECTED") {
      badge.classList.add("live");
      badgeText.textContent = "LIVE";
    } else if (t.connectionState === "DEVICE_OFFLINE") {
      badge.classList.add("offline");
      badgeText.textContent = "OFFLINE";
    } else {
      badge.classList.add("sim");
      badgeText.textContent = "SIMULATED";
    }

    $("powerSourceText").textContent =
      state.config.powerSource === "DUAL_18650" ? `Dual 18650 • ${t.batteryPercent}%` : "5V Wall Adapter";

    $("simModeToggle").checked = shouldUseSimulation();
    $("simControlsWrapper").classList.toggle("hidden", !shouldUseSimulation());

    $("lowWaterBanner").classList.toggle("hidden", t.tankLevel >= 20);
    $("alertTankPct").textContent = String(t.tankLevel);

    // Moisture gauge (circumference = 2 * PI * 50 = 314.16)
    const offset = 314.16 * (1 - Math.max(0, Math.min(100, t.moisture)) / 100);
    const arc = $("moistureGaugeArc");
    arc.style.strokeDashoffset = offset.toFixed(2);
    $("moistureValue").textContent = `${t.moisture}%`;

    const statusBadge = $("moistureStatusBadge");
    statusBadge.classList.remove("dry", "optimal", "wet");
    if (t.moisture < t.minThreshold) {
      statusBadge.classList.add("dry");
      statusBadge.textContent = "Dry";
      arc.style.stroke = "var(--warn)";
    } else if (t.moisture > t.maxThreshold) {
      statusBadge.classList.add("wet");
      statusBadge.textContent = "Wet";
      arc.style.stroke = "var(--water)";
    } else {
      statusBadge.classList.add("optimal");
      statusBadge.textContent = "Optimal";
      arc.style.stroke = "var(--primary)";
    }
    $("moistureTargetText").textContent = `Target: ${t.minThreshold}%–${t.maxThreshold}%`;

    // Water Level & Climate
    $("tankFillBar").style.height = `${Math.max(0, Math.min(100, t.tankLevel))}%`;
    $("tankValue").textContent = `${t.tankLevel}%`;
    $("tankStatusText").textContent = t.tankLevel < 20 ? "Refill Required" : "Reservoir Healthy";
    $("tempValue").textContent = `${t.temperatureC}°C`;
    $("humidityValue").textContent = `${t.humidity}%`;

    // Pump Control
    const pumpBtn = $("pumpToggleBtn");
    const syncBadge = $("pumpSyncBadge");
    syncBadge.classList.toggle("hidden", !t.isPumpSyncing);
    pumpBtn.disabled = t.isPumpSyncing;
    pumpBtn.classList.toggle("stop-state", t.isPumpOn);
    pumpBtn.textContent = t.isPumpSyncing ? "Syncing..." : t.isPumpOn ? "STOP" : "PUMP ON";

    $("pumpIconCircle").className = `icon-circle ${t.isPumpOn ? "optimal-bg" : "neutral-bg"}`;
    $("pumpSubtitle").textContent = t.isPumpSyncing
      ? `Syncing V4=${t.isPumpOn ? 1 : 0} to Cloud...`
      : t.isPumpOn
      ? `ACTIVE • Running ${formatTimer(t.pumpStartTimeMs)} (V4=1)`
      : "STANDBY • 5V Relay Off (V4=0)";

    $("autoModeToggle").checked = t.autoMode;
    $("minThresholdSlider").value = String(t.minThreshold);
    $("maxThresholdSlider").value = String(t.maxThreshold);
    $("minThresholdLabel").textContent = `${t.minThreshold}%`;
    $("maxThresholdLabel").textContent = `${t.maxThreshold}%`;
    $("autoRuleText").textContent = `Auto-start below ${t.minThreshold}% and stop at ${t.maxThreshold}%`;

    $("simMoistureSlider").value = String(t.moisture);
    $("simMoistureLabel").textContent = `${t.moisture}%`;
    $("simTankSlider").value = String(t.tankLevel);
    $("simTankLabel").textContent = `${t.tankLevel}%`;

    renderOledEyes();
  }

  function renderPlantProfiles() {
    const row = $("plantProfileRow");
    row.innerHTML = PLANT_PROFILES.map((p) => {
      const active = p.id === state.config.selectedPlantId ? "active" : "";
      return `<button type="button" class="profile-chip ${active}" data-plant="${p.id}">${escapeHtml(p.name)}</button>`;
    }).join("");

    row.querySelectorAll("[data-plant]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const prof = PLANT_PROFILES.find((x) => x.id === btn.dataset.plant);
        if (!prof) return;
        state.config.selectedPlantId = prof.id;
        state.telemetry.minThreshold = prof.min;
        state.telemetry.maxThreshold = prof.max;
        saveJson(STORAGE_KEYS.CONFIG, state.config);
        renderPlantProfiles();
        renderDashboard();
        pushAutoModeAndThresholds();
        addLog(`Profile: ${prof.name}`, `Thresholds set ${prof.min}%–${prof.max}%`);
      });
    });
  }

  function renderLogs() {
    const box = $("activityLogList");
    if (!state.logs.length) {
      box.innerHTML = `<div class="glass-card"><p class="meta-label">No watering events recorded yet.</p></div>`;
      return;
    }
    box.innerHTML = state.logs
      .map(
        (item) => `
      <div class="log-item">
        <div>
          <p class="log-title">${escapeHtml(item.title)}</p>
          <p class="log-detail">${escapeHtml(item.detail)}</p>
        </div>
        <span class="log-time mono">${formatTime(item.timeMs)}</span>
      </div>`
      )
      .join("");
  }

  function renderConnectInputs() {
    $("wifiSsidInput").value = state.config.wifiSsid || "";
    $("blynkTokenInput").value = state.config.blynkToken || "";
    $("rtdbUrlInput").value = state.config.rtdbUrl || "";
    $("rtdbSecretInput").value = state.config.rtdbSecret || "";
    document.querySelectorAll(".provider-chip").forEach((chip) => {
      chip.classList.toggle("active", chip.dataset.provider === state.config.provider);
    });
    $("connectCloudStatus").textContent = shouldUseSimulation()
      ? "Simulated Mode Active • Enter Blynk Token or RTDB URL to go live"
      : `Live 1.5s Polling Active (${useBlynkPrimary() ? "Blynk V0–V7" : "Firebase RTDB"})`;
  }

  function renderStore() {
    $("storeCatalogList").innerHTML = STORE_PRODUCTS.map(
      (p) => `
      <article class="glass-card product-card">
        <div class="row-between">
          <span class="mini-pill">${escapeHtml(p.badge)}</span>
          <span class="price-tag mono">₹${p.priceInr.toLocaleString("en-IN")}</span>
        </div>
        <h3 class="card-title">${escapeHtml(p.name)}</h3>
        <p class="body-muted">${escapeHtml(p.subtitle)}</p>
        <button type="button" class="btn-primary full-width mt-8" data-add-cart="${p.id}">Add to Cart</button>
      </article>`
    ).join("");

    $("storeCatalogList").querySelectorAll("[data-add-cart]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const id = btn.dataset.addCart;
        state.cart[id] = (state.cart[id] || 0) + 1;
        saveJson(STORAGE_KEYS.CART, state.cart);
        renderCartBadge();
        showToast("Added item to cart");
      });
    });

    renderCartBadge();
    renderOrders();
  }

  function renderCartBadge() {
    const count = Object.values(state.cart).reduce((a, b) => a + b, 0);
    $("cartCountText").textContent = String(count);
    const navBadge = $("cartNavBadge");
    navBadge.textContent = String(count);
    navBadge.classList.toggle("hidden", count === 0);
  }

  function renderCartModal() {
    const items = STORE_PRODUCTS.filter((p) => (state.cart[p.id] || 0) > 0).map((p) => ({
      product: p,
      qty: state.cart[p.id]
    }));

    const container = $("cartItemsContainer");
    const wrapper = $("checkoutFormWrapper");

    if (!items.length) {
      container.innerHTML = `<p class="body-muted">Your cart is empty. Add kits or add-ons from the Order tab.</p>`;
      wrapper.classList.add("hidden");
      return;
    }

    wrapper.classList.remove("hidden");
    let total = 0;
    container.innerHTML = items
      .map(({ product, qty }) => {
        total += product.priceInr * qty;
        return `
        <div class="log-item">
          <div>
            <p class="log-title">${escapeHtml(product.name)}</p>
            <p class="log-detail mono">₹${product.priceInr.toLocaleString("en-IN")} each</p>
          </div>
          <div class="qty-row">
            <button class="qty-btn" type="button" data-qty-delta="-1" data-prod="${product.id}" aria-label="Decrease quantity">−</button>
            <span class="mono">${qty}</span>
            <button class="qty-btn" type="button" data-qty-delta="1" data-prod="${product.id}" aria-label="Increase quantity">+</button>
          </div>
        </div>`;
      })
      .join("");

    $("cartTotalText").textContent = `₹${total.toLocaleString("en-IN")}`;

    container.querySelectorAll("[data-qty-delta]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const id = btn.dataset.prod;
        const next = (state.cart[id] || 0) + Number(btn.dataset.qtyDelta);
        if (next <= 0) delete state.cart[id];
        else state.cart[id] = next;
        saveJson(STORAGE_KEYS.CART, state.cart);
        renderCartBadge();
        renderCartModal();
      });
    });
  }

  function renderOrders() {
    const list = $("ordersList");
    if (!state.orders.length) {
      list.innerHTML = `<div class="glass-card"><p class="meta-label">No orders placed yet.</p></div>`;
      return;
    }
    list.innerHTML = state.orders
      .map(
        (o) => `
      <article class="glass-card">
        <div class="row-between">
          <strong class="mono optimal-text">${escapeHtml(o.orderId)}</strong>
          <span class="mini-pill">${escapeHtml(o.paymentMethod)}</span>
        </div>
        <p class="body-muted">${escapeHtml(o.itemsSummary)}</p>
        <p class="meta-label mt-8">${escapeHtml(o.customerName)} • Total ₹${o.totalInr.toLocaleString("en-IN")}</p>
      </article>`
      )
      .join("");
  }

  // ---------- Event Wiring ----------
  function switchTab(tab) {
    if (!$("view-" + tab)) tab = "monitor";
    state.activeTab = tab;
    document.querySelectorAll(".tab-view").forEach((el) => {
      el.classList.toggle("active", el.id === `view-${tab}`);
    });
    document.querySelectorAll(".nav-btn").forEach((btn) => {
      btn.classList.toggle("active", btn.dataset.tab === tab);
    });
    const labels = {
      monitor: "Live Monitoring • 6–8 Plants",
      connect: "Connect • Provisioning & Sketch",
      hardware: "Hardware • Kit, Pinout & Power",
      order: "Order • Store & Unit Economics",
      team: "Team & FAQ • Official Support"
    };
    $("headerSubtitle").textContent = labels[tab] || "AQUA ROOT INNOVATOR";
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  function setWizardStep(step) {
    state.wizardStep = step;
    $("wizardBadge").textContent = `Step ${step} / 3`;
    document.querySelectorAll(".wizard-tab").forEach((b) => {
      b.classList.toggle("active", Number(b.dataset.step) === step);
    });
    [1, 2, 3].forEach((n) => {
      $(`wizardStep${n}`).classList.toggle("active", n === step);
    });
  }

  async function loadFirmwareSketch() {
    try {
      const res = await fetch("./firmware/aqua_root_nodemcu.ino", { cache: "no-store" });
      if (res.ok) {
        state.sketchText = await res.text();
        $("arduinoCodePreview").textContent = state.sketchText;
        return;
      }
    } catch {
      // Fallback when opened directly over file://
    }
    state.sketchText = FALLBACK_SKETCH;
    $("arduinoCodePreview").textContent = state.sketchText;
  }

  function closeAllModals() {
    ["demoModal", "cartModal", "orderConfirmModal"].forEach((id) => {
      const el = $(id);
      if (el) el.classList.add("hidden");
    });
  }

  function init() {
    applyTheme(loadJson(STORAGE_KEYS.THEME, "dark"));
    renderPlantProfiles();
    renderLogs();
    renderConnectInputs();
    renderStore();
    renderDashboard();
    loadFirmwareSketch();

    $("themeToggleBtn").addEventListener("click", () => {
      const cur = document.documentElement.getAttribute("data-theme") || "dark";
      applyTheme(cur === "dark" ? "light" : "dark");
    });

    document.querySelectorAll(".nav-btn").forEach((btn) => {
      btn.addEventListener("click", () => switchTab(btn.dataset.tab));
    });

    $("powerSourceBtn").addEventListener("click", () => {
      state.config.powerSource = state.config.powerSource === "DUAL_18650" ? "ADAPTER_5V" : "DUAL_18650";
      saveJson(STORAGE_KEYS.CONFIG, state.config);
      renderDashboard();
    });

    $("simModeToggle").addEventListener("change", (e) => {
      const enableSim = e.target.checked;
      const hasCloud = state.config.blynkToken.trim() || state.config.rtdbUrl.trim();
      if (!enableSim && !hasCloud) {
        e.target.checked = true;
        showToast("Enter a Blynk Token or Firebase URL in Connect first.");
        return;
      }
      state.config.isSimulationMode = enableSim;
      if (!enableSim && state.config.provider === "simulation") {
        state.config.provider = state.config.blynkToken.trim() ? "blynk" : "firebase";
      }
      saveJson(STORAGE_KEYS.CONFIG, state.config);
      renderConnectInputs();
      pollTelemetry();
    });

    $("toggleSimSlidersBtn").addEventListener("click", () => {
      $("simSlidersPanel").classList.toggle("hidden");
    });

    $("simMoistureSlider").addEventListener("input", (e) => {
      state.telemetry.moisture = Number(e.target.value);
      renderDashboard();
    });

    $("simTankSlider").addEventListener("input", (e) => {
      state.telemetry.tankLevel = Number(e.target.value);
      renderDashboard();
    });

    // Mini AI Robot OLED Eyes manual preview pills
    document.querySelectorAll(".oled-pill").forEach((pill) => {
      pill.addEventListener("click", () => {
        clearTimeout(scenarioTimerId);
        state.oledOverride = pill.dataset.oled || "auto";
        state.isBlinkPulse = false;
        renderOledEyes();
      });
    });

    $("pumpToggleBtn").addEventListener("click", togglePump);

    $("autoModeToggle").addEventListener("change", (e) => {
      state.telemetry.autoMode = e.target.checked;
      renderDashboard();
      pushAutoModeAndThresholds();
      addLog(
        e.target.checked ? "Auto-Moisture Armed" : "Auto-Moisture Paused",
        `Start < ${state.telemetry.minThreshold}%, Stop >= ${state.telemetry.maxThreshold}%`
      );
    });

    $("minThresholdSlider").addEventListener("input", (e) => {
      const minV = Number(e.target.value);
      state.telemetry.minThreshold = minV;
      if (state.telemetry.maxThreshold < minV + 5) {
        state.telemetry.maxThreshold = Math.min(95, minV + 5);
      }
      renderDashboard();
    });
    $("minThresholdSlider").addEventListener("change", pushAutoModeAndThresholds);

    $("maxThresholdSlider").addEventListener("input", (e) => {
      const maxV = Number(e.target.value);
      state.telemetry.maxThreshold = Math.max(maxV, state.telemetry.minThreshold + 5);
      renderDashboard();
    });
    $("maxThresholdSlider").addEventListener("change", pushAutoModeAndThresholds);

    $("clearLogsBtn").addEventListener("click", () => {
      state.logs = [];
      saveJson(STORAGE_KEYS.LOGS, state.logs);
      renderLogs();
    });

    // Connect & Provisioning handlers
    document.querySelectorAll(".wizard-tab").forEach((b) => {
      b.addEventListener("click", () => setWizardStep(Number(b.dataset.step)));
    });
    $("goStep2Btn").addEventListener("click", () => setWizardStep(2));
    $("goStep3Btn").addEventListener("click", () => setWizardStep(3));
    $("jumpCloudFormBtn").addEventListener("click", () => {
      $("cloudConfigCard").scrollIntoView({ behavior: "smooth" });
    });
    $("sendWifiProvisionBtn").addEventListener("click", provisionHotspot);

    document.querySelectorAll(".provider-chip").forEach((chip) => {
      chip.addEventListener("click", () => {
        state.config.provider = chip.dataset.provider;
        renderConnectInputs();
      });
    });

    $("saveCloudConfigBtn").addEventListener("click", () => {
      const blynk = $("blynkTokenInput").value.trim();
      const rtdb = $("rtdbUrlInput").value.trim().replace(/\/+$/, "");
      const secret = $("rtdbSecretInput").value.trim();
      const ssid = $("wifiSsidInput").value.trim();

      let provider = state.config.provider;
      if (provider === "simulation" && (blynk || rtdb)) {
        provider = blynk ? "blynk" : "firebase";
      } else if (!blynk && !rtdb) {
        provider = "simulation";
      }

      state.config.wifiSsid = ssid;
      state.config.blynkToken = blynk;
      state.config.rtdbUrl = rtdb;
      state.config.rtdbSecret = secret;
      state.config.provider = provider;
      state.config.isSimulationMode = provider === "simulation";
      state.lastObservedHeartbeat = null;
      state.lastHeartbeatChangeAtMs = 0;

      saveJson(STORAGE_KEYS.CONFIG, state.config);
      renderConnectInputs();
      pollTelemetry();
      showToast(state.config.isSimulationMode ? "Simulated Mode active" : "Cloud config saved • 1.5s live sync started");
    });

    $("resetCloudConfigBtn").addEventListener("click", () => {
      state.config.blynkToken = "";
      state.config.rtdbUrl = "";
      state.config.rtdbSecret = "";
      state.config.provider = "simulation";
      state.config.isSimulationMode = true;
      state.lastObservedHeartbeat = null;
      state.lastHeartbeatChangeAtMs = 0;
      saveJson(STORAGE_KEYS.CONFIG, state.config);
      renderConnectInputs();
      pollTelemetry();
      showToast("Switched to Simulated Mode");
    });

    $("toggleCodeBtn").addEventListener("click", () => {
      const box = $("arduinoCodePreview");
      box.classList.toggle("hidden");
      $("toggleCodeBtn").textContent = box.classList.contains("hidden") ? "Preview" : "Hide";
    });

    $("copySketchBtn").addEventListener("click", async () => {
      const text = state.sketchText || $("arduinoCodePreview").textContent || FALLBACK_SKETCH;
      try {
        await navigator.clipboard.writeText(text);
        showToast("ESP8266 WiFiManager + Blynk V0–V7 + OLED sketch copied!");
      } catch {
        showToast("Copy blocked — use Download .ino or Preview box");
      }
    });

    // Floating Leaf Demo Modal handlers
    $("leafDemoFab").addEventListener("click", () => {
      $("demoModal").classList.remove("hidden");
    });
    $("closeDemoModalBtn").addEventListener("click", () => $("demoModal").classList.add("hidden"));
    document.querySelectorAll(".demo-btn[data-scenario]").forEach((btn) => {
      btn.addEventListener("click", () => runDemoScenario(btn.dataset.scenario));
    });

    // Cart & Order Checkout
    $("openCartBtn").addEventListener("click", () => {
      renderCartModal();
      $("cartModal").classList.remove("hidden");
    });
    $("closeCartModalBtn").addEventListener("click", () => $("cartModal").classList.add("hidden"));
    $("closeOrderModalBtn").addEventListener("click", () => $("orderConfirmModal").classList.add("hidden"));

    // Backdrop & Escape dismissal for all modals
    ["demoModal", "cartModal", "orderConfirmModal"].forEach((id) => {
      const modal = $(id);
      if (modal) {
        modal.addEventListener("click", (e) => {
          if (e.target === modal) modal.classList.add("hidden");
        });
      }
    });
    document.addEventListener("keydown", (e) => {
      if (e.key === "Escape") closeAllModals();
    });

    $("checkoutForm").addEventListener("submit", (e) => {
      e.preventDefault();
      const items = STORE_PRODUCTS.filter((p) => (state.cart[p.id] || 0) > 0).map((p) => ({
        product: p,
        qty: state.cart[p.id]
      }));
      if (!items.length) return;

      const orderId = `#ARI-${Math.floor(1000 + Math.random() * 9000)}`;
      const totalInr = items.reduce((sum, i) => sum + i.product.priceInr * i.qty, 0);
      const itemsSummary = items.map((i) => `${i.qty}x ${i.product.name}`).join(", ");
      const order = {
        orderId,
        customerName: $("custName").value.trim(),
        phone: $("custPhone").value.trim(),
        address: $("custAddress").value.trim(),
        paymentMethod: $("custPayment").value,
        itemsSummary,
        totalInr,
        createdAt: Date.now()
      };

      state.orders.unshift(order);
      state.cart = {};
      saveJson(STORAGE_KEYS.ORDERS, state.orders);
      saveJson(STORAGE_KEYS.CART, state.cart);
      $("checkoutForm").reset();
      $("cartModal").classList.add("hidden");
      renderStore();

      const bodyText =
        `AQUA ROOT INNOVATOR Order ${order.orderId}\n` +
        `Items: ${order.itemsSummary}\n` +
        `Total: ₹${order.totalInr}\n` +
        `Payment: ${order.paymentMethod}\n` +
        `Customer: ${order.customerName} (${order.phone})\n` +
        `Address: ${order.address}`;

      $("orderConfirmSummary").textContent = `${order.orderId} saved to My Orders • Total ₹${order.totalInr.toLocaleString("en-IN")}`;
      $("confirmEmailBtn").href = `mailto:ARI.Delivery.in@gmail.com?subject=${encodeURIComponent(`New Kit Order ${order.orderId}`)}&body=${encodeURIComponent(bodyText)}`;
      $("confirmWhatsappBtn").href = `https://wa.me/?text=${encodeURIComponent(bodyText)}`;
      $("orderConfirmModal").classList.remove("hidden");
    });

    // Pump runtime clock, OLED natural blink cycle & 1.5s Live Polling Engine
    setInterval(() => {
      if (state.telemetry.isPumpOn && !state.telemetry.isPumpSyncing) {
        $("pumpSubtitle").textContent = `ACTIVE • Running ${formatTimer(state.telemetry.pumpStartTimeMs)} (V4=1)`;
      }
    }, 1000);

    setInterval(triggerOledBlinkPulse, OLED_BLINK_INTERVAL_MS);

    pollTelemetry();
    setInterval(pollTelemetry, POLL_INTERVAL_MS);
  }

  document.addEventListener("DOMContentLoaded", init);
})();
