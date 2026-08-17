package com.example.smartrecorder


import android.net.Uri
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.smartrecorder.data.*
import kotlinx.coroutines.launch
import java.io.File

class PlayerActivity:AppCompatActivity(){
    private lateinit var db:AppDatabase
    private var id=0L
    private var player:ExoPlayer?=null
    private lateinit var box:LinearLayout

    override fun onCreate(b:Bundle?){
        super.onCreate(b);setContentView(R.layout.activity_player)
        db=AppDatabase.get(this);id=intent.getLongExtra("recording_id",0)
        box=findViewById(R.id.markersContainer);load()
    }

    private fun load(){lifecycleScope.launch{
        val r=db.dao().recording(id)?:return@launch
        findViewById<TextView>(R.id.recordingTitle).text=r.name
        if(player==null){
            player=ExoPlayer.Builder(this@PlayerActivity).build().also{p->
                p.setMediaItem(MediaItem.fromUri(Uri.fromFile(File(r.filePath))))
                p.prepare();findViewById<PlayerView>(R.id.playerView).player=p
            }
        }
        box.removeAllViews()
        db.dao().markers(id).forEach{m->
            val row=LinearLayout(this@PlayerActivity).apply{orientation=LinearLayout.HORIZONTAL}
            val jump=Button(this@PlayerActivity).apply{
                text="⭐ ${fmt(m.positionMs)}";textSize=17f
                setOnClickListener{player?.seekTo(m.positionMs);player?.play()}
            }
            val del=Button(this@PlayerActivity).apply{
                text="🗑";contentDescription="Удалить таймкод"
                setOnClickListener{
                    AlertDialog.Builder(this@PlayerActivity).setTitle("Удалить таймкод?")
                        .setMessage("Момент ${fmt(m.positionMs)} будет удалён.")
                        .setNegativeButton("Отмена",null)
                        .setPositiveButton("Удалить"){_,_->
                            lifecycleScope.launch{db.dao().deleteMarker(m.id);load()}
                        }.show()
                }
            }
            row.addView(jump,LinearLayout.LayoutParams(0,-2,1f))
            row.addView(del,LinearLayout.LayoutParams(-2,-2));box.addView(row)
        }
    }}

    private fun fmt(ms:Long):String{
        val s=ms/1000
        return if(s>=3600)String.format("%02d:%02d:%02d",s/3600,(s%3600)/60,s%60)
        else String.format("%02d:%02d",s/60,s%60)
    }
    override fun onDestroy(){player?.release();player=null;super.onDestroy()}
}
