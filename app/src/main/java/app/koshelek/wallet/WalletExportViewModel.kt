package app.koshelek.wallet

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class WalletExportViewModel : ViewModel() {
    private var pendingArchive: ByteArray? = null
    var pendingImportArchive: ByteArray? = null
        private set

    var writing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    fun prepare(archive: ByteArray) {
        discardPending()
        pendingArchive = archive
    }

    fun discardPending() {
        pendingArchive?.fill(0)
        pendingArchive = null
    }

    fun prepareImport(archive: ByteArray) {
        discardPendingImport()
        pendingImportArchive = archive
    }

    fun discardPendingImport() {
        pendingImportArchive?.fill(0)
        pendingImportArchive = null
    }

    fun clearMessage() {
        message = null
    }

    fun finish(resolver: ContentResolver, destination: Uri?) {
        if (destination == null) {
            discardPending()
            return
        }
        val archive = pendingArchive
        pendingArchive = null
        writing = true
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    try {
                        checkNotNull(archive) { "Экспорт прерван. Создайте архив заново." }
                        resolver.openOutputStream(destination, "wt")?.use { it.write(archive) }
                            ?: error("Не удалось записать файл")
                    } catch (error: Exception) {
                        runCatching { DocumentsContract.deleteDocument(resolver, destination) }
                        throw error
                    }
                }
                message = "Зашифрованный архив сохранён. Пароль не хранится в приложении."
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                message = error.message ?: "Не удалось сохранить архив"
            } finally {
                archive?.fill(0)
                writing = false
            }
        }
    }

    override fun onCleared() {
        discardPending()
        discardPendingImport()
    }
}
