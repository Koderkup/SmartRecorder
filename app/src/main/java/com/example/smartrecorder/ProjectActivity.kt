package com.example.smartrecorder

import android.content.*
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.smartrecorder.data.AppDatabase
import com.example.smartrecorder.data.Recording
import com.google.android.material.card.MaterialCardView
import com.google.android.material.floatingactionbutton.ExtendedFloatingActionButton
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale

class ProjectActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase

    private lateinit var recordingsContainer: LinearLayout
    private lateinit var fab: ExtendedFloatingActionButton

    private var projectId = 0L

    private var loadJob: Job? = null

    private var recordingService: RecordingService? = null
    private var bound = false
    private val handler = Handler(Looper.getMainLooper())

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as RecordingService.LocalBinder
            recordingService = binder.getService()
            bound = true
            updateFab()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            bound = false
            recordingService = null
        }
    }

    private val timerRunnable = object : Runnable {
        override fun run() {
            updateFab()
            handler.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContentView(
            R.layout.activity_project
        )

        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        db = AppDatabase.get(this)

        projectId =
            intent.getLongExtra(
                "project_id",
                0L
            )

        findViewById<TextView>(
            R.id.projectTitle
        ).text =
            intent.getStringExtra(
                "project_name"
            )

        recordingsContainer =
            findViewById(
                R.id.recordingsContainer
            )

        fab = findViewById(R.id.newRecordingButton)
        fab.setOnClickListener {

            val intent = Intent(
                this,
                RecorderActivity::class.java
            )

            intent.putExtra(
                "project_id",
                projectId
            )

            startActivity(intent)
        }
    }

    private fun updateFab() {
        val service = recordingService
        if (service != null && service.isRecording()) {
            val elapsed = SystemClock.elapsedRealtime() - service.startElapsed
            fab.text = getString(R.string.recording_fab_format, formatDuration(elapsed))
        } else {
            fab.setText(R.string.start_recording)
        }
    }

    override fun onStart() {
        super.onStart()
        val intent = Intent(this, RecordingService::class.java)
        bindService(intent, connection, BIND_AUTO_CREATE)
        handler.post(timerRunnable)
    }

    override fun onStop() {
        super.onStop()
        if (bound) {
            unbindService(connection)
            bound = false
        }
        handler.removeCallbacks(timerRunnable)
    }

    override fun onResume() {
        super.onResume()

        loadRecordings()
    }

    override fun onDestroy() {

        loadJob?.cancel()

        super.onDestroy()
    }

    private fun loadRecordings() {


        loadJob?.cancel()

        loadJob = lifecycleScope.launch {


            val recordings =
                db.dao()
                    .recordings(projectId)

            if (!isActive) {
                return@launch
            }


            recordingsContainer
                .removeAllViews()


            recordings.forEach { recording ->

                addRecordingView(recording)
            }
        }
    }

    private fun addRecordingView(
        recording: Recording
    ) {

        val card = MaterialCardView(this).apply {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 16, 0, 16)
            layoutParams = lp
            radius = 24f
            cardElevation = 4f

            isClickable = true
            isFocusable = true
            setOnLongClickListener {
                confirmRenameRecording(recording)
                true
            }
        }

        val row = LinearLayout(this).apply {
            orientation =
                LinearLayout.HORIZONTAL

            setPadding(
                16,
                8,
                16,
                8
            )
            gravity = Gravity.CENTER_VERTICAL
        }

        val openButton =
            Button(this).apply {

                text =
                    getString(
                        R.string.recording_item_format,
                        recording.name,
                        formatDuration(recording.duration)
                    )

                textSize = 16f

                setOnClickListener {

                    val intent =
                        Intent(
                            this@ProjectActivity,
                            PlayerActivity::class.java
                        )

                    intent.putExtra(
                        "recording_id",
                        recording.id
                    )

                    startActivity(intent)
                }
            }

        val renameButton =
            Button(this).apply {
                text = "✏️"
                contentDescription = getString(R.string.rename_recording_title)
                setOnClickListener {
                    confirmRenameRecording(recording)
                }
            }

        val deleteButton =
            Button(this).apply {

                text = "🗑️"

                contentDescription =
                    getString(R.string.delete)

                setOnClickListener {

                    confirmDeleteRecording(
                        recording.id,
                        recording.name,
                        recording.filePath
                    )
                }
            }

        row.addView(
            openButton,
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

        card.addView(row)
        recordingsContainer.addView(card)
    }

    private fun confirmDeleteRecording(
        recordingId: Long,
        recordingName: String,
        filePath: String
    ) {

        AlertDialog.Builder(this)
            .setTitle(R.string.delete_recording_title)
            .setMessage(
                getString(R.string.delete_recording_message, recordingName)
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
                        .deleteMarkersForRecording(
                            recordingId
                        )


                    File(filePath).delete()


                    db.dao()
                        .deleteRecording(
                            recordingId
                        )


                    loadRecordings()
                }
            }
            .show()
    }

    private fun confirmRenameRecording(recording: Recording) {
        val input = EditText(this)
        input.hint = getString(R.string.recording_name_hint)
        input.setText(recording.name)

        AlertDialog.Builder(this)
            .setTitle(R.string.rename_recording_title)
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty()) {
                    lifecycleScope.launch {
                        db.dao().updateRecordingName(recording.id, newName)
                        loadRecordings()
                    }
                }
            }
            .show()
    }

    private fun formatDuration(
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