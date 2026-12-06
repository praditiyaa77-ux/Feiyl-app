package com.feiyl.app.v2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FieldPath
import kotlinx.coroutines.delay

private data class Found(
    val key: String, val screen: Screen, val title: String, val subtitle: String, val photo: String,
    val uid: String = "", val tags: List<String> = emptyList()
)

@Composable
fun SearchScreen(nav: Nav, me: User) {
    var query by remember { mutableStateOf("") }
    val results = remember { mutableStateMapOf<String, Found>() }
    var error by remember { mutableStateOf("") }

    fun addUser(user: User) {
        if (user.username.isEmpty() || user.id == me.id) return
        Users.cache[user.id] = user
        results["u" + user.id] = Found(user.id, Screen.Profile(user.id), user.title, "@" + user.username, user.photo, user.id, user.tags)
    }

    fun addRoom(room: Room) {
        results["r" + room.id] = Found(
            room.id, Screen.Group(room.id), room.title,
            room.kind + (if (room.username.isEmpty()) "" else " · @" + room.username) + " · " + room.countLabel,
            room.photo, tags = room.tags
        )
    }

    LaunchedEffect(query) {
        results.clear()
        error = ""
        val raw = query.trim().removePrefix("@")
        if (raw.length < 3) return@LaunchedEffect
        delay(400)
        val asked = query
        // cari berdasarkan username (awalan)
        val prefix = raw.lowercase()
        if (Regex("^[a-z0-9_]{3,20}$").matches(prefix)) {
            db.collection("usernames").orderBy(FieldPath.documentId())
                .startAt(prefix).endAt(prefix + "").limit(20).get()
                .addOnSuccessListener { snap ->
                    for (doc in snap.documents) {
                        val uid = doc.getString("uid")
                        val roomId = doc.getString("room")
                        if (uid != null) db.collection("users").document(uid).get()
                            .addOnSuccessListener { if (query == asked) addUser(it.toUser()) }
                        if (roomId != null) db.collection("rooms").document(roomId).get()
                            .addOnSuccessListener { if (query == asked && it.exists()) addRoom(it.toRoom()) }
                    }
                }
                .addOnFailureListener { error = explain(it) }
        }
        // cari berdasarkan ID akun / ID group / ID channel
        if (raw.all { it.isDigit() } && raw.length in 4..64) {
            db.collection("accountIds").document(raw).get()
                .addOnSuccessListener { doc ->
                    val targetUid = doc.getString("uid")
                    if (query == asked && targetUid != null) db.collection("users").document(targetUid).get()
                        .addOnSuccessListener { if (query == asked && it.exists()) addUser(it.toUser()) }
                }
        }
        if (raw.length >= 18 && Regex("^[A-Za-z0-9]+$").matches(raw)) {
            db.collection("users").document(raw).get()
                .addOnSuccessListener { if (query == asked && it.exists()) addUser(it.toUser()) }
            // group privat akan ditolak server, itu memang disengaja
            db.collection("rooms").document(raw).get()
                .addOnSuccessListener { if (query == asked && it.exists()) addRoom(it.toRoom()) }
        }
    }

    Column(Modifier.fillMaxSize()) {
        BackBar("Cari") { nav.back() }
        OutlinedTextField(
            query, { query = it }, Modifier.fillMaxWidth().padding(horizontal = 14.dp),
            placeholder = { Text("Username atau ID") }, singleLine = true
        )
        if (error.isNotEmpty()) Hint(error)
        else if (results.isEmpty()) Hint(if (query.trim().length < 3) "Ketik minimal 3 karakter" else "Belum ada hasil")
        LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp)) {
            items(results.values.sortedBy { it.title.lowercase() }, key = { it.key }) { found ->
                Row2(found.key, found.title, found.subtitle, photo = found.photo, verified = verifiedOf(found.uid), tags = found.tags) { nav.go(found.screen) }
            }
        }
    }
}
