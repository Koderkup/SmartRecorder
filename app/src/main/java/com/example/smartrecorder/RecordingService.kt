package com.example.smartrecorder

import android.app.*
import android.content.Intent
import android.media.MediaRecorder
import android.os.*
import androidx.core.app.NotificationCompat
import java.io.File

class RecordingService : Service() {

    companion object {
        const val ACTION_START = "com.example.smartrecorder.START"
        const val ACTION_STOP = "com.example.smartrecorder.STOP"
        const val ACTION_MARK = "com.example.smartrecorder.MARK"

        const val EXTRA_FILE_PATH = "file_path"
        const val EXTRA_MARK_MS = "mark_ms"

        const val CHANNEL_ID = "recording"
        const val NOTIFICATION_ID = 1001
    }

    private var recorder: MediaRecorder? = null
    private var startElapsed = 0L
    private var filePath: String? = null
    private val markers = mutableListOf<Long>()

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
            ACTION_START -> startRecording()
            ACTION_MARK -> mark()
            ACTION_STOP -> stopRecording()
        }

        return START_NOT_STICKY
    }

    private fun startRecording() {

        if (recorder != null) return

        val file = File(
            filesDir,
            "rec_${System.currentTimeMillis()}.m4a"
        )

        filePath = file.absolutePath
        markers.clear()

        recorder = MediaRecorder(this).apply {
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

        startForeground(
            NOTIFICATION_ID,
            buildNotification()
        )
    }

    private fun mark() {

        if (recorder == null) return

        val position =
            SystemClock.elapsedRealtime() - startElapsed

        markers.add(position)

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
                    putExtra("duration", duration)
                    putExtra("markers", markers.toLongArray())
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
            .setContentTitle("Smart Recorder")
            .setContentText("🔴 Идёт запись")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .addAction(
                android.R.drawable.ic_media_pause,
                "Остановить",
                stopPending
            )
            .build()
    }

    private fun createChannel() {

        val channel =
            NotificationChannel(
                CHANNEL_ID,
                "Запись",
                NotificationManager.IMPORTANCE_LOW
            )

        getSystemService(
            NotificationManager::class.java
        ).createNotificationChannel(channel)
    }

    override fun onBind(intent: Intent?) = null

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
