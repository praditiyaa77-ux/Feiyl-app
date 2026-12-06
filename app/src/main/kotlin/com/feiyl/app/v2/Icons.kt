package com.feiyl.app.v2

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Ikon FUNGSIONAL buatan sendiri (ImageVector). Tidak ada emoji Unicode di sini.
 * Artwork emoji ada di Emoji.kt, sengaja dipisah supaya keduanya tidak saling mengganggu.
 */
object FeiylIcons {
    private fun build(name: String, block: ImageVector.Builder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply(block).build()

    private val ink = SolidColor(Color.Black) // warna asli diganti tint di Icon()

    private fun ImageVector.Builder.fillPath(d: String) {
        addPath(PathParser().parsePathString(d).toNodes(), fill = ink)
    }

    /** Segel bergelombang 8 lekuk, halus di ujung (mirip badge verified Telegram). */
    private fun seal(b: PathBuilder) {
        val n = 16
        fun x(i: Int): Float {
            val k = ((i % n) + n) % n
            val r = if (k % 2 == 0) 11.5f else 9.4f
            return 12f + r * cos(2 * PI * k / n - PI / 2).toFloat()
        }
        fun y(i: Int): Float {
            val k = ((i % n) + n) % n
            val r = if (k % 2 == 0) 11.5f else 9.4f
            return 12f + r * sin(2 * PI * k / n - PI / 2).toFloat()
        }
        b.moveTo((x(-1) + x(0)) / 2, (y(-1) + y(0)) / 2)
        for (i in 0 until n) b.quadTo(x(i), y(i), (x(i) + x(i + 1)) / 2, (y(i) + y(i + 1)) / 2)
        b.close()
    }

    /** Centang biru. Warna sudah tetap (jangan di-tint): pakai Image(), bukan Icon(). */
    val Verified: ImageVector by lazy {
        build("verified") {
            path(
                fill = Brush.linearGradient(
                    listOf(Color(0xFF5BC0FF), Color(0xFF2B7FEF)),
                    start = Offset(3f, 2f), end = Offset(21f, 22f)
                )
            ) { seal(this) }
            path(
                fill = null, stroke = SolidColor(Color.White), strokeLineWidth = 2.1f,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(7.7f, 12.4f)
                lineTo(10.6f, 15.3f)
                lineTo(16.5f, 9.1f)
            }
        }
    }

    val Pin: ImageVector by lazy {
        build("pin") {
            fillPath(
                "M16,9V4h1c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H7C6.45,2 6,2.45 6,3s0.45,1 1,1h1v5" +
                    "c0,1.66 -1.34,3 -3,3v2h5.97v7l1,1l1,-1v-7H19v-2c-1.66,0 -3,-1.34 -3,-3z"
            )
        }
    }

    /** Pin dicoret, untuk "Lepas pin". */
    val PinOff: ImageVector by lazy {
        build("pin_off") {
            fillPath(
                "M16,9V4h1c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1H7C6.45,2 6,2.45 6,3s0.45,1 1,1h1v5" +
                    "c0,1.66 -1.34,3 -3,3v2h5.97v7l1,1l1,-1v-7H19v-2c-1.66,0 -3,-1.34 -3,-3z"
            )
            path(
                fill = null, stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round
            ) {
                moveTo(3.5f, 3.5f)
                lineTo(20.5f, 20.5f)
            }
        }
    }

    val Attach: ImageVector by lazy {
        build("attach") {
            fillPath(
                "M16.5,6v11.5c0,2.21 -1.79,4 -4,4s-4,-1.79 -4,-4V5c0,-1.38 1.12,-2.5 2.5,-2.5" +
                    "s2.5,1.12 2.5,2.5v10.5c0,0.55 -0.45,1 -1,1s-1,-0.45 -1,-1V6H10v9.5c0,1.38 1.12,2.5 2.5,2.5" +
                    "s2.5,-1.12 2.5,-2.5V5c0,-2.21 -1.79,-4 -4,-4S7,2.79 7,5v12.5c0,3.04 2.46,5.5 5.5,5.5" +
                    "s5.5,-2.46 5.5,-5.5V6h-1.5z"
            )
        }
    }

    val EmojiFace: ImageVector by lazy {
        build("emoji_face") {
            path(fill = null, stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 2.5f)
                curveTo(6.75f, 2.5f, 2.5f, 6.75f, 2.5f, 12f)
                curveTo(2.5f, 17.25f, 6.75f, 21.5f, 12f, 21.5f)
                curveTo(17.25f, 21.5f, 21.5f, 17.25f, 21.5f, 12f)
                curveTo(21.5f, 6.75f, 17.25f, 2.5f, 12f, 2.5f)
                moveTo(8.5f, 9.5f); lineTo(8.5f, 9.6f)
                moveTo(15.5f, 9.5f); lineTo(15.5f, 9.6f)
                moveTo(8f, 14f); curveTo(9f, 15.5f, 10.3f, 16.2f, 12f, 16.2f)
                curveTo(13.7f, 16.2f, 15f, 15.5f, 16f, 14f)
            }
        }
    }


    // Navigasi dan aksi dasar: vector paths (bukan glyph/emoji font).
    val Back: ImageVector by lazy { build("back") { path(fill = null, stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) { moveTo(19f, 12f); lineTo(5f, 12f); moveTo(11f, 18f); lineTo(5f, 12f); lineTo(11f, 6f) } } }
    val Search: ImageVector by lazy { build("search") { path(fill = null, stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) { moveTo(10.8f, 3.5f); curveTo(6.77f, 3.5f, 3.5f, 6.77f, 3.5f, 10.8f); curveTo(3.5f, 14.83f, 6.77f, 18.1f, 10.8f, 18.1f); curveTo(14.83f, 18.1f, 18.1f, 14.83f, 18.1f, 10.8f); curveTo(18.1f, 6.77f, 14.83f, 3.5f, 10.8f, 3.5f); moveTo(16.2f, 16.2f); lineTo(21f, 21f) } } }
    val Chats: ImageVector by lazy { build("chats") { fillPath("M3,4.5C3,3.67 3.67,3 4.5,3h15c.83,0 1.5,.67 1.5,1.5v10c0,.83-.67,1.5-1.5,1.5H9l-5,4v-4.5c-.62-.25-1-.8-1-1.5z") } }
    val Contacts: ImageVector by lazy { build("contacts") { fillPath("M12,12c2.21,0 4,-1.79 4,-4s-1.79,-4-4,-4-4,1.79-4,4 1.79,4 4,4zM4,20c0-3.31 3.58-5 8-5s8,1.69 8,5v1H4z") } }
    val Settings: ImageVector by lazy { build("settings") { path(fill = null, stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) { moveTo(12f, 8f); curveTo(9.79f, 8f, 8f, 9.79f, 8f, 12f); curveTo(8f, 14.21f, 9.79f, 16f, 12f, 16f); curveTo(14.21f, 16f, 16f, 14.21f, 16f, 12f); curveTo(16f, 9.79f, 14.21f, 8f, 12f, 8f); moveTo(12f, 2.5f); lineTo(13.3f, 4.5f); lineTo(15.6f, 5.1f); lineTo(17.6f, 4.1f); lineTo(19.9f, 6.4f); lineTo(18.9f, 8.4f); lineTo(19.5f, 10.7f); lineTo(21.5f, 12f); lineTo(19.5f, 13.3f); lineTo(18.9f, 15.6f); lineTo(19.9f, 17.6f); lineTo(17.6f, 19.9f); lineTo(15.6f, 18.9f); lineTo(13.3f, 19.5f); lineTo(12f, 21.5f); lineTo(10.7f, 19.5f); lineTo(8.4f, 18.9f); lineTo(6.4f, 19.9f); lineTo(4.1f, 17.6f); lineTo(5.1f, 15.6f); lineTo(4.5f, 13.3f); lineTo(2.5f, 12f); lineTo(4.5f, 10.7f); lineTo(5.1f, 8.4f); lineTo(4.1f, 6.4f); lineTo(6.4f, 4.1f); lineTo(8.4f, 5.1f); lineTo(10.7f, 4.5f); close() } } }
    val Profile: ImageVector by lazy { build("profile") { path(fill = null, stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round) { moveTo(12f, 12f); curveTo(14.49f, 12f, 16.5f, 9.99f, 16.5f, 7.5f); curveTo(16.5f, 5.01f, 14.49f, 3f, 12f, 3f); curveTo(9.51f, 3f, 7.5f, 5.01f, 7.5f, 7.5f); curveTo(7.5f, 9.99f, 9.51f, 12f, 12f, 12f); moveTo(4f, 21f); curveTo(4f, 16.86f, 7.58f, 14f, 12f, 14f); curveTo(16.42f, 14f, 20f, 16.86f, 20f, 21f) } } }
    val Add: ImageVector by lazy { build("add") { path(fill = null, stroke = ink, strokeLineWidth = 2f, strokeLineCap = StrokeCap.Round) { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) } } }
    val Warning: ImageVector by lazy { build("warning") { path(fill = null, stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) { moveTo(10.27f, 3.9f); curveTo(11.04f, 2.57f, 12.96f, 2.57f, 13.73f, 3.9f); lineTo(21f, 16.5f); curveTo(21.77f, 17.83f, 20.81f, 19.5f, 19.27f, 19.5f); lineTo(4.73f, 19.5f); curveTo(3.19f, 19.5f, 2.23f, 17.83f, 3f, 16.5f); close(); moveTo(12f, 8f); lineTo(12f, 13f); moveTo(12f, 16.5f); lineTo(12f, 16.6f) } } }
    val Author: ImageVector by lazy { build("author") { path(fill = null, stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) { moveTo(12f, 20f); lineTo(20f, 12f); curveTo(21.1f, 10.9f, 21.1f, 9.1f, 20f, 8f); lineTo(16f, 4f); curveTo(14.9f, 2.9f, 13.1f, 2.9f, 12f, 4f); lineTo(4f, 12f); lineTo(3f, 21f); close(); moveTo(10f, 6f); lineTo(18f, 14f); moveTo(3.5f, 17.5f); lineTo(6.5f, 20.5f) } } }


    val Compose: ImageVector by lazy {
        build("compose") {
            path(fill = null, stroke = ink, strokeLineWidth = 1.8f, strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round) {
                moveTo(12f, 20f); lineTo(20f, 20f)
                moveTo(16.5f, 3.5f); curveTo(17.33f, 2.67f, 18.67f, 2.67f, 19.5f, 3.5f)
                curveTo(20.33f, 4.33f, 20.33f, 5.67f, 19.5f, 6.5f)
                lineTo(8f, 18f); lineTo(4f, 19f); lineTo(5f, 15f); close()
            }
        }
    }

    val Mic: ImageVector by lazy {
        build("mic") {
            fillPath(
                "M12,14c1.66,0 3,-1.34 3,-3V5c0,-1.66 -1.34,-3 -3,-3S9,3.34 9,5v6c0,1.66 1.34,3 3,3z" +
                    "M17.3,11c0,3 -2.54,5.1 -5.3,5.1S6.7,14 6.7,11H5c0,3.41 2.72,6.23 6,6.72V21h2v-3.28" +
                    "c3.28,-0.48 6,-3.3 6,-6.72h-1.7z"
            )
        }
    }
}
