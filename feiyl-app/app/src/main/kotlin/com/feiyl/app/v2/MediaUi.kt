package com.feiyl.app.v2

import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import kotlinx.coroutines.delay

fun mmss(seconds: Int): String = "%d:%02d".format(seconds / 60, seconds % 60)

@Composable
private fun Remote(name: String, modifier: Modifier, scale: ContentScale) {
    AsyncImage(
        model = ImageRequest.Builder(LocalContext.current).data(mediaUrl(name)).crossfade(true).build(),
        contentDescription = null, contentScale = scale, modifier = modifier
    )
}

/** Foto layar penuh, bisa dicubit untuk zoom. */
@Composable
fun ImageViewer(name: String, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableFloatStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        Box(
            Modifier.fillMaxSize().background(Color.Black).pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    offset = if (scale == 1f) Offset.Zero else offset + pan
                }
            },
            contentAlignment = Alignment.Center
        ) {
            Remote(
                name,
                Modifier.fillMaxSize().graphicsLayer(
                    scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y
                ),
                ContentScale.Fit
            )
            IconButton(onClose, Modifier.align(Alignment.TopStart).padding(12.dp)) {
                Icon(Icons.Filled.Close, "Tutup", tint = Color.White)
            }
        }
    }
}

/** Pemutar video layar penuh (streaming dari server, bisa digeser). */
@Composable
fun VideoViewer(name: String, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black), contentAlignment = Alignment.Center) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        val controller = MediaController(ctx)
                        controller.setAnchorView(this)
                        setMediaController(controller)
                        setVideoURI(Uri.parse(mediaUrl(name)))
                        setOnPreparedListener { it.start() }
                        setOnErrorListener { _, _, _ ->
                            ctx.toast("Video gagal diputar")
                            true
                        }
                    }
                },
                modifier = Modifier.fillMaxSize(),
                onRelease = { it.stopPlayback() }
            )
            IconButton(onClose, Modifier.align(Alignment.TopStart).padding(12.dp)) {
                Icon(Icons.Filled.Close, "Tutup", tint = Color.White)
            }
        }
    }
}

private fun ratioOf(w: Int, h: Int): Float = if (w > 0 && h > 0) (w.toFloat() / h).coerceIn(0.6f, 1.6f) else 1f

@Composable
fun ImageBody(name: String, w: Int, h: Int, onLong: () -> Unit, onOpen: () -> Unit) {
    Remote(
        name,
        Modifier.width(240.dp).aspectRatio(ratioOf(w, h)).clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer).combinedClickable(onClick = onOpen, onLongClick = onLong),
        ContentScale.Crop
    )
}

@Composable
fun VideoBody(thumb: String, w: Int, h: Int, dur: Int, onLong: () -> Unit, onOpen: () -> Unit) {
    Box(
        Modifier.width(240.dp).aspectRatio(ratioOf(w, h)).clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1B1F24)).combinedClickable(onClick = onOpen, onLongClick = onLong),
        contentAlignment = Alignment.Center
    ) {
        if (thumb.isNotEmpty()) Remote(thumb, Modifier.fillMaxSize(), ContentScale.Crop)
        Box(Modifier.size(52.dp).clip(CircleShape).background(Color(0x99000000)), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.PlayArrow, "Putar", tint = Color.White, modifier = Modifier.size(32.dp))
        }
        if (dur > 0) Text(
            mmss(dur), color = Color.White, fontSize = 12.sp,
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp)
                .clip(RoundedCornerShape(8.dp)).background(Color(0x99000000)).padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun VoiceBody(name: String, dur: Int, onLong: () -> Unit) {
    val context = LocalContext.current
    val active = VoicePlayer.current == name
    val playing = active && VoicePlayer.playing
    LaunchedEffect(playing) {
        while (playing) {
            VoicePlayer.tick()
            delay(200)
        }
    }
    val total = if (active && VoicePlayer.length > 0) VoicePlayer.length else dur * 1000
    val progress = if (active && total > 0) (VoicePlayer.position.toFloat() / total).coerceIn(0f, 1f) else 0f
    val shown = if (active && VoicePlayer.position > 0) VoicePlayer.position / 1000 else dur
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    Row(Modifier.width(210.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(primary)
                .combinedClickable(onClick = { VoicePlayer.toggle(context, name) }, onLongClick = onLong),
            contentAlignment = Alignment.Center
        ) {
            if (playing) Row {
                Box(Modifier.size(4.dp, 14.dp).background(onPrimary))
                Spacer(Modifier.width(4.dp))
                Box(Modifier.size(4.dp, 14.dp).background(onPrimary))
            } else Icon(Icons.Filled.PlayArrow, "Putar", tint = onPrimary)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            LinearProgressIndicator(progress = { progress }, Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            Text(mmss(shown), fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Tombol pilih foto dari galeri (dan hapus foto). Tidak butuh izin storage. */
@Composable
fun PhotoButtons(hasPhoto: Boolean, onPick: (Uri) -> Unit, onRemove: (() -> Unit)? = null) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPick(uri)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton({
            launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        }) { Text(if (hasPhoto) "Ganti foto" else "Pilih foto dari galeri") }
        if (hasPhoto && onRemove != null) TextButton(onRemove) {
            Text("Hapus", color = MaterialTheme.colorScheme.error)
        }
    }
}
