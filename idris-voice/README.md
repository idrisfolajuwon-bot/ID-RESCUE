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

## “Hey Idris” wake phrase — not yet implemented

The custom IDRIS microphone panel is **not** an always-listening wake-word detector. A real “Hey Idris” feature needs a dedicated on-device hotword model or an Android/OEM-supported hotword integration, plus a carefully controlled microphone service. The Android default-assistant role and `ACTION_ASSIST` entry point do not create a custom wake phrase by themselves.

We are not adding a permanent microphone loop as a shortcut. The target Tecno Pop 10C has limited resources, and a wake-word detector must be tested for microphone privacy indication, battery use, heat, false activations, lock-screen behavior, and Android 14/HiOS restrictions before it can be called ready. Any future always-listening mode must be explicit opt-in, visibly indicated, easy to turn off, and preferably process the wake phrase on-device.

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

1. Install version 0.3.0.
2. Invoke IDRIS using the phone's assistant gesture and confirm the IDRIS-branded microphone panel appears.
3. Speak a command and verify it is processed.
4. Test app launching, flashlight, battery, settings, and contact-picker call flow.
5. Check the microphone privacy indicator and observe battery/heat during a short voice session.
6. Do not treat “Hey Idris” as supported until a dedicated wake-word implementation has been tested on the Tecno Pop 10C.
