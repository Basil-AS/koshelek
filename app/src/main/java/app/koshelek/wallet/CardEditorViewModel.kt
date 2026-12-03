package app.koshelek.wallet

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

internal class CardEditorViewModel : ViewModel() {
    // Keep an unsaved barcode across rotation without putting it in the Activity's saved state.
    var barcode: String? by mutableStateOf(null)

    fun clear() {
        barcode = null
    }
}
