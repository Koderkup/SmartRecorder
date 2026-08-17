package com.example.smartrecorder
import android.content.*
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.smartrecorder.data.*
import kotlinx.coroutines.launch
import java.io.File

class MainActivity: AppCompatActivity() {
    private lateinit var db: AppDatabase
    private lateinit var box: LinearLayout

    override fun onCreate(b: Bundle?) {
        super.onCreate(b); setContentView(R.layout.activity_main)
        db=AppDatabase.get(this); box=findViewById(R.id.projectsContainer)
        findViewById<Button>(R.id.addProjectButton).setOnClickListener { createProject() }
        load()
    }
    override fun onResume(){super.onResume();load()}

    private fun createProject(){
        val input=EditText(this); input.hint="Название проекта"
        AlertDialog.Builder(this).setTitle("Новый проект").setView(input)
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Создать"){_,_->
                val name=input.text.toString().trim()
                if(name.isNotEmpty()) lifecycleScope.launch {
                    db.dao().insertProject(Project(name=name)); load()
                }
            }.show()
    }

    private fun load(){ lifecycleScope.launch {
        box.removeAllViews()
        db.dao().projects().forEach { p ->
            val row=LinearLayout(this@MainActivity).apply{orientation=LinearLayout.HORIZONTAL}
            val open=Button(this@MainActivity).apply{
                text="📁 ${p.name}"; textSize=17f
                setOnClickListener{
                    startActivity(Intent(this@MainActivity,ProjectActivity::class.java)
                        .putExtra("project_id",p.id).putExtra("project_name",p.name))
                }
            }
            val del=Button(this@MainActivity).apply{
                text="🗑"; contentDescription="Удалить проект"
                setOnClickListener{confirmDeleteProject(p.id,p.name)}
            }
            row.addView(open,LinearLayout.LayoutParams(0,-2,1f))
            row.addView(del,LinearLayout.LayoutParams(-2,-2)); box.addView(row)
        }
    }}

    private fun confirmDeleteProject(id:Long,name:String){
        AlertDialog.Builder(this).setTitle("Удалить проект?")
            .setMessage("«$name» и все записи внутри него будут удалены.")
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Удалить"){_,_->
                lifecycleScope.launch{
                    db.dao().recordings(id).forEach{
                        db.dao().deleteMarkersForRecording(it.id)
                        File(it.filePath).delete()
                        db.dao().deleteRecording(it.id)
                    }
                    db.dao().deleteProject(id); load()
                }
            }.show()
    }
}
