package com.feiyl.app.v2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.firebase.firestore.FieldValue

private val FEIYL_TAGS = listOf("FAKE", "SCAM", "AUTHOR")

fun isTagOwner(): Boolean = auth.currentUser?.let { user -> user.email?.lowercase()?.let { it in OWNER_EMAILS } == true && user.isEmailVerified } == true

@Composable
fun TagLabel(tag: String, compact: Boolean = false) {
    val normalized = if (tag == "SCAME") "SCAM" else tag
    if (normalized !in FEIYL_TAGS) return
    val color = when (normalized) {
        "FAKE", "SCAM" -> androidx.compose.ui.graphics.Color(0xFFD94B4B)
        else -> androidx.compose.ui.graphics.Color(0xFF369FE0)
    }
    // Telegram-style status stamp: thin outline, uppercase text, no emoji glyph.
    Surface(
        color = androidx.compose.ui.graphics.Color.Transparent,
        shape = RoundedCornerShape(2.dp),
        modifier = Modifier.border(1.dp, color, RoundedCornerShape(2.dp))
    ) {
        Text(
            normalized,
            Modifier.padding(horizontal = if (compact) 3.dp else 4.dp, vertical = 1.dp),
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontSize = if (compact) 8.sp else 9.sp,
            lineHeight = if (compact) 9.sp else 10.sp,
            letterSpacing = 0.35.sp,
            fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            maxLines = 1
        )
    }
}

@Composable
fun TagBadges(tags: List<String>, modifier: Modifier = Modifier) {
    val valid = tags.map { if (it == "SCAME") "SCAM" else it }.filter { it in FEIYL_TAGS }.distinct()
    if (valid.isNotEmpty()) Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        valid.forEach { TagLabel(it) }
    }
}

@Composable
fun TagWarnings(tags: List<String>, modifier: Modifier = Modifier) {
    val normalized = tags.map { if (it == "SCAME") "SCAM" else it }.distinct()
    val warnings = normalized.mapNotNull { tag ->
        when (tag) {
            "SCAM" -> Triple("Scam warning", "Warning: Many users reported this account as a scam or a fake account. Please be careful, especially if it asks you for money.", androidx.compose.ui.graphics.Color(0xFFFF9638))
            "FAKE" -> Triple("Fake account warning", "Warning: Many users report that this account impersonates a famous person or organisation.", androidx.compose.ui.graphics.Color(0xFFE34F5F))
            "AUTHOR" -> Triple("Author", "Author: This account is recognized as an author or content creator on Feiyl.", androidx.compose.ui.graphics.Color(0xFF369FE0))
            else -> null
        }
    }
    if (warnings.isNotEmpty()) Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        warnings.forEach { (title, message, color) ->
            Surface(
                color = color.copy(alpha = .10f),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(13.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = androidx.compose.ui.Alignment.Top) {
                    androidx.compose.material3.Icon(
                        if (title == "Author") FeiylIcons.Author else FeiylIcons.Warning,
                        contentDescription = null, tint = color, modifier = Modifier.size(20.dp)
                    )
                    Column(Modifier.weight(1f)) {
                        Text(title, color = color, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                        Text(message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        }
    }
}

@Composable
fun TagManagerScreen(nav: Nav) {
    val context = LocalContext.current
    var target by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    var targetType by remember { mutableStateOf("user") }
    var targetId by remember { mutableStateOf("") }
    var targetName by remember { mutableStateOf("") }
    var tags by remember { mutableStateOf(setOf<String>()) }
    var busy by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        BackBar("Tag Manager") { nav.back() }
        if (!isTagOwner()) { Hint("Hanya tiga akun owner Feiyl terverifikasi yang dapat mengakses Tag Manager."); return@Column }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("Kelola tag pengguna dan channel", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(target, { target = it }, Modifier.fillMaxWidth(), label = { Text("Username / ID pengguna atau channel") }, singleLine = true)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(targetType == "user", { targetType = "user" }, label = { Text("Pengguna") })
                FilterChip(targetType == "room", { targetType = "room" }, label = { Text("Channel") })
                Button(enabled = target.isNotBlank() && !busy, onClick = {
                    busy = true; status = "Mencari..."; targetId = ""; tags = emptySet()
                    val key = target.trim().removePrefix("@")
                    fun found(id: String, name: String, existing: List<String>) {
                        targetId = id; targetName = name; tags = existing.map { if (it == "SCAME") "SCAM" else it }.filter { it in FEIYL_TAGS }.toSet(); status = "Target ditemukan"; busy = false
                    }
                    if (targetType == "user") {
                        val lookup = if (key.matches(Regex("^[0-9]{4,64}$"))) db.collection("accountIds").document(key).get().continueWithTask { task ->
                            val uid = task.result?.getString("uid") ?: key
                            db.collection("users").document(uid).get()
                        } else if (key.matches(Regex("^[a-z0-9_]{3,20}$"))) db.collection("usernames").document(key.lowercase()).get().continueWithTask { task ->
                            val uid = task.result?.getString("uid") ?: ""
                            if (uid.isBlank()) throw Exception("Username pengguna tidak ditemukan")
                            db.collection("users").document(uid).get()
                        } else db.collection("users").document(key).get()
                        lookup.addOnSuccessListener { d -> if (d.exists()) found(d.id, "@${d.getString("username") ?: d.id}", d.get("tags") as? List<String> ?: emptyList()) else { status = "Pengguna tidak ditemukan"; busy = false } }
                            .addOnFailureListener { status = it.localizedMessage ?: "Gagal mencari pengguna"; busy = false }
                    } else {
                        val lookup = if (key.matches(Regex("^[a-z0-9_]{3,20}$"))) db.collection("usernames").document(key.lowercase()).get().continueWithTask { task ->
                            val room = task.result?.getString("room") ?: ""
                            if (room.isBlank()) throw Exception("Channel tidak ditemukan")
                            db.collection("rooms").document(room).get()
                        } else db.collection("rooms").document(key).get()
                        lookup.addOnSuccessListener { d -> if (d.exists() && d.getString("type") == "channel") found(d.id, d.getString("title") ?: d.id, d.get("tags") as? List<String> ?: emptyList()) else { status = "Channel tidak ditemukan"; busy = false } }
                            .addOnFailureListener { status = it.localizedMessage ?: "Gagal mencari channel"; busy = false }
                    }
                }) { Text("Cari") }
            }
            if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
            if (targetId.isNotBlank()) {
                Spacer(Modifier.height(8.dp)); Text(targetName, style = MaterialTheme.typography.titleMedium)
                Text("ID: $targetId", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TagBadges(tags.toList(), Modifier.padding(vertical = 12.dp))
                FEIYL_TAGS.forEach { tag ->
                    val desc = when (tag) { "FAKE" -> "Peringatan akun palsu"; "SCAM" -> "Akun terindikasi penipuan"; else -> "Kreator atau penulis" }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) { Text(tag, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold); Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Checkbox(tags.contains(tag), { checked -> tags = if (checked) tags + tag else tags - tag })
                    }
                }
                Button(enabled = !busy, onClick = {
                    busy = true
                    db.collection(if (targetType == "user") "users" else "rooms").document(targetId)
                        .update("tags", tags.toList().sorted())
                        .addOnSuccessListener { status = "Tag berhasil disimpan"; busy = false }
                        .addOnFailureListener { status = explain(it); busy = false }
                }, modifier = Modifier.fillMaxWidth()) { Text(if (busy) "Memproses..." else "Simpan tag") }
            }
        }
    }
}
