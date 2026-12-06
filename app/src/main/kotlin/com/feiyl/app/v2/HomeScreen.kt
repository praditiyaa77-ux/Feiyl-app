package com.feiyl.app.v2

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontWeight
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue

private val tabs = listOf("Chats", "Kontak", "Berita", "Pengaturan", "Profil")

@Composable
fun HomeScreen(nav: Nav, me: User, theme: Int, onTheme: (Int) -> Unit) {
    var menu by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                expandedHeight = 56.dp,
                title = { Text(if (nav.tab == 0) "Feiyl" else tabs[nav.tab], fontWeight = FontWeight.SemiBold) },
                actions = { IconButton({ nav.go(Screen.Search) }) { Icon(FeiylIcons.Search, "Cari") } },
                colors = TopAppBarDefaults.centerAlignedTopAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Row(Modifier.fillMaxWidth().navigationBarsPadding().height(58.dp), verticalAlignment = Alignment.CenterVertically) {
                    val icons = listOf(FeiylIcons.Chats, FeiylIcons.Contacts, Icons.Filled.DateRange, FeiylIcons.Settings, FeiylIcons.Profile)
                    tabs.forEachIndexed { index, label ->
                        val selected = nav.tab == index
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clickable { nav.tab = index }.padding(top = 7.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(icons[index], label, tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                            Text(label, style = MaterialTheme.typography.labelSmall, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        floatingActionButton = {
            if (nav.tab == 0) Box {
                FloatingActionButton({ menu = true }, containerColor = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) { Icon(FeiylIcons.Add, "Baru") }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem({ Text("Chat baru") }, { menu = false; nav.go(Screen.Search) })
                    DropdownMenuItem({ Text("Group baru") }, { menu = false; nav.go(Screen.NewRoom("group")) })
                    DropdownMenuItem({ Text("Channel baru") }, { menu = false; nav.go(Screen.NewRoom("channel")) })
                    DropdownMenuItem({ Text("Pesan Tersimpan") }, {
                        menu = false
                        openSaved(context, me) { nav.go(Screen.Chat(it, me.id)) }
                    })
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (nav.tab) {
                0 -> ChatList(nav, me)
                1 -> Contacts(nav, me)
                2 -> NewsFeed(nav, me)
                3 -> SettingsTab(nav, theme, onTheme)
                else -> MyProfile(nav, me)
            }
        }
    }
}

private data class Entry(
    val screen: Screen, val kind: Int, val seed: String, val title: String,
    val last: String, val time: Long, val unread: Boolean, val photo: String = "", val chat: String = "", val tags: List<String> = emptyList()
)

@Composable
private fun ChatList(nav: Nav, me: User) {
    var chats by remember { mutableStateOf<List<DocumentSnapshot>>(emptyList()) }
    var rooms by remember { mutableStateOf<List<DocumentSnapshot>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    var filter by remember { mutableIntStateOf(0) }
    var archived by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showArchive by remember { mutableStateOf(false) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val archive = db.collection("users").document(me.id).collection("archived")
    BackHandler(enabled = showArchive) { showArchive = false }

    DisposableEffect(me.id) {
        val listener = archive.addSnapshotListener { snap, e ->
            if (e != null) error = explain(e) else archived = snap?.documents?.map { it.id }?.toSet() ?: emptySet()
        }
        onDispose { listener.remove() }
    }

    DisposableEffect(me.id) {
        val a = db.collection("chats").whereArrayContains("members", me.id).addSnapshotListener { snap, e ->
            if (e != null) error = explain(e) else chats = snap?.documents ?: emptyList()
        }
        val b = db.collection("rooms").whereArrayContains("members", me.id).addSnapshotListener { snap, e ->
            if (e != null) error = explain(e) else rooms = snap?.documents ?: emptyList()
        }
        onDispose { a.remove(); b.remove() }
    }

    val entries = mutableListOf<Entry>()
    for (doc in chats) {
        val members = doc.stringList("members")
        val other = members.firstOrNull { it != me.id } ?: members.firstOrNull() ?: continue
        val user = userOf(other)
        val oldName = (doc.get("names") as? Map<*, *>)?.get(other) as? String
        val updated = doc.time("updatedAt")?.time ?: 0L
        val read = ((doc.get("read") as? Map<*, *>)?.get(me.id) as? Timestamp).millis()
        val lastFrom = doc.getString("lastFrom")
        entries.add(
            Entry(
                Screen.Chat(doc.id, other), 1, other, if (other == me.id) SAVED_TITLE else user?.title ?: oldName ?: "...",
                doc.getString("last") ?: "Belum ada pesan", updated,
                lastFrom != null && lastFrom != me.id && updated > read, user?.photo ?: "", doc.id, user?.tags ?: emptyList()
            )
        )
    }
    for (doc in rooms) {
        val room = doc.toRoom()
        entries.add(
            Entry(
                Screen.Group(room.id), if (room.isChannel) 3 else 2, room.id, room.title,
                doc.getString("last") ?: "${room.kind} dibuat",
                doc.time("updatedAt")?.time ?: 0L, false, room.photo, room.id, room.tags
            )
        )
    }
    val hidden = entries.count { it.chat in archived }
    val shown = entries.filter { (it.chat in archived) == showArchive && (filter == 0 || (filter == 4 && it.unread) || it.kind == filter) }
        .sortedWith(compareByDescending<Entry> { it.chat in Prefs.pinnedChats }.thenByDescending { it.time })

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
            listOf("Semua", "Pribadi", "Group", "Channel", "Belum dibaca").forEachIndexed { index, label ->
                FilterChip(filter == index, { filter = index }, { Text(label) }, Modifier.padding(end = 8.dp))
            }
        }
        if (error.isNotEmpty()) Hint(error)
        if (showArchive) TextButton({ showArchive = false }) { Text("← Kembali dari Arsip") }
        else if (hidden > 0) TextButton({ showArchive = true }, Modifier.padding(horizontal = 8.dp)) { Text("Arsip ($hidden)") }
        if (shown.isEmpty()) Hint(if (showArchive) "Arsip kosong" else "Belum ada chat. Tekan + untuk mulai.")
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.kind.toString() + it.seed }) { e ->
                val mark = when (e.kind) { 2 -> "Group · "; 3 -> "Channel · "; else -> "" }
                Box {
                    Row2(
                        e.seed, e.title, mark + e.last, (if (e.chat in Prefs.pinnedChats) "Dipin  " else "") + listTime(if (e.time == 0L) null else java.util.Date(e.time)), e.unread, e.photo,
                        verifiedOf(if (e.kind == 1) e.seed else ""), onLongClick = { menuFor = e.chat }, tags = e.tags
                    ) {
                        nav.go(e.screen)
                    }
                    DropdownMenu(menuFor == e.chat, { menuFor = null }) {
                        val isArchived = e.chat in archived
                        DropdownMenuItem({ Text(if (e.chat in Prefs.pinnedChats) "Lepas pin chat" else "Pin chat") }, {
                            menuFor = null
                            Prefs.togglePinned(context, e.chat)
                        })
                        DropdownMenuItem({ Text(if (isArchived) "Keluarkan dari arsip" else "Arsipkan") }, {
                            menuFor = null
                            val item = archive.document(e.chat)
                            val task = if (isArchived) item.delete() else item.set(mapOf("at" to FieldValue.serverTimestamp()))
                            task.addOnFailureListener { context.toast(explain(it)) }
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun Contacts(nav: Nav, me: User) {
    var ids by remember { mutableStateOf<List<String>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    DisposableEffect(me.id) {
        val listener = db.collection("users").document(me.id).collection("contacts").addSnapshotListener { snap, e ->
            if (e != null) error = explain(e) else ids = snap?.documents?.map { it.id } ?: emptyList()
        }
        onDispose { listener.remove() }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        if (error.isNotEmpty()) item { Hint(error) }
        else if (ids.isEmpty()) item { Hint("Belum ada kontak. Cari username teman, lalu tekan Simpan kontak.") }
        items(ids, key = { it }) { id ->
            val user = userOf(id)
            Row2(id, user?.title ?: "...", if (user == null) "" else "@" + user.username, photo = user?.photo ?: "", verified = verifiedOf(id), tags = user?.tags ?: emptyList()) {
                nav.go(Screen.Profile(id))
            }
        }
    }
}

@Composable
private fun SettingsTab(nav: Nav, theme: Int, onTheme: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Card(Modifier.fillMaxWidth().padding(bottom = 16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(16.dp)) { ChatSettings() }
        }
        if (isTagOwner()) {
            OutlinedButton(onClick = { nav.go(Screen.TagManager) }, modifier = Modifier.fillMaxWidth()) { Text("Tag Manager") }
        }
        Text("Tema", color = MaterialTheme.colorScheme.primary)
        listOf("Ikut sistem", "Terang", "Gelap").forEachIndexed { index, label ->
            Row(
                Modifier.fillMaxWidth().clickable { onTheme(index) }.padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(theme == index, { onTheme(index) })
                Text(label)
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 10.dp))
        val context = LocalContext.current
        var licenses by remember { mutableStateOf(false) }
        // versi dibaca dari build.gradle supaya selalu sinkron
        val version = remember {
            try { context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "" } catch (e: Exception) { "" }
        }
        Text("Feiyl App! versi $version", color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton({ licenses = true }) { Text("Lisensi dan atribusi") }
        if (licenses) AlertDialog(
            onDismissRequest = { licenses = false },
            title = { Text("Lisensi dan atribusi") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Emoji menggunakan font Apple Color Emoji dari file TTF yang disertakan di aplikasi.")
                    Spacer(Modifier.height(8.dp))
                    Text("Hak cipta dan ketentuan penggunaan font tetap mengikuti pemiliknya, Apple. Lisensi kode proyek sumber tidak otomatis memberi lisensi atas artwork/font Apple.")
                    Spacer(Modifier.height(8.dp))
                    Text("Ikon navigasi dan aksi aplikasi tetap berupa vector, bukan emoji.")
                }
            },
            confirmButton = { TextButton({ licenses = false }) { Text("Tutup") } }
        )
        TextButton({
            Users.clear()
            Verified.clear()
            auth.signOut()
        }) { Text("Keluar akun", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun MyProfile(nav: Nav, me: User) {
    val context = LocalContext.current
    var viewPhoto by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (Media.pending > 0) LinearProgressIndicator(Modifier.fillMaxWidth())
            Avatar(me.id, me.title, 104.dp, me.photo, onClick = if (me.photo.isNotEmpty()) ({ viewPhoto = true }) else null)
            Spacer(Modifier.height(12.dp))
            val verified = verifiedOf(me.id)
            TitleWithBadge(me.title, verified, style = MaterialTheme.typography.headlineSmall, badge = 22.dp, tags = me.tags)
            Text(if (me.online) "online" else "Tele Apps", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TagWarnings(me.tags, Modifier.fillMaxWidth().padding(top = 10.dp))
            if (!verified && Verified.isOwnerAccount()) {
                Text(Verified.status.ifEmpty { "Centang biru owner belum aktif." },
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp))
                Row {
                    TextButton({ Verified.claimIfOwner(context) }) { Text("Cek sekarang") }
                    TextButton({ Verified.resendMail(context) }) { Text("Kirim ulang email") }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                OutlinedButton(onClick = { nav.go(Screen.EditProfile) }, modifier = Modifier.weight(1f)) {
                    Icon(FeiylIcons.Attach, null); Spacer(Modifier.width(6.dp)); Text("Foto / info")
                }
                Button(onClick = { nav.go(Screen.EditProfile) }, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Filled.Edit, null); Spacer(Modifier.width(6.dp)); Text("Edit profil")
                }
            }
        }
        Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
            shape = RoundedCornerShape(22.dp)) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                InfoItem("ID akun · ketuk untuk salin", me.accountId.ifBlank { me.id }) {
                    context.copy("ID akun", me.accountId.ifBlank { me.id })
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                InfoItem("Username", "@" + me.username) { context.copy("Username", "@" + me.username) }
                if (me.about.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                    InfoItem("Bio", me.about, null)
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .45f))
                InfoItem("Email", auth.currentUser?.email.orEmpty(), null)
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (viewPhoto && me.photo.isNotEmpty()) ImageViewer(me.photo) { viewPhoto = false }
}

@Composable
fun InfoItem(label: String, value: String, onClick: (() -> Unit)?) {
    Column(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp)
    ) {
        EmojiText(value)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
