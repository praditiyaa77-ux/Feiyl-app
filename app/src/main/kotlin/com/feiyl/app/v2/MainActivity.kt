package com.feiyl.app.v2

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.MetadataChanges

/** true selama aplikasi terlihat; dipakai supaya pesan tidak ditandai dibaca saat app di background. */
val foreground = mutableStateOf(false)

sealed interface Screen {
    data object Home : Screen
    data object Search : Screen
    data object EditProfile : Screen
    data object TagManager : Screen
    data class Profile(val uid: String) : Screen
    data class Chat(val chatId: String, val other: String) : Screen
    data class Group(val roomId: String) : Screen
    data class RoomInfo(val roomId: String) : Screen
    data class NewRoom(val type: String) : Screen
}

class Nav {
    private val stack = mutableStateListOf<Screen>(Screen.Home)
    val current: Screen get() = stack.last()
    val canBack: Boolean get() = stack.size > 1
    var tab by mutableIntStateOf(0)

    fun go(screen: Screen) { stack.add(screen) }
    fun back() { if (canBack) stack.removeAt(stack.lastIndex) }
    fun replace(screen: Screen) { back(); go(screen) }
    fun reset() {
        while (canBack) back()
        tab = 0
    }
}

class MainActivity : ComponentActivity() {
    private val handler = Handler(Looper.getMainLooper())
    private val beat = object : Runnable {
        override fun run() {
            val uid = auth.currentUser?.uid
            // hanya setelah punya username, supaya dokumen user tidak dibuat duluan
            if (uid != null && Users.cache[uid]?.username?.isNotEmpty() == true) heartbeat(uid)
            handler.postDelayed(this, 45_000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Hidden.load(this)
        val prefs = getSharedPreferences("feiyl", Context.MODE_PRIVATE)
        setContent {
            var theme by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
            FeiylTheme(theme) {
                App(theme) {
                    theme = it
                    prefs.edit().putInt("theme", it).apply()
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        foreground.value = true
        handler.post(beat)
    }

    override fun onPause() {
        super.onPause()
        foreground.value = false
        handler.removeCallbacks(beat)
    }
}

@Composable
private fun App(theme: Int, onTheme: (Int) -> Unit) {
    var uid by remember { mutableStateOf(auth.currentUser?.uid) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { uid = it.currentUser?.uid }
        auth.addAuthStateListener(listener)
        onDispose { auth.removeAuthStateListener(listener) }
    }
    val id = uid
    if (id == null) LoginScreen() else key(id) { SignedIn(id, theme, onTheme) }
}

@Composable
private fun SignedIn(uid: String, theme: Int, onTheme: (Int) -> Unit) {
    val nav = remember { Nav() }
    var me by remember { mutableStateOf<User?>(null) }
    var error by remember { mutableStateOf("") }
    val context = LocalContext.current

    // akun owner mengklaim centang biru; dicoba lagi tiap app kembali terlihat (mis. setelah verifikasi email)
    LaunchedEffect(uid, foreground.value) { if (foreground.value) Verified.claimIfOwner(context) }

    DisposableEffect(uid) {
        val listener = db.collection("users").document(uid).addSnapshotListener(MetadataChanges.INCLUDE) { doc, e ->
            if (e != null) error = explain(e)
            // abaikan "belum ada username" yang cuma dari cache offline
            else if (doc != null && (!doc.metadata.isFromCache || doc.getString("username") != null)
                && (!doc.metadata.hasPendingWrites() || me?.username?.isNotEmpty() == true)
            ) {
                val user = doc.toUser()
                if (user.username.isNotEmpty() && user.accountId.isBlank()) assignAccountIdIfMissing(uid, auth.currentUser?.email)
                me = user
                if (!doc.metadata.hasPendingWrites() && user.username.isNotEmpty()) {
                    val first = Users.cache[uid] == null
                    Users.cache[uid] = user
                    if (first) heartbeat(uid)
                }
            }
        }
        onDispose { listener.remove() }
    }

    val user = me
    when {
        user == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            if (error.isEmpty()) CircularProgressIndicator() else Hint(error)
        }
        user.username.isEmpty() -> UsernameScreen(uid)
        else -> {
            BackHandler(enabled = nav.canBack) { nav.back() }
            val screen = nav.current
            key(screen) {
                when (screen) {
                    Screen.Home -> HomeScreen(nav, user, theme, onTheme)
                    Screen.Search -> SearchScreen(nav, user)
                    Screen.EditProfile -> EditProfileScreen(nav, user)
                    Screen.TagManager -> TagManagerScreen(nav)
                    is Screen.Profile -> ProfileScreen(nav, user, screen.uid)
                    is Screen.Chat -> PrivateChatScreen(nav, user, screen.chatId, screen.other)
                    is Screen.Group -> RoomScreen(nav, user, screen.roomId)
                    is Screen.RoomInfo -> RoomInfoScreen(nav, user, screen.roomId)
                    is Screen.NewRoom -> NewRoomScreen(nav, user, screen.type)
                }
            }
        }
    }
}
