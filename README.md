# AirSync Lab — independent prototype 0.1

This branch is reserved for AirSync Lab. Original AI VTuber work remains unchanged on main. Independent prototype inspired by https://github.com/livingcool/AirSync; not a fork or Huawei system feature.

## Prototype
Android phone: choose an image or share from Gallery into AirSync, pair both phones using Nearby Connections point-to-point transport (Google Play services required). Enable Bluetooth and Wi-Fi; no shared router or internet required by design. Match the pairing code on both phones. CameraX + on-device MediaPipe recognizes open-palm to fist (grab) and fist to open-palm (release). Transfers original image bytes up to 50 MB; receiver saves in Pictures/AirSync. Keep both apps visible. Manual buttons help isolate transport from recognition failures.

Wear OS: manual Grab/Release buttons send commands to paired phone via Data Layer; both APKs must have the same package and signing certificate. No physical fist recognition yet. Phone app must be visible.

## Build
Push to airsync-lab triggers GitHub Actions, which downloads the model, tests the pure Java GestureGate, builds both debug APKs and uploads AirSync-Lab-APKs as an artifact. Install phone APK on both phones and wear APK on the watch. Debug signing keys can differ between CI runs.

## Not implemented or verified
Seamless use from any Gallery, background camera, automatic reconnect, persistent pairing, real-device gesture reliability, watch sensor classifier and production signing. Android integration and offline transfer need real-device verification. This is not a production-ready app.
