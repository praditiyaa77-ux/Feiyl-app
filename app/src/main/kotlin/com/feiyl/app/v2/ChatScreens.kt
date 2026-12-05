package com.feiyl.app.v2

import androidx.compose.foundation.background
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

/** 100 pesan terakhir, urutan terbaru dulu. Hanya mendengarkan saat app terlihat. */
@Composable
private fun messagesOf(collection: String, id: String): Messages {
    var docs by remember { mutableStateOf<List<DocumentSnapshot>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    val visible = foreground.value
    DisposableEffect(collection, id, visible) {
        val listener = if (!visible) null else db.collection(collection).document(id).collection("messages")
            .orderBy("at", Query.Direction.DESCENDING).limit(100)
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
private fun ChatHeader(seed: String, title: String, subtitle: String, onBack: () -> Unit, onClick: () -> Unit) {
    TopAppBar(
        navigationIcon = { IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") } },
        title = {
            Row(Modifier.fillMaxWidth().clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
                Avatar(seed, title, 40.dp)
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    )
}

@Composable
private fun MessageList(
    modifier: Modifier, messages: Messages, me: String, showSender: Boolean, otherRead: Long?
) {
    val context = LocalContext.current
    val state = rememberLazyListState()
    val newest = messages.docs.firstOrNull()
    LaunchedEffect(newest?.id) {
        if (newest != null && (state.firstVisibleItemIndex <= 2 || newest.getString("from") == me)) state.scrollToItem(0)
    }
    Box(modifier) {
        if (messages.error.isNotEmpty()) Hint(messages.error)
        else if (messages.docs.isEmpty()) Hint("Belum ada pesan")
        LazyColumn(Modifier.fillMaxSize(), state = state, reverseLayout = true, contentPadding = PaddingValues(10.dp)) {
            items(messages.docs, key = { it.id }) { doc ->
                val from = doc.getString("from") ?: ""
                val text = doc.getString("text") ?: ""
                val mine = from == me
                val at = doc.time("at")
                var meta = clock(at)
                if (mine) meta += when {
                    doc.metadata.hasPendingWrites() -> "  …"
                    otherRead != null && at != null && otherRead >= at.time -> "  ✓✓"
                    else -> "  ✓"
                }
                val bubble = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
                Box(Modifier.fillMaxWidth().padding(vertical = 3.dp), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(
                        Modifier.widthIn(max = 300.dp)
                            .clip(RoundedCornerShape(18.dp, 18.dp, if (mine) 4.dp else 18.dp, if (mine) 18.dp else 4.dp))
                            .background(bubble)
                            .combinedClickable(onClick = {}, onLongClick = { context.copy("Pesan", text) })
                            .padding(horizontal = 13.dp, vertical = 8.dp)
                    ) {
                        if (showSender && !mine) {
                            val sender = userOf(from)
                            Text(sender?.title ?: "...", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        }
                        Text(text)
                        Text(meta, Modifier.align(Alignment.End), fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun Composer(onSend: (String) -> Unit) {
    val context = LocalContext.current
    var text by remember { mutableStateOf("") }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.Bottom) {
            TextField(
                text, { text = it }, Modifier.weight(1f).clip(RoundedCornerShape(24.dp)),
                placeholder = { Text("Pesan") }, maxLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences)
            )
            IconButton({
                val value = text.trim()
                if (value.length > 4000) context.toast("Pesan terlalu panjang")
                else if (value.isNotEmpty()) {
                    onSend(value)
                    text = ""
                }
            }) { Icon(Icons.AutoMirrored.Filled.Send, "Kirim", tint = MaterialTheme.colorScheme.primary) }
        }
    }
}

@Composable
fun PrivateChatScreen(nav: Nav, me: User, chatId: String, other: String) {
    val context = LocalContext.current
    var partner by remember { mutableStateOf(Users.cache[other]) }
    var otherRead by remember { mutableStateOf<Long?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    val messages = messagesOf("chats", chatId)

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
        ChatHeader(other, partner?.title ?: "...", status, { nav.back() }) { nav.go(Screen.Profile(other)) }
        MessageList(Modifier.weight(1f).fillMaxWidth(), messages, me.id, false, otherRead)
        Composer { sendMessage(context, "chats", chatId, me.id, it) }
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

    Column(Modifier.fillMaxSize()) {
        if (room == null) {
            BackBar("") { nav.back() }
            Hint(state.error.ifEmpty { "Memuat..." })
        } else {
        ChatHeader(room.id, room.title, room.countLabel, { nav.back() }) { nav.go(Screen.RoomInfo(roomId)) }
        if (state.confirmedMember) {
            val messages = messagesOf("rooms", roomId)
            MessageList(Modifier.weight(1f).fillMaxWidth(), messages, me.id, !room.isChannel, null)
            if (!room.isChannel || room.owner == me.id) Composer { sendMessage(context, "rooms", roomId, me.id, it) }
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
