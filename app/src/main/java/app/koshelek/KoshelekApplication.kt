package app.koshelek

import android.app.Application
import androidx.room.Room
import app.koshelek.security.AndroidCardKeyProvider
import app.koshelek.security.ManualCardCipher
import app.koshelek.wallet.ManualCardRepository
import app.koshelek.wallet.WalletDatabase

class KoshelekApplication : Application() {
    val cardRepository: ManualCardRepository by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val database = Room.databaseBuilder(this, WalletDatabase::class.java, "koshelek.db").build()
        ManualCardRepository(database, ManualCardCipher(AndroidCardKeyProvider()))
    }
}
