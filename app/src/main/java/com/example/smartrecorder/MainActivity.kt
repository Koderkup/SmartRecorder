package com.example.smartrecorder

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.smartrecorder.data.AppDatabase
import com.example.smartrecorder.data.Project
import com.google.android.material.card.MaterialCardView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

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
        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_main)

        db = AppDatabase.get(this)

        projectsContainer =
            findViewById(R.id.projectsContainer)

        currentRecordingCard = findViewById(R.id.currentRecordingCard)
        returnButton = findViewById(R.id.returnToRecordingButton)

        returnButton.setOnClickListener {
            startActivity(Intent(this, RecorderActivity::class.java))
        }

        findViewById<FloatingActionButton>(R.id.addProjectButton)
            .setOnClickListener {
                createProject()
            }
    }

    private fun updateRecordingUI() {
        currentRecordingCard.visibility = if (isRecording) android.view.View.VISIBLE else android.view.View.GONE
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


            if (!isActive) {
                return@launch
            }


            projectsContainer.removeAllViews()


            projects.forEach { project ->

                addProjectView(project)
            }
        }
    }

    private fun addProjectView(project: Project) {

        val card = MaterialCardView(this).apply {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            lp.setMargins(0, 16, 0, 16)
            layoutParams = lp
            radius = 24f
            cardElevation = 4f
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(16, 8, 16, 8)
            gravity = Gravity.CENTER_VERTICAL
        }

        val openButton = Button(this).apply {

            text = getString(R.string.project_item_format, project.name)

            textSize = 17f

            setOnClickListener {

                val intent = Intent(
                    this@MainActivity,
                    ProjectActivity::class.java
                )

                intent.putExtra(
                    "project_id",
                    project.id
                )

                intent.putExtra(
                    "project_name",
                    project.name
                )

                startActivity(intent)
            }
        }

        val renameButton = Button(this).apply {
            text = "✏️"
            contentDescription = getString(R.string.rename_project_title)
            setOnClickListener {
                confirmRenameProject(project)
            }
        }

        val deleteButton = Button(this).apply {

            text = "🗑️"

            contentDescription =
                getString(R.string.delete)

            setOnClickListener {

                confirmDeleteProject(
                    project.id,
                    project.name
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
        projectsContainer.addView(card)
    }

    private fun createProject() {

        val input = EditText(this)

        input.hint = getString(R.string.new_project_hint)

        AlertDialog.Builder(this)
            .setTitle(R.string.new_project_title)
            .setView(input)
            .setNegativeButton(
                R.string.cancel,
                null
            )
            .setPositiveButton(
                R.string.create
            ) { _, _ ->

                val name =
                    input.text
                        .toString()
                        .trim()

                if (name.isEmpty()) {
                    return@setPositiveButton
                }

                lifecycleScope.launch {

                    db.dao().insertProject(
                        Project(
                            name = name
                        )
                    )


                    loadProjects()
                }
            }
            .show()
    }

    private fun confirmDeleteProject(
        projectId: Long,
        projectName: String
    ) {

        AlertDialog.Builder(this)
            .setTitle(R.string.delete_project_title)
            .setMessage(
                getString(R.string.delete_project_message, projectName)
            )
            .setNegativeButton(
                R.string.cancel,
                null
            )
            .setPositiveButton(
                R.string.delete
            ) { _, _ ->

                lifecycleScope.launch {


                    val recordings =
                        db.dao()
                            .recordings(projectId)


                    recordings.forEach { recording ->

                        db.dao()
                            .deleteMarkersForRecording(
                                recording.id
                            )

                        File(
                            recording.filePath
                        ).delete()

                        db.dao()
                            .deleteRecording(
                                recording.id
                            )
                    }


                    db.dao()
                        .deleteProject(projectId)


                    loadProjects()
                }
            }
            .show()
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
                if (newName.isNotEmpty()) {
                    lifecycleScope.launch {
                        db.dao().updateProjectName(project.id, newName)
                        loadProjects()
                    }
                }
            }
            .show()
    }
}