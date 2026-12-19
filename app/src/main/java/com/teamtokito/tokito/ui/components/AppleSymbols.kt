package com.teamtokito.tokito.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Unified Apple SF-Symbol-inspired icon set:
 * Uniform 24x24dp viewport, 1.8dp stroke weight, rounded caps & joins,
 * and clean geometric proportions for consistent visual rhythm across the entire app.
 */
object AppleSymbols {

    private fun symbol(
        name: String,
        strokeWidth: Float = 1.85f,
        filled: Boolean = false,
        builder: PathBuilder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = if (filled) SolidColor(Color.Black) else null,
            stroke = if (filled) null else SolidColor(Color.Black),
            strokeLineWidth = strokeWidth,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = builder
        )
    }.build()

    private fun multiSymbol(
        name: String,
        block: ImageVector.Builder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply(block).build()

    private fun ImageVector.Builder.strokePath(
        width: Float = 1.85f,
        builder: PathBuilder.() -> Unit
    ) {
        path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = builder
        )
    }

    private fun ImageVector.Builder.fillPath(builder: PathBuilder.() -> Unit) {
        path(fill = SolidColor(Color.Black), pathBuilder = builder)
    }

    // ---- Navigation & Chrome ----

    /** SF `chevron.left` */
    val ChevronLeft: ImageVector by lazy {
        symbol("ChevronLeft", strokeWidth = 2.1f) {
            moveTo(15f, 5.5f)
            lineTo(8.5f, 12f)
            lineTo(15f, 18.5f)
        }
    }

    /** SF `chevron.right` */
    val ChevronRight: ImageVector by lazy {
        symbol("ChevronRight", strokeWidth = 2.0f) {
            moveTo(9.5f, 6.5f)
            lineTo(15f, 12f)
            lineTo(9.5f, 17.5f)
        }
    }

    /** SF `chevron.down` */
    val ChevronDown: ImageVector by lazy {
        symbol("ChevronDown", strokeWidth = 2.0f) {
            moveTo(6.5f, 9.5f)
            lineTo(12f, 15f)
            lineTo(17.5f, 9.5f)
        }
    }

    /** SF `plus` */
    val Plus: ImageVector by lazy {
        symbol("Plus", strokeWidth = 2.0f) {
            moveTo(12f, 5f)
            lineTo(12f, 19f)
            moveTo(5f, 12f)
            lineTo(19f, 12f)
        }
    }

    /** SF `magnifyingglass` */
    val Search: ImageVector by lazy {
        symbol("Search", strokeWidth = 1.9f) {
            moveTo(10.5f, 4.5f)
            arcTo(6f, 6f, 0f, true, true, 10.49f, 4.5f)
            moveTo(15f, 15f)
            lineTo(19.5f, 19.5f)
        }
    }

    /** SF `xmark.circle.fill` */
    val ClearCircle: ImageVector by lazy {
        multiSymbol("ClearCircle") {
            fillPath {
                moveTo(12f, 3f)
                arcTo(9f, 9f, 0f, true, true, 11.99f, 3f)
                close()
            }
            path(
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.8f,
                strokeLineCap = StrokeCap.Round
            ) {
                moveTo(9.2f, 9.2f)
                lineTo(14.8f, 14.8f)
                moveTo(14.8f, 9.2f)
                lineTo(9.2f, 14.8f)
            }
        }
    }

    /** SF `arrow.up` */
    val ArrowUp: ImageVector by lazy {
        symbol("ArrowUp", strokeWidth = 2.15f) {
            moveTo(12f, 18.5f)
            lineTo(12f, 5.5f)
            moveTo(6.5f, 11f)
            lineTo(12f, 5.5f)
            lineTo(17.5f, 11f)
        }
    }

    /** SF `checkmark` */
    val Checkmark: ImageVector by lazy {
        symbol("Checkmark", strokeWidth = 2.2f) {
            moveTo(5.5f, 12.5f)
            lineTo(10f, 17f)
            lineTo(18.5f, 7.5f)
        }
    }

    /** SF `ellipsis` */
    val Ellipsis: ImageVector by lazy {
        multiSymbol("Ellipsis") {
            fillPath {
                moveTo(6.5f, 12f)
                arcTo(1.4f, 1.4f, 0f, true, true, 6.49f, 12f)
                close()
                moveTo(12f, 12f)
                arcTo(1.4f, 1.4f, 0f, true, true, 11.99f, 12f)
                close()
                moveTo(17.5f, 12f)
                arcTo(1.4f, 1.4f, 0f, true, true, 17.49f, 12f)
                close()
            }
        }
    }

    /** SF `gearshape` */
    val Gear: ImageVector by lazy {
        multiSymbol("Gear") {
            strokePath(1.8f) {
                moveTo(12f, 8.8f)
                arcTo(3.2f, 3.2f, 0f, true, true, 11.99f, 8.8f)
                moveTo(19.4f, 15f)
                lineTo(20.6f, 13.5f)
                lineTo(20.6f, 10.5f)
                lineTo(19.4f, 9f)
                lineTo(17.5f, 8.7f)
                lineTo(16.7f, 6.9f)
                lineTo(17.6f, 5.1f)
                lineTo(15.5f, 3.4f)
                lineTo(13.8f, 4.4f)
                lineTo(12f, 4.1f)
                lineTo(10.2f, 4.4f)
                lineTo(8.5f, 3.4f)
                lineTo(6.4f, 5.1f)
                lineTo(7.3f, 6.9f)
                lineTo(6.5f, 8.7f)
                lineTo(4.6f, 9f)
                lineTo(3.4f, 10.5f)
                lineTo(3.4f, 13.5f)
                lineTo(4.6f, 15f)
                lineTo(6.5f, 15.3f)
                lineTo(7.3f, 17.1f)
                lineTo(6.4f, 18.9f)
                lineTo(8.5f, 20.6f)
                lineTo(10.2f, 19.6f)
                lineTo(12f, 19.9f)
                lineTo(13.8f, 19.6f)
                lineTo(15.5f, 20.6f)
                lineTo(17.6f, 18.9f)
                lineTo(16.7f, 17.1f)
                lineTo(17.5f, 15.3f)
                close()
            }
        }
    }

    // ---- Tab Bar Icons (Outline + Active Filled) ----

    /** SF `calendar` (Today) */
    val Calendar: ImageVector by lazy {
        multiSymbol("Calendar") {
            strokePath(1.8f) {
                moveTo(5.5f, 5f)
                lineTo(18.5f, 5f)
                arcTo(2f, 2f, 0f, false, true, 20.5f, 7f)
                lineTo(20.5f, 18.5f)
                arcTo(2f, 2f, 0f, false, true, 18.5f, 20.5f)
                lineTo(5.5f, 20.5f)
                arcTo(2f, 2f, 0f, false, true, 3.5f, 18.5f)
                lineTo(3.5f, 7f)
                arcTo(2f, 2f, 0f, false, true, 5.5f, 5f)
                close()
                moveTo(3.5f, 9.5f)
                lineTo(20.5f, 9.5f)
                moveTo(8f, 3.5f)
                lineTo(8f, 6f)
                moveTo(16f, 3.5f)
                lineTo(16f, 6f)
            }
        }
    }

    /** SF `calendar` filled with subtle indicator */
    val CalendarFill: ImageVector by lazy {
        multiSymbol("CalendarFill") {
            fillPath {
                moveTo(5.5f, 5.2f)
                lineTo(18.5f, 5.2f)
                arcTo(2.2f, 2.2f, 0f, false, true, 20.7f, 7.4f)
                lineTo(20.7f, 9.2f)
                lineTo(3.3f, 9.2f)
                lineTo(3.3f, 7.4f)
                arcTo(2.2f, 2.2f, 0f, false, true, 5.5f, 5.2f)
                close()
            }
            strokePath(1.85f) {
                moveTo(5.5f, 5.2f)
                lineTo(18.5f, 5.2f)
                arcTo(2.2f, 2.2f, 0f, false, true, 20.7f, 7.4f)
                lineTo(20.7f, 18.5f)
                arcTo(2.2f, 2.2f, 0f, false, true, 18.5f, 20.7f)
                lineTo(5.5f, 20.7f)
                arcTo(2.2f, 2.2f, 0f, false, true, 3.3f, 18.5f)
                lineTo(3.3f, 7.4f)
                arcTo(2.2f, 2.2f, 0f, false, true, 5.5f, 5.2f)
                close()
                moveTo(8f, 3.5f)
                lineTo(8f, 6f)
                moveTo(16f, 3.5f)
                lineTo(16f, 6f)
            }
            fillPath {
                moveTo(8.5f, 13.8f)
                arcTo(1.2f, 1.2f, 0f, true, true, 8.49f, 13.8f)
                close()
                moveTo(12f, 13.8f)
                arcTo(1.2f, 1.2f, 0f, true, true, 11.99f, 13.8f)
                close()
            }
        }
    }

    /** SF `bubble.left` (Ask) */
    val ChatBubble: ImageVector by lazy {
        symbol("ChatBubble", strokeWidth = 1.85f) {
            moveTo(6f, 4.5f)
            lineTo(18f, 4.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 20.5f, 7f)
            lineTo(20.5f, 14.5f)
            arcTo(2.5f, 2.5f, 0f, false, true, 18f, 17f)
            lineTo(9.2f, 17f)
            lineTo(5.2f, 20.2f)
            lineTo(5.2f, 17f)
            arcTo(2.5f, 2.5f, 0f, false, true, 3.5f, 14.5f)
            lineTo(3.5f, 7f)
            arcTo(2.5f, 2.5f, 0f, false, true, 6f, 4.5f)
            close()
        }
    }

    /** SF `bubble.left.fill` */
    val ChatBubbleFill: ImageVector by lazy {
        symbol("ChatBubbleFill", filled = true) {
            moveTo(6f, 4.2f)
            lineTo(18f, 4.2f)
            arcTo(2.8f, 2.8f, 0f, false, true, 20.8f, 7f)
            lineTo(20.8f, 14.5f)
            arcTo(2.8f, 2.8f, 0f, false, true, 18f, 17.3f)
            lineTo(9.4f, 17.3f)
            lineTo(5f, 20.6f)
            lineTo(5f, 17.2f)
            arcTo(2.8f, 2.8f, 0f, false, true, 3.2f, 14.5f)
            lineTo(3.2f, 7f)
            arcTo(2.8f, 2.8f, 0f, false, true, 6f, 4.2f)
            close()
        }
    }

    /** SF `square.stack.3d.up` (Library) */
    val Stack: ImageVector by lazy {
        multiSymbol("Stack") {
            strokePath(1.8f) {
                moveTo(12f, 4f)
                lineTo(20f, 8f)
                lineTo(12f, 12f)
                lineTo(4f, 8f)
                close()
                moveTo(4f, 12f)
                lineTo(12f, 16f)
                lineTo(20f, 12f)
                moveTo(4f, 16f)
                lineTo(12f, 20f)
                lineTo(20f, 16f)
            }
        }
    }

    /** SF `square.stack.3d.up.fill` */
    val StackFill: ImageVector by lazy {
        multiSymbol("StackFill") {
            fillPath {
                moveTo(12f, 3.8f)
                lineTo(20.4f, 8f)
                lineTo(12f, 12.2f)
                lineTo(3.6f, 8f)
                close()
            }
            strokePath(1.9f) {
                moveTo(4f, 12.2f)
                lineTo(12f, 16.2f)
                lineTo(20f, 12.2f)
                moveTo(4f, 16.2f)
                lineTo(12f, 20.2f)
                lineTo(20f, 16.2f)
            }
        }
    }

    /** SF `mic.fill` */
    val Mic: ImageVector by lazy {
        multiSymbol("Mic") {
            fillPath {
                moveTo(12f, 3f)
                arcTo(2.8f, 2.8f, 0f, false, true, 14.8f, 5.8f)
                lineTo(14.8f, 11.2f)
                arcTo(2.8f, 2.8f, 0f, false, true, 9.2f, 11.2f)
                lineTo(9.2f, 5.8f)
                arcTo(2.8f, 2.8f, 0f, false, true, 12f, 3f)
                close()
            }
            strokePath(1.85f) {
                moveTo(6.8f, 11.2f)
                arcTo(5.2f, 5.2f, 0f, false, false, 17.2f, 11.2f)
                moveTo(12f, 16.4f)
                lineTo(12f, 20.5f)
                moveTo(9f, 20.5f)
                lineTo(15f, 20.5f)
            }
        }
    }

    // ---- Feature & Settings Symbols ----

    /** SF `bell` */
    val Bell: ImageVector by lazy {
        symbol("Bell", strokeWidth = 1.85f) {
            moveTo(6.5f, 15.5f)
            lineTo(6.5f, 10.5f)
            arcTo(5.5f, 5.5f, 0f, false, true, 17.5f, 10.5f)
            lineTo(17.5f, 15.5f)
            lineTo(19.2f, 17.5f)
            lineTo(4.8f, 17.5f)
            close()
            moveTo(10f, 19.5f)
            arcTo(2.2f, 2.2f, 0f, false, false, 14f, 19.5f)
        }
    }

    /** SF `clock.arrow.circlepath` */
    val History: ImageVector by lazy {
        symbol("History", strokeWidth = 1.85f) {
            moveTo(4.5f, 9f)
            arcTo(8f, 8f, 0f, true, true, 4.5f, 15f)
            moveTo(4.2f, 5.2f)
            lineTo(4.2f, 9.2f)
            lineTo(8.2f, 9.2f)
            moveTo(12f, 7.8f)
            lineTo(12f, 12.2f)
            lineTo(15f, 14f)
        }
    }

    /** SF `checkmark.circle` */
    val CheckCircle: ImageVector by lazy {
        symbol("CheckCircle", strokeWidth = 1.85f) {
            moveTo(12f, 3.5f)
            arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
            moveTo(8.2f, 12.3f)
            lineTo(10.8f, 14.8f)
            lineTo(15.8f, 9.5f)
        }
    }

    /** SF `tray` */
    val Tray: ImageVector by lazy {
        symbol("Tray", strokeWidth = 1.85f) {
            moveTo(5f, 5f)
            lineTo(19f, 5f)
            lineTo(20.5f, 13.5f)
            lineTo(20.5f, 18f)
            arcTo(1.5f, 1.5f, 0f, false, true, 19f, 19.5f)
            lineTo(5f, 19.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 3.5f, 18f)
            lineTo(3.5f, 13.5f)
            close()
            moveTo(3.5f, 13.5f)
            lineTo(8.5f, 13.5f)
            lineTo(9.8f, 15.8f)
            lineTo(14.2f, 15.8f)
            lineTo(15.5f, 13.5f)
            lineTo(20.5f, 13.5f)
        }
    }

    /** SF `bookmark` / saved facts */
    val Bookmark: ImageVector by lazy {
        symbol("Bookmark", strokeWidth = 1.85f) {
            moveTo(6.5f, 4.5f)
            lineTo(17.5f, 4.5f)
            arcTo(1.5f, 1.5f, 0f, false, true, 19f, 6f)
            lineTo(19f, 20f)
            lineTo(12f, 15.2f)
            lineTo(5f, 20f)
            lineTo(5f, 6f)
            arcTo(1.5f, 1.5f, 0f, false, true, 6.5f, 4.5f)
            close()
        }
    }

    /** SF `person` */
    val Person: ImageVector by lazy {
        symbol("Person", strokeWidth = 1.85f) {
            moveTo(15.2f, 8.2f)
            arcTo(3.2f, 3.2f, 0f, true, true, 8.8f, 8.2f)
            arcTo(3.2f, 3.2f, 0f, true, true, 15.2f, 8.2f)
            close()
            moveTo(5.2f, 19.2f)
            arcTo(6.8f, 5.2f, 0f, false, true, 18.8f, 19.2f)
        }
    }

    /** SF `person.text.rectangle` */
    val PersonCard: ImageVector by lazy {
        symbol("PersonCard", strokeWidth = 1.85f) {
            moveTo(4.5f, 5.5f)
            lineTo(19.5f, 5.5f)
            arcTo(2f, 2f, 0f, false, true, 21.5f, 7.5f)
            lineTo(21.5f, 16.5f)
            arcTo(2f, 2f, 0f, false, true, 19.5f, 18.5f)
            lineTo(4.5f, 18.5f)
            arcTo(2f, 2f, 0f, false, true, 2.5f, 16.5f)
            lineTo(2.5f, 7.5f)
            arcTo(2f, 2f, 0f, false, true, 4.5f, 5.5f)
            close()
            moveTo(8.2f, 9.5f)
            arcTo(1.6f, 1.6f, 0f, true, true, 8.19f, 9.5f)
            moveTo(5.8f, 15.2f)
            arcTo(2.6f, 2.2f, 0f, false, true, 10.6f, 15.2f)
            moveTo(13.8f, 10f)
            lineTo(18.5f, 10f)
            moveTo(13.8f, 14f)
            lineTo(17.5f, 14f)
        }
    }

    /** SF `icloud` */
    val Cloud: ImageVector by lazy {
        symbol("Cloud", strokeWidth = 1.85f) {
            moveTo(7.2f, 18.2f)
            lineTo(17.2f, 18.2f)
            arcTo(3.6f, 3.6f, 0f, false, false, 17.8f, 11.1f)
            arcTo(4.8f, 4.8f, 0f, false, false, 8.4f, 9.8f)
            arcTo(3.8f, 3.8f, 0f, false, false, 7.2f, 18.2f)
            close()
        }
    }

    /** SF `circle.lefthalf.filled` / Appearance */
    val Appearance: ImageVector by lazy {
        multiSymbol("Appearance") {
            strokePath(1.85f) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
            }
            fillPath {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, false, false, 12f, 20.5f)
                close()
            }
        }
    }

    /** SF `cpu` */
    val Cpu: ImageVector by lazy {
        symbol("Cpu", strokeWidth = 1.8f) {
            moveTo(7f, 6f)
            lineTo(17f, 6f)
            arcTo(1f, 1f, 0f, false, true, 18f, 7f)
            lineTo(18f, 17f)
            arcTo(1f, 1f, 0f, false, true, 17f, 18f)
            lineTo(7f, 18f)
            arcTo(1f, 1f, 0f, false, true, 6f, 17f)
            lineTo(6f, 7f)
            arcTo(1f, 1f, 0f, false, true, 7f, 6f)
            close()
            moveTo(9.5f, 9.5f)
            lineTo(14.5f, 9.5f)
            lineTo(14.5f, 14.5f)
            lineTo(9.5f, 14.5f)
            close()
            moveTo(9.5f, 3.2f); lineTo(9.5f, 6f)
            moveTo(14.5f, 3.2f); lineTo(14.5f, 6f)
            moveTo(9.5f, 18f); lineTo(9.5f, 20.8f)
            moveTo(14.5f, 18f); lineTo(14.5f, 20.8f)
            moveTo(3.2f, 9.5f); lineTo(6f, 9.5f)
            moveTo(3.2f, 14.5f); lineTo(6f, 14.5f)
            moveTo(18f, 9.5f); lineTo(20.8f, 9.5f)
            moveTo(18f, 14.5f); lineTo(20.8f, 14.5f)
        }
    }

    /** SF `lock` */
    val Lock: ImageVector by lazy {
        symbol("Lock", strokeWidth = 1.85f) {
            moveTo(6.5f, 10.5f)
            lineTo(17.5f, 10.5f)
            arcTo(1.8f, 1.8f, 0f, false, true, 19.3f, 12.3f)
            lineTo(19.3f, 18.7f)
            arcTo(1.8f, 1.8f, 0f, false, true, 17.5f, 20.5f)
            lineTo(6.5f, 20.5f)
            arcTo(1.8f, 1.8f, 0f, false, true, 4.7f, 18.7f)
            lineTo(4.7f, 12.3f)
            arcTo(1.8f, 1.8f, 0f, false, true, 6.5f, 10.5f)
            close()
            moveTo(8.5f, 10.5f)
            lineTo(8.5f, 7.5f)
            arcTo(3.5f, 3.5f, 0f, false, true, 15.5f, 7.5f)
            lineTo(15.5f, 10.5f)
        }
    }

    /** SF `shield` */
    val Shield: ImageVector by lazy {
        symbol("Shield", strokeWidth = 1.85f) {
            moveTo(12f, 3.5f)
            lineTo(19f, 6.2f)
            lineTo(19f, 11.8f)
            curveTo(19f, 16.2f, 15.8f, 19.3f, 12f, 20.6f)
            curveTo(8.2f, 19.3f, 5f, 16.2f, 5f, 11.8f)
            lineTo(5f, 6.2f)
            close()
        }
    }

    /** SF `globe` */
    val Globe: ImageVector by lazy {
        symbol("Globe", strokeWidth = 1.8f) {
            moveTo(12f, 3.5f)
            arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
            moveTo(3.8f, 12f)
            lineTo(20.2f, 12f)
            moveTo(12f, 3.5f)
            curveTo(15f, 6.2f, 15f, 17.8f, 12f, 20.5f)
            moveTo(12f, 3.5f)
            curveTo(9f, 6.2f, 9f, 17.8f, 12f, 20.5f)
        }
    }

    /** SF `waveform` */
    val Waveform: ImageVector by lazy {
        symbol("Waveform", strokeWidth = 1.95f) {
            moveTo(4f, 10.5f); lineTo(4f, 13.5f)
            moveTo(8f, 7f); lineTo(8f, 17f)
            moveTo(12f, 4.5f); lineTo(12f, 19.5f)
            moveTo(16f, 7.5f); lineTo(16f, 16.5f)
            moveTo(20f, 10.5f); lineTo(20f, 13.5f)
        }
    }

    /** SF `alarm` */
    val Alarm: ImageVector by lazy {
        symbol("Alarm", strokeWidth = 1.85f) {
            moveTo(12f, 5.5f)
            arcTo(7.5f, 7.5f, 0f, true, true, 11.99f, 5.5f)
            moveTo(12f, 9f)
            lineTo(12f, 13f)
            lineTo(14.8f, 14.5f)
            moveTo(4.5f, 6f)
            lineTo(7f, 3.8f)
            moveTo(19.5f, 6f)
            lineTo(17f, 3.8f)
        }
    }

    /** SF `arrow.up.right.square` */
    val OpenExternal: ImageVector by lazy {
        symbol("OpenExternal", strokeWidth = 1.85f) {
            moveTo(14f, 4.5f)
            lineTo(19.5f, 4.5f)
            lineTo(19.5f, 10f)
            moveTo(19.5f, 4.5f)
            lineTo(11.5f, 12.5f)
            moveTo(10.5f, 5.5f)
            lineTo(6.5f, 5.5f)
            arcTo(2f, 2f, 0f, false, false, 4.5f, 7.5f)
            lineTo(4.5f, 17.5f)
            arcTo(2f, 2f, 0f, false, false, 6.5f, 19.5f)
            lineTo(16.5f, 19.5f)
            arcTo(2f, 2f, 0f, false, false, 18.5f, 17.5f)
            lineTo(18.5f, 13.5f)
        }
    }

    /** SF `flashlight.on.fill` / `bolt` */
    val Bolt: ImageVector by lazy {
        symbol("Bolt", strokeWidth = 1.85f) {
            moveTo(13.2f, 3.5f)
            lineTo(6.5f, 13f)
            lineTo(11.8f, 13f)
            lineTo(10.8f, 20.5f)
            lineTo(17.5f, 11f)
            lineTo(12.2f, 11f)
            close()
        }
    }

    /** SF `camera` */
    val Camera: ImageVector by lazy {
        symbol("Camera", strokeWidth = 1.85f) {
            moveTo(4.5f, 7.5f)
            lineTo(8f, 7.5f)
            lineTo(9.5f, 5.5f)
            lineTo(14.5f, 5.5f)
            lineTo(16f, 7.5f)
            lineTo(19.5f, 7.5f)
            arcTo(2f, 2f, 0f, false, true, 21.5f, 9.5f)
            lineTo(21.5f, 17.5f)
            arcTo(2f, 2f, 0f, false, true, 19.5f, 19.5f)
            lineTo(4.5f, 19.5f)
            arcTo(2f, 2f, 0f, false, true, 2.5f, 17.5f)
            lineTo(2.5f, 9.5f)
            arcTo(2f, 2f, 0f, false, true, 4.5f, 7.5f)
            close()
            moveTo(12f, 10f)
            arcTo(3.2f, 3.2f, 0f, true, true, 11.99f, 10f)
        }
    }

    /** SF `video` */
    val Video: ImageVector by lazy {
        symbol("Video", strokeWidth = 1.85f) {
            moveTo(4.5f, 7f)
            lineTo(14f, 7f)
            arcTo(2f, 2f, 0f, false, true, 16f, 9f)
            lineTo(16f, 15f)
            arcTo(2f, 2f, 0f, false, true, 14f, 17f)
            lineTo(4.5f, 17f)
            arcTo(2f, 2f, 0f, false, true, 2.5f, 15f)
            lineTo(2.5f, 9f)
            arcTo(2f, 2f, 0f, false, true, 4.5f, 7f)
            close()
            moveTo(16f, 10.5f)
            lineTo(21.2f, 7.5f)
            lineTo(21.2f, 16.5f)
            lineTo(16f, 13.5f)
        }
    }

    /** SF `trash` */
    val Trash: ImageVector by lazy {
        symbol("Trash", strokeWidth = 1.85f) {
            moveTo(4.5f, 6.5f)
            lineTo(19.5f, 6.5f)
            moveTo(9f, 6.5f)
            lineTo(9.8f, 4.2f)
            lineTo(14.2f, 4.2f)
            lineTo(15f, 6.5f)
            moveTo(6.8f, 6.5f)
            lineTo(7.6f, 18.8f)
            arcTo(1.5f, 1.5f, 0f, false, false, 9.1f, 20.2f)
            lineTo(14.9f, 20.2f)
            arcTo(1.5f, 1.5f, 0f, false, false, 16.4f, 18.8f)
            lineTo(17.2f, 6.5f)
        }
    }

    /** SF `speaker.wave.2` */
    val Speaker: ImageVector by lazy {
        symbol("Speaker", strokeWidth = 1.85f) {
            moveTo(4.5f, 9.5f)
            lineTo(8f, 9.5f)
            lineTo(12.5f, 5.5f)
            lineTo(12.5f, 18.5f)
            lineTo(8f, 14.5f)
            lineTo(4.5f, 14.5f)
            close()
            moveTo(15.8f, 9.2f)
            arcTo(4f, 4f, 0f, false, true, 15.8f, 14.8f)
            moveTo(18.5f, 7f)
            arcTo(7f, 7f, 0f, false, true, 18.5f, 17f)
        }
    }

    /** SF `info.circle` */
    val InfoCircle: ImageVector by lazy {
        multiSymbol("InfoCircle") {
            strokePath(1.85f) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                moveTo(12f, 11.2f)
                lineTo(12f, 16f)
            }
            fillPath {
                moveTo(12f, 7.6f)
                arcTo(1f, 1f, 0f, true, true, 11.99f, 7.6f)
                close()
            }
        }
    }

    /** SF `exclamationmark.circle` */
    val ExclamationCircle: ImageVector by lazy {
        multiSymbol("ExclamationCircle") {
            strokePath(1.85f) {
                moveTo(12f, 3.5f)
                arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
                moveTo(12f, 8f)
                lineTo(12f, 13f)
            }
            fillPath {
                moveTo(12f, 16f)
                arcTo(1f, 1f, 0f, true, true, 11.99f, 16f)
                close()
            }
        }
    }

    /** SF `arrow.uturn.left` / Reply */
    val Reply: ImageVector by lazy {
        symbol("Reply", strokeWidth = 1.9f) {
            moveTo(9f, 8f)
            lineTo(4.5f, 12f)
            lineTo(9f, 16f)
            moveTo(4.5f, 12f)
            lineTo(14.5f, 12f)
            arcTo(5f, 5f, 0f, false, true, 19.5f, 17f)
            lineTo(19.5f, 18.5f)
        }
    }

    /** SF `paperplane` / Send */
    val Paperplane: ImageVector by lazy {
        symbol("Paperplane", strokeWidth = 1.85f) {
            moveTo(20.5f, 3.5f)
            lineTo(3.8f, 10.5f)
            lineTo(10.5f, 13.5f)
            lineTo(13.5f, 20.2f)
            close()
            moveTo(20.5f, 3.5f)
            lineTo(10.5f, 13.5f)
        }
    }

    /** SF `arrow.right` */
    val ArrowRight: ImageVector by lazy {
        symbol("ArrowRight", strokeWidth = 2.0f) {
            moveTo(5f, 12f); lineTo(19f, 12f)
            moveTo(13.5f, 6.5f); lineTo(19f, 12f); lineTo(13.5f, 17.5f)
        }
    }

    /** SF `envelope` */
    val Envelope: ImageVector by lazy {
        symbol("Envelope") {
            moveTo(4f, 6.5f); lineTo(20f, 6.5f)
            quadTo(21f, 6.5f, 21f, 7.5f); lineTo(21f, 16.5f)
            quadTo(21f, 17.5f, 20f, 17.5f); lineTo(4f, 17.5f)
            quadTo(3f, 17.5f, 3f, 16.5f); lineTo(3f, 7.5f)
            quadTo(3f, 6.5f, 4f, 6.5f)
            moveTo(3.5f, 7.2f); lineTo(12f, 13.2f); lineTo(20.5f, 7.2f)
        }
    }

    /** SF `eye` */
    val Eye: ImageVector by lazy {
        multiSymbol("Eye") {
            strokePath {
                moveTo(2.5f, 12f)
                quadTo(12f, 4.5f, 21.5f, 12f)
                quadTo(12f, 19.5f, 2.5f, 12f)
                close()
            }
            strokePath {
                moveTo(15f, 12f)
                arcTo(3f, 3f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9f, 12f)
                arcTo(3f, 3f, 0f, isMoreThanHalf = true, isPositiveArc = true, 15f, 12f)
            }
        }
    }

    /** SF `eye.slash` */
    val EyeSlash: ImageVector by lazy {
        multiSymbol("EyeSlash") {
            strokePath {
                moveTo(2.5f, 12f)
                quadTo(12f, 4.5f, 21.5f, 12f)
                quadTo(12f, 19.5f, 2.5f, 12f)
                close()
            }
            strokePath {
                moveTo(4f, 4f); lineTo(20f, 20f)
            }
        }
    }

    /** SF `key` */
    val Key: ImageVector by lazy {
        symbol("Key") {
            moveTo(11f, 11.5f)
            arcTo(3.8f, 3.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.4f, 11.5f)
            arcTo(3.8f, 3.8f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11f, 11.5f)
            moveTo(11f, 11.5f); lineTo(20.5f, 11.5f)
            moveTo(17.5f, 11.5f); lineTo(17.5f, 15f)
            moveTo(20.5f, 11.5f); lineTo(20.5f, 14.5f)
        }
    }

    /** SF `creditcard` */
    val CreditCard: ImageVector by lazy {
        symbol("CreditCard") {
            moveTo(4f, 5.5f); lineTo(20f, 5.5f)
            quadTo(21.5f, 5.5f, 21.5f, 7f); lineTo(21.5f, 17f)
            quadTo(21.5f, 18.5f, 20f, 18.5f); lineTo(4f, 18.5f)
            quadTo(2.5f, 18.5f, 2.5f, 17f); lineTo(2.5f, 7f)
            quadTo(2.5f, 5.5f, 4f, 5.5f)
            moveTo(2.5f, 9.5f); lineTo(21.5f, 9.5f)
            moveTo(5.5f, 14.5f); lineTo(9.5f, 14.5f)
        }
    }

    /** SF `doc.text` */
    val DocText: ImageVector by lazy {
        symbol("DocText") {
            moveTo(6.5f, 3.5f); lineTo(14f, 3.5f); lineTo(18.5f, 8f); lineTo(18.5f, 19.5f)
            quadTo(18.5f, 20.5f, 17.5f, 20.5f); lineTo(6.5f, 20.5f)
            quadTo(5.5f, 20.5f, 5.5f, 19.5f); lineTo(5.5f, 4.5f)
            quadTo(5.5f, 3.5f, 6.5f, 3.5f)
            moveTo(14f, 3.5f); lineTo(14f, 8f); lineTo(18.5f, 8f)
            moveTo(8.5f, 12f); lineTo(15.5f, 12f)
            moveTo(8.5f, 15.5f); lineTo(13.5f, 15.5f)
        }
    }

    /** SF `doc.viewfinder` */
    val DocViewfinder: ImageVector by lazy {
        symbol("DocViewfinder") {
            moveTo(4f, 7.5f); lineTo(4f, 5f); quadTo(4f, 4f, 5f, 4f); lineTo(7.5f, 4f)
            moveTo(16.5f, 4f); lineTo(19f, 4f); quadTo(20f, 4f, 20f, 5f); lineTo(20f, 7.5f)
            moveTo(20f, 16.5f); lineTo(20f, 19f); quadTo(20f, 20f, 19f, 20f); lineTo(16.5f, 20f)
            moveTo(7.5f, 20f); lineTo(5f, 20f); quadTo(4f, 20f, 4f, 19f); lineTo(4f, 16.5f)
            moveTo(8.5f, 9.5f); lineTo(15.5f, 9.5f)
            moveTo(8.5f, 12.5f); lineTo(15.5f, 12.5f)
            moveTo(8.5f, 15.5f); lineTo(12.5f, 15.5f)
        }
    }

    /** SF `photo` */
    val Photo: ImageVector by lazy {
        symbol("Photo") {
            moveTo(4.5f, 4.5f); lineTo(19.5f, 4.5f)
            quadTo(20.5f, 4.5f, 20.5f, 5.5f); lineTo(20.5f, 18.5f)
            quadTo(20.5f, 19.5f, 19.5f, 19.5f); lineTo(4.5f, 19.5f)
            quadTo(3.5f, 19.5f, 3.5f, 18.5f); lineTo(3.5f, 5.5f)
            quadTo(3.5f, 4.5f, 4.5f, 4.5f)
            moveTo(4f, 16.5f); lineTo(9f, 11.5f); lineTo(13f, 15.5f); lineTo(16f, 12.5f); lineTo(20f, 16.5f)
            moveTo(9.5f, 9f)
            arcTo(1.2f, 1.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 7.1f, 9f)
            arcTo(1.2f, 1.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.5f, 9f)
        }
    }

    /** SF `building.columns` */
    val BuildingColumns: ImageVector by lazy {
        symbol("BuildingColumns") {
            moveTo(3.5f, 8.5f); lineTo(12f, 3.8f); lineTo(20.5f, 8.5f); close()
            moveTo(5.5f, 11f); lineTo(5.5f, 17f)
            moveTo(9.8f, 11f); lineTo(9.8f, 17f)
            moveTo(14.2f, 11f); lineTo(14.2f, 17f)
            moveTo(18.5f, 11f); lineTo(18.5f, 17f)
            moveTo(3.5f, 19.5f); lineTo(20.5f, 19.5f)
        }
    }

    /** SF `wifi` */
    val Wifi: ImageVector by lazy {
        multiSymbol("Wifi") {
            strokePath {
                moveTo(3.5f, 9.5f); quadTo(12f, 3f, 20.5f, 9.5f)
                moveTo(6.5f, 12.8f); quadTo(12f, 8.3f, 17.5f, 12.8f)
                moveTo(9.5f, 16f); quadTo(12f, 13.8f, 14.5f, 16f)
            }
            fillPath {
                moveTo(13.2f, 19f)
                arcTo(1.2f, 1.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 10.8f, 19f)
                arcTo(1.2f, 1.2f, 0f, isMoreThanHalf = true, isPositiveArc = true, 13.2f, 19f)
            }
        }
    }

    /** SF `clock` */
    val Clock: ImageVector by lazy {
        symbol("Clock") {
            moveTo(20.5f, 12f)
            arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 3.5f, 12f)
            arcTo(8.5f, 8.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 20.5f, 12f)
            moveTo(12f, 7.2f); lineTo(12f, 12f); lineTo(15.5f, 14f)
        }
    }

    /** SF `icloud.and.arrow.up` */
    val CloudUpload: ImageVector by lazy {
        symbol("CloudUpload") {
            moveTo(7.5f, 16.5f); lineTo(6f, 16.5f)
            quadTo(3f, 16.5f, 3f, 13.5f); quadTo(3f, 10.8f, 5.8f, 10.4f)
            quadTo(6.5f, 6f, 11.5f, 6f); quadTo(15.8f, 6f, 17.2f, 9.6f)
            quadTo(21f, 9.8f, 21f, 13.2f); quadTo(21f, 16.5f, 17.8f, 16.5f); lineTo(16.5f, 16.5f)
            moveTo(12f, 19.5f); lineTo(12f, 11.5f)
            moveTo(9.2f, 14.2f); lineTo(12f, 11.5f); lineTo(14.8f, 14.2f)
        }
    }

    /** SF `icloud.and.arrow.down` */
    val CloudDownload: ImageVector by lazy {
        symbol("CloudDownload") {
            moveTo(7.5f, 15.5f); lineTo(6f, 15.5f)
            quadTo(3f, 15.5f, 3f, 12.5f); quadTo(3f, 9.8f, 5.8f, 9.4f)
            quadTo(6.5f, 5f, 11.5f, 5f); quadTo(15.8f, 5f, 17.2f, 8.6f)
            quadTo(21f, 8.8f, 21f, 12.2f); quadTo(21f, 15.5f, 17.8f, 15.5f); lineTo(16.5f, 15.5f)
            moveTo(12f, 11.5f); lineTo(12f, 19.5f)
            moveTo(9.2f, 16.8f); lineTo(12f, 19.5f); lineTo(14.8f, 16.8f)
        }
    }

    /** SF `doc.on.doc` / Copy */
    val Copy: ImageVector by lazy {
        symbol("Copy") {
            moveTo(8.5f, 7.5f); lineTo(17.5f, 7.5f); lineTo(17.5f, 20f); lineTo(8.5f, 20f); close()
            moveTo(6.5f, 16.5f); lineTo(6.5f, 4.5f); lineTo(15f, 4.5f)
        }
    }

    /** SF `stop.fill` */
    val StopFill: ImageVector by lazy {
        symbol("StopFill", filled = true) {
            moveTo(6.5f, 6.5f); lineTo(17.5f, 6.5f); lineTo(17.5f, 17.5f); lineTo(6.5f, 17.5f); close()
        }
    }

    /** SF `pause.fill` */
    val Pause: ImageVector by lazy {
        symbol("Pause", filled = true) {
            moveTo(7f, 5.5f); lineTo(10.3f, 5.5f); lineTo(10.3f, 18.5f); lineTo(7f, 18.5f); close()
            moveTo(13.7f, 5.5f); lineTo(17f, 5.5f); lineTo(17f, 18.5f); lineTo(13.7f, 18.5f); close()
        }
    }

    /** SF `sparkles` */
    val Sparkles: ImageVector by lazy {
        symbol("Sparkles") {
            moveTo(12f, 3f); lineTo(13.8f, 9.2f); lineTo(20f, 11f); lineTo(13.8f, 12.8f); lineTo(12f, 19f)
            lineTo(10.2f, 12.8f); lineTo(4f, 11f); lineTo(10.2f, 9.2f); close()
            moveTo(18f, 4f); lineTo(18.6f, 5.4f); lineTo(20f, 6f); lineTo(18.6f, 6.6f); lineTo(18f, 8f)
            lineTo(17.4f, 6.6f); lineTo(16f, 6f); lineTo(17.4f, 5.4f); close()
        }
    }

    /** SF `exclamationmark.triangle` */
    val Warning: ImageVector by lazy {
        multiSymbol("Warning") {
            strokePath {
                moveTo(12f, 4f); lineTo(20.5f, 19f); lineTo(3.5f, 19f); close()
                moveTo(12f, 9.8f); lineTo(12f, 13.8f)
            }
            fillPath {
                moveTo(13f, 16.5f)
                arcTo(1f, 1f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11f, 16.5f)
                arcTo(1f, 1f, 0f, isMoreThanHalf = true, isPositiveArc = true, 13f, 16.5f)
            }
        }
    }

    /** SF `arrow.counterclockwise` */
    val ArrowCounterClockwise: ImageVector by lazy {
        symbol("ArrowCounterClockwise") {
            moveTo(5f, 10f); lineTo(5f, 5.5f); moveTo(5f, 10f); lineTo(9.5f, 10f)
            moveTo(5.5f, 9.5f); arcTo(7.5f, 7.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 5f, 14.5f)
        }
    }

    /** SF `play.fill` */
    val PlayFill: ImageVector by lazy {
        symbol("PlayFill", filled = true) {
            moveTo(7.5f, 5.5f); lineTo(18.5f, 12f); lineTo(7.5f, 18.5f); close()
        }
    }

    /** SF `internaldrive` */
    val Storage: ImageVector by lazy {
        symbol("Storage") {
            moveTo(4f, 6.5f); lineTo(20f, 6.5f)
            quadTo(21f, 6.5f, 21f, 7.5f); lineTo(21f, 16.5f)
            quadTo(21f, 17.5f, 20f, 17.5f); lineTo(4f, 17.5f)
            quadTo(3f, 17.5f, 3f, 16.5f); lineTo(3f, 7.5f)
            quadTo(3f, 6.5f, 4f, 6.5f)
            moveTo(3f, 13.5f); lineTo(21f, 13.5f)
            moveTo(16.5f, 15.5f); lineTo(18f, 15.5f)
        }
    }

    /** SF `touchid` / Biometric */
    val TouchId: ImageVector by lazy {
        symbol("TouchId") {
            moveTo(6.5f, 16.5f); quadTo(6f, 12f, 6.5f, 9.5f); quadTo(7.5f, 5f, 12f, 5f); quadTo(16.5f, 5f, 17.5f, 9.5f); quadTo(18f, 12f, 17.5f, 16.5f)
            moveTo(9.5f, 18.5f); quadTo(9f, 13.5f, 9.5f, 10.5f); quadTo(10f, 8f, 12f, 8f); quadTo(14f, 8f, 14.5f, 10.5f); quadTo(15f, 13.5f, 14.5f, 18.5f)
            moveTo(12f, 11f); lineTo(12f, 19f)
        }
    }

    /** SF `figure.stand` / Accessibility */
    val Accessibility: ImageVector by lazy {
        multiSymbol("Accessibility") {
            fillPath {
                moveTo(13.5f, 5.2f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 10.5f, 5.2f)
                arcTo(1.5f, 1.5f, 0f, isMoreThanHalf = true, isPositiveArc = true, 13.5f, 5.2f)
            }
            strokePath {
                moveTo(5.5f, 9f); lineTo(18.5f, 9f)
                moveTo(12f, 9f); lineTo(12f, 14f)
                moveTo(12f, 14f); lineTo(9f, 20f)
                moveTo(12f, 14f); lineTo(15f, 20f)
            }
        }
    }

    /** SF `nosign` / Block */
    val Block: ImageVector by lazy {
        symbol("Block") {
            moveTo(12f, 3.5f)
            arcTo(8.5f, 8.5f, 0f, true, true, 11.99f, 3.5f)
            moveTo(6.2f, 6.2f); lineTo(17.8f, 17.8f)
        }
    }

    /** SF `square.2.layers.3d` / Layers */
    val Layers: ImageVector by lazy {
        symbol("Layers") {
            moveTo(12f, 4.5f); lineTo(20f, 9f); lineTo(12f, 13.5f); lineTo(4f, 9f); close()
            moveTo(4f, 14.5f); lineTo(12f, 19f); lineTo(20f, 14.5f)
        }
    }

    /** SF `textformat` / Typography */
    val TextFormat: ImageVector by lazy {
        symbol("TextFormat") {
            moveTo(4.5f, 18f); lineTo(8.5f, 6.5f); lineTo(12.5f, 18f)
            moveTo(5.8f, 14.2f); lineTo(11.2f, 14.2f)
            moveTo(15.2f, 11.5f); quadTo(17.2f, 10.5f, 18.8f, 12f); lineTo(18.8f, 18f)
            moveTo(18.8f, 14.5f); quadTo(15f, 14.2f, 15f, 16.5f); quadTo(15f, 18.2f, 18.8f, 17.5f)
        }
    }

    /** SF `dock.rectangle` */
    val DockBottom: ImageVector by lazy {
        symbol("DockBottom") {
            moveTo(5f, 4.5f); lineTo(19f, 4.5f)
            arcTo(2f, 2f, 0f, false, true, 21f, 6.5f); lineTo(21f, 17.5f)
            arcTo(2f, 2f, 0f, false, true, 19f, 19.5f); lineTo(5f, 19.5f)
            arcTo(2f, 2f, 0f, false, true, 3f, 17.5f); lineTo(3f, 6.5f)
            arcTo(2f, 2f, 0f, false, true, 5f, 4.5f); close()
            moveTo(6.5f, 16f); lineTo(17.5f, 16f)
        }
    }

    /** SF `checkmark.shield` */
    val ShieldCheck: ImageVector by lazy {
        symbol("ShieldCheck") {
            moveTo(12f, 3.5f); lineTo(19f, 6.2f); lineTo(19f, 11.8f)
            curveTo(19f, 16.2f, 15.8f, 19.3f, 12f, 20.6f)
            curveTo(8.2f, 19.3f, 5f, 16.2f, 5f, 11.8f); lineTo(5f, 6.2f); close()
            moveTo(9f, 12.2f); lineTo(11.2f, 14.4f); lineTo(15.4f, 9.8f)
        }
    }

    /** SF `exclamationmark.shield` */
    val ShieldAlert: ImageVector by lazy {
        multiSymbol("ShieldAlert") {
            strokePath {
                moveTo(12f, 3.5f); lineTo(19f, 6.2f); lineTo(19f, 11.8f)
                curveTo(19f, 16.2f, 15.8f, 19.3f, 12f, 20.6f)
                curveTo(8.2f, 19.3f, 5f, 16.2f, 5f, 11.8f); lineTo(5f, 6.2f); close()
                moveTo(12f, 8.2f); lineTo(12f, 12.6f)
            }
            fillPath {
                moveTo(13f, 15.5f)
                arcTo(1f, 1f, 0f, isMoreThanHalf = true, isPositiveArc = true, 11f, 15.5f)
                arcTo(1f, 1f, 0f, isMoreThanHalf = true, isPositiveArc = true, 13f, 15.5f)
            }
        }
    }

    /** SF `qrcode.viewfinder` */
    val QrCode: ImageVector by lazy {
        multiSymbol("QrCode") {
            // Smooth Apple SF curved viewfinder corner brackets
            strokePath(width = 1.9f) {
                moveTo(3.5f, 8.2f); lineTo(3.5f, 5.7f); quadTo(3.5f, 3.5f, 5.7f, 3.5f); lineTo(8.2f, 3.5f)
                moveTo(15.8f, 3.5f); lineTo(18.3f, 3.5f); quadTo(20.5f, 3.5f, 20.5f, 5.7f); lineTo(20.5f, 8.2f)
                moveTo(20.5f, 15.8f); lineTo(20.5f, 18.3f); quadTo(20.5f, 20.5f, 18.3f, 20.5f); lineTo(15.8f, 20.5f)
                moveTo(8.2f, 20.5f); lineTo(5.7f, 20.5f); quadTo(3.5f, 20.5f, 3.5f, 18.3f); lineTo(3.5f, 15.8f)
            }
            // Three crisp QR corner finder markers
            strokePath(width = 1.45f) {
                fun finderBox(left: Float, top: Float, right: Float, bottom: Float, r: Float = 0.5f) {
                    moveTo(left + r, top)
                    lineTo(right - r, top); quadTo(right, top, right, top + r)
                    lineTo(right, bottom - r); quadTo(right, bottom, right - r, bottom)
                    lineTo(left + r, bottom); quadTo(left, bottom, left, bottom - r)
                    lineTo(left, top + r); quadTo(left, top, left + r, top)
                    close()
                }
                finderBox(7.2f, 7.2f, 10.4f, 10.4f)
                finderBox(13.6f, 7.2f, 16.8f, 10.4f)
                finderBox(7.2f, 13.6f, 10.4f, 16.8f)
            }
            // Bottom-right QR data blocks
            fillPath {
                fun dot(left: Float, top: Float, right: Float, bottom: Float, r: Float = 0.35f) {
                    moveTo(left + r, top)
                    lineTo(right - r, top); quadTo(right, top, right, top + r)
                    lineTo(right, bottom - r); quadTo(right, bottom, right - r, bottom)
                    lineTo(left + r, bottom); quadTo(left, bottom, left, bottom - r)
                    lineTo(left, top + r); quadTo(left, top, left + r, top)
                    close()
                }
                dot(12.9f, 12.9f, 14.55f, 14.55f)
                dot(15.85f, 12.9f, 17.5f, 14.55f)
                dot(14.35f, 14.35f, 16.05f, 16.05f)
                dot(12.9f, 15.85f, 14.55f, 17.5f)
                dot(15.85f, 15.85f, 17.5f, 17.5f)
            }
        }
    }

    /** SF `arrow.down` */
    val ArrowDown: ImageVector by lazy {
        symbol("ArrowDown", strokeWidth = 2.0f) {
            moveTo(12f, 5f); lineTo(12f, 19f)
            moveTo(6f, 13f); lineTo(12f, 19f); lineTo(18f, 13f)
        }
    }

    private fun thumb(name: String, down: Boolean, filled: Boolean): ImageVector {
        // Drawn thumb-up; thumb-down mirrors every y around the middle of the 24 dp box.
        fun y(v: Float) = if (down) 24f - v else v
        return symbol(name, strokeWidth = 1.85f, filled = filled) {
            moveTo(3f, y(10f)); lineTo(7f, y(10f)); lineTo(7f, y(20f)); lineTo(3f, y(20f)); close()
            moveTo(7f, y(10f)); lineTo(11f, y(3f))
            curveTo(12.6f, y(3f), 14f, y(4.2f), 13.6f, y(6f))
            lineTo(13f, y(10f)); lineTo(18.5f, y(10f))
            curveTo(19.8f, y(10f), 20.8f, y(11.2f), 20.5f, y(12.5f))
            lineTo(19.2f, y(18.5f))
            curveTo(19f, y(19.4f), 18.2f, y(20f), 17.3f, y(20f))
            lineTo(7f, y(20f))
        }
    }

    /** SF `hand.thumbsup` / `.fill` */
    val ThumbUp: ImageVector by lazy { thumb("ThumbUp", down = false, filled = false) }
    val ThumbUpFill: ImageVector by lazy { thumb("ThumbUpFill", down = false, filled = true) }
    val ThumbDown: ImageVector by lazy { thumb("ThumbDown", down = true, filled = false) }
    val ThumbDownFill: ImageVector by lazy { thumb("ThumbDownFill", down = true, filled = true) }
}
