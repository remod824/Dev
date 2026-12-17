# FIELD VISION — Android 16 prototype

Phone-only prototype for Infinix NOTE 40 Pro+ 5G.

## Included
- Camera preview using CameraX.
- Live magnetometer magnitude in microtesla, when the device exposes that sensor.
- Wi-Fi scan-result RSSI, subject to Android permissions, location settings and OS scan throttling.
- Animated blue contour/grid overlay and a local clarity toggle.
- No external hardware required.

## Measurement limits
The camera does not detect radio waves. The contour overlay visualizes phone sensor readings; it is not a measured 3D radio-field map or an image of energy travelling through space. Wi-Fi RSSI is not a calibrated power-density or wireless-energy measurement. The magnetometer measures the local magnetic field and can be affected by the phone, magnets, speakers and nearby metal.

## Enhancement status
The first build contains a deterministic contour-clarity control. It is not a trained neural network. A real on-device enhancement model needs model weights, validation images and performance tests; it will be added only after those are available.

## Build
From this directory run:
```bash
gradle --no-daemon testDebugUnitTest assembleDebug
```
APK: `app/build/outputs/apk/debug/app-debug.apk`.

Build pipeline updated: Android SDK packages are installed as separate quoted arguments.

CI package setup adjusted for Android SDK action input format.
