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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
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
    onBack: () -> Unit, onClick: () -> Unit, tags: List<String> = emptyList(), onSearch: () -> Unit = {}
) {
    // gaya iOS: nama dan status di tengah, cari dan foto di kanan
    CenterAlignedTopAppBar(
        expandedHeight = 56.dp,
        navigationIcon = { IconButton(onBack) { Icon(FeiylIcons.Back, "Kembali", tint = MaterialTheme.colorScheme.primary) } },
        title = {
            Column(Modifier.clickable(onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
                TitleWithBadge(title, verified, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, badge = 16.dp, tags = tags)
                EmojiText(subtitle, fontSize = 12.sp, lineHeight = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        },
        actions = {
            IconButton(onSearch) { Icon(FeiylIcons.Search, "Cari di chat", tint = MaterialTheme.colorScheme.primary) }
            Box(Modifier.padding(end = 8.dp)) { Avatar(seed, title, 36.dp, photo, onClick = onClick) }
        },
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
    )
}

@Composable
private fun MessageList(
    modifier: Modifier, messages: Messages, target: Dest, canModerate: Boolean, showSender: Boolean, otherRead: Long?,
    pins: PinControls, jump: String?, compose: ComposeState, canSend: Boolean, query: String, onJumped: () -> Unit
) {
    val context = LocalContext.current
    val me = target.uid
    val state = rememberLazyListState()
    val docs = messages.docs.filterNot { Hidden.has(it.id) }
        .filter { query.isBlank() || (it.getString("text") ?: "").contains(query.trim(), true) || (it.getString("body") ?: "").contains(query.trim(), true) }
    var forwarding by remember { mutableStateOf<DocumentSnapshot?>(null) }
    var reading by remember { mutableStateOf<DocumentSnapshot?>(null) }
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
        else if (docs.isEmpty()) Hint(if (query.isBlank()) "Belum ada pesan" else "Tidak ditemukan")
        LazyColumn(Modifier.fillMaxSize().background(wallpaper()), state = state, reverseLayout = true, contentPadding = PaddingValues(10.dp)) {
            itemsIndexed(docs, key = { _, d -> d.id }) { index, doc ->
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
                if (doc.get("edited") != null) meta = "diedit  $meta"
                val day = dayLabel(at)
                Column(Modifier.fillMaxWidth()) {
                if (day != dayLabel(docs.getOrNull(index + 1)?.time("at"))) DaySeparator(day)
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(
                        Modifier.widthIn(max = 300.dp)
                            .clip(Prefs.corner.dp.let { r -> RoundedCornerShape(r, r, if (mine) 4.dp else r, if (mine) r else 4.dp) })
                            .background(bubble)
                            .combinedClickable(onClick = {}, onLongClick = openMenu)
                            .padding(horizontal = 13.dp, vertical = 8.dp)
                    ) {
                        DropdownMenu(menu, { menu = false }) {
                            ReactionPicker(doc, me) { menu = false }
                            if (canSend) DropdownMenuItem({ Text("Balas") }, { menu = false; compose.replyTo(doc) })
                            DropdownMenuItem({ Text("Teruskan") }, { menu = false; forwarding = doc })
                            if (mine && canSend && (type == "text" || type == "article") && doc.get("fwd") == null) DropdownMenuItem(
                                { Text("Edit") },
                                { menu = false; compose.startEdit(doc) }
                            )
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
                                    color = MaterialTheme.colorScheme.primary, badge = 14.dp, tags = sender?.tags ?: emptyList()
                                )
                            }
                        }
                        MessageHeader(doc) { id -> compose.jumpTo = id }
                        when {
                            type == "poll" -> PollBody(doc, me)
                            type == "article" -> ArticleCard(doc, openMenu) { reading = doc }
                            type == "file" && media.isNotEmpty() -> FileBody(doc, openMenu)
                            type == "image" && media.isNotEmpty() -> ImageBody(media, w, h, openMenu) { viewImage = media }
                            type == "video" && media.isNotEmpty() -> VideoBody(thumb, w, h, dur, openMenu) { viewVideo = media }
                            type == "voice" && media.isNotEmpty() -> VoiceBody(media, dur, openMenu)
                            else -> RichText(text, openMenu)
                        }
                        ReactionRow(doc, me)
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
        }
        forwarding?.let { doc -> ForwardDialog(doc, me) { forwarding = null } }
        reading?.let { ArticleReader(it) { reading = null } }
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
private fun Composer(target: Dest, compose: ComposeState) {
    val context = LocalContext.current
    var text by remember { mutableStateOf(Prefs.draft(context, target.id)) }
    var lastTyping by remember { mutableStateOf(0L) }
    var newPoll by remember { mutableStateOf(false) }
    var newArticle by remember { mutableStateOf(false) }
    val editing = compose.edit
    LaunchedEffect(editing?.id) {
        if (editing != null && editing.getString("type") != "article") text = editing.getString("text") ?: ""
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) Media.sendFile(context, target, uri)
    }
    fun submit() {
        val value = text.trim()
        if (value.length > 4000) context.toast("Pesan terlalu panjang")
        else if (value.isNotEmpty()) {
            val old = compose.edit
            if (old != null) editMessage(context, old, value)
            else sendOutgoing(context, target, Outgoing("text", value, extra = compose.takeReply()))
            compose.clear()
            text = ""
            Prefs.saveDraft(context, target.id, "")
        }
    }
    var attach by remember { mutableStateOf(false) }
    var emojiPicker by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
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
            ComposeBanner(compose) {
                if (compose.edit != null) text = ""
                compose.clear()
            }
            if (emojiPicker && !recording) EmojiPanel {
                text += it
                if (compose.edit == null) Prefs.saveDraft(context, target.id, text)
            }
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
                            DropdownMenuItem({ Text("File") }, { attach = false; pickFile.launch("*/*") })
                            DropdownMenuItem({ Text("Polling") }, { attach = false; newPoll = true })
                            DropdownMenuItem({ Text("Artikel") }, { attach = false; newArticle = true })
                            DropdownMenuItem({ Text("Video") }, {
                                attach = false
                                pickVideo.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))
                            })
                        }
                    }
                    Box {
                        IconButton({
                            emojiPicker = !emojiPicker
                            if (emojiPicker) focus.clearFocus()
                        }) {
                            Icon(FeiylIcons.EmojiFace, "Buka emoji", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    TextField(
                        text, {
                            text = it
                            if (compose.edit == null) Prefs.saveDraft(context, target.id, it)
                            val now = System.currentTimeMillis()
                            if (it.isNotEmpty() && now - lastTyping > 4000) {
                                lastTyping = now
                                sendTyping(target)
                            }
                        }, Modifier.weight(1f).onFocusChanged { if (it.isFocused) emojiPicker = false },
                        shape = RoundedCornerShape(24.dp),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent
                        ),
                        placeholder = { Text("Pesan") }, maxLines = 4,
                        keyboardOptions = KeyboardOptions(
                            capitalization = KeyboardCapitalization.Sentences,
                            imeAction = if (Prefs.enterSends) ImeAction.Send else ImeAction.Default
                        ),
                        keyboardActions = KeyboardActions(onSend = { submit() })
                    )
                    if (text.isBlank()) IconButton({
                        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                            PackageManager.PERMISSION_GRANTED
                        if (granted) begin() else askMic.launch(Manifest.permission.RECORD_AUDIO)
                    }) { Icon(FeiylIcons.Mic, "Rekam suara", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    else IconButton({ submit() }) { Icon(Icons.AutoMirrored.Filled.Send, "Kirim", tint = MaterialTheme.colorScheme.primary) }
                }
            }
        }
    }
    if (newPoll) PollDialog({ newPoll = false }) { question, options ->
        val extra = compose.takeReply() + mapOf<String, Any>("options" to options)
        sendOutgoing(context, target, Outgoing("poll", question, extra = extra))
        newPoll = false
    }
    if (newArticle) ArticleEditor("", "", { newArticle = false }) { title, body ->
        val extra = compose.takeReply() + mapOf<String, Any>("body" to body)
        sendOutgoing(context, target, Outgoing("article", title, extra = extra))
        newArticle = false
    }
    if (editing != null && editing.getString("type") == "article") ArticleEditor(
        editing.getString("text") ?: "", editing.getString("body") ?: "", { compose.clear() }
    ) { title, body ->
        editMessage(context, editing, title, body)
        compose.clear()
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
    val compose = remember { ComposeState() }
    var query by remember { mutableStateOf<String?>(null) }
    var typing by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    val saved = other == me.id
    val messages = messagesOf("chats", chatId, limit)
    LaunchedEffect(compose.jumpTo) {
        val id = compose.jumpTo ?: return@LaunchedEffect
        if (messages.docs.none { it.id == id }) limit = 1000
        jump = id
        compose.jumpTo = null
    }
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
            typing = typingStamps(doc, me.id)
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
        val someone = typingUser(typing)
        val status = if (saved) "catatan pribadi" else if (someone != null) "sedang mengetik..." else if (tick >= 0) statusText(partner) else ""
        ChatHeader(other, if (saved) SAVED_TITLE else partner?.title ?: "...", status, partner?.photo ?: "", verifiedOf(other),
            { nav.back() }, { nav.go(Screen.Profile(other)) }, partner?.tags ?: emptyList()) {
            query = if (query == null) "" else null
            if (query != null) limit = 1000
        }
        query?.let { q -> ChatSearchField(q) { query = it } }
        PinnedBanner("chats", chatId, pin, true, { id ->
            if (messages.docs.none { it.id == id }) limit = 1000
            jump = id
        }, pins.onUnpin)
        MessageList(
            Modifier.weight(1f).fillMaxWidth(), messages, Dest("chats", chatId, me.id), false, false, otherRead, pins, jump, compose, true, query ?: ""
        ) { jump = null }
        Composer(Dest("chats", chatId, me.id), compose)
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
    val compose = remember { ComposeState() }
    var query by remember { mutableStateOf<String?>(null) }
    var typing by remember { mutableStateOf<Map<String, Long>>(emptyMap()) }
    DisposableEffect(roomId) {
        val listener = db.collection("rooms").document(roomId).addSnapshotListener { doc, _ -> typing = typingStamps(doc, me.id) }
        onDispose { listener.remove() }
    }

    Column(Modifier.fillMaxSize()) {
        if (room == null) {
            BackBar("") { nav.back() }
            Hint(state.error.ifEmpty { "Memuat..." })
        } else {
        val someone = typingUser(typing)
        val subtitle = if (someone != null) (userOf(someone)?.title ?: "Seseorang") + " sedang mengetik..." else room.countLabel
        ChatHeader(room.id, room.title, subtitle, room.photo, false, { nav.back() }, { nav.go(Screen.RoomInfo(roomId)) }, room.tags) {
            query = if (query == null) "" else null
            if (query != null) limit = 1000
        }
        query?.let { q -> ChatSearchField(q) { query = it } }
        if (state.confirmedMember) {
            val messages = messagesOf("rooms", roomId, limit)
            // channel: owner/admin saja; group: owner/admin, atau anggota bila diizinkan pemilik
            val canPin = room.canPin(me.id)
            val pins = PinControls(
                room.pin?.id, canPin, { pinMessage(context, "rooms", roomId, me.id, it) }, { unpinMessage(context, "rooms", roomId) }
            )
            val canSend = !room.isChannel || room.owner == me.id
            LaunchedEffect(compose.jumpTo) {
                val id = compose.jumpTo ?: return@LaunchedEffect
                if (messages.docs.none { it.id == id }) limit = 1000
                jump = id
                compose.jumpTo = null
            }
            PinnedBanner("rooms", roomId, room.pin, canPin, { id ->
                if (messages.docs.none { it.id == id }) limit = 1000
                jump = id
            }, pins.onUnpin)
            MessageList(
                Modifier.weight(1f).fillMaxWidth(), messages, Dest("rooms", roomId, me.id),
                room.owner == me.id || me.id in room.admins, !room.isChannel, null, pins, jump, compose, canSend, query ?: ""
            ) { jump = null }
            if (canSend) Composer(Dest("rooms", roomId, me.id), compose)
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
