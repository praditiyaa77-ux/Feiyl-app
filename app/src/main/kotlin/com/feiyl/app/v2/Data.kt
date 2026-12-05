package com.feiyl.app.v2

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.runtime.*
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()
val auth: FirebaseAuth get() = FirebaseAuth.getInstance()

val HANDLE = Regex("^[a-z0-9_]{3,20}$")

data class User(val id: String, val username: String, val name: String, val about: String, val lastSeen: Date?) {
    val title: String get() = name.ifBlank { username.ifBlank { "Tanpa nama" } }
    val online: Boolean get() = lastSeen != null && System.currentTimeMillis() - lastSeen.time < 90_000
}

data class Room(
    val id: String, val type: String, val title: String, val about: String, val username: String,
    val owner: String, val members: List<String>
) {
    val isChannel: Boolean get() = type == "channel"
    val kind: String get() = if (isChannel) "Channel" else "Group"
    val countLabel: String get() = "${members.size} " + if (isChannel) "subscriber" else "anggota"
}

fun DocumentSnapshot.toUser() = User(
    id, getString("username") ?: "", getString("name") ?: "", getString("about") ?: "",
    getTimestamp("lastSeen")?.toDate()
)

fun DocumentSnapshot.stringList(field: String): List<String> =
    (get(field) as? List<*>)?.filterIsInstance<String>() ?: emptyList()

fun DocumentSnapshot.toRoom() = Room(
    id, getString("type") ?: "group", getString("title") ?: "", getString("about") ?: "",
    getString("username") ?: "", getString("owner") ?: "", stringList("members")
)

fun DocumentSnapshot.time(field: String): Date? =
    getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()

/** Cache profil supaya nama pengirim tidak dibaca berulang-ulang. */
object Users {
    val cache = mutableStateMapOf<String, User>()
    private val loading = mutableSetOf<String>()

    fun load(uid: String) {
        if (uid.isEmpty() || uid in cache || !loading.add(uid)) return
        db.collection("users").document(uid).get()
            .addOnSuccessListener { if (it.exists()) cache[uid] = it.toUser() }
            .addOnCompleteListener { loading.remove(uid) }
    }

    fun clear() {
        cache.clear()
        loading.clear()
    }
}

@Composable
fun userOf(uid: String): User? {
    LaunchedEffect(uid) { Users.load(uid) }
    return Users.cache[uid]
}

fun heartbeat(uid: String) {
    db.collection("users").document(uid)
        .set(mapOf("lastSeen" to FieldValue.serverTimestamp()), SetOptions.merge())
}

fun privateChatId(a: String, b: String) = if (a < b) "${a}_$b" else "${b}_$a"

fun openPrivateChat(context: Context, me: User, other: User, done: (String) -> Unit) {
    val id = privateChatId(me.id, other.id)
    val data = mapOf(
        "members" to listOf(me.id, other.id).sorted(),
        "names" to mapOf(me.id to me.username, other.id to other.username)
    )
    db.collection("chats").document(id).set(data, SetOptions.merge())
        .addOnSuccessListener { done(id) }
        .addOnFailureListener { context.toast(explain(it)) }
}

/** Kirim pesan sekaligus update ringkasan di daftar chat. */
fun sendMessage(context: Context, collection: String, id: String, uid: String, text: String) {
    val parent = db.collection(collection).document(id)
    val batch = db.batch()
    batch.set(
        parent.collection("messages").document(),
        mapOf("from" to uid, "text" to text, "at" to FieldValue.serverTimestamp())
    )
    batch.set(
        parent,
        mapOf("last" to text.take(80), "lastFrom" to uid, "updatedAt" to FieldValue.serverTimestamp()),
        SetOptions.merge()
    )
    batch.commit().addOnFailureListener { context.toast("Gagal kirim. " + explain(it)) }
}

fun explain(e: Exception): String =
    if (e is FirebaseFirestoreException && e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
        "Akses ditolak. Pastikan firestore.rules versi baru sudah di-Publish."
    else e.localizedMessage ?: "Terjadi kesalahan"

fun Context.toast(message: String) {
    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}

fun Context.copy(label: String, value: String) {
    (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager)
        .setPrimaryClip(ClipData.newPlainText(label, value))
    toast("$label disalin")
}

fun clock(date: Date?): String = if (date == null) "" else SimpleDateFormat("HH:mm", Locale.US).format(date)

fun listTime(date: Date?): String {
    if (date == null) return ""
    val day = SimpleDateFormat("yyyyMMdd", Locale.US)
    val pattern = if (day.format(date) == day.format(Date())) "HH:mm" else "dd/MM"
    return SimpleDateFormat(pattern, Locale.US).format(date)
}

fun statusText(user: User?): String = when {
    user == null || user.lastSeen == null -> ""
    user.online -> "online"
    else -> "terakhir dilihat " + SimpleDateFormat("dd/MM HH:mm", Locale.US).format(user.lastSeen)
}

fun Timestamp?.millis(): Long = this?.toDate()?.time ?: 0L
