package com.example.smartrecorder

import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.smartrecorder.data.AppDatabase
import com.example.smartrecorder.data.Marker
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

        setContentView(
            R.layout.activity_player
        )

        db = AppDatabase.get(this)

        recordingId =
            intent.getLongExtra(
                "recording_id",
                0L
            )

        markersContainer =
            findViewById(
                R.id.markersContainer
            )

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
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

            val recording =
                db.dao()
                    .recording(recordingId)
                    ?: return@launch

            if (!isActive) {
                return@launch
            }

            findViewById<TextView>(
                R.id.recordingTitle
            ).text =
                recording.name

            setupPlayer(
                recording.filePath
            )

            loadMarkers()
        }
    }

    private fun setupPlayer(
        filePath: String
    ) {

        if (player != null) {
            return
        }

        player =
            ExoPlayer
                .Builder(this)
                .build()
                .also { exoPlayer ->

                    val mediaItem =
                        MediaItem.fromUri(
                            Uri.fromFile(
                                File(filePath)
                            )
                        )

                    exoPlayer.setMediaItem(
                        mediaItem
                    )

                    exoPlayer.prepare()

                    findViewById<PlayerView>(
                        R.id.playerView
                    ).player =
                        exoPlayer
                }
    }

    private suspend fun CoroutineScope.loadMarkers() {

        val markers =
            db.dao()
                .markers(recordingId)

        if (!isActive) {
            return
        }

        markersContainer
            .removeAllViews()

        markers.forEach { marker ->

            addMarkerView(marker)
        }
    }

    private fun addMarkerView(
        marker: Marker
    ) {

        val row =
            LinearLayout(this).apply {

                orientation =
                    LinearLayout.HORIZONTAL

                setPadding(0, 8, 0, 8)
                gravity = Gravity.CENTER_VERTICAL

                setBackgroundResource(android.R.drawable.list_selector_background)

                isClickable = true
                isFocusable = true

                setOnLongClickListener {
                    confirmRenameMarker(marker)
                    true
                }
            }

        val jumpButton =
            Button(this).apply {

                val label = marker.label ?: formatTime(marker.positionMs)
                text = getString(R.string.marker_item_format, label)

                textSize = 17f

                setOnClickListener {

                    player?.seekTo(
                        marker.positionMs
                    )

                    player?.play()
                }
            }

        val renameButton =
            Button(this).apply {
                text = "✏️"
                contentDescription = getString(R.string.rename_marker_title)
                setOnClickListener {
                    confirmRenameMarker(marker)
                }
            }

        val deleteButton =
            Button(this).apply {

                text = "🗑️"

                contentDescription =
                    "Remove timecode"

                setOnClickListener {

                    confirmDeleteMarker(
                        marker
                    )
                }
            }

        row.addView(
            jumpButton,
            LinearLayout.LayoutParams(
                0,
                LinearLayout.LayoutParams.MATCH_PARENT,
                1f
            )
        )

        row.addView(
            renameButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        )

        row.addView(
            deleteButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.MATCH_PARENT
            )
        )

        markersContainer.addView(row)
    }

    private fun confirmDeleteMarker(
        marker: Marker
    ) {

        AlertDialog.Builder(this)
            .setTitle(R.string.delete_marker_title)
            .setMessage(
                getString(R.string.delete_marker_message, formatTime(marker.positionMs))
            )
            .setNegativeButton(
                R.string.cancel,
                null
            )
            .setPositiveButton(
                R.string.delete
            ) { _, _ ->

                lifecycleScope.launch {

                    db.dao()
                        .deleteMarker(
                            marker.id
                        )

                    loadMarkers()
                }
            }
            .show()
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
            }
            .show()
    }

    private fun formatTime(
        milliseconds: Long
    ): String {

        val seconds =
            milliseconds / 1000

        return if (seconds >= 3600) {

            String.format(
                Locale.getDefault(),
                "%02d:%02d:%02d",
                seconds / 3600,
                (seconds % 3600) / 60,
                seconds % 60
            )

        } else {

            String.format(
                Locale.getDefault(),
                "%02d:%02d",
                seconds / 60,
                seconds % 60
            )
        }
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}