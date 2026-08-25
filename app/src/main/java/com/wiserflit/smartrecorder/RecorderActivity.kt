package com.wiserflit.smartrecorder

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.*
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.wiserflit.smartrecorder.data.*
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.card.MaterialCardView
import kotlinx.coroutines.launch
import java.util.Locale

class RecorderActivity : AppCompatActivity() {

    companion object {
        const val ACTION_MARKED = "com.example.smartrecorder.MARKED"
        const val ACTION_FINISHED = "com.example.smartrecorder.FINISHED"
        private const val AUDIO_REQUEST = 10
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
    private lateinit var markersContainer: LinearLayout

    private var recordingService: RecordingService? = null
    private var bound = false

    private val connection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            val binder = service as RecordingService.LocalBinder
            recordingService = binder.getService()
            bound = true
            checkServiceState()
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            bound = false
            recordingService = null
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_MARKED -> {
                    val ms = intent.getLongExtra(RecordingService.EXTRA_MARK_MS, 0)
                    status.text = getString(R.string.important_mark_format, format(ms))
                    refreshMarkers()
                }
                ACTION_FINISHED -> saveFinishedRecording(intent)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_recorder)

        db = AppDatabase.get(this)
        projectId = intent.getLongExtra("project_id", 0)

        timer = findViewById(R.id.timerText)
        status = findViewById(R.id.statusText)
        startButton = findViewById(R.id.startButton)
        importantButton = findViewById(R.id.importantButton)
        stopButton = findViewById(R.id.stopButton)
        markersContainer = findViewById(R.id.markersContainer)

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)
        if (toolbar != null) {
            setSupportActionBar(toolbar)
            supportActionBar?.setDisplayHomeAsUpEnabled(true)
        }

        startButton.setOnClickListener { checkPermissions() }
        importantButton.setOnClickListener { if (recording) sendServiceAction(RecordingService.ACTION_MARK) }
        stopButton.setOnClickListener { sendServiceAction(RecordingService.ACTION_STOP) }

        ContextCompat.registerReceiver(this, receiver, IntentFilter().apply {
            addAction(ACTION_MARKED)
            addAction(ACTION_FINISHED)
        }, ContextCompat.RECEIVER_NOT_EXPORTED)

        setupBottomNavigation()

        bindService(Intent(this, RecordingService::class.java), connection, BIND_AUTO_CREATE)
    }

    private fun setupBottomNavigation() {
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_navigation)
        bottomNav.selectedItemId = R.id.nav_status
        bottomNav.menu.findItem(R.id.nav_status).setTitle(R.string.nav_recording_active)
        bottomNav.menu.findItem(R.id.nav_status).setIcon(android.R.drawable.ic_btn_speak_now)
        
        // Update theme icon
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

    private fun checkServiceState() {
        val service = recordingService ?: return
        if (service.isRecording()) {
            recording = true
            startElapsed = service.startElapsed
            projectId = service.projectId
            startButton.isEnabled = false
            importantButton.isEnabled = true
            stopButton.isEnabled = true
            status.text = getString(R.string.recording_status)
            updateTimer()
            refreshMarkers()
        } else {
            status.text = getString(R.string.ready_to_record)
            timer.text = getString(R.string.timer_zero)
            startButton.isEnabled = true
            importantButton.isEnabled = false
            stopButton.isEnabled = false
        }
    }

    private fun refreshMarkers() {
        val service = recordingService ?: return
        markersContainer.removeAllViews()
        service.getMarkers().forEachIndexed { index, marker -> addMarkerView(index, marker) }
    }

    private fun addMarkerView(index: Int, marker: RecordingService.MarkerData) {
        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 4, 0, 4) }
            radius = 12f
            cardElevation = 1f
            strokeWidth = 1
            
            val strokeColor = com.google.android.material.color.MaterialColors.getColor(this@RecorderActivity, com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY)
            val surfaceColor = com.google.android.material.color.MaterialColors.getColor(this@RecorderActivity, com.google.android.material.R.attr.colorSurface, Color.WHITE)
            
            setStrokeColor(ColorStateList.valueOf(strokeColor))
            setCardBackgroundColor(surfaceColor)
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(12, 8, 12, 8)
            gravity = Gravity.CENTER_VERTICAL
        }

        val label = marker.label ?: format(marker.positionMs)
        val textBtn = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialButtonTonalStyle).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            text = getString(R.string.marker_item_format, label)
            textSize = 15f
            cornerRadius = 16
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(16, 0, 16, 0)
        }

        val renameBtn = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
            setIconResource(android.R.drawable.ic_menu_edit)
            setIconTint(ColorStateList.valueOf(Color.parseColor("#6750A4")))
            setOnClickListener { confirmRenameMarker(index, marker) }
        }

        row.addView(textBtn)
        row.addView(renameBtn)
        card.addView(row)
        markersContainer.addView(card)
    }

    private fun confirmRenameMarker(index: Int, marker: RecordingService.MarkerData) {
        val input = EditText(this)
        input.hint = getString(R.string.marker_label_hint)
        input.setText(marker.label ?: "")
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle(R.string.rename_marker_title)
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                val newLabel = input.text.toString().trim()
                recordingService?.updateMarkerLabel(index, newLabel)
                refreshMarkers()
            }.show()
    }

    private fun checkPermissions() {
        val p = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) p.add(Manifest.permission.RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) p.add(Manifest.permission.POST_NOTIFICATIONS)
        if (p.isNotEmpty()) ActivityCompat.requestPermissions(this, p.toTypedArray(), AUDIO_REQUEST)
        else startRecording()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == AUDIO_REQUEST && grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) startRecording()
    }

    private fun startRecording() {
        ContextCompat.startForegroundService(this, Intent(this, RecordingService::class.java).setAction(RecordingService.ACTION_START).putExtra(RecordingService.EXTRA_PROJECT_ID, projectId))
        recording = true
        startElapsed = SystemClock.elapsedRealtime()
        startButton.isEnabled = false
        importantButton.isEnabled = true
        stopButton.isEnabled = true
        status.text = getString(R.string.recording_status)
        updateTimer()
    }

    private fun updateTimer() {
        if (!recording) return
        timer.text = format(SystemClock.elapsedRealtime() - startElapsed)
        timer.postDelayed({ updateTimer() }, 500)
    }

    private fun sendServiceAction(action: String) {
        startService(Intent(this, RecordingService::class.java).setAction(action))
    }

    private fun saveFinishedRecording(intent: Intent) {
        recording = false
        val filePath = intent.getStringExtra(RecordingService.EXTRA_FILE_PATH) ?: return
        val id = intent.getLongExtra(RecordingService.EXTRA_PROJECT_ID, projectId)
        val duration = intent.getLongExtra("duration", 0)
        val positions = intent.getLongArrayExtra("markers_positions") ?: longArrayOf()
        val labels = intent.getStringArrayExtra("markers_labels") ?: arrayOf()

        lifecycleScope.launch {
            val rid = db.dao().insertRecording(Recording(projectId = id, name = getString(R.string.recording_name_prefix, System.currentTimeMillis()), filePath = filePath, duration = duration))
            positions.forEachIndexed { i, p ->
                db.dao().insertMarker(Marker(recordingId = rid, positionMs = p, label = if (labels.size > i && labels[i].isNotEmpty()) labels[i] else null))
            }
            Toast.makeText(this@RecorderActivity, R.string.recording_saved, Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun format(ms: Long): String {
        val s = ms / 1000
        return if (s >= 3600) String.format(Locale.getDefault(), "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60)
        else String.format(Locale.getDefault(), "%02d:%02d", s / 60, s % 60)
    }

    override fun onSupportNavigateUp(): Boolean { finish(); return true }
    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        if (bound) { unbindService(connection); bound = false }
        super.onDestroy()
    }
}
