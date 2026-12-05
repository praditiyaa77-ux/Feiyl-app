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
