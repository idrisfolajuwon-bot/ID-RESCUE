package com.idlabs.idrisvoice

import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionSession

/**
 * Hands an OS assistant invocation to the IDRIS host activity.
 * The user then sees Android's speech UI and can approve phone actions.
 */
class IdrisVoiceInteractionSession(
    private val hostContext: android.content.Context
) : VoiceInteractionSession(hostContext) {

    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        val launch = Intent(hostContext, MainActivity::class.java).apply {
            putExtra("com.idlabs.idrisvoice.START_VOICE", true)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startVoiceActivity(launch)
    }
}
