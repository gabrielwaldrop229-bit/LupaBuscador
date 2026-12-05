package com.lupa.buscador

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.voice.VoiceInteractionService
import android.service.voice.VoiceInteractionSession
import android.service.voice.VoiceInteractionSessionService

/** Opcional: hace que Android liste "Lupa" como asistente digital. */
class LupaInteractionService : VoiceInteractionService()

class LupaSessionService : VoiceInteractionSessionService() {
    override fun onNewSession(args: Bundle?): VoiceInteractionSession = LupaSession(this)
}

class LupaSession(context: Context) : VoiceInteractionSession(context) {
    override fun onShow(args: Bundle?, showFlags: Int) {
        super.onShow(args, showFlags)
        startAssistantActivity(
            Intent(context, MainActivity::class.java)
                .setAction(Intent.ACTION_ASSIST)
                .addCategory(Intent.CATEGORY_VOICE)
        )
    }
}
