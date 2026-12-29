package app.koshelek.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/** Crisp 24dp vector icons replacing Unicode fallback glyphs across OEM Android builds. */
object KoshelekIcons {
    val Wallet: ImageVector by lazy {
        vector("Wallet") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(21f, 18f)
                verticalLineTo(19f)
                curveTo(21f, 20.1f, 20.1f, 21f, 19f, 21f)
                horizontalLineTo(5f)
                curveTo(3.89f, 21f, 3f, 20.1f, 3f, 19f)
                verticalLineTo(5f)
                curveTo(3f, 3.9f, 3.89f, 3f, 5f, 3f)
                horizontalLineTo(19f)
                curveTo(20.1f, 3f, 21f, 3.9f, 21f, 5f)
                verticalLineTo(6f)
                horizontalLineTo(12f)
                curveTo(10.89f, 6f, 10f, 6.9f, 10f, 8f)
                verticalLineTo(16f)
                curveTo(10f, 17.1f, 10.89f, 18f, 12f, 18f)
                horizontalLineTo(21f)
                close()
                moveTo(12f, 16f)
                horizontalLineTo(22f)
                verticalLineTo(8f)
                horizontalLineTo(12f)
                verticalLineTo(16f)
                close()
                moveTo(16f, 13.5f)
                curveTo(15.17f, 13.5f, 14.5f, 12.83f, 14.5f, 12f)
                curveTo(14.5f, 11.17f, 15.17f, 10.5f, 16f, 10.5f)
                curveTo(16.83f, 10.5f, 17.5f, 11.17f, 17.5f, 12f)
                curveTo(17.5f, 12.83f, 16.83f, 13.5f, 16f, 13.5f)
                close()
            }
        }
    }

    val Settings: ImageVector by lazy {
        vector("Settings") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 15f)
                curveTo(13.66f, 15f, 15f, 13.66f, 15f, 12f)
                curveTo(15f, 10.34f, 13.66f, 9f, 12f, 9f)
                curveTo(10.34f, 9f, 9f, 10.34f, 9f, 12f)
                curveTo(9f, 13.66f, 10.34f, 15f, 12f, 15f)
                close()
                moveTo(19.4f, 15f)
                lineTo(21f, 16.2f)
                lineTo(19.5f, 18.8f)
                lineTo(17.6f, 18.1f)
                lineTo(15.9f, 19.1f)
                lineTo(15.5f, 21f)
                horizontalLineTo(12.5f)
                horizontalLineTo(8.5f)
                lineTo(8.1f, 19.1f)
                lineTo(6.4f, 18.1f)
                lineTo(4.5f, 18.8f)
                lineTo(3f, 16.2f)
                lineTo(4.6f, 15f)
                lineTo(4.6f, 12f)
                lineTo(4.6f, 9f)
                lineTo(3f, 7.8f)
                lineTo(4.5f, 5.2f)
                lineTo(6.4f, 5.9f)
                lineTo(8.1f, 4.9f)
                lineTo(8.5f, 3f)
                horizontalLineTo(15.5f)
                lineTo(15.9f, 4.9f)
                lineTo(17.6f, 5.9f)
                lineTo(19.5f, 5.2f)
                lineTo(21f, 7.8f)
                lineTo(19.4f, 9f)
                lineTo(19.4f, 12f)
                close()
            }
        }
    }

    val Add: ImageVector by lazy {
        vector("Add") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(12f, 5f); verticalLineTo(19f)
                moveTo(5f, 12f); horizontalLineTo(19f)
            }
        }
    }

    val ArrowBack: ImageVector by lazy {
        vector("ArrowBack") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(19f, 12f); horizontalLineTo(5f)
                moveTo(12f, 19f); lineTo(5f, 12f); lineTo(12f, 5f)
            }
        }
    }

    val Close: ImageVector by lazy {
        vector("Close") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(6f, 6f); lineTo(18f, 18f)
                moveTo(18f, 6f); lineTo(6f, 18f)
            }
        }
    }

    val Search: ImageVector by lazy {
        vector("Search") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(11f, 18f)
                curveTo(14.87f, 18f, 18f, 14.87f, 18f, 11f)
                curveTo(18f, 7.13f, 14.87f, 4f, 11f, 4f)
                curveTo(7.13f, 4f, 4f, 7.13f, 4f, 11f)
                curveTo(4f, 14.87f, 7.13f, 18f, 11f, 18f)
                close()
                moveTo(16.2f, 16.2f); lineTo(20.5f, 20.5f)
            }
        }
    }

    val StarFilled: ImageVector by lazy {
        vector("StarFilled") {
            path(fill = SolidColor(Color.Black)) {
                moveTo(12f, 2.5f)
                lineTo(14.9f, 8.6f)
                lineTo(21.5f, 9.5f)
                lineTo(16.7f, 14.2f)
                lineTo(17.9f, 20.8f)
                lineTo(12f, 17.6f)
                lineTo(6.1f, 20.8f)
                lineTo(7.3f, 14.2f)
                lineTo(2.5f, 9.5f)
                lineTo(9.1f, 8.6f)
                close()
            }
        }
    }

    val StarOutline: ImageVector by lazy {
        vector("StarOutline") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 2.8f)
                lineTo(14.8f, 8.6f)
                lineTo(21.2f, 9.5f)
                lineTo(16.6f, 14f)
                lineTo(17.7f, 20.4f)
                lineTo(12f, 17.3f)
                lineTo(6.3f, 20.4f)
                lineTo(7.4f, 14f)
                lineTo(2.8f, 9.5f)
                lineTo(9.2f, 8.6f)
                close()
            }
        }
    }

    val Edit: ImageVector by lazy {
        vector("Edit") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 20f); horizontalLineTo(8.5f); lineTo(19f, 9.5f)
                lineTo(14.5f, 5f); lineTo(4f, 15.5f); close()
                moveTo(13f, 6.5f); lineTo(17.5f, 11f)
            }
        }
    }

    val Delete: ImageVector by lazy {
        vector("Delete") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 7f); horizontalLineTo(20f)
                moveTo(9f, 7f); verticalLineTo(4.5f); horizontalLineTo(15f); verticalLineTo(7f)
                moveTo(6.5f, 7f); lineTo(7.5f, 20f); horizontalLineTo(16.5f); lineTo(17.5f, 7f)
                moveTo(10f, 11f); verticalLineTo(16.5f)
                moveTo(14f, 11f); verticalLineTo(16.5f)
            }
        }
    }

    val ChevronRight: ImageVector by lazy {
        vector("ChevronRight") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 6f); lineTo(15f, 12f); lineTo(9f, 18f)
            }
        }
    }

    val ChevronDown: ImageVector by lazy {
        vector("ChevronDown") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 9f); lineTo(12f, 15f); lineTo(18f, 9f)
            }
        }
    }

    val Grid: ImageVector by lazy {
        vector("Grid") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 4f); horizontalLineTo(10.5f); verticalLineTo(10.5f); horizontalLineTo(4f); close()
                moveTo(13.5f, 4f); horizontalLineTo(20f); verticalLineTo(10.5f); horizontalLineTo(13.5f); close()
                moveTo(4f, 13.5f); horizontalLineTo(10.5f); verticalLineTo(20f); horizontalLineTo(4f); close()
                moveTo(13.5f, 13.5f); horizontalLineTo(20f); verticalLineTo(20f); horizontalLineTo(13.5f); close()
            }
        }
    }

    val ListView: ImageVector by lazy {
        vector("ListView") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(8f, 6f); horizontalLineTo(20f)
                moveTo(8f, 12f); horizontalLineTo(20f)
                moveTo(8f, 18f); horizontalLineTo(20f)
                moveTo(4f, 6f); horizontalLineTo(4.01f)
                moveTo(4f, 12f); horizontalLineTo(4.01f)
                moveTo(4f, 18f); horizontalLineTo(4.01f)
            }
        }
    }

    val Sort: ImageVector by lazy {
        vector("Sort") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
            ) {
                moveTo(4f, 7f); horizontalLineTo(20f)
                moveTo(7f, 12f); horizontalLineTo(17f)
                moveTo(10f, 17f); horizontalLineTo(14f)
            }
        }
    }

    val Copy: ImageVector by lazy {
        vector("Copy") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(9f, 9f); horizontalLineTo(19f); verticalLineTo(20f); horizontalLineTo(9f); close()
                moveTo(5f, 15f); verticalLineTo(4f); horizontalLineTo(15f)
            }
        }
    }

    val Fullscreen: ImageVector by lazy {
        vector("Fullscreen") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 9f); verticalLineTo(4f); horizontalLineTo(9f)
                moveTo(15f, 4f); horizontalLineTo(20f); verticalLineTo(9f)
                moveTo(20f, 15f); verticalLineTo(20f); horizontalLineTo(15f)
                moveTo(9f, 20f); horizontalLineTo(4f); verticalLineTo(15f)
            }
        }
    }

    val Camera: ImageVector by lazy {
        vector("Camera") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 8f); horizontalLineTo(7.5f); lineTo(9f, 5.5f); horizontalLineTo(15f); lineTo(16.5f, 8f)
                horizontalLineTo(20f); verticalLineTo(19f); horizontalLineTo(4f); close()
                moveTo(12f, 16.5f)
                curveTo(13.66f, 16.5f, 15f, 15.16f, 15f, 13.5f)
                curveTo(15f, 11.84f, 13.66f, 10.5f, 12f, 10.5f)
                curveTo(10.34f, 10.5f, 9f, 11.84f, 9f, 13.5f)
                curveTo(9f, 15.16f, 10.34f, 16.5f, 12f, 16.5f)
                close()
            }
        }
    }

    val Gallery: ImageVector by lazy {
        vector("Gallery") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(4f, 5f); horizontalLineTo(20f); verticalLineTo(19f); horizontalLineTo(4f); close()
                moveTo(4f, 16f); lineTo(9f, 11f); lineTo(13f, 15f); lineTo(16f, 12f); lineTo(20f, 16f)
            }
        }
    }

    val PassFile: ImageVector by lazy {
        vector("PassFile") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 3f); horizontalLineTo(14f); lineTo(18f, 7f); verticalLineTo(21f); horizontalLineTo(6f); close()
                moveTo(14f, 3f); verticalLineTo(7f); horizontalLineTo(18f)
                moveTo(9f, 13f); horizontalLineTo(15f)
                moveTo(9f, 16.5f); horizontalLineTo(13f)
            }
        }
    }

    val Torch: ImageVector by lazy {
        vector("Torch") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(13f, 2f); lineTo(5f, 13f); horizontalLineTo(12f); lineTo(11f, 22f); lineTo(19f, 11f); horizontalLineTo(12f); close()
            }
        }
    }

    val Lock: ImageVector by lazy {
        vector("Lock") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(6f, 11f); horizontalLineTo(18f); verticalLineTo(20f); horizontalLineTo(6f); close()
                moveTo(8.5f, 11f); verticalLineTo(8f)
                curveTo(8.5f, 6.07f, 10.07f, 4.5f, 12f, 4.5f)
                curveTo(13.93f, 4.5f, 15.5f, 6.07f, 15.5f, 8f)
                verticalLineTo(11f)
            }
        }
    }

    val Shield: ImageVector by lazy {
        vector("Shield") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3f); lineTo(19f, 6f); verticalLineTo(11.5f)
                curveTo(19f, 15.8f, 16f, 19.3f, 12f, 21f)
                curveTo(8f, 19.3f, 5f, 15.8f, 5f, 11.5f)
                verticalLineTo(6f); close()
                moveTo(9f, 12f); lineTo(11f, 14f); lineTo(15f, 9.5f)
            }
        }
    }

    val Visibility: ImageVector by lazy {
        vector("Visibility") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(2.5f, 12f)
                curveTo(4.8f, 7.5f, 8.2f, 5.5f, 12f, 5.5f)
                curveTo(15.8f, 5.5f, 19.2f, 7.5f, 21.5f, 12f)
                curveTo(19.2f, 16.5f, 15.8f, 18.5f, 12f, 18.5f)
                curveTo(8.2f, 18.5f, 4.8f, 16.5f, 2.5f, 12f)
                close()
                moveTo(12f, 14.5f)
                curveTo(13.38f, 14.5f, 14.5f, 13.38f, 14.5f, 12f)
                curveTo(14.5f, 10.62f, 13.38f, 9.5f, 12f, 9.5f)
                curveTo(10.62f, 9.5f, 9.5f, 10.62f, 9.5f, 12f)
                curveTo(9.5f, 13.38f, 10.62f, 14.5f, 12f, 14.5f)
                close()
            }
        }
    }

    val VisibilityOff: ImageVector by lazy {
        vector("VisibilityOff") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(3f, 3f); lineTo(21f, 21f)
                moveTo(4.2f, 9.5f)
                curveTo(3.5f, 10.3f, 3f, 11.1f, 2.5f, 12f)
                curveTo(4.8f, 16.5f, 8.2f, 18.5f, 12f, 18.5f)
                curveTo(13.5f, 18.5f, 14.9f, 18.2f, 16.2f, 17.5f)
                moveTo(9.5f, 6f)
                curveTo(10.3f, 5.7f, 11.1f, 5.5f, 12f, 5.5f)
                curveTo(15.8f, 5.5f, 19.2f, 7.5f, 21.5f, 12f)
                curveTo(20.8f, 13.4f, 19.9f, 14.6f, 18.9f, 15.6f)
            }
        }
    }

    val OpenExternal: ImageVector by lazy {
        vector("OpenExternal") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(14f, 4f); horizontalLineTo(20f); verticalLineTo(10f)
                moveTo(10f, 14f); lineTo(20f, 4f)
                moveTo(18f, 14f); verticalLineTo(19f); horizontalLineTo(5f); verticalLineTo(6f); horizontalLineTo(10f)
            }
        }
    }

    val Check: ImageVector by lazy {
        vector("Check") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2.2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f)
            }
        }
    }

    val Warning: ImageVector by lazy {
        vector("Warning") {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ) {
                moveTo(12f, 3.5f); lineTo(21f, 19.5f); horizontalLineTo(3f); close()
                moveTo(12f, 9.5f); verticalLineTo(14f)
                moveTo(12f, 16.8f); verticalLineTo(16.9f)
            }
        }
    }

    private inline fun vector(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        ).apply(block).build()
}
