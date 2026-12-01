package com.idlabs.idrisvoice

import android.service.voice.VoiceInteractionService

/**
 * Lightweight OS-level assistant entry point.
 * Android keeps the selected voice interaction service available for assistant invocations.
 * Custom "Hey Idris" hotword detection is not claimed here; it requires platform/OEM hotword support.
 */
class IdrisVoiceInteractionService : VoiceInteractionService()
