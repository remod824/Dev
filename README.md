# NexaDev Studio

Android APK build is automated with GitHub Actions.

1. Open the Actions tab.
2. Select **Build NexaDev APK**.
3. Open the latest successful run.
4. Download the `nexadev-debug-apk` artifact and extract `app-debug.apk`.

The workflow builds the source archive `nexadev-updated-source.zip` and applies the mobile navigation overrides before running `assembleDebug`.
