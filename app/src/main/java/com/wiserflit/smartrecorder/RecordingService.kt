package com.wiserflit.smartrecorder

import android.app.*
import android.content.Intent
import android.media.MediaRecorder
import android.os.*
import androidx.core.app.NotificationCompat
import java.io.File

class RecordingService : Service() {

    data class MarkerData(val positionMs: Long, var label: String? = null)

    inner class LocalBinder : Binder() {
        fun getService(): RecordingService = this@RecordingService
    }

    private val binder = LocalBinder()

    companion object {
        const val ACTION_START = "com.example.smartrecorder.START"
        const val ACTION_STOP = "com.example.smartrecorder.STOP"
        const val ACTION_MARK = "com.example.smartrecorder.MARK"

        const val EXTRA_FILE_PATH = "file_path"
        const val EXTRA_MARK_MS = "mark_ms"
        const val EXTRA_PROJECT_ID = "project_id"

        const val CHANNEL_ID = "recording"
        const val NOTIFICATION_ID = 1001
    }

    private var recorder: MediaRecorder? = null
    var startElapsed = 0L
        private set
    var projectId = 0L
        private set
    private var filePath: String? = null
    private val markers = mutableListOf<MarkerData>()

    fun getMarkers(): List<MarkerData> = markers

    fun updateMarkerLabel(position: Int, label: String) {
        if (position in markers.indices) {
            markers[position].label = label
        }
    }

    fun isRecording() = recorder != null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int
    ): Int {

        when (intent?.action) {
            ACTION_START -> {
                val id = intent.getLongExtra(EXTRA_PROJECT_ID, 0L)
                startRecording(id)
            }
            ACTION_MARK -> mark()
            ACTION_STOP -> stopRecording()
        }

        return START_NOT_STICKY
    }

    private fun startRecording(id: Long) {

        if (recorder != null) return

        projectId = id
        val file = File(
            filesDir,
            "rec_${System.currentTimeMillis()}.m4a"
        )

        filePath = file.absolutePath
        markers.clear()

        val newRecorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            MediaRecorder(this)
        } else {
            @Suppress("DEPRECATION")
            MediaRecorder()
        }

        recorder = newRecorder.apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioEncodingBitRate(128000)
            setAudioSamplingRate(44100)
            setOutputFile(file.absolutePath)
            prepare()
            start()
        }

        startElapsed = SystemClock.elapsedRealtime()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                buildNotification(),
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(
                NOTIFICATION_ID,
                buildNotification()
            )
        }
    }

    private fun mark() {

        if (recorder == null) return

        val position =
            SystemClock.elapsedRealtime() - startElapsed

        markers.add(MarkerData(position))

        val intent =
            Intent(RecorderActivity.ACTION_MARKED).apply {
                setPackage(packageName)
                putExtra(EXTRA_MARK_MS, position)
            }

        sendBroadcast(intent)
    }

    private fun stopRecording() {

        val currentRecorder = recorder ?: return

        val duration =
            SystemClock.elapsedRealtime() - startElapsed

        try {
            currentRecorder.stop()
        } catch (_: Exception) {
        }

        currentRecorder.release()
        recorder = null

        val path = filePath

        if (path != null) {

            val intent =
                Intent(RecorderActivity.ACTION_FINISHED).apply {
                    setPackage(packageName)
                    putExtra(EXTRA_FILE_PATH, path)
                    putExtra(EXTRA_PROJECT_ID, projectId)
                    putExtra("duration", duration)
                    
                    val positions = markers.map { it.positionMs }.toLongArray()
                    val labels = markers.map { it.label ?: "" }.toTypedArray()
                    
                    putExtra("markers_positions", positions)
                    putExtra("markers_labels", labels)
                }

            sendBroadcast(intent)
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(): Notification {

        val stopIntent =
            Intent(this, RecordingService::class.java)
                .setAction(ACTION_STOP)

        val stopPending =
            PendingIntent.getService(
                this,
                2,
                stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                        PendingIntent.FLAG_IMMUTABLE
            )

        return NotificationCompat.Builder(
            this,
            CHANNEL_ID
        )
            .setContentTitle(getString(R.string.app_name))
            .setContentText(getString(R.string.recording_status))
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.stop),
                stopPending
            )
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel =
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.recording_status),
                    NotificationManager.IMPORTANCE_LOW
                )

            getSystemService(
                NotificationManager::class.java
            ).createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?) = binder

    override fun onDestroy() {

        recorder?.let {
            try {
                it.stop()
            } catch (_: Exception) {
            }
            it.release()
        }

        recorder = null

        super.onDestroy()
    }
}
