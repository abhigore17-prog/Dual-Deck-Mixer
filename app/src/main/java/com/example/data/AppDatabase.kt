package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "midi_bindings")
data class MidiBindingEntity(
    @PrimaryKey val actionName: String,
    val messageType: String,
    val channel: Int,
    val data1: Int,
)

@Entity(tableName = "saved_tracks")
data class SavedTrackEntity(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val bpm: Float,
    val musicalKey: String,
    val durationMs: Long,
    val uriString: String,
    val cue0Frame: Int = -1,
    val cue1Frame: Int = -1,
    val cue2Frame: Int = -1,
    val cue3Frame: Int = -1,
)

@Dao
interface MidiBindingDao {
    @Query("SELECT * FROM midi_bindings")
    fun observeAll(): Flow<List<MidiBindingEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MidiBindingEntity)

    @Query("DELETE FROM midi_bindings")
    suspend fun clearAll()
}

@Dao
interface SavedTrackDao {
    @Query("SELECT * FROM saved_tracks ORDER BY title ASC")
    fun observeAll(): Flow<List<SavedTrackEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: SavedTrackEntity)

    @Query("DELETE FROM saved_tracks WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [MidiBindingEntity::class, SavedTrackEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun midiBindingDao(): MidiBindingDao
    abstract fun savedTrackDao(): SavedTrackDao

    companion object {
        @Volatile private var instance: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "inpulse_deck.db",
                ).build().also { instance = it }
            }
        }
    }
}
