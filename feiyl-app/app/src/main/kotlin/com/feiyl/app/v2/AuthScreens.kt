package com.feiyl.app.v2

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.google.firebase.firestore.SetOptions
import java.security.SecureRandom
import java.util.Calendar

@Composable
fun LoginScreen() {
    val context = LocalContext.current
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }

    fun submit(create: Boolean) {
        val address = email.trim()
        if (address.isEmpty() || password.length < 6) {
            context.toast("Isi email dan password minimal 6 karakter")
            return
        }
        busy = true
        val task = if (create) auth.createUserWithEmailAndPassword(address, password)
        else auth.signInWithEmailAndPassword(address, password)
        task.addOnFailureListener {
            busy = false
            context.toast(it.localizedMessage ?: "Gagal")
        }
    }

    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Avatar("Feiyl", "F", 96.dp)
        Spacer(Modifier.height(16.dp))
        Text("Feiyl App!", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(28.dp))
        OutlinedTextField(
            email, { email = it }, Modifier.fillMaxWidth(), label = { Text("Email") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email)
        )
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            password, { password = it }, Modifier.fillMaxWidth(), label = { Text("Password") }, singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
        )
        Spacer(Modifier.height(20.dp))
        Button({ submit(false) }, Modifier.fillMaxWidth(), enabled = !busy) { Text("Masuk") }
        TextButton({ submit(true) }, enabled = !busy) { Text("Daftar akun baru") }
    }
}

@Composable
fun UsernameScreen(uid: String) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().padding(28.dp), verticalArrangement = Arrangement.Center) {
        Text("Pilih username", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            name, { name = it.lowercase().trim() }, Modifier.fillMaxWidth(),
            label = { Text("huruf kecil, angka, _ (3-20)") }, prefix = { Text("@") }, singleLine = true
        )
        Spacer(Modifier.height(16.dp))
        Button({
            if (!HANDLE.matches(name)) {
                context.toast("Format username salah")
                return@Button
            }
            val accountId = newAccountId(auth.currentUser?.email)
            val batch = db.batch()
            batch.set(db.collection("usernames").document(name), mapOf("uid" to uid))
            batch.set(db.collection("accountIds").document(accountId), mapOf("uid" to uid))
            batch.set(db.collection("users").document(uid), mapOf(
                "username" to name, "accountId" to accountId, "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            ), SetOptions.merge())
            batch.commit().addOnFailureListener { context.toast("Username atau ID sudah dipakai. Coba simpan lagi.") }
        }, Modifier.fillMaxWidth()) { Text("Simpan") }
        TextButton({ auth.signOut() }) { Text("Keluar") }
    }
}


/** Backfill ID numerik untuk akun yang dibuat sebelum sistem ID cantik tersedia. */
private val assigningAccountIds = mutableSetOf<String>()

fun assignAccountIdIfMissing(uid: String, email: String?) {
    if (!assigningAccountIds.add(uid)) return
    db.collection("users").document(uid).get().addOnCompleteListener { read ->
        if (!read.isSuccessful || read.result == null || !read.result.exists()
            || !read.result.getString("accountId").isNullOrBlank()) {
            assigningAccountIds.remove(uid)
            return@addOnCompleteListener
        }
        val fixed = OWNER_ACCOUNT_IDS[email?.lowercase().orEmpty()]
        fun attempt(left: Int) {
            if (left <= 0) {
                assigningAccountIds.remove(uid)
                return
            }
            val id = fixed ?: newAccountId(email)
            val batch = db.batch()
            batch.set(db.collection("accountIds").document(id), mapOf("uid" to uid))
            batch.update(db.collection("users").document(uid), "accountId", id)
            batch.commit()
                .addOnSuccessListener { assigningAccountIds.remove(uid) }
                .addOnFailureListener {
                    if (fixed == null) attempt(left - 1)
                    else assigningAccountIds.remove(uid)
                }
        }
        attempt(5)
    }
}
