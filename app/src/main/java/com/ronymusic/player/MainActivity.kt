
package com.ronymusic.player

import android.content.ComponentName
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class MainActivity : AppCompatActivity() {

    private var controller: MediaController? = null

    private lateinit var status: TextView
    private lateinit var playButton: Button
    private lateinit var favoriteButton: Button
    private lateinit var playlistText: TextView
    private lateinit var onlineResults: LinearLayout

    private val tracks = mutableListOf<Uri>()
    private var currentIndex = -1

    private var currentFavoriteKey = ""
    private var currentTrackTitle = ""

    private val prefs by lazy {
        getSharedPreferences("rony_music", MODE_PRIVATE)
    }

    private val favorites = mutableSetOf<String>()

    data class JamendoTrack(
        val id: String,
        val title: String,
        val artist: String,
        val audio: String,
        val duration: Int,
        val license: String
    )

    private val picker =
        registerForActivityResult(
            ActivityResultContracts.OpenMultipleDocuments()
        ) { uris ->

            if (uris.isNotEmpty()) {
                uris.forEach { uri ->
                    try {
                        contentResolver.takePersistableUriPermission(
                            uri,
                            android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
                        )
                    } catch (_: SecurityException) {
                    }

                    if (!tracks.contains(uri)) {
                        tracks.add(uri)
                    }
                }

                if (currentIndex == -1) {
                    playTrack(0)
                }

                refreshPlaylist()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        favorites.addAll(
            prefs.getStringSet("favorites", emptySet()) ?: emptySet()
        )

        window.decorView.setBackgroundColor(0xFF080817.toInt())

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(24, 30, 24, 24)
        }

        fun label(
            value: String,
            size: Float,
            color: Int
        ) = TextView(this).apply {
            text = value
            textSize = size
            gravity = Gravity.CENTER
            setTextColor(color)
        }

        val brand = label(
            "♫ RONY MUSIC",
            30f,
            0xFFE9D5FF.toInt()
        )

        val tagline = label(
            "FEEL THE MUSIC • PLAY BEYOND",
            11f,
            0xFF67E8F9.toInt()
        )

        status = label(
            "Welcome to RONY MUSIC",
            15f,
            0xFFE5E7EB.toInt()
        )

        status.setPadding(0, 20, 0, 15)

        val choose = Button(this).apply {
            text = "ADD LOCAL SONGS"
            setOnClickListener {
                picker.launch(arrayOf("audio/*"))
            }
        }

        val searchInput = EditText(this).apply {
            hint = "Search songs or artists"
            setHintTextColor(0xFF9CA3AF.toInt())
            setTextColor(0xFFFFFFFF.toInt())
            setSingleLine(true)
        }

        val searchButton = Button(this).apply {
            text = "SEARCH FULL SONGS"
            setOnClickListener {
                val query = searchInput.text.toString().trim()

                if (query.isNotEmpty()) {
                    searchOnline(query)
                } else {
                    Toast.makeText(
                        this@MainActivity,
                        "Enter a song or artist name",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }

        playButton = Button(this).apply {
            text = "PLAY"
            setOnClickListener {
                controller?.let { player ->
                    if (player.isPlaying) {
                        player.pause()
                        text = "RESUME"
                    } else {
                        if (currentIndex >= 0 && tracks.isNotEmpty()) {
                            player.play()
                        } else {
                            player.play()
                        }
                        text = "PAUSE"
                    }
                } ?: run {
                    status.text = "Player is starting..."
                }
            }
        }

        val controls = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            orientation = LinearLayout.HORIZONTAL
        }

        val previous = Button(this).apply {
            text = "PREVIOUS"
            setOnClickListener {
                if (tracks.isNotEmpty()) {
                    playTrack(
                        (currentIndex - 1 + tracks.size) % tracks.size
                    )
                }
            }
        }

        val next = Button(this).apply {
            text = "NEXT"
            setOnClickListener {
                if (tracks.isNotEmpty()) {
                    playTrack((currentIndex + 1) % tracks.size)
                }
            }
        }

        controls.addView(
            previous,
            LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            )
        )

        controls.addView(
            next,
            LinearLayout.LayoutParams(
                0,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                1f
            )
        )

        favoriteButton = Button(this).apply {
            text = "♡ ADD / REMOVE FAVOURITE"

            setOnClickListener {
                if (currentFavoriteKey.isNotEmpty()) {

                    if (!favorites.add(currentFavoriteKey)) {
                        favorites.remove(currentFavoriteKey)
                    }

                    prefs.edit()
                        .putStringSet("favorites", favorites.toSet())
                        .apply()

                    updateFavoriteButton()
                    refreshPlaylist()
                } else {
                    status.text = "Play a song first"
                }
            }
        }

        playlistText = label(
            "YOUR LOCAL PLAYLIST\nNo songs added yet",
            13f,
            0xFFC4B5FD.toInt()
        ).apply {
            gravity = Gravity.START
            setPadding(8, 20, 8, 12)
        }

        val onlineTitle = label(
            "ONLINE SONG RESULTS",
            16f,
            0xFF67E8F9.toInt()
        )

        onlineResults = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        val note = label(
            "Online streaming by Jamendo. Available tracks and playback depend on their licensing terms. YouTube audio is not included.",
            11f,
            0xFF9CA3AF.toInt()
        )

        note.setPadding(0, 20, 0, 10)

        listOf(
            brand,
            tagline,
            status,
            choose,
            searchInput,
            searchButton,
            playButton,
            controls,
            favoriteButton,
            playlistText,
            onlineTitle,
            onlineResults,
            note
        ).forEach {
            layout.addView(
                it,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = 8
                }
            )
        }

        val scrollView = ScrollView(this)
        scrollView.addView(layout)
        setContentView(scrollView)
    }

    private fun searchOnline(query: String) {

        if (BuildConfig.JAMENDO_CLIENT_ID.isBlank()) {
            status.text = "Jamendo Client ID missing. Check GitHub Secret."
            return
        }

        status.text = "Searching Jamendo..."
        onlineResults.removeAllViews()

        Thread {
            try {
                val encodedQuery = URLEncoder.encode(query, "UTF-8")
                val encodedClient =
                    URLEncoder.encode(BuildConfig.JAMENDO_CLIENT_ID, "UTF-8")

                val apiUrl =
                    "https://api.jamendo.com/v3.0/tracks/?" +
                    "client_id=$encodedClient" +
                    "&format=json" +
                    "&limit=20" +
                    "&namesearch=$encodedQuery" +
                    "&audioformat=mp32"

                val connection =
                    (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                        connectTimeout = 15000
                        readTimeout = 15000
                        requestMethod = "GET"
                    }

                val responseCode = connection.responseCode

                if (responseCode !in 200..299) {
                    throw Exception("API error: $responseCode")
                }

                val body = connection.inputStream
                    .bufferedReader()
                    .use { it.readText() }

                connection.disconnect()

                val json = JSONObject(body)
                val results = json.getJSONArray("results")

                val found = mutableListOf<JamendoTrack>()

                for (i in 0 until results.length()) {

                    val item = results.getJSONObject(i)

                    val audio = item.optString("audio")

                    if (audio.startsWith("https://")) {

                        found.add(
                            JamendoTrack(
                                id = item.optString("id"),
                                title = item.optString("name", "Unknown"),
                                artist = item.optString(
                                    "artist_name",
                                    "Unknown artist"
                                ),
                                audio = audio,
                                duration = item.optInt("duration", 0),
                                license = item.optString("license_ccurl", "")
                            )
                        )
                    }
                }

                runOnUiThread {

                    if (found.isEmpty()) {
                        status.text = "No playable songs found."
                        return@runOnUiThread
                    }

                    status.text =
                        "${found.size} songs found. Tap a song to play."

                    found.forEachIndexed { index, track ->

                        val minutes = track.duration / 60
                        val seconds = track.duration % 60

                        val songButton = Button(this).apply {
                            text = "${index + 1}. ${track.title}\n" +
                                "${track.artist} • %d:%02d".format(
                                    minutes,
                                    seconds
                                )

                            setOnClickListener {
                                playOnlineTrack(track)
                            }
                        }

                        onlineResults.addView(
                            songButton,
                            LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                            ).apply {
                                bottomMargin = 6
                            }
                        )
                    }
                }

            } catch (e: Exception) {

                runOnUiThread {
                    status.text =
                        "Search failed: Check internet or Jamendo API settings."
                }
            }

        }.start()
    }

    private fun playOnlineTrack(track: JamendoTrack) {

        val player = controller

        if (player == null) {
            status.text = "Player is starting. Try again."
            return
        }

        currentIndex = -1
        currentFavoriteKey = "jamendo:${track.id}"
        currentTrackTitle = track.title

        player.setMediaItem(
            MediaItem.fromUri(track.audio)
        )

        player.prepare()
        player.play()

        playButton.text = "PAUSE"

        status.text =
            "Playing: ${track.title} — ${track.artist}"

        updateFavoriteButton()
    }

    private fun playTrack(index: Int) {

        if (index !in tracks.indices) return

        val player = controller

        if (player == null) {
            status.text = "Player is starting. Try again."
            return
        }

        currentIndex = index

        currentFavoriteKey = tracks[index].toString()
        currentTrackTitle =
            tracks[index].lastPathSegment ?: "Local song"

        player.setMediaItems(
            tracks.map { MediaItem.fromUri(it) },
            index,
            0L
        )

        player.prepare()
        player.play()

        playButton.text = "PAUSE"

        status.text = "Playing: $currentTrackTitle"

        updateFavoriteButton()
        refreshPlaylist()
    }

    private fun updateFavoriteButton() {
        favoriteButton.text =
            if (favorites.contains(currentFavoriteKey)) {
                "♥ REMOVE FAVOURITE"
            } else {
                "♡ ADD FAVOURITE"
            }
    }

    private fun refreshPlaylist() {

        if (!::playlistText.isInitialized) return

        playlistText.text = buildString {

            append("YOUR LOCAL PLAYLIST • ${tracks.size} SONG(S)\n")

            tracks.forEachIndexed { i, uri ->

                append(
                    if (i == currentIndex) "▶ " else "   "
                )

                append(
                    uri.lastPathSegment ?: "Audio ${i + 1}"
                )

                if (favorites.contains(uri.toString())) {
                    append(" ♥")
                }

                append("\n")
            }

            if (tracks.isEmpty()) {
                append("No local songs added yet")
            }
        }
    }

    override fun onStart() {
        super.onStart()

        val token = SessionToken(
            this,
            ComponentName(this, MusicService::class.java)
        )

        val future = MediaController.Builder(this, token).buildAsync()

        future.addListener(
            {
                try {
                    controller = future.get()
                } catch (_: Exception) {
                    status.text = "Could not connect to music player."
                }
            },
            MoreExecutors.directExecutor()
        )
    }

    override fun onStop() {
        controller?.release()
        controller = null
        super.onStop()
    }
}
