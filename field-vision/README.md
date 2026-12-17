# FIELD VISION — Android 16 phone-only prototype

Target device: Infinix NOTE 40 Pro+ 5G (Android 16).

## Current prototype
- Camera preview using CameraX.
- Live phone magnetometer magnitude in microtesla, when the sensor is available.
- Wi-Fi scan-result RSSI, subject to Android permissions, location settings and OS scan throttling.
- Animated perspective wave traces. Their animation amplitude/speed responds to the latest Wi-Fi RSSI; a small secondary modulation uses magnetometer readings.
- No external hardware required.

## Important measurement limits
The phone does not measure RF phase, wavefront geometry, propagation direction, or a spatial 3-D radio field. The moving wave traces are a scientific-style visualization driven by live phone readings, not a direct optical or RF image of waves. Wi-Fi RSSI is not calibrated power density or a wireless-energy measurement. The magnetometer measures the local magnetic field and can be affected by the phone, magnets, speakers and nearby metal.

## On-device AI decision
Planned local model: a compact INT8 DnCNN-style denoiser exported to TensorFlow Lite / LiteRT. This is a better fit for cleaning noisy contour/map renderings than a generic image-generation model, because it is designed to suppress noise while preserving edges. It will run offline on the phone.

The model is not yet included in this build: valid trained weights, a representative validation set, and device performance checks are required before claiming AI enhancement works. AI output must never overwrite raw sensor readings or invent missing measurements. Until the model is validated, image cleanup should remain a clearly labelled conventional rendering option, not be advertised as neural AI.

## Build
From this directory run:
```bash
gradle --no-daemon testDebugUnitTest assembleDebug
```
APK: `app/build/outputs/apk/debug/app-debug.apk`.


## FIELD VISION 0.3 direction
The primary screen is an RF research view, not a thermal camera. It displays measured Wi-Fi scan frequency and RSSI alongside a clearly-labelled propagation model. The phone cannot directly image radio waves or measure RF phase/spatial field geometry. Local AI enhancement runs only when a compatible TensorFlow Lite model is present and never changes raw measurements.
