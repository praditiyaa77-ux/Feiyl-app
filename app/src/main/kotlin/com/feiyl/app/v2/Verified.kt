package com.feiyl.app.v2

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.FieldValue

/**
 * Status centang biru. Sumber kebenaran: dokumen `verified/{uid}` di Firestore.
 * Dokumen itu TIDAK bisa ditulis dari app biasa: rules hanya mengizinkan create untuk akun
 * dengan token email_verified = true dan email owner, update/delete dilarang total.
 * Field `verified` di dokumen `users` tidak pernah dibaca (dan diblokir rules).
 */
object Verified {
    val cache = mutableStateMapOf<String, Boolean>()
    private val loading = mutableSetOf<String>()
    private val fetched = mutableMapOf<String, Long>()
    private var mailSent = false
    private var claiming = false

    fun load(uid: String) {
        if (uid.isEmpty()) return
        val now = System.currentTimeMillis()
        // yang sudah terverifikasi cukup dicek sekali per sesi, yang belum dicek ulang tiap 10 menit
        if (cache[uid] == true) return
        if (uid in cache && now - (fetched[uid] ?: 0L) < 600_000L) return
        if (!loading.add(uid)) return
        db.collection("verified").document(uid).get()
            .addOnSuccessListener {
                cache[uid] = it.exists()
                fetched[uid] = now
            }
            .addOnCompleteListener { loading.remove(uid) }
    }

    fun clear() {
        cache.clear()
        loading.clear()
        fetched.clear()
        mailSent = false
        claiming = false
    }

    /**
     * Akun owner mengklaim centang birunya sendiri. Aman karena rules menolak kecuali token Firebase
     * berisi email owner DAN email_verified = true. Email belum terverifikasi -> kirim email verifikasi.
     */
    fun claimIfOwner(context: Context) {
        val user = auth.currentUser ?: return
        val email = user.email?.lowercase() ?: return
        if (email !in OWNER_EMAILS || cache[user.uid] == true || claiming) return
        claiming = true
        db.collection("verified").document(user.uid).get().addOnSuccessListener { doc ->
            if (doc.exists()) {
                cache[user.uid] = true
                claiming = false
                return@addOnSuccessListener
            }
            user.reload().addOnCompleteListener {
                val fresh = auth.currentUser
                if (fresh == null) {
                    claiming = false
                } else if (!fresh.isEmailVerified) {
                    claiming = false
                    if (!mailSent) {
                        mailSent = true
                        fresh.sendEmailVerification()
                        context.toast("Email owner belum terverifikasi. Buka link di email dari Firebase, lalu kembali ke app.")
                    }
                } else {
                    // token baru supaya klaim email_verified ikut terbawa
                    fresh.getIdToken(true).addOnCompleteListener {
                        db.collection("verified").document(fresh.uid)
                            .set(mapOf("role" to "owner", "at" to FieldValue.serverTimestamp()))
                            .addOnSuccessListener { cache[fresh.uid] = true }
                            .addOnFailureListener { context.toast(explain(it)) }
                            .addOnCompleteListener { claiming = false }
                    }
                }
            }
        }.addOnFailureListener { claiming = false }
    }
}

@Composable
fun verifiedOf(uid: String): Boolean {
    LaunchedEffect(uid) { Verified.load(uid) }
    return uid.isNotEmpty() && Verified.cache[uid] == true
}

@Composable
fun VerifiedBadge(size: Dp = 16.dp, modifier: Modifier = Modifier) {
    Image(FeiylIcons.Verified, "Akun terverifikasi", modifier.size(size))
}

/** Nama + centang biru di sebelahnya. Nama dipotong dulu kalau sempit, badge tidak ikut terpotong. */
@Composable
fun TitleWithBadge(
    text: String, verified: Boolean, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current,
    fontSize: TextUnit = TextUnit.Unspecified, fontWeight: FontWeight? = null, color: Color = Color.Unspecified,
    badge: Dp = 16.dp, maxLines: Int = 1
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        EmojiText(
            text, Modifier.weight(1f, fill = false), fontSize = fontSize, color = color, fontWeight = fontWeight,
            maxLines = maxLines, overflow = TextOverflow.Ellipsis, style = style
        )
        if (verified) {
            Spacer(Modifier.width(4.dp))
            VerifiedBadge(badge)
        }
    }
}
