package com.feiyl.app.v2

import android.content.Context
import android.graphics.Typeface as AndroidTypeface
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import coil.compose.AsyncImage

/**
 * ARTWORK emoji = Fluent Emoji 3D dari Microsoft (MIT), dibundel LOKAL di APK
 * (folder assets/openmoji, diisi oleh tools/fetch-fluent-emoji.sh saat build). Tidak ada gambar emoji
 * yang diambil dari internet/VPS. Teks emoji asli tetap disimpan apa adanya di Firestore; yang
 * diganti hanya cara menggambarnya di layar. Terpisah dari ikon fungsional di Icons.kt.
 *
 * Kalau aset belum dibundel, atau satu emoji tidak ada di Fluent Emoji, otomatis dipakai emoji sistem.
 */
object Emoji {
    class Part(val text: String, val hex: String?)

    private const val DIR = "openmoji"
    private var index: Map<String, String> = emptyMap()
    private var tried = false
    private var appleFontTried = false
    private var appleFontFamily: FontFamily? = null

    /** Font opsional dari pemilik build. Tidak ada font/desain Apple yang dibundel oleh source ini. */
    fun loadOptionalAppleFont(context: Context): FontFamily? {
        if (appleFontTried) return appleFontFamily
        appleFontTried = true
        appleFontFamily = try {
            val typeface = AndroidTypeface.createFromAsset(context.applicationContext.assets, "fonts/AppleColorEmoji.ttf")
            FontFamily(typeface)
        } catch (_: Exception) {
            null
        }
        return appleFontFamily
    }

    /** true setelah daftar aset Fluent Emoji terbaca dan tidak kosong. */
    var ready by mutableStateOf(false)
        private set

    /** Baca daftar nama file aset sekali saja (di thread terpisah), lalu simpan sebagai peta kode -> nama file. */
    fun init(context: Context) {
        if (tried) return
        tried = true
        val assets = context.applicationContext.assets
        Thread {
            val map = HashMap<String, String>()
            try {
                assets.list(DIR)?.forEach { name ->
                    if (name.endsWith(".png", ignoreCase = true)) {
                        // Nama file Fluent berbasis kode Unicode; samakan formatnya
                        val key = name.dropLast(4).lowercase().split('-').filter { it != "fe0f" }
                            .joinToString("-") { it.trimStart('0').ifEmpty { "0" } }
                        map.putIfAbsent(key, name)
                    }
                }
            } catch (_: Exception) {
            }
            Handler(Looper.getMainLooper()).post {
                index = map
                ready = map.isNotEmpty()
            }
        }.start()
    }

    /** Nama file aset untuk satu emoji; kalau varian skin tone tidak ada, pakai versi dasar. null = pakai emoji sistem. */
    fun fileFor(hex: String): String? {
        index[hex]?.let { return it }
        val plain = hex.split('-').filter { (it.toIntOrNull(16) ?: 0) !in 0x1F3FB..0x1F3FF }.joinToString("-")
        return index[plain]
    }

    // ---- pemotong teks -> potongan teks biasa + emoji ----

    private val defaultPresentation = listOf(
        0x231A..0x231B, 0x23E9..0x23EC, 0x23F0..0x23F0, 0x23F3..0x23F3, 0x25FD..0x25FE, 0x2614..0x2615,
        0x2648..0x2653, 0x267F..0x267F, 0x2693..0x2693, 0x26A1..0x26A1, 0x26AA..0x26AB, 0x26BD..0x26BE,
        0x26C4..0x26C5, 0x26CE..0x26CE, 0x26D4..0x26D4, 0x26EA..0x26EA, 0x26F2..0x26F3, 0x26F5..0x26F5,
        0x26FA..0x26FA, 0x26FD..0x26FD, 0x2705..0x2705, 0x270A..0x270B, 0x2728..0x2728, 0x274C..0x274C,
        0x274E..0x274E, 0x2753..0x2755, 0x2757..0x2757, 0x2795..0x2797, 0x27B0..0x27B0, 0x27BF..0x27BF,
        0x2B1B..0x2B1C, 0x2B50..0x2B50, 0x2B55..0x2B55
    )
    private val textDefault = listOf(
        0x00A9..0x00A9, 0x00AE..0x00AE, 0x203C..0x203C, 0x2049..0x2049, 0x2122..0x2122, 0x2139..0x2139,
        0x2194..0x21AA, 0x231A..0x23FF, 0x24C2..0x24C2, 0x25AA..0x25FE, 0x2600..0x27BF, 0x2934..0x2935,
        0x2B05..0x2B55, 0x3030..0x3030, 0x303D..0x303D, 0x3297..0x3299
    )

    private fun isZwj(cp: Int) = cp == 0x200D
    private fun isVs16(cp: Int) = cp == 0xFE0F
    private fun isSkin(cp: Int) = cp in 0x1F3FB..0x1F3FF
    private fun isRegional(cp: Int) = cp in 0x1F1E6..0x1F1FF
    private fun isTag(cp: Int) = cp in 0xE0020..0xE007F
    private fun isKeycapBase(cp: Int) = cp == '#'.code || cp == '*'.code || cp in '0'.code..'9'.code

    private fun startsEmoji(cp: Int, next: Int): Boolean = when {
        cp in 0x1F000..0x1FAFF -> true
        defaultPresentation.any { cp in it } -> true
        textDefault.any { cp in it } -> isVs16(next)
        else -> false
    }

    /** null = teks tidak berisi emoji. Kode emoji: code point huruf kecil dipisah "-", FE0F dibuang. */
    fun split(text: String): List<Part>? {
        if (text.none { it.code >= 0x00A9 }) return null
        val cps = text.codePoints().toArray()
        val parts = ArrayList<Part>()
        val plain = StringBuilder()
        var emojiCount = 0
        var i = 0
        fun at(k: Int) = if (k in cps.indices) cps[k] else -1

        fun flushPlain() {
            if (plain.isNotEmpty()) {
                parts.add(Part(plain.toString(), null))
                plain.setLength(0)
            }
        }

        while (i < cps.size) {
            val cp = cps[i]
            var end = -1
            if (isKeycapBase(cp) && (at(i + 1) == 0x20E3 || (isVs16(at(i + 1)) && at(i + 2) == 0x20E3))) {
                end = if (at(i + 1) == 0x20E3) i + 2 else i + 3
            } else if (isRegional(cp) && isRegional(at(i + 1))) {
                end = i + 2
            } else if (startsEmoji(cp, at(i + 1))) {
                var j = i + 1
                while (true) {
                    val c = at(j)
                    if (isVs16(c) || isSkin(c) || isTag(c)) j++
                    else if (isZwj(c) && at(j + 1) != -1 && startsEmoji(at(j + 1), at(j + 2))) j += 2
                    else break
                }
                end = j
            }
            if (end == -1) {
                plain.appendCodePoint(cp)
                i++
            } else {
                flushPlain()
                val raw = StringBuilder()
                val hex = ArrayList<String>()
                for (k in i until end) {
                    raw.appendCodePoint(cps[k])
                    if (!isVs16(cps[k])) hex.add(Integer.toHexString(cps[k]))
                }
                parts.add(Part(raw.toString(), hex.joinToString("-")))
                emojiCount++
                i = end
            }
        }
        flushPlain()
        return if (emojiCount == 0) null else parts
    }
}

@Composable
private fun EmojiGlyph(file: String?, native: String, appleFont: FontFamily?) {
    if (appleFont != null) {
        Text(
            native, modifier = Modifier.fillMaxSize(), textAlign = TextAlign.Center,
            style = LocalTextStyle.current.copy(fontFamily = appleFont)
        )
    } else if (file != null) {
        var failed by remember(file) { mutableStateOf(false) }
        if (failed) Text(native)
        else AsyncImage(
            model = "file:///android_asset/openmoji/$file", contentDescription = native,
            modifier = Modifier.fillMaxSize(), onError = { failed = true }
        )
    } else Text(native)
}

/**
 * Pengganti Text() untuk teks yang mungkin berisi emoji. Tanpa emoji (atau aset Fluent Emoji belum ada)
 * hasilnya sama persis dengan Text() biasa. Maks 40 emoji per teks supaya bubble tetap ringan.
 */
@Composable
fun EmojiText(
    text: String, modifier: Modifier = Modifier, fontSize: TextUnit = TextUnit.Unspecified,
    color: Color = Color.Unspecified, fontWeight: FontWeight? = null, maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip, style: TextStyle = LocalTextStyle.current
) {
    val context = LocalContext.current
    val parts = remember(text) { Emoji.split(text)?.takeIf { p -> p.count { it.hex != null } <= 40 } }
    LaunchedEffect(parts != null) { if (parts != null) Emoji.init(context) }
    val appleFont = remember(context) { Emoji.loadOptionalAppleFont(context) }
    val resolved = if (parts == null || (!Emoji.ready && appleFont == null)) null else remember(parts, Emoji.ready, appleFont) {
        parts.map { it to it.hex?.let { hex -> Emoji.fileFor(hex) } }
    }
    if (resolved == null || resolved.none { it.first.hex != null && (it.second != null || appleFont != null) }) {
        Text(
            text, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
            maxLines = maxLines, overflow = overflow, style = style
        )
        return
    }
    val inline = remember(resolved, appleFont) {
        resolved.mapIndexedNotNull { index, (part, file) ->
            if (part.hex == null || (file == null && appleFont == null)) null else {
                "emoji$index" to InlineTextContent(
                    Placeholder(1.25.em, 1.25.em, PlaceholderVerticalAlign.TextCenter)
                ) { alt -> EmojiGlyph(file, alt, appleFont) }
            }
        }.toMap()
    }
    val annotated = remember(resolved, appleFont) {
        buildAnnotatedString {
            resolved.forEachIndexed { index, (part, file) ->
                if (part.hex != null && (file != null || appleFont != null)) appendInlineContent("emoji$index", part.text)
                else append(part.text)
            }
        }
    }
    Text(
        annotated, modifier, color = color, fontSize = fontSize, fontWeight = fontWeight,
        maxLines = maxLines, overflow = overflow, inlineContent = inline, style = style
    )
}
