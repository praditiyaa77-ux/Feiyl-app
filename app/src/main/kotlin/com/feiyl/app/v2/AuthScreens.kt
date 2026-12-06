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


/** Menjaga ID numerik akun lama, sekaligus memigrasikan akun owner ke ID tetap. */
private val assigningAccountIds = mutableSetOf<String>()

fun assignAccountIdIfMissing(uid: String, email: String?) {
    val normalizedEmail = email?.trim()?.lowercase().orEmpty()
    val fixedOwnerId = if (auth.currentUser?.isEmailVerified == true) OWNER_ACCOUNT_IDS[normalizedEmail] else null
    if (fixedOwnerId == null && assigningAccountIds.contains(uid)) return
    if (!assigningAccountIds.add(uid)) return

    db.collection("users").document(uid).get().addOnCompleteListener { read ->
        if (!read.isSuccessful || read.result == null || !read.result.exists()) {
            assigningAccountIds.remove(uid)
            return@addOnCompleteListener
        }
        val userRef = db.collection("users").document(uid)
        val currentId = read.result.getString("accountId").orEmpty()
        val targetId = fixedOwnerId ?: currentId.ifBlank { newAccountId(email) }

        if (targetId == currentId) {
            assigningAccountIds.remove(uid)
            return@addOnCompleteListener
        }

        val targetRef = db.collection("accountIds").document(targetId)
        targetRef.get().addOnSuccessListener { targetDoc ->
            if (targetDoc.exists() && targetDoc.getString("uid") != uid) {
                assigningAccountIds.remove(uid)
                return@addOnSuccessListener
            }
            val batch = db.batch()
            if (!targetDoc.exists()) batch.set(targetRef, mapOf("uid" to uid))

            if (currentId.isNotBlank() && currentId != targetId) {
                val oldRef = db.collection("accountIds").document(currentId)
                oldRef.get().addOnSuccessListener { oldDoc ->
                    if (oldDoc.exists() && oldDoc.getString("uid") == uid) batch.delete(oldRef)
                    batch.update(userRef, "accountId", targetId)
                    batch.commit()
                        .addOnFailureListener { assigningAccountIds.remove(uid) }
                        .addOnSuccessListener { assigningAccountIds.remove(uid); Users.load(uid) }
                }.addOnFailureListener { assigningAccountIds.remove(uid) }
            } else {
                batch.update(userRef, "accountId", targetId)
                batch.commit()
                    .addOnFailureListener { assigningAccountIds.remove(uid) }
                    .addOnSuccessListener { assigningAccountIds.remove(uid); Users.load(uid) }
            }
        }.addOnFailureListener { assigningAccountIds.remove(uid) }
    }
}
