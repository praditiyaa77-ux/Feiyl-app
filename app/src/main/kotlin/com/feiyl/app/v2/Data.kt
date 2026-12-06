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

data class User(
    val id: String, val username: String, val name: String, val about: String, val lastSeen: Date?,
    val photo: String = "", val accountId: String = "", val tags: List<String> = emptyList()
) {
    val title: String get() = name.ifBlank { username.ifBlank { "Tanpa nama" } }
    val online: Boolean get() = lastSeen != null && System.currentTimeMillis() - lastSeen.time < 90_000
}

/** Pesan yang dipin: ID pesan, UID yang mem-pin, waktu pin. Tersimpan di field `pin` pada dokumen chat/room. */
class Pin(val id: String, val by: String, val at: Date?)

data class Room(
    val id: String, val type: String, val title: String, val about: String, val username: String,
    val owner: String, val members: List<String>, val photo: String = "",
    val admins: List<String> = emptyList(), val pinMembers: Boolean = false, val pin: Pin? = null, val tags: List<String> = emptyList()
) {
    /** Hak pin/unpin: owner dan admin selalu; anggota biasa hanya di group yang mengizinkan (bukan channel). */
    fun canPin(uid: String): Boolean = uid == owner || uid in admins || (!isChannel && pinMembers)

    val isChannel: Boolean get() = type == "channel"
    val kind: String get() = if (isChannel) "Channel" else "Group"
    val countLabel: String get() = "${members.size} " + if (isChannel) "subscriber" else "anggota"
}

fun DocumentSnapshot.toUser() = User(
    id, getString("username") ?: "", getString("name") ?: "", getString("about") ?: "",
    getTimestamp("lastSeen")?.toDate(), getString("photo") ?: "", getString("accountId") ?: "", stringList("tags").map { if (it == "SCAME") "SCAM" else it }.filter { it in listOf("FAKE", "SCAM", "AUTHOR") }
)

fun DocumentSnapshot.stringList(field: String): List<String> =
    (get(field) as? List<*>)?.filterIsInstance<String>() ?: emptyList()

fun DocumentSnapshot.toPin(): Pin? {
    val map = get("pin") as? Map<*, *> ?: return null
    val id = map["id"] as? String ?: return null
    if (id.isEmpty()) return null
    return Pin(id, map["by"] as? String ?: "", (map["at"] as? Timestamp)?.toDate())
}

fun DocumentSnapshot.toRoom() = Room(
    id, getString("type") ?: "group", getString("title") ?: "", getString("about") ?: "",
    getString("username") ?: "", getString("owner") ?: "", stringList("members"),
    getString("photo") ?: "", stringList("admins"), getBoolean("pinMembers") ?: false, toPin(), stringList("tags").map { if (it == "SCAME") "SCAM" else it }.filter { it in listOf("FAKE", "SCAM", "AUTHOR") }
)

/** Pin satu pesan (menggantikan pin lama). Hanya field `pin` yang berubah, pesan tidak disentuh. */
fun pinMessage(context: Context, collection: String, id: String, uid: String, messageId: String) {
    db.collection(collection).document(id)
        .update("pin", mapOf("id" to messageId, "by" to uid, "at" to FieldValue.serverTimestamp()))
        .addOnFailureListener { context.toast(explain(it)) }
}

fun unpinMessage(context: Context, collection: String, id: String) {
    db.collection(collection).document(id).update("pin", FieldValue.delete())
        .addOnFailureListener { context.toast(explain(it)) }
}

fun DocumentSnapshot.time(field: String): Date? =
    getTimestamp(field, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)?.toDate()

/** Cache profil supaya nama pengirim tidak dibaca berulang-ulang. */
object Users {
    val cache = mutableStateMapOf<String, User>()
    private val loading = mutableSetOf<String>()
    private val fetched = mutableMapOf<String, Long>()

    /** Ambil ulang kalau data sudah lebih dari 5 menit, supaya foto/nama baru ikut muncul. */
    fun load(uid: String) {
        if (uid.isEmpty()) return
        val now = System.currentTimeMillis()
        if (uid in cache && now - (fetched[uid] ?: 0L) < 300_000L) return
        if (!loading.add(uid)) return
        db.collection("users").document(uid).get()
            .addOnSuccessListener {
                if (it.exists()) {
                    cache[uid] = it.toUser()
                    fetched[uid] = now
                }
            }
            .addOnCompleteListener { loading.remove(uid) }
    }

    fun clear() {
        cache.clear()
        loading.clear()
        fetched.clear()
    }
}

@Composable
fun userOf(uid: String): User? {
    LaunchedEffect(uid) { Users.load(uid) }
    return Users.cache[uid]
}

fun heartbeat(uid: String) {
    val seen: Any = if (Prefs.hideSeen) FieldValue.delete() else FieldValue.serverTimestamp()
    db.collection("users").document(uid)
        .set(mapOf("lastSeen" to seen), SetOptions.merge())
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

/** Tujuan pesan: chat pribadi ("chats") atau group/channel ("rooms"). */
class Dest(val collection: String, val id: String, val uid: String)

/** Isi pesan. type: text | image | video | voice. File media disimpan sebagai nama file di server media. */
class Outgoing(
    val type: String, val text: String = "", val media: String = "", val thumb: String = "",
    val dur: Int = 0, val w: Int = 0, val h: Int = 0,
    val extra: Map<String, Any> = emptyMap()
) {
    val preview: String get() = when (type) {
        "image" -> "Foto"
        "video" -> "Video"
        "voice" -> "Pesan suara"
        "file" -> "File"
        "poll" -> "Polling: " + text.take(70)
        "article" -> "Artikel: " + text.take(70)
        else -> text.take(80)
    }
}

/** Kirim pesan sekaligus update ringkasan di daftar chat. */
fun sendOutgoing(context: Context, t: Dest, m: Outgoing) {
    val parent = db.collection(t.collection).document(t.id)
    val data = mutableMapOf<String, Any>("from" to t.uid, "text" to m.text, "at" to FieldValue.serverTimestamp())
    data.putAll(m.extra)
    if (m.type != "text") {
        data["type"] = m.type
        if (m.media.isNotEmpty()) data["media"] = m.media
        if (m.thumb.isNotEmpty()) data["thumb"] = m.thumb
        if (m.dur > 0) data["dur"] = m.dur
        if (m.w > 0 && m.h > 0) {
            data["w"] = m.w
            data["h"] = m.h
        }
    }
    val batch = db.batch()
    batch.set(parent.collection("messages").document(), data)
    batch.set(
        parent,
        mapOf("last" to m.preview, "lastFrom" to t.uid, "updatedAt" to FieldValue.serverTimestamp()),
        SetOptions.merge()
    )
    batch.commit().addOnFailureListener { context.toast("Gagal kirim. " + explain(it)) }
}

fun sendMessage(context: Context, collection: String, id: String, uid: String, text: String) =
    sendOutgoing(context, Dest(collection, id, uid), Outgoing("text", text))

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
