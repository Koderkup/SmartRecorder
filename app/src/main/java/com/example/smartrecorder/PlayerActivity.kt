package com.example.smartrecorder

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.smartrecorder.data.AppDatabase
import com.example.smartrecorder.data.Marker
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class PlayerActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase
    private lateinit var markersContainer: LinearLayout
    private var recordingId = 0L
    private var player: ExoPlayer? = null
    private var loadJob: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)

        db = AppDatabase.get(this)
        recordingId = intent.getLongExtra("recording_id", 0L)
        markersContainer = findViewById(R.id.markersContainer)

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        setupBottomNavigation()
    }

    private fun setupBottomNavigation() {
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_navigation)
        bottomNav.selectedItemId = R.id.nav_status
        bottomNav.menu.findItem(R.id.nav_status).setTitle(R.string.nav_playing)
        bottomNav.menu.findItem(R.id.nav_status).setIcon(android.R.drawable.ic_media_play)
        
        val isDark = AppCompatDelegate.getDefaultNightMode() == AppCompatDelegate.MODE_NIGHT_YES
        bottomNav.menu.findItem(R.id.nav_theme).setIcon(if (isDark) R.drawable.ic_sun else R.drawable.ic_moon)

        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_status -> true
                R.id.nav_theme -> {
                    toggleTheme()
                    true
                }
                else -> false
            }
        }
    }

    private fun toggleTheme() {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val currentMode = AppCompatDelegate.getDefaultNightMode()
        val isDark = currentMode != AppCompatDelegate.MODE_NIGHT_YES
        prefs.edit().putBoolean("dark_mode", isDark).apply()
        AppCompatDelegate.setDefaultNightMode(if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO)
    }

    override fun onResume() {
        super.onResume()
        loadRecording()
    }

    override fun onPause() {
        super.onPause()
    }

    override fun onDestroy() {
        loadJob?.cancel()
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun loadRecording() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            val recording = db.dao().recording(recordingId) ?: return@launch
            if (!isActive) return@launch

            findViewById<TextView>(R.id.recordingTitle).text = recording.name
            supportActionBar?.title = recording.name
            
            setupPlayer(recording.filePath)
            loadMarkers()
        }
    }

    private fun setupPlayer(filePath: String) {
        if (player != null) return
        player = ExoPlayer.Builder(this).build().also { p ->
            p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(filePath))))
            p.prepare()
            findViewById<PlayerView>(R.id.playerView).player = p
        }
    }

    private suspend fun CoroutineScope.loadMarkers() {
        val markers = db.dao().markers(recordingId)
        if (!isActive) return
        markersContainer.removeAllViews()
        markers.forEach { addMarkerView(it) }
    }

    private fun addMarkerView(marker: Marker) {
        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 4, 0, 4) }
            radius = 12f
            cardElevation = 1f
            strokeWidth = 1
            
            val strokeColor = com.google.android.material.color.MaterialColors.getColor(this@PlayerActivity, com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY)
            val surfaceColor = com.google.android.material.color.MaterialColors.getColor(this@PlayerActivity, com.google.android.material.R.attr.colorSurface, Color.WHITE)
            
            setStrokeColor(ColorStateList.valueOf(strokeColor))
            setCardBackgroundColor(surfaceColor)
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(12, 8, 12, 8)
            gravity = Gravity.CENTER_VERTICAL
        }

        val label = marker.label ?: formatTime(marker.positionMs)
        val textBtn = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialButtonTonalStyle).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            text = getString(R.string.marker_item_format, label)
            textSize = 15f
            cornerRadius = 16
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(16, 0, 16, 0)
            setOnClickListener {
                player?.seekTo(marker.positionMs)
                player?.play()
            }
        }

        val renameBtn = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
            setIconResource(android.R.drawable.ic_menu_edit)
            setIconTint(ColorStateList.valueOf(Color.parseColor("#6750A4")))
            setOnClickListener { confirmRenameMarker(marker) }
        }

        val deleteBtn = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
            setIconResource(android.R.drawable.ic_menu_delete)
            setIconTint(ColorStateList.valueOf(Color.parseColor("#BA1A1A")))
            setOnClickListener { confirmDeleteMarker(marker) }
        }

        row.addView(textBtn)
        row.addView(renameBtn)
        row.addView(deleteBtn)
        card.addView(row)
        markersContainer.addView(card)
    }

    private fun confirmDeleteMarker(marker: Marker) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_marker_title)
            .setMessage(getString(R.string.delete_marker_message, formatTime(marker.positionMs)))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    db.dao().deleteMarker(marker.id)
                    loadMarkers()
                }
            }.show()
    }

    private fun confirmRenameMarker(marker: Marker) {
        val input = EditText(this)
        input.hint = getString(R.string.marker_label_hint)
        input.setText(marker.label ?: "")
        AlertDialog.Builder(this)
            .setTitle(R.string.rename_marker_title)
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                val newLabel = input.text.toString().trim()
                lifecycleScope.launch {
                    db.dao().updateMarkerLabel(marker.id, newLabel)
                    loadMarkers()
                }
            }.show()
    }

    private fun formatTime(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) String.format(Locale.getDefault(), "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
        else String.format(Locale.getDefault(), "%02d:%02d", s / 60, s % 60)
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }
}
