package app.koshelek

import android.app.Application
import androidx.room.Room
import app.koshelek.security.AndroidCardKeyProvider
import app.koshelek.security.ManualCardCipher
import app.koshelek.security.EncryptedSessionStore
import app.koshelek.retail.VkusVillRepository
import app.koshelek.retail.MagnitIdRepository
import app.koshelek.retail.X5IdRepository
import app.koshelek.retail.LentaRepository
import app.koshelek.wallet.ManualCardRepository
import app.koshelek.wallet.WalletDatabase

class KoshelekApplication : Application() {
    val vkusVillRepository: VkusVillRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        VkusVillRepository(this, EncryptedSessionStore(this, "vkusvill"))
    }
    val magnitIdRepository: MagnitIdRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        MagnitIdRepository(this, EncryptedSessionStore(this, "magnit"))
    }
    val x5IdRepository: X5IdRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        X5IdRepository(this, EncryptedSessionStore(this, "perekrestok"))
    }
    val lentaRepository: LentaRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        LentaRepository(EncryptedSessionStore(this, "lenta"))
    }
    val cardRepository: ManualCardRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val database = Room.databaseBuilder(this, WalletDatabase::class.java, "koshelek.db")
            .addMigrations(WalletDatabase.MIGRATION_1_2, WalletDatabase.MIGRATION_2_3)
            .build()
        ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider()))
    }
}
