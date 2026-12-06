package com.feiyl.app.v2

import android.content.Context
import android.os.Handler
import android.os.Looper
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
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

    /** Penjelasan kenapa centang owner belum muncul; ditampilkan di tab Profil. */
    var status by mutableStateOf("")
        private set

    fun isOwnerAccount(): Boolean = auth.currentUser?.email?.lowercase() in OWNER_EMAILS

    fun resendMail(context: Context) {
        auth.currentUser?.sendEmailVerification()
            ?.addOnSuccessListener { context.toast("Email verifikasi dikirim. Cek juga folder Spam.") }
            ?.addOnFailureListener { context.toast(it.localizedMessage ?: "Gagal mengirim email") }
    }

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
        status = ""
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
        status = "Memeriksa..."
        db.collection("verified").document(user.uid).get()
            .addOnSuccessListener { doc ->
                if (doc.exists()) {
                    user.reload().addOnSuccessListener {
                        val fresh = auth.currentUser
                        if (fresh?.isEmailVerified == true) {
                            fresh.getIdToken(true).addOnSuccessListener {
                                assignAccountIdIfMissing(fresh.uid, fresh.email)
                                done(fresh.uid)
                            }.addOnFailureListener { done(user.uid) }
                        } else done(user.uid)
                    }.addOnFailureListener { done(user.uid) }
                } else checkMail(context)
            }
            .addOnFailureListener { fail(explain(it)) }
    }

    private fun done(uid: String) {
        cache[uid] = true
        status = ""
        claiming = false
    }

    private fun fail(message: String) {
        status = message
        claiming = false
    }

    private fun checkMail(context: Context) {
        val user = auth.currentUser ?: return fail("Belum login")
        user.reload().addOnCompleteListener { reloaded ->
            val fresh = auth.currentUser
            if (!reloaded.isSuccessful || fresh == null) fail("Gagal memeriksa akun. Cek koneksi.")
            else if (!fresh.isEmailVerified) {
                fail("Email belum diverifikasi. Buka link di email dari Firebase (cek folder Spam), lalu tekan Cek sekarang.")
                if (!mailSent) {
                    mailSent = true
                    resendMail(context)
                }
            } else {
                // token baru supaya klaim email_verified ikut terbawa
                fresh.getIdToken(true)
                    .addOnSuccessListener {
                        assignAccountIdIfMissing(fresh.uid, fresh.email)
                        write(fresh.uid, 1)
                    }
                    .addOnFailureListener { fail(it.localizedMessage ?: "Gagal memperbarui sesi") }
            }
        }
    }

    private fun write(uid: String, retries: Int) {
        db.collection("verified").document(uid)
            .set(mapOf("role" to "owner", "at" to FieldValue.serverTimestamp()))
            .addOnSuccessListener { done(uid) }
            .addOnFailureListener {
                // token baru kadang belum terpakai pada percobaan pertama
                if (retries > 0) Handler(Looper.getMainLooper()).postDelayed({ write(uid, retries - 1) }, 3000)
                else fail("Ditolak server. Pastikan firestore.rules terbaru sudah di-Publish.")
            }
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
    badge: Dp = 16.dp, maxLines: Int = 1, tags: List<String> = emptyList()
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
        tags.map { if (it == "SCAME") "SCAM" else it }.distinct().filter { it in listOf("SCAM", "FAKE", "AUTHOR") }.forEach { tag ->
            Spacer(Modifier.width(4.dp))
            TagLabel(tag, compact = badge < 16.dp)
        }
    }
}
