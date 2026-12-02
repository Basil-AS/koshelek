package app.koshelek.design

import androidx.compose.ui.graphics.Color

/** Brand tokens are deliberately fixed; retailer logos never determine app chrome. */
object KoshelekPalette {
    object Light {
        val background = Color(0xFFF1F2EC)
        val surface = Color(0xFFFAF9F4)
        val surfaceRaised = Color(0xFFFFFEFA)
        val primary = Color(0xFF17634F)
        val onPrimary = Color(0xFFFFFFFF)
        val primaryContainer = Color(0xFFDCECE3)
        val onPrimaryContainer = Color(0xFF173B2F)
        val onSurface = Color(0xFF172B25)
        val onSurfaceVariant = Color(0xFF65756D)
        val outline = Color(0xFFD9E0D9)
        val secondary = Color(0xFFB36B3B)
        val error = Color(0xFF9D4942)
    }

    object Dark {
        val background = Color(0xFF101915)
        val surface = Color(0xFF18221C)
        val surfaceRaised = Color(0xFF202C24)
        val primary = Color(0xFFB8D487)
        val onPrimary = Color(0xFF17241B)
        val primaryContainer = Color(0xFF2A3B2E)
        val onPrimaryContainer = Color(0xFFE0EBD5)
        val onSurface = Color(0xFFECF0E9)
        val onSurfaceVariant = Color(0xFFA1ADA4)
        val outline = Color(0xFF344139)
        val secondary = Color(0xFFF0A471)
        val error = Color(0xFFF0A49A)
    }

    object Freshness {
        val current = Color(0xFF2E765E)
        val outdated = Color(0xFF9A5D35)
        val unknown = Color(0xFF66736B)
        const val currentLabel = "Актуально"
        const val outdatedLabel = "Нужно обновить"
        const val unknownLabel = "Свежесть неизвестна"
    }
}

object KoshelekDimensions {
    const val minimumTouchTargetDp = 48
}
