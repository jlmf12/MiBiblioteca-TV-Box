package com.mibiblioteca.tv

import android.app.Activity
import android.app.AlertDialog
import android.content.SharedPreferences
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File

class PlayerActivity : Activity() {
    private lateinit var libVLC: LibVLC
    private lateinit var player: MediaPlayer
    private lateinit var osd: TextView
    private lateinit var paths: Array<String>
    private lateinit var prefs: SharedPreferences
    private var index = 0
    private var pendingSeek = 0L
    private val handler = Handler(Looper.getMainLooper())
    private val hideOsd = Runnable { osd.visibility = View.GONE }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        prefs = getSharedPreferences("resume", MODE_PRIVATE)
        paths = intent.getStringArrayExtra("paths") ?: run { finish(); return }
        index = intent.getIntExtra("index", 0)

        val root = FrameLayout(this)
        val video = VLCVideoLayout(this)
        root.addView(video, FrameLayout.LayoutParams(-1, -1))
        osd = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 22f
            setBackgroundColor(0x99000000.toInt())
            setPadding(32, 16, 32, 16)
            visibility = View.GONE
        }
        val lp = FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        lp.bottomMargin = 60
        root.addView(osd, lp)
        setContentView(root)

        libVLC = LibVLC(this, arrayListOf<String>())
        player = MediaPlayer(libVLC)
        player.attachViews(video, null, false, false)
        player.setEventListener { e ->
            when (e.type) {
                MediaPlayer.Event.Playing -> {
                    if (pendingSeek > 0) { player.setTime(pendingSeek); pendingSeek = 0 }
                }
                MediaPlayer.Event.EndReached -> runOnUiThread {
                    prefs.edit().remove(paths[index]).apply()
                    if (index + 1 < paths.size) { index++; start() } else finish()
                }
                else -> {}
            }
        }
        start()
    }

    private fun start() {
        val p = paths[index]
        val media = Media(libVLC, Uri.fromFile(File(p)))
        media.setHWDecoderEnabled(true, false)
        player.setMedia(media)
        media.release()
        pendingSeek = prefs.getLong(p, 0L)
        player.play()
        showOsd(File(p).name)
    }

    private fun fmt(ms: Long): String {
        val s = ms / 1000
        val h = s / 3600
        val m = (s % 3600) / 60
        val sec = s % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%02d:%02d".format(m, sec)
    }

    private fun showOsd(text: String) {
        osd.text = text
        osd.visibility = View.VISIBLE
        handler.removeCallbacks(hideOsd)
        handler.postDelayed(hideOsd, 2500)
    }

    private fun timeText(): String {
        val len = player.getLength()
        return fmt(player.getTime()) + (if (len > 0) " / " + fmt(len) else "")
    }

    private fun seek(delta: Long) {
        val len = player.getLength()
        val max = if (len > 0) len else Long.MAX_VALUE
        player.setTime((player.getTime() + delta).coerceIn(0L, max))
        showOsd((if (delta > 0) "⏩ " else "⏪ ") + timeText())
    }

    private fun toggle() {
        val was = player.isPlaying
        if (was) player.pause() else player.play()
        showOsd((if (was) "⏸ " else "▶ ") + timeText())
    }

    private fun pickTrack(audio: Boolean) {
        val tracks = (if (audio) player.getAudioTracks() else player.getSpuTracks())
        if (tracks == null || tracks.isEmpty()) {
            showOsd(if (audio) "Sin pistas de audio" else "Sin subtítulos")
            return
        }
        val cur = if (audio) player.getAudioTrack() else player.getSpuTrack()
        val names = tracks.map { it.name ?: "Pista ${it.id}" }.toTypedArray()
        val checked = tracks.indexOfFirst { it.id == cur }
        AlertDialog.Builder(this)
            .setTitle(if (audio) "Audio" else "Subtítulos")
            .setSingleChoiceItems(names, checked) { d, which ->
                val id = tracks[which].id
                if (audio) player.setAudioTrack(id) else player.setSpuTrack(id)
                d.dismiss()
            }
            .show()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_SPACE -> { toggle(); return true }
            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> { seek(10_000); return true }
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND -> { seek(-10_000); return true }
            KeyEvent.KEYCODE_DPAD_UP -> { pickTrack(true); return true }
            KeyEvent.KEYCODE_DPAD_DOWN -> { pickTrack(false); return true }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onPause() {
        super.onPause()
        try {
            val len = player.getLength()
            val t = player.getTime()
            val e = prefs.edit()
            if (len > 0 && t > 30000 && t < len * 0.95) e.putLong(paths[index], t) else e.remove(paths[index])
            e.apply()
            player.pause()
        } catch (ex: Exception) {
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(hideOsd)
        try {
            player.stop()
            player.detachViews()
            player.release()
            libVLC.release()
        } catch (ex: Exception) {
        }
    }
}
