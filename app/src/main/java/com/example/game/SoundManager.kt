package com.example.game

import android.media.AudioManager
import android.media.ToneGenerator

class SoundManager(initialMuted: Boolean = false) {
    @Volatile
    var isMuted: Boolean = initialMuted

    private var toneGenerator: ToneGenerator? = null
    private var initAttempted = false

    private fun getOrCreateGenerator(): ToneGenerator? {
        if (!initAttempted) {
            initAttempted = true
            toneGenerator = runCatching {
                ToneGenerator(AudioManager.STREAM_MUSIC, 58)
            }.getOrNull()
        }
        return toneGenerator
    }

    fun playEvent(event: GameEvent) {
        if (isMuted) return
        val toneAndDuration = when (event) {
            GameEvent.LAUNCH -> ToneGenerator.TONE_PROP_BEEP to 45
            GameEvent.CAPTURE -> ToneGenerator.TONE_PROP_ACK to 75
            GameEvent.GOLDEN_CAPTURE -> ToneGenerator.TONE_PROP_BEEP2 to 120
            GameEvent.STARDUST -> ToneGenerator.TONE_DTMF_D to 55
            GameEvent.NEW_BEST -> ToneGenerator.TONE_PROP_PROMPT to 150
            GameEvent.UNSTABLE_TICK -> ToneGenerator.TONE_DTMF_9 to 40
            GameEvent.CRASH -> ToneGenerator.TONE_SUP_ERROR to 240
        }
        runCatching {
            val gen = getOrCreateGenerator() ?: return@runCatching
            gen.stopTone()
            gen.startTone(toneAndDuration.first, toneAndDuration.second)
        }
    }

    fun release() {
        runCatching {
            toneGenerator?.stopTone()
            toneGenerator?.release()
        }
        toneGenerator = null
        initAttempted = false
    }
}
