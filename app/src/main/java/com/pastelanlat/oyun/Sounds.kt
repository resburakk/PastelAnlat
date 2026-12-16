package com.pastelanlat.oyun

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool

/** Kısa ses efektleri (res/raw içindeki WAV dosyaları). */
class Sounds(context: Context) {

    enum class Fx { TAP, NOTE, PLACE, WRONG, UNIT, ERASE, WIN, GAME_OVER, HINT }

    var enabled = true

    private val pool: SoundPool = SoundPool.Builder()
        .setMaxStreams(6)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val ids = HashMap<Fx, Int>()

    init {
        ids[Fx.TAP] = pool.load(context, R.raw.tap, 1)
        ids[Fx.NOTE] = pool.load(context, R.raw.note, 1)
        ids[Fx.PLACE] = pool.load(context, R.raw.place, 1)
        ids[Fx.WRONG] = pool.load(context, R.raw.wrong, 1)
        ids[Fx.UNIT] = pool.load(context, R.raw.unit, 1)
        ids[Fx.ERASE] = pool.load(context, R.raw.erase, 1)
        ids[Fx.WIN] = pool.load(context, R.raw.win, 1)
        ids[Fx.GAME_OVER] = pool.load(context, R.raw.gameover, 1)
        ids[Fx.HINT] = pool.load(context, R.raw.hint, 1)
    }

    fun play(fx: Fx, volume: Float = 1f, rate: Float = 1f) {
        if (!enabled) return
        val id = ids[fx] ?: return
        pool.play(id, volume, volume, 1, 0, rate.coerceIn(0.5f, 2f))
    }

    fun release() = pool.release()
}
