package com.wiserflit.smartrecorder.data
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName="projects")
data class Project(@PrimaryKey(autoGenerate=true) val id:Long=0,val name:String,val createdAt:Long=System.currentTimeMillis())

@Entity(tableName="recordings")
data class Recording(@PrimaryKey(autoGenerate=true) val id:Long=0,val projectId:Long,val name:String,val filePath:String,val duration:Long,val createdAt:Long=System.currentTimeMillis())

@Entity(tableName="markers")
data class Marker(@PrimaryKey(autoGenerate=true) val id:Long=0,val recordingId:Long,val positionMs:Long,val label:String?=null)
