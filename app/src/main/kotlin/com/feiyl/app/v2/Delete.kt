package com.feiyl.app.v2

import android.content.Context
import androidx.compose.runtime.mutableStateMapOf
import com.google.firebase.firestore.DocumentSnapshot

/** "Hapus untuk saya": ID pesan disembunyikan di HP ini saja. */
object Hidden {
    private val ids = mutableStateMapOf<String, Boolean>()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("feiyl", Context.MODE_PRIVATE)

    fun load(context: Context) {
        prefs(context).getStringSet("hidden", emptySet())?.forEach { ids[it] = true }
    }

    fun has(id: String): Boolean = ids[id] == true

    fun hide(context: Context, id: String) {
        ids[id] = true
        prefs(context).edit().putStringSet("hidden", ids.keys.toSet()).apply()
    }
}

/** "Hapus untuk semua": dokumen pesan dihapus, lalu file medianya di server (hanya milik sendiri). */
fun deleteForAll(context: Context, t: Dest, doc: DocumentSnapshot, newest: Boolean) {
    val app = context.applicationContext
    val mine = doc.getString("from") == t.uid
    val files = listOfNotNull(doc.getString("media"), doc.getString("thumb")).filter { it.isNotEmpty() }
    doc.reference.delete()
        .addOnSuccessListener {
            // salinan terusan memakai file milik pesan asli, jadi filenya tidak ikut dihapus
            if (mine && files.isNotEmpty() && doc.getString("fwd") == null) Media.deleteFiles(app, files)
            // supaya isi pesan tidak tertinggal di daftar chat
            if (newest) db.collection(t.collection).document(t.id).update("last", "Pesan dihapus")
        }
        .addOnFailureListener { app.toast(explain(it)) }
}
