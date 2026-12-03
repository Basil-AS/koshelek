package app.koshelek.wallet

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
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
    val retailerId: String? = null,
    @ColumnInfo(defaultValue = "0") val favorite: Boolean = false,
)

@Dao
interface ManualCardDao {
    @Query("SELECT * FROM manual_cards ORDER BY favorite DESC, name COLLATE NOCASE ASC")
    suspend fun getAll(): List<ManualCardEntity>

    @Query("SELECT * FROM manual_cards ORDER BY favorite DESC, name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<ManualCardEntity>>

    @Query("SELECT COUNT(*) FROM manual_cards")
    suspend fun count(): Int

    @Query("SELECT * FROM manual_cards WHERE id = :id LIMIT 1")
    suspend fun find(id: String): ManualCardEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(card: ManualCardEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(card: ManualCardEntity): Long

    @Query("UPDATE manual_cards SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean): Int

    @Query("DELETE FROM manual_cards WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [ManualCardEntity::class], version = 3, exportSchema = true)
abstract class WalletDatabase : RoomDatabase() {
    abstract fun manualCards(): ManualCardDao

    companion object {
        /** Add optional brand metadata without touching existing encrypted card payloads. */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE manual_cards ADD COLUMN retailerId TEXT")
            }
        }

        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE manual_cards ADD COLUMN favorite INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
