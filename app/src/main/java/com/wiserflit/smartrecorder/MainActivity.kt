package com.wiserflit.smartrecorder

import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.lifecycleScope
import com.wiserflit.smartrecorder.data.AppDatabase
import com.wiserflit.smartrecorder.data.Project
import com.google.android.material.card.MaterialCardView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.google.android.material.bottomnavigation.BottomNavigationView
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen

class MainActivity : AppCompatActivity() {

    private lateinit var db: AppDatabase
    private lateinit var projectsContainer: LinearLayout
    private lateinit var currentRecordingCard: MaterialCardView
    private lateinit var returnButton: Button

    private var loadJob: Job? = null
    private var isRecording = false

    private val connection = object : android.content.ServiceConnection {
        override fun onServiceConnected(name: android.content.ComponentName?, service: android.os.IBinder?) {
            val binder = service as RecordingService.LocalBinder
            isRecording = binder.getService().isRecording()
            updateRecordingUI()
        }

        override fun onServiceDisconnected(name: android.content.ComponentName?) {
            isRecording = false
            updateRecordingUI()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val isDark = prefs.getBoolean("dark_mode", false)
        AppCompatDelegate.setDefaultNightMode(if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO)

        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        db = AppDatabase.get(this)
        projectsContainer = findViewById(R.id.projectsContainer)
        currentRecordingCard = findViewById(R.id.currentRecordingCard)
        returnButton = findViewById(R.id.returnToRecordingButton)

        val toolbar = findViewById<com.google.android.material.appbar.MaterialToolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)

        returnButton.setOnClickListener {
            startActivity(Intent(this, RecorderActivity::class.java))
        }

        findViewById<FloatingActionButton>(R.id.addProjectButton).setOnClickListener {
            createProject()
        }

        val bottomNav = findViewById<BottomNavigationView>(R.id.bottom_navigation)
        bottomNav.selectedItemId = R.id.nav_status
        bottomNav.menu.findItem(R.id.nav_status).setTitle(R.string.nav_projects)
        bottomNav.menu.findItem(R.id.nav_status).setIcon(android.R.drawable.ic_menu_agenda)
        
        bottomNav.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_status -> {
                    loadProjects()
                    true
                }
                R.id.nav_theme -> {
                    toggleTheme()
                    updateThemeIcon(item)
                    true
                }
                else -> false
            }
        }
        updateThemeIcon(bottomNav.menu.findItem(R.id.nav_theme))
    }

    private fun updateThemeIcon(item: android.view.MenuItem?) {
        if (item == null) return
        val isDark = AppCompatDelegate.getDefaultNightMode() == AppCompatDelegate.MODE_NIGHT_YES
        item.setIcon(if (isDark) R.drawable.ic_sun else R.drawable.ic_moon)
    }

    private fun toggleTheme() {
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        val currentMode = AppCompatDelegate.getDefaultNightMode()
        val isDark = currentMode != AppCompatDelegate.MODE_NIGHT_YES
        
        prefs.edit().putBoolean("dark_mode", isDark).apply()
        AppCompatDelegate.setDefaultNightMode(if (isDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO)
    }

    private fun updateRecordingUI() {
        currentRecordingCard.visibility = if (isRecording) View.VISIBLE else View.GONE
    }

    override fun onStart() {
        super.onStart()
        val intent = Intent(this, RecordingService::class.java)
        bindService(intent, connection, BIND_AUTO_CREATE)
    }

    override fun onStop() {
        super.onStop()
        try { unbindService(connection) } catch(e: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        loadProjects()
    }

    override fun onDestroy() {
        loadJob?.cancel()
        super.onDestroy()
    }

    private fun loadProjects() {
        loadJob?.cancel()
        loadJob = lifecycleScope.launch {
            val projects = db.dao().projects()
            if (!isActive) return@launch
            projectsContainer.removeAllViews()
            projects.forEach { addProjectView(it) }
        }
    }

    private fun addProjectView(project: Project) {
        val card = MaterialCardView(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { setMargins(0, 8, 0, 8) }
            radius = 20f
            cardElevation = 2f
            strokeWidth = 2
            
            val strokeColor = com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorOutlineVariant, Color.LTGRAY)
            val surfaceColor = com.google.android.material.color.MaterialColors.getColor(this@MainActivity, com.google.android.material.R.attr.colorSurface, Color.WHITE)
            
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
            text = getString(R.string.project_item_format, project.name)
            textSize = 16f
            cornerRadius = 16
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setOnClickListener {
                startActivity(Intent(this@MainActivity, ProjectActivity::class.java).apply {
                    putExtra("project_id", project.id)
                    putExtra("project_name", project.name)
                })
            }
        }

        val renameButton = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
            setIconResource(android.R.drawable.ic_menu_edit)
            setIconTint(ColorStateList.valueOf(Color.parseColor("#6750A4")))
            setOnClickListener { confirmRenameProject(project) }
        }

        val deleteButton = com.google.android.material.button.MaterialButton(this, null, com.google.android.material.R.attr.materialIconButtonStyle).apply {
            setIconResource(android.R.drawable.ic_menu_delete)
            setIconTint(ColorStateList.valueOf(Color.parseColor("#BA1A1A")))
            setOnClickListener { confirmDeleteProject(project.id, project.name) }
        }

        row.addView(openButton)
        row.addView(renameButton)
        row.addView(deleteButton)
        card.addView(row)
        projectsContainer.addView(card)
    }

    private fun createProject() {
        val input = EditText(this)
        input.hint = getString(R.string.new_project_hint)
        AlertDialog.Builder(this)
            .setTitle(R.string.new_project_title)
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.create) { _, _ ->
                val name = input.text.toString().trim()
                if (name.isNotEmpty()) lifecycleScope.launch {
                    db.dao().insertProject(Project(name = name))
                    loadProjects()
                }
            }.show()
    }

    private fun confirmDeleteProject(projectId: Long, projectName: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.delete_project_title)
            .setMessage(getString(R.string.delete_project_message, projectName))
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                lifecycleScope.launch {
                    db.dao().recordings(projectId).forEach {
                        db.dao().deleteMarkersForRecording(it.id)
                        File(it.filePath).delete()
                        db.dao().deleteRecording(it.id)
                    }
                    db.dao().deleteProject(projectId)
                    loadProjects()
                }
            }.show()
    }

    private fun confirmRenameProject(project: Project) {
        val input = EditText(this)
        input.hint = getString(R.string.project_name_hint)
        input.setText(project.name)
        AlertDialog.Builder(this)
            .setTitle(R.string.rename_project_title)
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                val newName = input.text.toString().trim()
                if (newName.isNotEmpty()) lifecycleScope.launch {
                    db.dao().updateProjectName(project.id, newName)
                    loadProjects()
                }
            }.show()
    }
}
