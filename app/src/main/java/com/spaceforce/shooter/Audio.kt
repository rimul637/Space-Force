package com.spaceforce.shooter

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.SoundPool
import android.os.SystemClock

internal class Audio(private val context: Context) {
    private val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    private val effects = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(attrs).build()
    private val ids = (Signal.entries.map { it.name.lowercase() } + "button").associateWith { name ->
        context.assets.openFd("audio/$name.ogg").use { effects.load(it, 1) }
    }
    private var music: MediaPlayer? = null
    private var track: String? = null
    private var prepared = false
    private var active = false
    private var release = false
    private var lastLaser = 0L
    var effectsEnabled = true

    fun foreground(value: Boolean) {
        active = value
        if (prepared) music?.let { if (value) it.start() else it.pause() }
        if (!value) effects.autoPause() else effects.autoResume()
    }

    fun soundtrack(name: String?) {
        if (release || name == track) return
        track = name
        prepared = false
        music?.release()
        music = name?.let {
            MediaPlayer().apply {
                val media = this
                context.assets.openFd("audio/$name.ogg").use { media.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                isLooping = true
                setVolume(.43f, .43f)
                setOnPreparedListener {
                    if (music === it) {
                        prepared = true
                        if (active) it.start()
                    }
                }
                prepareAsync()
            }
        }
    }

    fun play(signal: Signal) {
        if (signal == Signal.FIRE) {
            val now = SystemClock.uptimeMillis()
            if (now - lastLaser < 115) return
            lastLaser = now
        }
        play(signal.name.lowercase(), if (signal == Signal.FIRE) .22f else .62f)
    }

    fun button() = play("button", .55f)

    private fun play(name: String, volume: Float) {
        if (active && effectsEnabled && !release) {
            ids[name]?.let { effects.play(it, volume, volume, 1, 0, 1f) }
        }
    }

    fun close() {
        release = true
        music?.release()
        effects.release()
    }
}
