package com.ronymusic.player

import android.content.ComponentName
import android.net.Uri
import android.os.StrictMode
import android.widget.EditText
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors

class MainActivity : AppCompatActivity() {
    private var controller: MediaController? = null
    private lateinit var status: TextView
    private lateinit var playButton: Button
    private lateinit var playlistText: TextView
    private val tracks = mutableListOf<Uri>()
    private var currentIndex = -1
    private val prefs by lazy { getSharedPreferences("rony_music", MODE_PRIVATE) }
    private val favorites = mutableSetOf<String>()

    private val picker = registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                try {
                    contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) { }
                if (!tracks.contains(uri)) tracks.add(uri)
            }
            if (currentIndex == -1) playTrack(0)
            refreshPlaylist()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        favorites.addAll(prefs.getStringSet("favorites", emptySet()) ?: emptySet())
        window.decorView.setBackgroundColor(0xFF080817.toInt())
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 38, 24, 24)
        }
        fun label(value: String, size: Float, color: Int) = TextView(this).apply {
            text = value
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(color)
        }
        val brand = label("♫  RONY MUSIC", 30f, 0xFFE9D5FF.toInt())
        val tagline = label("FEEL THE MUSIC • PLAY BEYOND", 11f, 0xFF67E8F9.toInt())
        status = label("Choose audio files from your phone", 15f, 0xFFE5E7EB.toInt())
        status.setPadding(0, 30, 0, 20)
        val choose = Button(this).apply {
            text = "ADD SONGS TO LIBRARY"
            setOnClickListener { picker.launch(arrayOf("audio/*")) }
        }
        val searchInput = EditText(this).apply {
            hint = "Search online songs / artists"
            setHintTextColor(0xFF9CA3AF.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setSingleLine(true)
        }
        val searchButton = Button(this).apply {
            text = "SEARCH 30-SECOND PREVIEWS"
            setOnClickListener {
                val query = searchInput.text.toString().trim()
                if (query.isNotEmpty()) searchOnline(query)
            }
        }
        playButton = Button(this).apply {
            text = "PLAY"
            setOnClickListener {
                controller?.let {
                    if (it.isPlaying) { it.pause(); text = "RESUME" }
                    else { if (currentIndex < 0 && tracks.isNotEmpty()) playTrack(0) else it.play(); text = "PAUSE" }
                }
            }
        }
        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }
        val previous = Button(this).apply { text = "PREVIOUS"; setOnClickListener { if (tracks.isNotEmpty()) playTrack((currentIndex - 1 + tracks.size) % tracks.size) } }
        val next = Button(this).apply { text = "NEXT"; setOnClickListener { if (tracks.isNotEmpty()) playTrack((currentIndex + 1) % tracks.size) } }
        controls.addView(previous, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        controls.addView(next, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        val favorite = Button(this).apply {
            text = "♡  ADD / REMOVE FAVOURITE"
            setOnClickListener {
                if (currentIndex >= 0) {
                    val key = tracks[currentIndex].toString()
                    if (!favorites.add(key)) favorites.remove(key)
                    prefs.edit().putStringSet("favorites", favorites).apply()
                    refreshPlaylist()
                }
            }
        }
        playlistText = label("YOUR PLAYLIST\nNo songs added yet", 13f, 0xFFC4B5FD.toInt()).apply {
            gravity = Gravity.START
            setPadding(8, 24, 8, 12)
        }
        val note = label(
            "Background playback and Android media controls are supported. Online search uses Apple iTunes 30-second previews where available. Full-song streaming and YouTube background audio are not provided.",
            11f, 0xFF9CA3AF.toInt()
        )
        note.setPadding(0, 20, 0, 0)
        listOf(brand, tagline, status, choose, searchInput, searchButton, playButton, controls, favorite, playlistText, note).forEach {
            layout.addView(it, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = 8 })
        }
        setContentView(layout)
    }

    private fun searchOnline(query: String) {
        status.text = "Searching previews..."
        Thread {
            var message = "No playable preview found."
            try {
                val encoded = java.net.URLEncoder.encode(query, "UTF-8")
                val connection = (URL("https://itunes.apple.com/search?term=$encoded&entity=song&limit=15").openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10000
                    readTimeout = 10000
                    requestMethod = "GET"
                }
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                connection.disconnect()
                val results = JSONObject(body).getJSONArray("results")
                val found = mutableListOf<Pair<String, String>>()
                for (i in 0 until results.length()) {
                    val item = results.getJSONObject(i)
                    val preview = item.optString("previewUrl")
                    if (preview.startsWith("https://")) {
                        val title = item.optString("trackName", "Unknown") + " — " + item.optString("artistName", "Unknown artist")
                        found.add(title to preview)
                    }
                }
                runOnUiThread {
                    if (found.isEmpty()) {
                        status.text = "No 30-second previews available for this search."
                    } else {
                        status.text = "Preview results (tap a title below):"
                        playlistText.text = found.mapIndexed { i, pair -> "${i + 1}. ${pair.first}" }.joinToString("\\n")
                        playlistText.setOnClickListener {
                            val selected = found.first()
                            controller?.let { player ->
                                player.setMediaItem(MediaItem.fromUri(selected.second))
                                player.prepare()
                                player.play()
                                playButton.text = "PAUSE"
                                status.text = "Previewing: ${selected.first}"
                            } ?: run { status.text = "Player is starting; try again." }
                        }
                    }
                }
            } catch (e: Exception) {
                runOnUiThread { status.text = "Online search failed. Check internet and try again." }
            }
        }.start()
    }

    private fun playTrack(index: Int) {
        if (index !in tracks.indices) return
        currentIndex = index
        val player = controller
        if (player == null) {
            status.text = "Player is starting. Please tap the song again in a moment."
            return
        }
        player.setMediaItems(tracks.map { MediaItem.fromUri(it) }, index, 0L)
        player.prepare()
        player.play()
        playButton.text = "PAUSE"
        status.text = "Playing ${tracks[index].lastPathSegment ?: "selected audio"}"
        refreshPlaylist()
    }

    private fun refreshPlaylist() {
        if (!::playlistText.isInitialized) return
        playlistText.text = buildString {
            append("YOUR PLAYLIST  •  ${tracks.size} SONG(S)\\n")
            tracks.forEachIndexed { i, uri ->
                append(if (i == currentIndex) "▶ " else "   ")
                append(uri.lastPathSegment ?: "Audio ${i + 1}")
                if (favorites.contains(uri.toString())) append("  ♥")
                append("\n")
            }
            if (tracks.isEmpty()) append("No songs added yet")
        }
    }

    override fun onStart() {
        super.onStart()
        val token = SessionToken(this, ComponentName(this, MusicService::class.java))
        val future = MediaController.Builder(this, token).buildAsync()
        future.addListener({ controller = future.get() }, MoreExecutors.directExecutor())
    }

    override fun onStop() {
        controller?.release()
        controller = null
        super.onStop()
    }
}
