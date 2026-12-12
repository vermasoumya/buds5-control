# Buds5 Control

**Buds5 Control** is a private, completely offline Android companion app built specifically for the **realme Buds Wireless 5 ANC** (`RMA2412` / Product ID `051412`).

It gives you full local control over your neckband's hardware features over classic Bluetooth RFCOMM **without requiring an account, cloud connection, location access, or invasive device permissions**.

---

## Supported Device

- **realme Buds Wireless 5 ANC** (`RMA2412`, Product ID `051412`)
- Transport: Classic Bluetooth RFCOMM (`0000079A-D102-11E1-9B23-00025B00A5A5` primary, with `1107` / `1101` fallback)
- Tested against live firmware `1.1.0.64` (Protocol `114`)

---

## Features

- **Battery & Device Status**: Live neckband battery percentage, charging status, firmware version, active audio codec (`AAC`/`SBC`), and **Find My Neckband** chime.
- **50dB Hybrid Noise Control (ANC)**:
  - Switch between **Noise Cancellation**, **Transparency**, and **Off**
  - Select ANC strength: **Smart**, **Deep (50dB)**, **Moderate**, or **Mild**
  - Toggle **Wind Noise Reduction**
  - Configure which modes the physical **Noise Button** cycles through (`ANC`, `Transparency`, `Off`)
- **Sound Effects & Equalizer**:
  - 4 built-in presets: **Nature Balance**, **Bass Boost**, **Clear Vocals**, **Clear Bass**
  - **Dynamic Audio**: Master switch + 3-band **Low / Mid / High** sliders (`-5` to `+5`)
  - **360° Spatial Audio** toggle
  - **Enhance Voices** (vocal enhancement) toggle
- **Gaming & Calls**:
  - **Game Mode (45ms Low Latency)** toggle
  - **Auto-Answer Incoming Calls** toggle
  - **Find Phone via Neckband** toggle (rings your phone locally when triggered from the neckband)
- **Dual Device Connection**:
  - Enable/disable **Dual Connection**
  - View paired/connected devices and **Connect**, **Disconnect**, or **Forget** secondary devices
- **Button Controls**:
  - Remap the Multi-Function Button for **Single Press**, **Double Press**, **Triple Press**, and **Press & Hold** (`None`, `Play / Pause`, `Voice Assistant`, `Previous Track`, `Next Track`, `Game Mode`)
  - Automatically preserves the dedicated Noise Button (`Single Press → ANC Cycle`) and verifies every write by reading back from the neckband
- **Live Protocol Inspector**: View Product ID, firmware, command bitmap, and raw TX/RX RFCOMM frames.

---

## Privacy & Permissions

Unlike the official companion app, **Buds5 Control** declares **zero** network, location, storage, contacts, camera, or microphone permissions:

- `BLUETOOTH` / `BLUETOOTH_ADMIN` (`maxSdkVersion="30"` for Android 8–11)
- `BLUETOOTH_CONNECT` (for already-paired Bluetooth devices on Android 12+)
- `VIBRATE` and `POST_NOTIFICATIONS` (only for local Find Phone alerts)

No internet access (`INTERNET` is not in `AndroidManifest.xml`), no account sign-in, and no analytics.

---

## Installation & Usage

1. Pair your **realme Buds Wireless 5 ANC** in Android **Settings → Bluetooth**.
2. Force-stop or uninstall **realme Link** if it is installed (the neckband's `079A` RFCOMM channel accepts only one companion connection at a time).
3. Install the signed APK (`app/build/outputs/apk/release/app-release.apk`) on Android 8.0+ (API 26+).
4. Open **Buds5 Control** and grant **Nearby devices / Bluetooth Connect** permission.

---

## Building from Source

Requirements: **JDK 17** and **Android SDK 35** (`compileSdk = 35`, `minSdk = 26`).

```bash
./gradlew testDebugUnitTest assembleDebug assembleRelease
```

---

## Protocol Notes

Built on the **OPOv1** RFCOMM protocol documented by [spizganed/QuickBuds](https://github.com/spizganed/QuickBuds) (`docs/OPPO-PROTOCOL.md`), with commands, bitmap flags, 3-band Dynamic Audio (`0x012C`/`0x041B`), and button table layout verified against live **realme Buds Wireless 5 ANC** hardware (`RMA2412`, firmware `1.1.0.64`).
