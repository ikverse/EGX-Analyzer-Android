package com.ikverse.egxanalyzer.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * The mark at the top of each hub tile in Settings, since 2026-12-11.
 *
 * Drawn the way the page header's two buttons are (`HeaderGlyph` in `PageHeader.kt`): 2.2-wide
 * round strokes on a 24-unit grid, in the tile's own ink, rather than Material's icons, whose
 * weights and corners belong to a different app. Decorative: the tile's name says the same thing,
 * so nothing here is read aloud.
 */
@Composable
internal fun SettingsGlyph(section: SettingsSection, modifier: Modifier = Modifier) {
    val ink = LocalContentColor.current
    Canvas(modifier.size(SettingsGlyphSize)) {
        val u = size.minDimension / 24f
        val line = Stroke(width = 2.2f * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun p(x: Float, y: Float) = Offset(x * u, y * u)
        fun path(build: Path.() -> Unit) = drawPath(Path().apply(build), ink, style = line)
        fun seg(x1: Float, y1: Float, x2: Float, y2: Float) =
            drawLine(ink, p(x1, y1), p(x2, y2), strokeWidth = line.width, cap = StrokeCap.Round)
        fun box(l: Float, t: Float, r: Float, b: Float, corner: Float) = drawRoundRect(
            ink, topLeft = p(l, t), size = Size((r - l) * u, (b - t) * u),
            cornerRadius = CornerRadius(corner * u), style = line,
        )
        fun rect(l: Float, t: Float, r: Float, b: Float) = Rect(l * u, t * u, r * u, b * u)

        when (section) {
            // A paper plane.
            SettingsSection.TELEGRAM -> {
                path {
                    moveTo(21f * u, 3.5f * u)
                    lineTo(3f * u, 10.5f * u)
                    lineTo(10f * u, 13.5f * u)
                    lineTo(13.5f * u, 20.5f * u)
                    close()
                }
                seg(10f, 13.5f, 21f, 3.5f)
            }
            // A chip, for the AI that reads.
            SettingsSection.ANALYSIS -> {
                box(6f, 6f, 18f, 18f, 2.5f)
                box(9.75f, 9.75f, 14.25f, 14.25f, 1f)
                listOf(9.5f, 14.5f).forEach { at ->
                    seg(at, 2.5f, at, 6f); seg(at, 18f, at, 21.5f)
                    seg(2.5f, at, 6f, at); seg(18f, at, 21.5f, at)
                }
            }
            // A page with a folded corner and two lines of wording.
            SettingsSection.READING_RULES -> {
                path {
                    moveTo(6f * u, 3f * u); lineTo(14f * u, 3f * u); lineTo(19f * u, 8f * u)
                    lineTo(19f * u, 21f * u); lineTo(6f * u, 21f * u); close()
                }
                path { moveTo(14f * u, 3f * u); lineTo(14f * u, 8f * u); lineTo(19f * u, 8f * u) }
                seg(9.5f, 13f, 15.5f, 13f)
                seg(9.5f, 17f, 13.5f, 17f)
            }
            // A speech bubble.
            SettingsSection.ASK_AI -> {
                path {
                    addRoundRect(androidx.compose.ui.geometry.RoundRect(rect(3f, 4f, 21f, 17f), CornerRadius(5f * u)))
                }
                path { moveTo(8.5f * u, 17f * u); lineTo(7.5f * u, 21f * u); lineTo(12.5f * u, 17f * u) }
            }
            // A bell.
            SettingsSection.NOTIFICATIONS -> {
                path {
                    moveTo(6f * u, 17f * u)
                    lineTo(6f * u, 11f * u)
                    arcTo(rect(6f, 5f, 18f, 17f), 180f, 180f, false)
                    lineTo(18f * u, 17f * u)
                }
                seg(4f, 17f, 20f, 17f)
                seg(12f, 3f, 12f, 5f)
                seg(10f, 20.5f, 14f, 20.5f)
            }
            // A price line over its base.
            SettingsSection.GENERAL -> {
                path {
                    moveTo(3f * u, 16f * u); lineTo(9f * u, 10f * u); lineTo(13f * u, 13.5f * u); lineTo(21f * u, 5.5f * u)
                }
                path { moveTo(16f * u, 5.5f * u); lineTo(21f * u, 5.5f * u); lineTo(21f * u, 10.5f * u) }
                seg(3f, 20.5f, 21f, 20.5f)
            }
            // A cloud.
            SettingsSection.DATA -> path {
                moveTo(7f * u, 19f * u)
                lineTo(17f * u, 19f * u)
                arcTo(rect(13f, 11f, 21f, 19f), 90f, -180f, false)
                arcTo(rect(6.5f, 5f, 17.5f, 16f), 0f, -180f, false)
                arcTo(rect(3f, 11f, 11f, 19f), -90f, -180f, false)
                close()
            }
            // An i in a ring.
            SettingsSection.ABOUT -> {
                drawCircle(ink, radius = 9f * u, center = p(12f, 12f), style = line)
                seg(12f, 11f, 12f, 16.5f)
                drawCircle(ink, radius = 1.4f * u, center = p(12f, 7.6f))
            }
        }
    }
}

private val SettingsGlyphSize = 22.dp
