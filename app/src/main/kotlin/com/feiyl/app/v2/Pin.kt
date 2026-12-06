package com.feiyl.app.v2

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.DocumentSnapshot

/** Yang dibutuhkan daftar pesan untuk fitur pin: pesan mana yang dipin, boleh pin atau tidak, dan aksinya. */
class PinControls(
    val pinnedId: String?, val canPin: Boolean, val onPin: (String) -> Unit, val onUnpin: () -> Unit
)

private fun previewOf(doc: DocumentSnapshot): String = when (doc.getString("type") ?: "text") {
    "image" -> "Foto"
    "video" -> "Video"
    "voice" -> "Pesan suara"
    "file" -> "File: " + (doc.getString("name") ?: "")
    "poll" -> "Polling: " + (doc.getString("text") ?: "")
    "article" -> "Artikel: " + (doc.getString("text") ?: "")
    else -> (doc.getString("text") ?: "").replace('\n', ' ').take(100)
}

/**
 * Banner pesan yang dipin di atas percakapan. Mendengarkan dokumen pesan yang dipin saja (1 dokumen),
 * jadi tidak menambah beban scroll. Kalau pesannya sudah tidak ada, banner disembunyikan dan
 * (kalau punya hak) field pin ikut dibersihkan.
 */
@Composable
fun PinnedBanner(
    collection: String, roomId: String, pin: Pin?, canPin: Boolean, onJump: (String) -> Unit, onUnpin: () -> Unit
) {
    var gone by remember(pin?.id) { mutableStateOf(false) }
    var preview by remember(pin?.id) { mutableStateOf("") }
    val visible = foreground.value

    DisposableEffect(collection, roomId, pin?.id, visible) {
        val id = pin?.id
        val listener = if (id == null || !visible) null
        else db.collection(collection).document(roomId).collection("messages").document(id)
            .addSnapshotListener { doc, e ->
                if (e != null || doc == null) return@addSnapshotListener
                if (doc.exists()) {
                    gone = false
                    preview = previewOf(doc)
                } else if (!doc.metadata.isFromCache) gone = true
            }
        onDispose { listener?.remove() }
    }
    // pesan sudah tidak ada: bersihkan pin yang menggantung (rules mengizinkan semua anggota untuk kasus ini)
    LaunchedEffect(gone) { if (gone) onUnpin() }

    // simpan pin terakhir supaya animasi keluar masih punya isi untuk digambar
    val last = remember { arrayOfNulls<Pin>(1) }
    if (pin != null) last[0] = pin
    val shown = pin ?: last[0]

    AnimatedVisibility(
        visible = pin != null && !gone,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut()
    ) {
        if (shown != null) Column {
            Row(
                Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { onJump(shown.id) }
                    .padding(start = 14.dp, end = if (canPin) 2.dp else 14.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier.width(3.dp).height(34.dp).clip(RoundedCornerShape(2.dp))
                        .background(MaterialTheme.colorScheme.primary)
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "Pesan dipin", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    EmojiText(
                        preview.ifEmpty { "..." }, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1, overflow = TextOverflow.Ellipsis
                    )
                }
                if (canPin) IconButton(onUnpin) {
                    Icon(Icons.Filled.Close, "Lepas pin", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                } else Icon(
                    FeiylIcons.Pin, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider(thickness = 0.5.dp)
        }
    }
}
