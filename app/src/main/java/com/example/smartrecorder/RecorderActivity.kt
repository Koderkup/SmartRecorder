package com.example.smartrecorder

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.smartrecorder.data.*
import kotlinx.coroutines.launch

class RecorderActivity : AppCompatActivity() {

    companion object {
        const val ACTION_MARKED =
            "com.example.smartrecorder.MARKED"

        const val ACTION_FINISHED =
            "com.example.smartrecorder.FINISHED"

        private const val AUDIO_REQUEST = 10
        private const val NOTIFICATION_REQUEST = 11
    }

    private lateinit var db: AppDatabase

    private var projectId = 0L

    private var recording = false
    private var startElapsed = 0L

    private lateinit var timer: TextView
    private lateinit var status: TextView
    private lateinit var startButton: Button
    private lateinit var importantButton: Button
    private lateinit var stopButton: Button

    private val receiver =
        object : BroadcastReceiver() {

            override fun onReceive(
                context: Context?,
                intent: Intent?
            ) {

                when (intent?.action) {

                    ACTION_MARKED -> {

                        val ms =
                            intent.getLongExtra(
                                RecordingService.EXTRA_MARK_MS,
                                0
                            )

                        status.text =
                            "⭐ Важно: ${format(ms)}"
                    }

                    ACTION_FINISHED -> {

                        saveFinishedRecording(intent)
                    }
                }
            }
        }

    override fun onCreate(
        savedInstanceState: Bundle?
    ) {

        super.onCreate(savedInstanceState)

        setContentView(
            R.layout.activity_recorder
        )

        db = AppDatabase.get(this)

        projectId =
            intent.getLongExtra(
                "project_id",
                0
            )

        timer = findViewById(R.id.timerText)
        status = findViewById(R.id.statusText)
        startButton = findViewById(R.id.startButton)
        importantButton = findViewById(R.id.importantButton)
        stopButton = findViewById(R.id.stopButton)

        importantButton.isEnabled = false
        stopButton.isEnabled = false

        startButton.setOnClickListener {
            checkPermissions()
        }

        importantButton.setOnClickListener {

            if (recording) {

                sendServiceAction(
                    RecordingService.ACTION_MARK
                )
            }
        }

        stopButton.setOnClickListener {

            sendServiceAction(
                RecordingService.ACTION_STOP
            )
        }

        registerReceiver(
            receiver,
            IntentFilter().apply {
                addAction(ACTION_MARKED)
                addAction(ACTION_FINISHED)
            },
            RECEIVER_NOT_EXPORTED
        )
    }

    private fun checkPermissions() {

        val permissions =
            mutableListOf<String>()

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissions.add(
                Manifest.permission.RECORD_AUDIO
            )
        }

        if (
            Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            permissions.add(
                Manifest.permission.POST_NOTIFICATIONS
            )
        }

        if (permissions.isNotEmpty()) {

            ActivityCompat.requestPermissions(
                this,
                permissions.toTypedArray(),
                AUDIO_REQUEST
            )

        } else {

            startRecording()
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray
    ) {

        super.onRequestPermissionsResult(
            requestCode,
            permissions,
            grantResults
        )

        if (
            requestCode == AUDIO_REQUEST &&
            grantResults.isNotEmpty() &&
            grantResults.all {
                it == PackageManager.PERMISSION_GRANTED
            }
        ) {

            startRecording()
        }
    }

    private fun startRecording() {

        val intent =
            Intent(
                this,
                RecordingService::class.java
            ).setAction(
                RecordingService.ACTION_START
            )

        ContextCompat.startForegroundService(
            this,
            intent
        )

        recording = true
        startElapsed = SystemClock.elapsedRealtime()

        startButton.isEnabled = false
        importantButton.isEnabled = true
        stopButton.isEnabled = true

        status.text = "🔴 Идёт запись"

        updateTimer()
    }

    private fun updateTimer() {

        if (!recording) return

        val elapsed =
            SystemClock.elapsedRealtime() -
                    startElapsed

        timer.text = format(elapsed)

        timer.postDelayed(
            {
                updateTimer()
            },
            500
        )
    }

    private fun sendServiceAction(
        action: String
    ) {

        val intent =
            Intent(
                this,
                RecordingService::class.java
            ).setAction(action)

        startService(intent)
    }

    private fun saveFinishedRecording(
        intent: Intent
    ) {

        recording = false

        val filePath =
            intent.getStringExtra(
                RecordingService.EXTRA_FILE_PATH
            ) ?: return

        val duration =
            intent.getLongExtra(
                "duration",
                0
            )

        val markers =
            intent.getLongArrayExtra(
                "markers"
            ) ?: longArrayOf()

        lifecycleScope.launch {

            val recordingId =
                db.dao().insertRecording(
                    Recording(
                        projectId = projectId,
                        name =
                            "Запись " +
                                    System.currentTimeMillis(),
                        filePath = filePath,
                        duration = duration
                    )
                )

            markers.forEach { position ->

                db.dao().insertMarker(
                    Marker(
                        recordingId =
                            recordingId,
                        positionMs =
                            position
                    )
                )
            }

            Toast.makeText(
                this@RecorderActivity,
                "✅ Запись сохранена",
                Toast.LENGTH_SHORT
            ).show()

            finish()
        }
    }

    private fun format(
        ms: Long
    ): String {

        val s = ms / 1000

        return if (s >= 3600) {

            String.format(
                "%02d:%02d:%02d",
                s / 3600,
                (s % 3600) / 60,
                s % 60
            )

        } else {

            String.format(
                "%02d:%02d",
                s / 60,
                s % 60
            )
        }
    }

    override fun onDestroy() {

        try {
            unregisterReceiver(receiver)
        } catch (_: Exception) {
        }

        super.onDestroy()
    }
}
