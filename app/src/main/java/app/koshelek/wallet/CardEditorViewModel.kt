package app.koshelek.wallet

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

internal class CardEditorViewModel : ViewModel() {
    // Keep unsaved barcode and note across rotation without putting them in Activity saved state.
    var barcode: String? by mutableStateOf(null)
    var note: String? by mutableStateOf(null)
    var pendingImportDraft: ManualCardDraft? by mutableStateOf(null)

    fun clear() {
        barcode = null
        note = null
        pendingImportDraft = null
    }
}
