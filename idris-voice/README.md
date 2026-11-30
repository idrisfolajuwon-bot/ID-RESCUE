# IDRIS AI STUDIO — Android host

This Android project is the native phone-integration host for the existing IDRIS AI STUDIO product. The launcher opens the Studio website inside a secure WebView; it is not intended to be a separate chatbot or a second AI product.

## Included in this integration stage

- Opens the existing IDRIS AI STUDIO at `https://idrisfolajuwon-bot.github.io/ID-RESCUE/studio/`.
- Displays a small native **Talk to Idris** microphone shortcut over Studio.
- Uses Android speech recognition after the user taps the shortcut.
- Routes ordinary spoken questions into the Studio chat composer and sends them through the existing IDRIS AI backend.
- Exposes a narrow native bridge for approved local actions: open TikTok, open Free Fire, flashlight on/off, battery percentage, and Android settings.
- Keeps the JavaScript bridge attached only to the trusted Studio page.

## Current limitation — hands-free wake word

**"Hey Idris" while the app is closed is not implemented in this build.** Android requires an explicitly enabled, visible microphone foreground service or an eligible system-assistant integration. A continuous software wake-word engine also needs an on-device model, extra storage and CPU, and careful battery/privacy testing. Android may restrict launching another app directly from the background after a wake phrase. This stage does not run a background microphone.

The next engineering stage is a device-feasibility prototype for an opt-in wake-word engine, with a visible notification and a clear stop control. It must be tested on the Tecno Pop 10C before claiming hands-free support.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools, and Gradle 8.9.

From this directory:

```bash
gradle assembleDebug
```

APK output:

`app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions also builds a debug APK artifact named `idris-voice-debug-apk`.

## Permissions and privacy

- Microphone permission is requested only when the user taps Talk to Idris.
- Camera permission is requested only when flashlight control is used.
- No always-listening service, background microphone, location tracking, contacts, or SMS access is included.
- Voice requests typed into Studio chat use the existing signed-in Studio session and its backend.
- Do not place passwords, OTPs, recovery secrets, or sensitive personal information in voice commands.

## Test checklist

1. Launch the app and confirm the IDRIS AI STUDIO website opens.
2. Sign in using the existing Studio account flow.
3. Tap Talk to Idris and ask a normal question; confirm it reaches the Studio chat.
4. Test opening TikTok and Free Fire.
5. Test flashlight permission and on/off.
6. Test battery percentage.
7. Confirm external/untrusted pages do not receive the native bridge.
