package com.cso.chessshashka.ui

import android.media.AudioManager
import android.media.ToneGenerator

object SoundPlayer {
    private val toneGen: ToneGenerator? by lazy {
        runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 55) }.getOrNull()
    }

    fun playMove(enabled: Boolean) {
        if (!enabled) return
        runCatching { toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 45) }
    }

    fun playCapture(enabled: Boolean) {
        if (!enabled) return
        runCatching { toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP2, 75) }
    }

    fun playNotify(enabled: Boolean) {
        if (!enabled) return
        runCatching { toneGen?.startTone(ToneGenerator.TONE_PROP_ACK, 110) }
    }
}
