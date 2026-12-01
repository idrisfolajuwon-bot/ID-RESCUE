package com.idlabs.idrisvoice

import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

class IdrisVoiceInteractionSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: android.os.Bundle?): VoiceInteractionSession {
        return IdrisVoiceInteractionSession(this)
    }
}
