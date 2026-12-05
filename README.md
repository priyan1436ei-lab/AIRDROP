# AirDrop for Android

An Android application built with **Kotlin** and **Jetpack Compose** that replicates the **Apple AirDrop** experience — featuring concentric radar ripple animations, circular avatar progress rings, spring-animated incoming transfer modals, and automatic peer-to-peer file sharing via **Google Nearby Connections API** (BLE discovery + Wi-Fi Direct high-speed transfer).

---

## Features

- **Apple AirDrop-Style UI & Animations**:
  - Expanding concentric blue radar ripple rings while scanning for nearby devices.
  - Bottom-sheet style nearby device list with circular avatars.
  - Real-time circular progress ring (`Waiting...`, `Sending X%`, `Sent`, `Declined`) around each device avatar.
  - Spring-animated incoming transfer modal with **Accept** and **Decline** actions.
- **Proximity Discovery & High-Speed Transfer**:
  - Uses `Strategy.P2P_POINT_TO_POINT` from Google Nearby Connections API.
  - Discovers nearby devices over Bluetooth Low Energy (BLE) and upgrades to Wi-Fi Direct / Hotspot automatically for fast file transfers.
- **Modern Android Permissions**:
  - Handles Android 12+ (`BLUETOOTH_SCAN`, `BLUETOOTH_ADVERTISE`, `BLUETOOTH_CONNECT`), Android 13+ (`NEARBY_WIFI_DEVICES`), and legacy Location permissions.

---

## Project Structure

```text
appple/
├── build.gradle.kts
├── settings.gradle.kts
├── README.md
└── app/
    ├── build.gradle.kts
    └── src/main/
        ├── AndroidManifest.xml
        ├── res/
        │   ├── drawable/
        │   │   ├── ic_launcher_background.xml
        │   │   └── ic_launcher_foreground.xml
        │   └── mipmap-anydpi-v26/
        │       ├── ic_launcher.xml
        │       └── ic_launcher_round.xml
        └── java/com/example/airdropandroid/
            ├── MainActivity.kt              # Permissions, file picker, and UI wiring
            ├── AirDropScreen.kt             # Jetpack Compose UI & AirDrop animations
            └── NearbyTransferManager.kt     # Nearby Connections advertising, discovery & file transfer
```

---

## Tech Stack

- **Language**: Kotlin 1.9.22
- **UI**: Jetpack Compose (Material 3, Canvas, Spring & InfiniteTransition animations)
- **Networking**: Google Play Services Nearby Connections (`com.google.android.gms:play-services-nearby:19.1.0`)
- **Min SDK**: 26 (Android 8.0) | **Target SDK**: 34 (Android 14)

---

## How to Build & Run

1. Open the project folder in **Android Studio** (Hedgehog or newer).
2. Let Gradle sync and download dependencies.
3. Connect **two physical Android devices** (emulators do not support BLE/Wi-Fi Direct hardware).
4. Run the app on both devices, grant Bluetooth & Nearby Wi-Fi permissions, tap the AirDrop radar on both phones, pick a file, and tap the discovered device to send!
