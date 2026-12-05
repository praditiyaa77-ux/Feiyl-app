package com.feiyl.app.v2

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions

@Composable
fun ProfileScreen(nav: Nav, me: User, uid: String) {
    val context = LocalContext.current
    var user by remember { mutableStateOf(Users.cache[uid]) }
    var saved by remember { mutableStateOf(false) }
    var viewPhoto by remember { mutableStateOf(false) }
    val contact = db.collection("users").document(me.id).collection("contacts").document(uid)

    DisposableEffect(uid) {
        val a = db.collection("users").document(uid).addSnapshotListener { doc, _ ->
            if (doc != null && doc.exists()) user = doc.toUser()
        }
        val b = contact.addSnapshotListener { doc, _ -> saved = doc?.exists() == true }
        onDispose { a.remove(); b.remove() }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Profil") { nav.back() }
        val value = user
        if (value != null) Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Avatar(uid, value.title, 96.dp, value.photo, onClick = if (value.photo.isNotEmpty()) ({ viewPhoto = true }) else null)
            Spacer(Modifier.height(10.dp))
            TitleWithBadge(
                value.title, verifiedOf(uid), style = MaterialTheme.typography.headlineSmall, badge = 22.dp
            )
            Text(statusText(value), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(12.dp))
            InfoItem("Username", "@" + value.username) { context.copy("Username", "@" + value.username) }
            InfoItem("ID akun (ketuk untuk salin)", value.accountId.ifBlank { uid }) { context.copy("ID", value.accountId.ifBlank { uid }) }
            if (value.tags.isNotEmpty()) Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(vertical = 8.dp)) {
                value.tags.filter { it in setOf("FAKE", "SCAME", "AUTHOR") }.forEach { tag ->
                    val tint = when (tag) { "FAKE" -> androidx.compose.ui.graphics.Color(0xFFE45B67); "SCAME" -> androidx.compose.ui.graphics.Color(0xFFFF9D43); else -> androidx.compose.ui.graphics.Color(0xFF39A7E8) }
                    Surface(color = tint.copy(alpha = .15f), shape = CircleShape) {
                        Text(tag, Modifier.padding(horizontal = 11.dp, vertical = 5.dp), color = tint, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            if (value.about.isNotEmpty()) InfoItem("Bio", value.about, null)
            if (uid != me.id) {
                Spacer(Modifier.height(12.dp))
                Button({ openPrivateChat(context, me, value) { nav.go(Screen.Chat(it, uid)) } }, Modifier.fillMaxWidth()) {
                    Text("Kirim pesan")
                }
                OutlinedButton({
                    val task = if (saved) contact.delete() else contact.set(mapOf("at" to FieldValue.serverTimestamp()))
                    task.addOnFailureListener { context.toast(explain(it)) }
                }, Modifier.fillMaxWidth()) { Text(if (saved) "Hapus kontak" else "Simpan kontak") }
            }
        }
    }
    val shown = user
    if (viewPhoto && shown != null && shown.photo.isNotEmpty()) ImageViewer(shown.photo) { viewPhoto = false }
}

@Composable
fun EditProfileScreen(nav: Nav, me: User) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(me.name) }
    var about by remember { mutableStateOf(me.about) }
    Column(Modifier.fillMaxSize()) {
        BackBar("Edit profil") { nav.back() }
        if (Media.pending > 0) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.padding(16.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Avatar(me.id, me.title, 96.dp, me.photo)
                PhotoButtons(
                    me.photo.isNotEmpty(), { Media.setUserPhoto(context, me.id, it) },
                    { Media.saveUserPhoto(context, me.id, "") }
                )
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(name, { name = it.take(40) }, Modifier.fillMaxWidth(), label = { Text("Nama") }, singleLine = true)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(about, { about = it.take(140) }, Modifier.fillMaxWidth(), label = { Text("Bio") }, maxLines = 4)
            Spacer(Modifier.height(16.dp))
            Button({
                db.collection("users").document(me.id)
                    .set(mapOf("name" to name.trim(), "about" to about.trim()), SetOptions.merge())
                    .addOnFailureListener { context.toast(explain(it)) }
                nav.back()
            }, Modifier.fillMaxWidth()) { Text("Simpan") }
        }
    }
}

@Composable
fun NewRoomScreen(nav: Nav, me: User, type: String) {
    val context = LocalContext.current
    val kind = if (type == "channel") "Channel" else "Group"
    var title by remember { mutableStateOf("") }
    var about by remember { mutableStateOf("") }
    var handle by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var photoUri by remember { mutableStateOf<Uri?>(null) }

    Column(Modifier.fillMaxSize()) {
        BackBar("$kind baru") { nav.back() }
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val picked = photoUri
                if (picked == null) Avatar("new", title.ifBlank { kind }, 96.dp)
                else AsyncImage(
                    model = picked, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.size(96.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)
                )
                PhotoButtons(picked != null, { photoUri = it }, { photoUri = null })
            }
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(title, { title = it.take(64) }, Modifier.fillMaxWidth(), label = { Text("Nama $kind") }, singleLine = true)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(about, { about = it.take(255) }, Modifier.fillMaxWidth(), label = { Text("Deskripsi (opsional)") }, maxLines = 4)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                handle, { handle = it.lowercase().trim().removePrefix("@") }, Modifier.fillMaxWidth(),
                label = { Text("Username publik (opsional)") }, prefix = { Text("@") }, singleLine = true,
                supportingText = { Text("Diisi = publik, bisa dicari. Kosong = privat, anggota ditambah pemilik.") }
            )
            Spacer(Modifier.height(16.dp))
            Button({
                if (title.isBlank()) {
                    context.toast("Nama wajib diisi")
                    return@Button
                }
                if (handle.isNotEmpty() && !HANDLE.matches(handle)) {
                    context.toast("Username: huruf kecil, angka, _ (3-20)")
                    return@Button
                }
                busy = true
                fun create(photo: String) {
                    val room = db.collection("rooms").document()
                    val batch = db.batch()
                    val data = mutableMapOf<String, Any>(
                        "type" to type, "title" to title.trim(), "about" to about.trim(), "username" to handle,
                        "owner" to me.id, "members" to listOf(me.id),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (photo.isNotEmpty()) data["photo"] = photo
                    batch.set(room, data)
                    if (handle.isNotEmpty()) batch.set(db.collection("usernames").document(handle), mapOf("room" to room.id))
                    batch.commit()
                        .addOnSuccessListener { nav.replace(Screen.Group(room.id)) }
                        .addOnFailureListener {
                            busy = false
                            context.toast(if (handle.isEmpty()) explain(it) else "Username sudah dipakai atau rules belum dipasang")
                        }
                }
                val picked = photoUri
                if (picked == null) create("")
                else Media.uploadAvatar(context, picked, onFail = { busy = false }) { create(it) }
            }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Buat") }
        }
    }
}

@Composable
fun RoomInfoScreen(nav: Nav, me: User, roomId: String) {
    val context = LocalContext.current
    val state = roomOf(roomId, me.id)
    var adding by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<String?>(null) }
    var viewPhoto by remember { mutableStateOf(false) }
    var newMember by remember { mutableStateOf("") }
    val reference = db.collection("rooms").document(roomId)

    Column(Modifier.fillMaxSize()) {
        BackBar("Info") { nav.back() }
        val room = state.room
        if (room == null) {
            Hint(state.error.ifEmpty { "Memuat..." })
        } else {
        val owner = room.owner == me.id
        val member = me.id in room.members
        // subscriber channel tidak melihat daftar subscriber lain
        val visibleMembers = if (member && (!room.isChannel || owner)) room.members else emptyList()

        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    if (Media.pending > 0) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Avatar(room.id, room.title, 96.dp, room.photo, onClick = if (room.photo.isNotEmpty()) ({ viewPhoto = true }) else null)
                    Spacer(Modifier.height(10.dp))
                    Text(room.title, style = MaterialTheme.typography.headlineSmall)
                    Text("${room.kind} · ${room.countLabel}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (owner) PhotoButtons(
                        room.photo.isNotEmpty(), { Media.setRoomPhoto(context, roomId, it) },
                        { Media.saveRoomPhoto(context, roomId, "") }
                    )
                    Spacer(Modifier.height(12.dp))
                    if (room.about.isNotEmpty()) InfoItem("Deskripsi", room.about, null)
                    if (room.username.isNotEmpty()) InfoItem("Username", "@" + room.username) { context.copy("Username", "@" + room.username) }
                    InfoItem("ID ${room.kind} (ketuk untuk salin)", room.id) { context.copy("ID", room.id) }
                    // pemilik selalu terlihat, termasuk oleh subscriber channel
                    val ownerUser = userOf(room.owner)
                    Row2(
                        room.owner, ownerUser?.title ?: "...", if (ownerUser == null) "" else "@" + ownerUser.username,
                        "pemilik", photo = ownerUser?.photo ?: "", verified = verifiedOf(room.owner)
                    ) { nav.go(Screen.Profile(room.owner)) }
                    if (owner && !room.isChannel) Row(
                        Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Anggota boleh pin pesan")
                            Text(
                                "Admin dan pemilik selalu boleh", style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(room.pinMembers, { on ->
                            reference.update("pinMembers", on).addOnFailureListener { context.toast(explain(it)) }
                        })
                    }
                    if (owner) Button({ adding = true }, Modifier.fillMaxWidth()) { Text("Tambah anggota") }
                    if (member && !owner) OutlinedButton({
                        reference.update("members", FieldValue.arrayRemove(me.id), "admins", FieldValue.arrayRemove(me.id))
                            .addOnSuccessListener { nav.reset() }
                            .addOnFailureListener { context.toast(explain(it)) }
                    }, Modifier.fillMaxWidth()) { Text("Keluar dari ${room.kind}") }
                }
            }
            items(visibleMembers, key = { it }) { id ->
                val user = userOf(id)
                val role = when { id == room.owner -> "pemilik"; id in room.admins -> "admin"; else -> "" }
                Row2(
                    id, user?.title ?: "...", if (user == null) "" else "@" + user.username, role,
                    photo = user?.photo ?: "", verified = verifiedOf(id)
                ) {
                    if (owner && id != me.id) removing = id else nav.go(Screen.Profile(id))
                }
            }
        }
        }
    }

    state.room?.let { r -> if (viewPhoto && r.photo.isNotEmpty()) ImageViewer(r.photo) { viewPhoto = false } }

    if (adding) AlertDialog(
        onDismissRequest = { adding = false },
        title = { Text("Tambah anggota") },
        text = { OutlinedTextField(newMember, { newMember = it.lowercase().trim().removePrefix("@") }, label = { Text("Username") }, singleLine = true) },
        confirmButton = {
            TextButton({
                val name = newMember
                if (!HANDLE.matches(name)) context.toast("Username tidak valid")
                else db.collection("usernames").document(name).get().addOnSuccessListener { doc ->
                    val uid = doc.getString("uid")
                    if (uid == null) context.toast("User tidak ditemukan")
                    else reference.update("members", FieldValue.arrayUnion(uid))
                        .addOnSuccessListener { context.toast("@$name ditambahkan") }
                        .addOnFailureListener { context.toast(explain(it)) }
                }.addOnFailureListener { context.toast(explain(it)) }
                newMember = ""
                adding = false
            }) { Text("Tambah") }
        },
        dismissButton = { TextButton({ adding = false }) { Text("Batal") } }
    )

    removing?.let { id ->
        AlertDialog(
            onDismissRequest = { removing = null },
            title = { Text(Users.cache[id]?.title ?: "Anggota") },
            text = {
                Column {
                    Text("Keluarkan anggota ini?")
                    val isAdmin = id in (state.room?.admins ?: emptyList())
                    TextButton({
                        reference.update("admins", if (isAdmin) FieldValue.arrayRemove(id) else FieldValue.arrayUnion(id))
                            .addOnFailureListener { context.toast(explain(it)) }
                        removing = null
                    }) { Text(if (isAdmin) "Cabut admin" else "Jadikan admin") }
                }
            },
            confirmButton = {
                TextButton({
                    reference.update("members", FieldValue.arrayRemove(id), "admins", FieldValue.arrayRemove(id))
                        .addOnFailureListener { context.toast(explain(it)) }
                    removing = null
                }) { Text("Keluarkan") }
            },
            dismissButton = {
                TextButton({
                    removing = null
                    nav.go(Screen.Profile(id))
                }) { Text("Lihat profil") }
            }
        )
    }
}
