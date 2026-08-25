package com.wiserflit.smartrecorder.data
import android.content.Context
import androidx.room.*

@Database(entities=[Project::class,Recording::class,Marker::class],version=2,exportSchema=false)
abstract class AppDatabase:RoomDatabase(){
    abstract fun dao():AppDao
    companion object {
        @Volatile private var instance:AppDatabase?=null
        fun get(context:Context):AppDatabase = instance ?: synchronized(this){
            instance ?: Room.databaseBuilder(context.applicationContext,AppDatabase::class.java,"smart_recorder.db")
                .fallbackToDestructiveMigration()
                .build().also{instance=it}
        }
    }
}
