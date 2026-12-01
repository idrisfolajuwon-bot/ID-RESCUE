# IDRIS AI STUDIO — Android host

This Android project is the native phone-integration host for the existing IDRIS AI STUDIO product. The launcher opens the Studio website inside a restricted WebView.

## Android assistant and phone actions

- Registers the app's main activity for Android's `ACTION_ASSIST` assistant entry point.
- Can be selected as the Android default assistant on supported devices.
- Opens a native IDRIS microphone panel when Android invokes the assistant or the user taps Talk to Idris.
- Uses Android's installed speech-recognition provider through the `SpeechRecognizer` API to convert speech to text. The visible microphone interface is IDRIS-branded; the underlying speech-to-text provider may still be Google or another provider configured on the phone.
- Opens installed launcher apps by their displayed app names.
- A spoken `call [name]` command opens Android's contact picker. The user chooses the intended contact; IDRIS opens the system dialler so the user reviews the number and taps Call.
- Retains flashlight, battery percentage, Wi-Fi/Bluetooth/settings shortcuts, and forwarding of ordinary questions to Studio chat.

## “Hey Idris” wake phrase — implemented for device testing

- The Studio home screen has a **HEY IDRIS: OFF/ON** control. Enabling it requests microphone permission and notification permission, then starts a microphone foreground service while the IDRIS app is visible.
- PocketSphinx performs the wake-phrase check locally on the phone. The phrase is **“Hey Idris”**; the `IDRIS` pronunciation is included in the local dictionary.
- The foreground notification clearly shows when listening is active and has a **Turn off** action. Audio is processed in memory; IDRIS does not save or upload the wake-word audio.
- Detection attempts to open the compact `AssistActivity` panel. If Android blocks the automatic panel launch, the notification provides a tap-to-open fallback.
- Recognition pauses when the display turns off and resumes when it turns on, while the opt-in service remains active. Turning the feature off stops the service.
- The build workflow fetches the PocketSphinx Android AAR and its English acoustic model from the upstream `cmusphinx/pocketsphinx-android-demo` project at build time. The upstream BSD license is copied into the build output as `POCKETSPHINX-ANDROID-LICENSE.txt`.

**This is a first hardware-test build, not a claim of guaranteed performance.** It must be tested on the Tecno Pop 10C for wake phrase accuracy, battery/heat, false triggers, Android 14/HiOS background behaviour, notification visibility, and microphone privacy indicators. The screen-on wake listener is not intended to work with the display off.

## Build

Requirements: JDK 17, Android SDK Platform 35, Android Build Tools, and Gradle 8.9.

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions builds a debug APK artifact named `idris-voice-debug-apk`.

## Permissions and privacy

- Microphone permission is requested when the user starts voice input. There is no hidden or always-on recording in this build.
- The IDRIS microphone panel is custom, but speech-to-text is handled by the phone's selected recognition service; network use depends on that provider.
- Camera permission is requested only when flashlight control is used.
- Contact details are accessed only after the user selects a contact in Android's system picker.
- Calls use Android's dialler; the user confirms by tapping Call.
- App launching uses Android launcher activities and does not request broad package-inventory permission.
- No location tracking, SMS access, background call placement, or always-on microphone service is included.

## Device test checklist

1. Install version 0.5.0.
2. Invoke IDRIS using the phone's assistant gesture and confirm the IDRIS-branded microphone panel appears.
3. Speak a command and verify it is processed.
4. Test app launching, flashlight, battery, settings, and contact-picker call flow.
5. Check the microphone privacy indicator and observe battery/heat during a short voice session.
6. Do not treat “Hey Idris” as supported until a dedicated wake-word implementation has been tested on the Tecno Pop 10C.
