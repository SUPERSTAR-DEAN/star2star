package com.example.game

import android.content.Context
import android.content.SharedPreferences

class ScoreRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getBestScore(): Int = prefs.getInt(KEY_BEST_SCORE, 0)

    fun saveBestScore(score: Int) {
        val current = getBestScore()
        if (score > current) {
            prefs.edit().putInt(KEY_BEST_SCORE, score).apply()
        }
    }

    fun isMuted(): Boolean = prefs.getBoolean(KEY_MUTED, false)

    fun setMuted(muted: Boolean) {
        prefs.edit().putBoolean(KEY_MUTED, muted).apply()
    }

    companion object {
        private const val PREFS_NAME = "orbit_sling_prefs"
        private const val KEY_BEST_SCORE = "best_score"
        private const val KEY_MUTED = "sound_muted"
    }
}
