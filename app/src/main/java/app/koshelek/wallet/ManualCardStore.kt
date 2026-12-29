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
    val colorArgb: Long? = null,
    @ColumnInfo(defaultValue = "0") val lastUsedAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val useCount: Int = 0,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ManualCardEntity) return false
        return id == other.id &&
            name == other.name &&
            createdAt == other.createdAt &&
            updatedAt == other.updatedAt &&
            encryptedPayload.contentEquals(other.encryptedPayload) &&
            retailerId == other.retailerId &&
            favorite == other.favorite &&
            colorArgb == other.colorArgb &&
            lastUsedAt == other.lastUsedAt &&
            useCount == other.useCount
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + updatedAt.hashCode()
        result = 31 * result + encryptedPayload.contentHashCode()
        result = 31 * result + (retailerId?.hashCode() ?: 0)
        result = 31 * result + favorite.hashCode()
        result = 31 * result + (colorArgb?.hashCode() ?: 0)
        result = 31 * result + lastUsedAt.hashCode()
        result = 31 * result + useCount
        return result
    }
}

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

    @Query("UPDATE manual_cards SET lastUsedAt = :usedAt, useCount = useCount + 1 WHERE id = :id")
    suspend fun recordUsage(id: String, usedAt: Long): Int

    @Query("DELETE FROM manual_cards WHERE id = :id")
    suspend fun delete(id: String)
}

@Database(entities = [ManualCardEntity::class], version = 4, exportSchema = true)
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

        val MIGRATION_3_4: Migration = object : Migration(3, 4) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE manual_cards ADD COLUMN colorArgb INTEGER")
                connection.execSQL("ALTER TABLE manual_cards ADD COLUMN lastUsedAt INTEGER NOT NULL DEFAULT 0")
                connection.execSQL("ALTER TABLE manual_cards ADD COLUMN useCount INTEGER NOT NULL DEFAULT 0")
            }
        }

        val ALL_MIGRATIONS: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
    }
}
