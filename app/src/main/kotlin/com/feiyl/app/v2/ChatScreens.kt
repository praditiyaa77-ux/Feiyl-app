package com.feiyl.app.v2

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Delete
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.delay

private class Messages(val docs: List<DocumentSnapshot>, val error: String)

/** [limit] pesan terakhir (awalnya 100), urutan terbaru dulu. Hanya mendengarkan saat app terlihat. */
@Composable
private fun messagesOf(collection: String, id: String, limit: Int = 100): Messages {
    var docs by remember { mutableStateOf<List<DocumentSnapshot>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    val visible = foreground.value
    DisposableEffect(collection, id, visible, limit) {
        val listener = if (!visible) null else db.collection(collection).document(id).collection("messages")
            .orderBy("at", Query.Direction.DESCENDING).limit(limit.toLong())
            .addSnapshotListener(MetadataChanges.INCLUDE) { snap, e ->
                if (e != null) error = explain(e)
                else if (snap != null) {
                    error = ""
                    docs = snap.documents
                }
            }
        onDispose { listener?.remove() }
    }
    return Messages(docs, error)
}

@Composable
private fun ChatHeader(
    seed: String, title: String, subtitle: String, photo: String, verified: Boolean,
    onBack: () -> Unit, onClick: () -> Unit, tags: List<String> = emptyList()
) {
    CenterAlignedTopAppBar(
        navigationIcon = { IconButton(onBack) { Icon(FeiylIcons.Back, "Kembali", tint = MaterialTheme.colorScheme.primary) } },
        title = {
            Row(Modifier.clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
                Avatar(seed, title, 36.dp, photo)
                Spacer(Modifier.width(9.dp))
                Column(horizontalAlignment = Alignment.Start) {
                    TitleWithBadge(title, verified, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, badge = 16.dp)
                    TagBadges(tags)
                    Text(subtitle, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
    )
}

@Composable
private fun MessageList(
    modifier: Modifier, messages: Messages, target: Dest, canModerate: Boolean, showSender: Boolean, otherRead: Long?,
    pins: PinControls, jump: String?, onJumped: () -> Unit
) {
    val context = LocalContext.current
    val me = target.uid
    val state = rememberLazyListState()
    val docs = messages.docs.filterNot { Hidden.has(it.id) }
    val newest = docs.firstOrNull()
    var removing by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var viewImage by remember { mutableStateOf<String?>(null) }
    var viewVideo by remember { mutableStateOf<String?>(null) }
    DisposableEffect(Unit) { onDispose { VoicePlayer.stop() } }
    LaunchedEffect(foreground.value) { if (!foreground.value) VoicePlayer.stop() }
    var flash by remember { mutableStateOf<String?>(null) }
    // lompat ke pesan yang dipin (dari banner); kalau belum termuat, layar induk menaikkan batas pesan dulu
    LaunchedEffect(jump, docs.size) {
        val wanted = jump ?: return@LaunchedEffect
        val index = docs.indexOfFirst { it.id == wanted }
        if (index >= 0) {
            state.animateScrollToItem(index)
            flash = wanted
            onJumped()
        } else {
            delay(6000)
            context.toast("Pesan yang dipin tidak ditemukan")
            onJumped()
        }
    }
    LaunchedEffect(flash) {
        if (flash != null) {
            delay(1500)
            flash = null
        }
    }
    LaunchedEffect(newest?.id) {
        if (newest != null && (state.firstVisibleItemIndex <= 2 || newest.getString("from") == me)) state.scrollToItem(0)
    }
    Box(modifier) {
        if (messages.error.isNotEmpty()) Hint(messages.error)
        else if (docs.isEmpty()) Hint("Belum ada pesan")
        LazyColumn(Modifier.fillMaxSize(), state = state, reverseLayout = true, contentPadding = PaddingValues(10.dp)) {
            items(docs, key = { it.id }) { doc ->
                val from = doc.getString("from") ?: ""
                val text = doc.getString("text") ?: ""
                val type = doc.getString("type") ?: "text"
                val media = doc.getString("media") ?: ""
                val thumb = doc.getString("thumb") ?: ""
                val dur = (doc.getLong("dur") ?: 0L).toInt()
                val w = (doc.getLong("w") ?: 0L).toInt()
                val h = (doc.getLong("h") ?: 0L).toInt()
                val mine = from == me
                val at = doc.time("at")
                var meta = clock(at)
                if (mine) meta += when {
                    doc.metadata.hasPendingWrites() -> "  …"
                    otherRead != null && at != null && otherRead >= at.time -> "  ✓✓"
                    else -> "  ✓"
                }
                var bubble = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                if (flash == doc.id) bubble = lerp(bubble, MaterialTheme.colorScheme.primary, 0.4f)
                val pinned = doc.id == pins.pinnedId
                val canAct = pins.canPin && !doc.metadata.hasPendingWrites()
                var menu by remember { mutableStateOf(false) }
                val sent = !doc.metadata.hasPendingWrites()
                val openMenu = { if (sent) menu = true }
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(
                        Modifier.widthIn(max = 300.dp)
                            .clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 4.dp else 18.dp, if (mine) 18.dp else 4.dp))
                            .background(bubble)
                            .combinedClickable(onClick = {}, onLongClick = openMenu)
                            .padding(horizontal = 13.dp, vertical = 8.dp)
                    ) {
                        DropdownMenu(menu, { menu = false }) {
                            if (text.isNotEmpty()) DropdownMenuItem({ Text("Salin") }, {
                                menu = false
                                context.copy("Pesan", text)
                            })
                            if (canAct) {
                                if (pinned) DropdownMenuItem(
                                    { Text("Lepas pin") },
                                    { menu = false; pins.onUnpin() },
                                    leadingIcon = { Icon(FeiylIcons.PinOff, null, Modifier.size(20.dp)) }
                                ) else DropdownMenuItem(
                                    { Text("Pin pesan") },
                                    { menu = false; pins.onPin(doc.id) },
                                    leadingIcon = { Icon(FeiylIcons.Pin, null, Modifier.size(20.dp)) }
                                )
                            }
                            DropdownMenuItem({ Text("Hapus untuk saya") }, {
                                menu = false
                                Hidden.hide(context, doc.id)
                            })
                            if (mine || canModerate) DropdownMenuItem(
                                { Text("Hapus untuk semua", color = MaterialTheme.colorScheme.error) },
                                { menu = false; removing = doc }
                            )
                        }
                        if (showSender && !mine) {
                            val sender = userOf(from)
                            Column {
                                TitleWithBadge(
                                    sender?.title ?: "...", verifiedOf(from), fontSize = 13.sp, fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary, badge = 14.dp
                                )
                                if (sender != null) TagBadges(sender.tags)
                            }
                        }
                        when {
                            type == "image" && media.isNotEmpty() -> ImageBody(media, w, h, openMenu) { viewImage = media }
                            type == "video" && media.isNotEmpty() -> VideoBody(thumb, w, h, dur, openMenu) { viewVideo = media }
                            type == "voice" && media.isNotEmpty() -> VoiceBody(media, dur, openMenu)
                            else -> EmojiText(text)
                        }
                        Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically) {
                            if (pinned) {
                                Icon(
                                    FeiylIcons.Pin, "Dipin", Modifier.size(12.dp).padding(end = 2.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(Modifier.width(3.dp))
                            }
                            Text(meta, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        removing?.let { doc ->
            AlertDialog(
                onDismissRequest = { removing = null },
                title = { Text("Hapus untuk semua?") },
                text = { Text("Pesan hilang untuk semua orang dan tidak bisa dikembalikan.") },
                confirmButton = {
                    TextButton({
                        deleteForAll(context, target, doc, doc.id == messages.docs.firstOrNull()?.id)
                        removing = null
                    }) { Text("Hapus") }
                },
                dismissButton = { TextButton({ removing = null }) { Text("Batal") } }
            )
        }
        viewImage?.let { ImageViewer(it) { viewImage = null } }
        viewVideo?.let { VideoViewer(it) { viewVideo = null } }
    }
}

@Composable
private fun Composer(target: Dest) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    var attach by remember { mutableStateOf(false) }
    var emojiPicker by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    val recorder = remember { VoiceRecorder(context) }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Media.sendImage(context, target, uri)
    }
    val pickVideo = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) Media.sendVideo(context, target, uri)
    }

    fun begin() {
        if (recorder.start()) {
            seconds = 0
            recording = true
        } else context.toast("Mikrofon tidak bisa dipakai")
    }

    fun finishRecording(send: Boolean) {
        recording = false
        if (!send) {
            recorder.cancel()
            return
        }
        val result = recorder.finish()
        if (result == null) context.toast("Rekaman terlalu singkat")
        else Media.sendVoice(context, target, result.first, result.second)
    }

    val askMic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) begin() else context.toast("Izin mikrofon dibutuhkan untuk pesan suara")
    }

    // batas 5 menit per pesan suara
    LaunchedEffect(recording) {
        while (recording) {
            delay(1000)
            seconds++
            if (seconds >= 300) {
                finishRecording(true)
                break
            }
        }
    }

    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            if (Media.pending > 0) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (recording) {
                Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton({ finishRecording(false) }) {
                        Icon(Icons.Filled.Delete, "Batal", tint = MaterialTheme.colorScheme.error)
                    }
                    Box(Modifier.size(10.dp).clip(CircleShape).background(MaterialTheme.colorScheme.error))
                    Spacer(Modifier.width(8.dp))
                    Text("Merekam  " + mmss(seconds), Modifier.weight(1f))
                    IconButton({ finishRecording(true) }) {
                        Icon(Icons.AutoMirrored.Filled.Send, "Kirim", tint = MaterialTheme.colorScheme.primary)
                    }
                }
            } else {
                Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.Bottom) {
                    Box {
                        IconButton({ attach = true }) {
                            Icon(FeiylIcons.Attach, "Lampiran", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(attach, { attach = false }) {
                            DropdownMenuItem({ Text("Foto") }, {
                                attach = false
                                pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            })
                            DropdownMenuItem({ Text("Video") }, {
                                attach = false
                                pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            })
                        }
                    }
                    Box {
                        IconButton({ emojiPicker = true }) {
                            Icon(FeiylIcons.EmojiFace, "Buka emoji", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        DropdownMenu(emojiPicker, { emojiPicker = false }) {
                            listOf("😀","😃","😄","😁","😆","🥹","😂","🤣","😊","😍","🥰","😘","😎","🤔","😭","😡","👍","👎","👏","🙏","❤️","🔥","🎉","✨","💯","🤝","👀","💀","🌙","☕").chunked(5).forEach { group ->
                                DropdownMenuItem(
                                    text = { Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        group.forEach { glyph -> EmojiText(glyph, modifier = Modifier.clickable {
                                            text += glyph
                                            emojiPicker = false
                                        }, fontSize = 22.sp) }
                                    } },
                                    onClick = { }
                                )
                            }
                        }
                    }
                    TextField(
                        text, { text = it }, Modifier.weight(1f).clip(RoundedCornerShape(24.dp)),
                        placeholder = { Text("Pesan") }, maxLines = 4,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
                    )
                    if (text.isBlank()) IconButton({
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) begin() else askMic.launch(Manifest.permission.RECORD_AUDIO)
                    }) { Icon(FeiylIcons.Mic, "Rekam suara", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    else IconButton({
                        val value = text.trim()
                        if (value.length > 4000) context.toast("Pesan terlalu panjang")
                        else if (value.isNotEmpty()) {
                            sendMessage(context, target.collection, target.id, target.uid, value)
                            text = ""
                        }
                    }) { Icon(Icons.AutoMirrored.Filled.Send, "Kirim", tint = MaterialTheme.colorScheme.primary) }
                }
            }
        }
    }
}

@Composable
fun PrivateChatScreen(nav: Nav, me: User, chatId: String, other: String) {
    val context = LocalContext.current
    var partner by remember { mutableStateOf(Users.cache[other]) }
    var otherRead by remember { mutableStateOf<Long?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    var pin by remember { mutableStateOf<Pin?>(null) }
    var limit by remember { mutableIntStateOf(100) }
    var jump by remember { mutableStateOf<String?>(null) }
    val messages = messagesOf("chats", chatId, limit)
    // chat pribadi: kedua pengguna boleh pin dan unpin
    val pins = PinControls(
        pin?.id, true, { pinMessage(context, "chats", chatId, me.id, it) }, { unpinMessage(context, "chats", chatId) }
    )

    DisposableEffect(chatId) {
        val a = db.collection("users").document(other).addSnapshotListener { doc, _ ->
            if (doc != null && doc.exists()) {
                val user = doc.toUser()
                partner = user
                Users.cache[other] = user
            }
        }
        val b = db.collection("chats").document(chatId).addSnapshotListener { doc, _ ->
            otherRead = ((doc?.get("read") as? Map<*, *>)?.get(other) as? Timestamp)?.toDate()?.time
            pin = doc?.toPin()
        }
        onDispose { a.remove(); b.remove() }
    }
    // supaya status online ikut basi walau tidak ada perubahan data
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000)
            tick++
        }
    }
    val newest = messages.docs.firstOrNull()
    LaunchedEffect(newest?.id, foreground.value) {
        if (foreground.value && newest?.getString("from") == other) {
            db.collection("chats").document(chatId)
                .set(mapOf("read" to mapOf(me.id to FieldValue.serverTimestamp())), SetOptions.merge())
        }
    }

    Column(Modifier.fillMaxSize()) {
        val status = if (tick >= 0) statusText(partner) else ""
        ChatHeader(other, partner?.title ?: "...", status, partner?.photo ?: "", verifiedOf(other),
            { nav.back() }, { nav.go(Screen.Profile(other)) }, partner?.tags ?: emptyList())
        PinnedBanner("chats", chatId, pin, true, { id ->
            if (messages.docs.none { it.id == id }) limit = 1000
            jump = id
        }, pins.onUnpin)
        MessageList(
            Modifier.weight(1f).fillMaxWidth(), messages, Dest("chats", chatId, me.id), false, false, otherRead, pins, jump
        ) { jump = null }
        Composer(Dest("chats", chatId, me.id))
    }
}

class RoomState(val room: Room?, val confirmedMember: Boolean, val error: String)

@Composable
fun roomOf(roomId: String, me: String): RoomState {
    var room by remember { mutableStateOf<Room?>(null) }
    var member by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    DisposableEffect(roomId) {
        val listener = db.collection("rooms").document(roomId).addSnapshotListener(MetadataChanges.INCLUDE) { doc, e ->
            if (e != null) {
                room = null
                member = false
                error = "Kamu bukan anggota, atau group/channel ini tidak tersedia."
            } else if (doc != null && doc.exists()) {
                val value = doc.toRoom()
                room = value
                // tunggu server mengonfirmasi sebelum membaca pesan
                if (!doc.metadata.hasPendingWrites()) member = me in value.members
            }
        }
        onDispose { listener.remove() }
    }
    return RoomState(room, member, error)
}

@Composable
fun RoomScreen(nav: Nav, me: User, roomId: String) {
    val context = LocalContext.current
    val state = roomOf(roomId, me.id)
    val room = state.room
    var limit by remember { mutableIntStateOf(100) }
    var jump by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize()) {
        if (room == null) {
            BackBar("") { nav.back() }
            Hint(state.error.ifEmpty { "Memuat..." })
        } else {
        ChatHeader(room.id, room.title, room.countLabel, room.photo, false, { nav.back() }, { nav.go(Screen.RoomInfo(roomId)) }, room.tags)
        if (state.confirmedMember) {
            val messages = messagesOf("rooms", roomId, limit)
            // channel: owner/admin saja; group: owner/admin, atau anggota bila diizinkan pemilik
            val canPin = room.canPin(me.id)
            val pins = PinControls(
                room.pin?.id, canPin, { pinMessage(context, "rooms", roomId, me.id, it) }, { unpinMessage(context, "rooms", roomId) }
            )
            PinnedBanner("rooms", roomId, room.pin, canPin, { id ->
                if (messages.docs.none { it.id == id }) limit = 1000
                jump = id
            }, pins.onUnpin)
            MessageList(
                Modifier.weight(1f).fillMaxWidth(), messages, Dest("rooms", roomId, me.id),
                room.owner == me.id || me.id in room.admins, !room.isChannel, null, pins, jump
            ) { jump = null }
            if (!room.isChannel || room.owner == me.id) Composer(Dest("rooms", roomId, me.id))
            else Hint("Cuma pemilik channel yang bisa kirim")
        } else {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                Hint(room.about.ifEmpty { "${room.kind} publik @${room.username}" })
            }
            Button({
                db.collection("rooms").document(roomId).update("members", FieldValue.arrayUnion(me.id))
                    .addOnFailureListener { context.toast(explain(it)) }
            }, Modifier.fillMaxWidth().padding(16.dp)) { Text("Gabung") }
        }
        }
    }
}
