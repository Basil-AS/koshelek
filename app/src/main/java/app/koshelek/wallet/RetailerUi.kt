package app.koshelek.wallet

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.koshelek.R
import app.koshelek.design.KoshelekIcons

/**
 * Preserves all 13 original offline retailer icons untouched.
 * Extended catalog retailers use clean monogram badges in brand accent colors.
 */
@Composable
fun RetailerLogo(
    brand: RetailerBrand,
    size: Dp = 48.dp,
    colorOverride: Long? = null,
) {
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
        else -> null
    }
    val shape = RoundedCornerShape(size * 0.24f)
    if (drawable != null) {
        Image(
            painter = painterResource(drawable),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(shape),
        )
    } else if (brand == RetailerBrand.OTHER) {
        val bg = colorOverride?.let(::Color) ?: MaterialTheme.colorScheme.primaryContainer
        val fg = if (colorOverride != null) {
            if (bg.luminance() > 0.55f) Color(0xFF172B25) else Color.White
        } else {
            MaterialTheme.colorScheme.onPrimaryContainer
        }
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(bg)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = KoshelekIcons.Wallet,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(size * 0.5f),
            )
        }
    } else {
        val bg = Color(colorOverride ?: brand.accentColor)
        val fg = if (bg.luminance() > 0.55f) Color(0xFF172B25) else Color.White
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(bg)
                .clearAndSetSemantics {},
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = brand.monogram,
                color = fg,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * (if (brand.monogram.length > 1) 0.33f else 0.44f)).sp,
            )
        }
    }
}

@Composable
fun RetailerPickerDialog(onSelect: (RetailerBrand) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query) {
        val needle = query.trim()
        if (needle.isEmpty()) RetailerBrand.entries
        else RetailerBrand.entries.filter {
            it == RetailerBrand.OTHER || it.label.contains(needle, ignoreCase = true)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Выберите магазин") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text("Поиск магазина") },
                    leadingIcon = { Icon(KoshelekIcons.Search, contentDescription = null) },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            IconButton(onClick = { query = "" }) {
                                Icon(KoshelekIcons.Close, contentDescription = "Очистить")
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = MaterialTheme.shapes.medium,
                )
                LazyColumn(
                    modifier = Modifier.heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    items(filtered, key = RetailerBrand::id) { brand ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelect(brand) }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            RetailerLogo(brand, 42.dp)
                            Text(brand.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}
