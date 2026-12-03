package app.koshelek.wallet

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import kotlinx.coroutines.flow.Flow

@Entity(
    tableName = "manual_cards",
)
data class ManualCardEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val encryptedPayload: ByteArray,
)

@Dao
interface ManualCardDao {
    @Query("SELECT * FROM manual_cards ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<ManualCardEntity>

    @Query("SELECT * FROM manual_cards ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ManualCardEntity>>

    @Query("SELECT COUNT(*) FROM manual_cards")
    suspend fun count(): Int

    @Query("SELECT * FROM manual_cards WHERE id = :id LIMIT 1")
    suspend fun find(id: String): ManualCardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(card: ManualCardEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(card: ManualCardEntity): Long

    @Query("DELETE FROM manual_cards WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [ManualCardEntity::class], version = 1, exportSchema = true)
abstract class WalletDatabase : RoomDatabase() {
    abstract fun manualCards(): ManualCardDao
}
