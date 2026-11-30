# IDRIS VOICE — Android v1

A native Android companion app for IDRIS AI STUDIO. Version 0.1.0 is a local, tap-to-talk command prototype.

## Included commands

- Open TikTok (if installed)
- Open Free Fire (standard or MAX package, if installed)
- Turn the flashlight on or off
- Read the battery percentage aloud
- Open Android Settings, Wi-Fi Settings, and Bluetooth Settings

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools, and Gradle 8.9.

From this directory:

```bash
gradle assembleDebug
```

APK output:

`app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions also builds the debug APK and stores it as the `idris-voice-debug-apk` artifact.

## Privacy and permissions

- Speech recognition is started only after the user taps the microphone button.
- Android's system speech-recognition UI handles the speech input.
- Microphone permission is requested at runtime.
- Camera permission is requested only when the user asks to control the flashlight; Android requires it for the camera torch API.
- No always-listening service, background microphone, location tracking, contacts, SMS, or private data access is included.
- Commands run locally on the phone. This first version does not send voice recordings or commands to IDRIS AI BRAIN.

## Current limits

This is a first prototype, not a full Siri replacement. It does not have a wake phrase, persistent background listening, arbitrary app control, or full device settings control. App launching depends on the app being installed and Android package visibility. Some devices may not expose a flashlight or speech recognizer.

## Next development stages

1. Test on physical Tecno Android devices.
2. Improve command understanding and local app discovery.
3. Add an optional, authenticated connection to IDRIS AI BRAIN for questions that need AI.
4. Explore a user-enabled wake phrase only after battery, privacy, and Android background restrictions are reviewed.
