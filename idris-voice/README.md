# IDRIS AI STUDIO — Android host

This Android project is the native phone-integration host for the existing IDRIS AI STUDIO product. The launcher opens the Studio website inside a restricted WebView; this is the Android integration for the Studio, not a second AI product.

## Android assistant and phone actions

- Declares IDRIS as an Android `VoiceInteractionService` with a matching session service, so Android can offer it as the default digital assistant.
- Includes a **Set as default assistant** entry point that asks Android to show its own role-selection screen.
- An OS assistant invocation opens IDRIS and starts Android speech recognition.
- Opens installed launcher apps by their displayed app names, without requesting broad package-inventory permission.
- A spoken `call [name]` command opens Android's contact picker. The user chooses the intended contact; IDRIS opens the system dialler with that selected number so the user must tap Call.
- Retains flashlight, battery percentage, Wi-Fi/Bluetooth/settings shortcuts, and forwarding of ordinary questions to the Studio chat.
- Keeps the JavaScript bridge attached only to the trusted Studio page.

## Important wake-word limitation

**A custom always-listening “Hey Idris” wake phrase is not implemented or claimed by this build.** Registering a `VoiceInteractionService` lets Android select IDRIS as its assistant and keep the service available for assistant interactions. It does not automatically grant a third-party app a custom hotword detector. Actual hands-free wake-word support depends on Android/OEM hotword facilities and supported device hardware/API access. A generic background microphone loop is not added: Android 14 restricts microphone foreground services, and the target Tecno Pop 10C has not been tested for sustained low-power detection.

Until a device-supported hotword path is validated, invoke IDRIS using Android's assistant gesture/button or the in-app Talk to Idris control. The assistant session then opens the speech recognizer visibly. Do not claim “Hey Idris” works until it has been physically tested on the target phone.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools, and Gradle 8.9. This assistant integration targets Android 12 (API 31) and newer.

From this directory:

```bash
gradle assembleDebug
```

APK output:

`app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions builds a debug APK artifact named `idris-voice-debug-apk`.

## Permissions and privacy

- Microphone permission is requested when the user starts voice input; no hidden recording is included.
- Camera permission is requested only when flashlight control is used.
- Contact details are obtained only after the user selects a contact in Android's system picker. IDRIS does not request blanket contact-list access.
- Calls use Android's dialler, not direct-call permission. The user reviews the number and confirms by tapping Call.
- App launching uses Android launcher activities and does not request `QUERY_ALL_PACKAGES`.
- No always-on microphone service, location tracking, SMS access, or background call placement is included.
- Voice requests sent to Studio chat use the existing signed-in Studio session and backend.

## Device test checklist

1. Install the updated APK and open IDRIS AI STUDIO.
2. Tap **Set as default assistant** and select IDRIS if Android offers it.
3. Invoke the assistant using the phone's supported assistant gesture/button and confirm the visible speech recognizer opens.
4. Say “open [an installed app]” and verify the correct app launches.
5. Say “call [contact]”, choose the intended contact in Android's picker, check the displayed number, and tap Call only if correct.
6. Test flashlight permission and on/off, battery percentage, and Settings shortcuts.
7. Sign in and verify ordinary voice questions reach the Studio chat.
8. Check the phone's microphone privacy indicator and battery/heat during testing.

Passing a cloud build does not establish that the assistant role, voice recognition provider, app visibility, or device-specific behavior works on the Tecno. Physical testing is required.


## Android assistant entry point

The Android host registers its main activity for `android.intent.action.ASSIST` and opens the visible speech recognizer when Android invokes that activity. This enables the standard assistant-role activity path; it does not provide an always-on custom wake phrase.
