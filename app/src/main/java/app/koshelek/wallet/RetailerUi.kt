package app.koshelek.wallet

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.koshelek.R

/** Offline retailer icons from original app assets. Adjacent text provides the accessible name. */
@Composable
fun RetailerLogo(brand: RetailerBrand, size: Dp = 48.dp) {
    val drawable = when (brand) {
        RetailerBrand.PEREKRESTOK -> R.drawable.brand_perekrestok
        RetailerBrand.VKUSVILL -> R.drawable.brand_vkusvill
        RetailerBrand.MAGNIT -> R.drawable.brand_magnit
        RetailerBrand.LENTA -> R.drawable.brand_lenta
        RetailerBrand.PYATEROCHKA -> R.drawable.brand_pyaterochka
        RetailerBrand.DIXY -> R.drawable.brand_dixy
        RetailerBrand.SPAR -> R.drawable.brand_spar
        RetailerBrand.AUCHAN -> R.drawable.brand_auchan
        RetailerBrand.VINLAB -> R.drawable.brand_vinlab
        RetailerBrand.BRISTOL -> R.drawable.brand_bristol
        RetailerBrand.MAGNOLIA -> R.drawable.brand_magnolia
        RetailerBrand.KRASNOE_BELOE -> R.drawable.brand_krasnoe_beloe
        RetailerBrand.ULYBKA_RADUGI -> R.drawable.brand_ulybka_radugi
        RetailerBrand.OTHER -> null
    }
    val shape = RoundedCornerShape(size * 0.24f)
    if (drawable != null) {
        Image(
            painter = painterResource(drawable),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape),
        )
    } else {
        Surface(
            modifier = Modifier.size(size).clearAndSetSemantics {},
            shape = shape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    "▤",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                )
            }
        }
    }
}

@Composable
fun RetailerPickerDialog(onSelect: (RetailerBrand) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выберите магазин") },
        text = {
            LazyColumn(
                modifier = Modifier.heightIn(max = 430.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                items(RetailerBrand.entries, key = RetailerBrand::id) { brand ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onSelect(brand) }
                            .padding(horizontal = 8.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        RetailerLogo(brand, 44.dp)
                        Text(brand.label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}
