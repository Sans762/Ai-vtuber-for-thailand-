# AirSync Lab 0.2 — phone-first
Independent prototype inspired by AirSync. Original AI VTuber main branch unchanged.
## Phone transfer
Install same phone APK on both Android 10+ devices with Google Play services. Enable Bluetooth and Wi-Fi; no shared router or internet is required by Nearby Connections design. Choose any local file (up to 100 MB) or share one file from another app. On receiver tap Ready to receive, on sender Find receiver. Confirm matching pairing digits. Tap Send file then Receive file; the camera gestures can invoke the same actions but are optional. Verify SHA-256 and size on receipt before publishing and acknowledging. Images saved in Pictures/AirSync; other files in Download/AirSync. Keep both apps visible. No automatic file opening.
## Wear OS
Existing remote buttons retained, but phone build no longer assembles watch APK. Physical gesture sensors and watch notifications not implemented.
## Build
CI builds phone only on airsync-lab, runs GestureGate and FileCheck Java tests, uploads AirSync-Phone-APK. Uses the runner's preinstalled SDK tools, avoiding obsolete tools package installation.
## Limitations
No direct gesture from arbitrary Gallery, background camera, persistent pairing or auto reconnect. No device tests performed; offline transport depends on Play services/device permissions. One file per transfer, 100 MB limit, 3-minute timeout. Prototype not production-ready. Debug signing keys can vary between CI runs.
