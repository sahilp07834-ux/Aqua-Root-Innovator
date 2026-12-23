# AQUA ROOT INNOVATOR — Smart Plant Drip Irrigation IoT

**Class 11 NEEEV Smart Drip Irrigation Kit** for **6–8 balcony or indoor plants**, built with **NodeMCU ESP8266**, **Blynk Cloud REST API (V0–V7)**, **Firebase Realtime Database**, **0.96" I2C OLED Robot Eyes**, and a mobile-first Web + Capacitor Android app.

---

## Repository Structure

```text
.
├── index.html                      # Mobile-first PWA shell & 5-tab layout
├── styles.css                      # Eco-tech dark/light theme, OLED eyes, FAQ & FAB demo UI
├── app.js                          # 1.5s live polling, 8s heartbeat check, OLED state machine & store
├── assets/                         # Brand logo, favicon, and apple-touch-icon
├── firmware/
│   └── aqua_root_nodemcu.ino       # ESP8266 sketch (WiFiManager + Blynk V0–V7 + I2C OLED eyes)
├── .github/
│   └── workflows/
│       ├── deploy.yml              # Auto-deploy static web app to GitHub Pages on push to main
│       └── build-android-apk.yml   # Automated Capacitor Android APK build
├── android/                        # Capacitor Android manifest, network security & launcher icons
├── app/                            # Native Android (Kotlin + Jetpack Compose) companion app
└── README.md
```

---

## App Sections (5 Tabs)

1. **Monitor:** Live Monitoring (`LIVE` / `OFFLINE` / `SIMULATED`), Blynk V0–V7 + Firebase RTDB 1.5s polling, Soil Moisture & Water Level gauges, Temperature & Humidity, Manual Pump ON/OFF, Auto-Moisture toggle & thresholds, Low Water alert (`< 20%`), Activity Log, **Mini AI Robot OLED Eyes** preview (`Idle`, `Blink`, `Happy / Optimal`, `Thirsty / Alert`, `Pumping`), and a **floating leaf button** launching the interactive irrigation demo modal.
2. **Connect:** Hotspot **`AquaRoot-Setup`** Wi-Fi provisioning (`http://192.168.4.1/wifisave` + direct link), Blynk Auth Token & Firebase RTDB URL config, and 1-click copyable ESP8266 Arduino sketch.
3. **Hardware:** Exact 9-component kit list, safe NodeMCU pinout map, and Dual Power architecture (`Dual 18650` + `5V Wall Adapter`).
4. **Order:** Kits & add-ons in ₹, cart, checkout, `#ARI-XXXX` Order ID, email dispatch to **`ARI.Delivery.in@gmail.com`**, and Unit Economics summary (`₹980` COGS / `₹1,499` MRP / `₹519` ~34.6% net margin).
5. **Team & FAQ:** Founding Team (**Lakash — CEO**, **Depanshu — CBM**, **Aman — CML**, **Manav — CDP**, **Sahil Pathan — COO**), FAQ accordion, and official contact links.

---

## Safe NodeMCU ESP8266 Hardware Wiring

| Component | NodeMCU Pin | Notes |
| --- | --- | --- |
| Capacitive Soil Moisture Sensor v1.2 | `A0` | Dry ~780, Wet ~320 (calibrate in sketch) |
| 0.96" I2C OLED Display | `D2` (`SDA`) / `D1` (`SCL`) | I2C address `0x3C` • Expressive robot eyes |
| 5V Relay Module (Submersible Pump) | `D5` | Primary relay trigger |
| Water Level / Float Sensor | `D6` | `INPUT_PULLUP` low-water safety cutoff (`< 20%`) |
| DHT11 / DHT22 Sensor | `D7` | Ambient Temperature (°C) & Humidity (%) |
| Dual Power Input | `VIN` / `GND` | Dual 18650 Rechargeable Battery + 5V Wall Adapter |

---

## Blynk Virtual Pins (`V0`–`V7`)

| Pin | Direction | Description |
| --- | --- | --- |
| `V0` | Device → App | Soil Moisture (%) |
| `V1` | Device → App | Water Level (%) |
| `V2` | Device → App | Temperature (°C) |
| `V3` | Device → App | Humidity (%) |
| `V4` | App ↔ Device | Pump Switch (`1` = ON, `0` = OFF) |
| `V5` | App ↔ Device | Auto-Moisture Mode (`1` = Enabled, `0` = Paused) |
| `V6` | App ↔ Device | Auto-Start Moisture Threshold (%) |
| `V7` | Device → App | Heartbeat counter (checked every 1.5s; >8s stale = `OFFLINE`) |

If using **Firebase Realtime Database** instead of Blynk, mirror `/sensors/moisture`, `/sensors/tank`, `/sensors/temp`, `/sensors/humidity`, `/sensors/heartbeat`, `/control/pump`, `/control/autoMode`, and `/control/threshold`.

---

## Flashing & Wi-Fi Provisioning (`192.168.4.1`)

1. Open `firmware/aqua_root_nodemcu.ino` in **Arduino IDE** (`ESP8266 Board 3.x`).
2. Install libraries from Library Manager: **`WiFiManager`** (by tzapu), **`DHT sensor library`** (by Adafruit), **`Adafruit GFX Library`**, and **`Adafruit SSD1306`**.
3. Flash the sketch to your NodeMCU ESP8266.
4. On your phone, connect Wi-Fi to hotspot **`AquaRoot-Setup`**.
5. Open the **Connect** tab in the app (or visit `http://192.168.4.1` in a browser), enter your 2.4 GHz Home Wi-Fi SSID/Password and Blynk Auth Token, and submit to `/wifisave`.
6. Reconnect your phone to Home Wi-Fi, save your Blynk Auth Token (or Firebase RTDB URL) in Step 3, and confirm green **`LIVE`** status on the **Monitor** tab.

---

## GitHub Pages Deployment

1. Push this repository to `main`:
   ```bash
   git add .
   git commit -m "Upgrade AQUA ROOT INNOVATOR 5-tab app, firmware, and CI deploy"
   git push -u origin main
   ```
2. On GitHub, go to **Settings → Pages → Build and deployment → Source** and select **GitHub Actions**.
3. Every `git push` to `main` automatically runs `.github/workflows/deploy.yml`, builds the static files into `./dist` (verifying `index.html` exists), and deploys `index.html`, `styles.css`, `app.js`, `assets/`, and `firmware/aqua_root_nodemcu.ino`.

### Fix Setup GitHub Pages Error (`HttpError: Not Found`)

GitHub's default `GITHUB_TOKEN` cannot enable GitHub Pages automatically (even if `enablement: true` is added—it requires a custom admin PAT). The workflow checks Pages status first and uses Node 24-compatible actions (`checkout@v5`, `configure-pages@v6`, `upload-pages-artifact@v4`, `deploy-pages@v5`).

To complete the one-time setup:

1. Open your **GitHub Repo → Settings → Pages → Build and deployment → Source** and select **GitHub Actions**.
2. Go to the **Actions** tab, select **Deploy AQUA ROOT INNOVATOR Web App**, and click **Run workflow** (`workflow_dispatch`) to re-run manually.
3. **Private repo on the Free plan?** GitHub Free blocks GitHub Pages on private repositories. Either switch the repository to **Public** (**Settings → General → Danger Zone → Change visibility**), or deploy the static files (`index.html`, `styles.css`, `app.js`, `assets/`, `firmware/`) via **Netlify** (drag-and-drop or connect the GitHub repo with publish directory `.`).

---

## Automated Android APK Build (Capacitor + GitHub Actions)

Every `push` to `main` (or a manual run via **Actions → Build Android APK (Capacitor) → Run workflow**) builds an installable Android APK (`in.aquarootinnovator.app`) using Capacitor 6, Java 17, Android SDK 34, and Gradle (`assembleDebug`):

1. **Download from GitHub Releases (easiest):**
   Open your repository's **Releases** page → **`latest-apk`** → download **`app-debug.apk`**.
2. **Download from GitHub Actions Artifacts:**
   Open **Actions** → select the latest **Build Android APK (Capacitor)** run → scroll to **Artifacts** → download **`aqua-root-innovator-debug-apk`** and unzip `app-debug.apk`.
3. **Install on Android:** Open `app-debug.apk` on your phone (enable *Install unknown apps* if prompted).

`android/app/src/main/AndroidManifest.xml` includes `INTERNET` and `ACCESS_NETWORK_STATE`, and `android/app/src/main/res/xml/network_security_config.xml` permits local HTTP access strictly for `192.168.4.1` and `localhost` so **Blynk Cloud**, **Firebase RTDB**, and **NodeMCU WiFiManager (`192.168.4.1/wifisave`)** all work inside the APK.

### Fix: Android Shows `"App not installed."`

The workflow verifies v1 + v2 + v3 signatures (`apksigner`) and bumps `versionCode` on every run. If Package Installer still shows **`App not installed.`**:

1. **Uninstall the previous version first:** GitHub Actions runners generate a fresh debug signing key unless you set the `ANDROID_KEYSTORE_BASE64` secret. If an older `AQUA ROOT INNOVATOR` APK is already on your phone, go to **Settings → Apps → AQUA ROOT INNOVATOR → Uninstall**, then install the new `app-debug.apk`.
2. **Allow installation if warned:** If Google Play Protect / Samsung Auto Blocker prompts, tap **More details → Install anyway**.
3. **Optional seamless updates (no uninstall needed):** Encode your local `debug.keystore` with `base64` and save it in **GitHub Repo → Settings → Secrets and variables → Actions** as `ANDROID_KEYSTORE_BASE64` (plus optional `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEYSTORE_ALIAS`, `ANDROID_KEY_PASSWORD`).

---

## Founding Team

- **Lakash** — CEO (Chief Executive Officer)
- **Depanshu** — CBM (Chief Business Manager)
- **Aman** — CML (Chief Marketing Lead)
- **Manav** — CDP (Chief Design & Product)
- **Sahil Pathan** — COO (Chief Operating Officer)

---

## Support & Delivery Desk

- **Official Email:** `ARI.Official.in@gmail.com`
- **Delivery Email:** `ARI.Delivery.in@gmail.com`
- **Instagram:** `@ari.official.in`
