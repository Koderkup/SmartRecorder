package com.wiserflit.smartrecorder

import android.content.*
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.lifecycleScope
import com.wiserflit.smartrecorder.data.AppDatabase
import com.wiserflit.smartrecorder.data.Recording
import com.google.android.material.bottomnavigation.BottomNavigationView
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
        setContentView(R.layout.activity_project)

        db = AppDatabase.get(this)
        projectId = intent.getLongExtra("project_id", 0L)
        recordingsContainer = findViewById(R.id.recordingsContainer)
        fab = findViewById(R.id.newRecordingButton)

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.title = intent.getStringExtra("project_name")

        fab.setOnClickListener {
            startActivity(Intent(this, RecorderActivity::class.java).apply {
                putExtra("project_id", projectId)
            })
        }

        setupBottomNavigation()
    }

    private fun setupBottomNavigation() {
        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_navigation)
        bottomNav.selectedItemId = R.id.nav_status
        bottomNav.menu.findItem(R.id.nav_status).setTitle(R.string.nav_project_single)
        bottomNav.menu.findItem(R.id.nav_status).setIcon(android.R.drawable.ic_menu_view)
        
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
            val recordings = db.dao().recordings(projectId)
            if (!isActive) return@launch
            recordingsContainer.removeAllViews()
            recordings.forEach { addRecordingView(it) }
        }
    }

    private fun addRecordingView(recording: Recording) {
        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 8, 0, 8) }
            radius = 20f
            cardElevation = 2f
            strokeWidth = 2
            
            val strokeColor = com.google.android.material.color.MaterialColors.getColor(this@ProjectActivity, com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY)
            val surfaceColor = com.google.android.material.color.MaterialColors.getColor(this@ProjectActivity, com.google.android.material.R.attr.colorSurface, Color.WHITE)
            
            setStrokeColor(ColorStateList.valueOf(strokeColor))
            setCardBackgroundColor(surfaceColor)
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 12, 16, 12)
            gravity = Gravity.CENTER_VERTICAL
        }

        val openButton = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialButtonTonalStyle).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            text = getString(R.string.recording_item_format, recording.name, formatDuration(recording.duration))
            textSize = 15f
            cornerRadius = 16
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(16, 0, 16, 0)
            setOnClickListener {
                startActivity(Intent(this@ProjectActivity, PlayerActivity::class.java).apply {
                    putExtra("recording_id", recording.id)
                })
            }
        }

        val renameButton = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
            setIconResource(android.R.drawable.ic_menu_edit)
            setIconTint(ColorStateList.valueOf(Color.parseColor("#6750A4")))
            setOnClickListener { confirmRenameRecording(recording) }
        }

        val deleteButton = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
            setIconResource(android.R.drawable.ic_menu_delete)
            setIconTint(ColorStateList.valueOf(Color.parseColor("#BA1A1A")))
            setOnClickListener { confirmDeleteRecording(recording.id, recording.name, recording.filePath) }
        }

        row.addView(openButton)
        row.addView(renameButton)
        row.addView(deleteButton)
        card.addView(row)
        recordingsContainer.addView(card)
    }

    private fun confirmDeleteRecording(id: Long, name: String, path: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_recording_title)
            .setMessage(getString(R.string.delete_recording_message, name))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    db.dao().deleteMarkersForRecording(id)
                    File(path).delete()
                    db.dao().deleteRecording(id)
                    loadRecordings()
                }
            }.show()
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
                if (newName.isNotEmpty()) lifecycleScope.launch {
                    db.dao().updateRecordingName(recording.id, newName)
                    loadRecordings()
                }
            }.show()
    }

    private fun formatDuration(milliseconds: Long): String {
        val seconds = milliseconds / 1000
        return if (seconds >= 3600) String.format(Locale.getDefault(), "%02d:%02d:%02d", seconds / 3600, (seconds % 3600) / 60, seconds % 60)
        else String.format(Locale.getDefault(), "%02d:%02d", seconds / 60, seconds % 60)
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }
}
