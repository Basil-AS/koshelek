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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.koshelek.R

/** Offline brand identifiers. Four icons are extracted from original app assets; others use clean initials. */
@Composable
fun RetailerLogo(brand: RetailerBrand, size: Dp = 48.dp) {
    val drawable = when (brand) {
        RetailerBrand.PEREKRESTOK -> R.drawable.brand_perekrestok
        RetailerBrand.VKUSVILL -> R.drawable.brand_vkusvill
        RetailerBrand.MAGNIT -> R.drawable.brand_magnit
        RetailerBrand.LENTA -> R.drawable.brand_lenta
        else -> null
    }
    val shape = RoundedCornerShape(size * 0.24f)
    if (drawable != null) {
        Image(
            painter = painterResource(drawable),
            contentDescription = brand.label,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape),
        )
    } else {
        val background = when (brand) {
            RetailerBrand.PYATEROCHKA -> Color(0xFFE62825)
            RetailerBrand.DIXY -> Color(0xFFEE8022)
            RetailerBrand.SPAR -> Color(0xFF087A33)
            RetailerBrand.AUCHAN -> Color(0xFFCD151B)
            RetailerBrand.VINLAB -> Color(0xFF673A6B)
            RetailerBrand.BRISTOL -> Color(0xFF3174A1)
            RetailerBrand.MAGNOLIA -> Color(0xFF166B45)
            RetailerBrand.KRASNOE_BELOE -> Color(0xFFB91C1C)
            RetailerBrand.ULYBKA_RADUGI -> Color(0xFF8060AB)
            else -> MaterialTheme.colorScheme.primaryContainer
        }
        val foreground = if (brand == RetailerBrand.OTHER) MaterialTheme.colorScheme.onPrimaryContainer else Color.White
        Surface(
            modifier = Modifier.size(size),
            shape = shape,
            color = background,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    brand.monogram,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = foreground,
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
