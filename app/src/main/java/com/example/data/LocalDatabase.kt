package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val title: String,
    val niche: String,
    val targetLanguage: String,
    val summary: String,
    val mode: String,
    val createdAt: Long,
    val updatedAt: Long
)

@Entity(
    tableName = "messages",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class ChatMessageEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val sender: String,
    val agentId: String,
    val text: String,
    val language: String,
    val createdAt: Long
)

@Entity(
    tableName = "artifacts",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("projectId")]
)
data class ProductionArtifactEntity(
    @PrimaryKey val id: String,
    val projectId: String,
    val category: String,
    val title: String,
    val agentId: String,
    val content: String,
    val score: Int?,
    val createdAt: Long,
    val updatedAt: Long
)

@Dao
interface StudioDao {
    @Query("SELECT * FROM projects ORDER BY updatedAt DESC")
    fun observeProjects(): Flow<List<ProjectEntity>>

    // IGNORE prevents SQLite INSERT OR REPLACE from deleting the parent row and
    // CASCADE-wiping all saved scripts, prompts, and chat messages!
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertProject(entity: ProjectEntity)

    @Update
    suspend fun updateProjectEntity(entity: ProjectEntity)

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun getProjectById(id: String): ProjectEntity?

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProjectById(id: String)

    @Query("SELECT * FROM messages WHERE projectId = :projectId ORDER BY createdAt ASC LIMIT 60")
    fun observeMessages(projectId: String): Flow<List<ChatMessageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMessage(entity: ChatMessageEntity)

    @Query("SELECT * FROM artifacts WHERE projectId = :projectId ORDER BY createdAt DESC")
    fun observeArtifacts(projectId: String): Flow<List<ProductionArtifactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertArtifact(entity: ProductionArtifactEntity)

    @Query("DELETE FROM artifacts WHERE id = :id")
    suspend fun deleteArtifactById(id: String)

    @Query("DELETE FROM artifacts WHERE projectId = :projectId")
    suspend fun deleteArtifactsForProject(projectId: String)
}

@Database(
    entities = [
        ProjectEntity::class,
        ChatMessageEntity::class,
        ProductionArtifactEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class CreatorCrewDatabase : RoomDatabase() {
    abstract fun studioDao(): StudioDao

    companion object {
        @Volatile
        private var instance: CreatorCrewDatabase? = null

        fun getInstance(context: Context): CreatorCrewDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    CreatorCrewDatabase::class.java,
                    "creator_crew_local.db"
                ).build().also { instance = it }
            }
    }
}
