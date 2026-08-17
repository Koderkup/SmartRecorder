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

class ProjectActivity:AppCompatActivity(){
    private lateinit var db:AppDatabase
    private var projectId=0L
    private lateinit var box:LinearLayout

    override fun onCreate(b:Bundle?){
        super.onCreate(b);setContentView(R.layout.activity_project)
        db=AppDatabase.get(this);projectId=intent.getLongExtra("project_id",0)
        findViewById<TextView>(R.id.projectTitle).text=intent.getStringExtra("project_name")
        box=findViewById(R.id.recordingsContainer)
        findViewById<Button>(R.id.newRecordingButton).setOnClickListener{
            startActivity(Intent(this,RecorderActivity::class.java).putExtra("project_id",projectId))
        };load()
    }
    override fun onResume(){super.onResume();load()}

    private fun load(){lifecycleScope.launch{
        box.removeAllViews()
        db.dao().recordings(projectId).forEach{r->
            val row=LinearLayout(this@ProjectActivity).apply{orientation=LinearLayout.HORIZONTAL}
            val open=Button(this@ProjectActivity).apply{
                text="🎙 ${r.name}\n${fmt(r.duration)}";textSize=16f
                setOnClickListener{startActivity(Intent(this@ProjectActivity,PlayerActivity::class.java).putExtra("recording_id",r.id))}
            }
            val del=Button(this@ProjectActivity).apply{
                text="🗑";contentDescription="Удалить запись"
                setOnClickListener{confirmDelete(r.id,r.name,r.filePath)}
            }
            row.addView(open,LinearLayout.LayoutParams(0,-2,1f))
            row.addView(del,LinearLayout.LayoutParams(-2,-2));box.addView(row)
        }
    }}

    private fun confirmDelete(id:Long,name:String,path:String){
        AlertDialog.Builder(this).setTitle("Удалить запись?")
            .setMessage("«$name» и все её таймкоды будут удалены.")
            .setNegativeButton("Отмена",null)
            .setPositiveButton("Удалить"){_,_->
                lifecycleScope.launch{
                    db.dao().deleteMarkersForRecording(id);File(path).delete()
                    db.dao().deleteRecording(id);load()
                }
            }.show()
    }
    private fun fmt(ms:Long):String{
        val s=ms/1000
        return if(s>=3600)String.format("%02d:%02d:%02d",s/3600,(s%3600)/60,s%60)
        else String.format("%02d:%02d",s/60,s%60)
    }
}
