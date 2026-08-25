package com.wiserflit.smartrecorder.data
import androidx.room.*

@Dao
interface AppDao {
    @Insert suspend fun insertProject(p: Project): Long
    @Query("SELECT * FROM projects ORDER BY createdAt DESC") suspend fun projects(): List<Project>
    @Query("DELETE FROM projects WHERE id=:id") suspend fun deleteProject(id: Long)

    @Insert suspend fun insertRecording(r: Recording): Long
    @Query("SELECT * FROM recordings WHERE projectId=:id ORDER BY createdAt DESC") suspend fun recordings(id: Long): List<Recording>
    @Query("SELECT * FROM recordings WHERE id=:id LIMIT 1") suspend fun recording(id: Long): Recording?
    @Query("DELETE FROM recordings WHERE id=:id") suspend fun deleteRecording(id: Long)

    @Insert suspend fun insertMarker(m: Marker)
    @Query("SELECT * FROM markers WHERE recordingId=:id ORDER BY positionMs") suspend fun markers(id: Long): List<Marker>
    @Query("DELETE FROM markers WHERE id=:id") suspend fun deleteMarker(id: Long)
    @Query("DELETE FROM markers WHERE recordingId=:id") suspend fun deleteMarkersForRecording(id: Long)

    @Query("UPDATE markers SET label=:label WHERE id=:id") suspend fun updateMarkerLabel(id: Long, label: String)

    @Query("UPDATE recordings SET name=:name WHERE id=:id") suspend fun updateRecordingName(id: Long, name: String)

    @Query("UPDATE projects SET name=:name WHERE id=:id") suspend fun updateProjectName(id: Long, name: String)
}
