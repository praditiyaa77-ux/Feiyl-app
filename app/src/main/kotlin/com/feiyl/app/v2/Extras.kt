package com.feiyl.app.v2

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

const val SAVED_TITLE = "Pesan Tersimpan"

/** Daftar ini harus sama dengan yang ada di firestore.rules (okReaction). */
private val REACTIONS = listOf("👍", "❤️", "🔥", "😂", "😮", "😢", "👎")

/** Pengaturan lokal di HP ini. */
object Prefs {
    var textSize by mutableIntStateOf(16)
    var corner by mutableIntStateOf(18)
    var accent by mutableIntStateOf(0)
    var wall by mutableIntStateOf(0)
    var enterSends by mutableStateOf(false)
    var hideSeen by mutableStateOf(false)
    var pinnedChats by mutableStateOf<Set<String>>(emptySet())

    val accents = listOf(Color(0xFF2F8CFF), Color(0xFF2EA66F), Color(0xFF8E6CEF), Color(0xFFE5678F), Color(0xFFE08A2E))
    val walls = listOf(Color.Transparent, Color(0x222F8CFF), Color(0x222EA66F), Color(0x228E6CEF), Color(0x22E08A2E))

    private fun store(context: Context) = context.applicationContext.getSharedPreferences("feiyl", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val p = store(context)
        textSize = p.getInt("textSize", 16)
        corner = p.getInt("corner", 18)
        accent = p.getInt("accent", 0)
        wall = p.getInt("wall", 0)
        enterSends = p.getBoolean("enterSends", false)
        hideSeen = p.getBoolean("hideSeen", false)
        pinnedChats = p.getStringSet("pinnedChats", emptySet())?.toSet() ?: emptySet()
    }

    fun save(context: Context) {
        store(context).edit().putInt("textSize", textSize).putInt("corner", corner).putInt("accent", accent)
            .putInt("wall", wall).putBoolean("enterSends", enterSends).putBoolean("hideSeen", hideSeen)
            .putStringSet("pinnedChats", pinnedChats).apply()
    }

    fun togglePinned(context: Context, chat: String) {
        pinnedChats = if (chat in pinnedChats) pinnedChats - chat else pinnedChats + chat
        save(context)
    }

    private fun draftKey(chat: String) = "draft_" + (auth.currentUser?.uid ?: "") + "_" + chat
    fun draft(context: Context, chat: String): String = store(context).getString(draftKey(chat), "") ?: ""
    fun saveDraft(context: Context, chat: String, text: String) {
        store(context).edit().putString(draftKey(chat), text).apply()
    }
}

@Composable
fun wallpaper(): Color = Prefs.walls[Prefs.wall.coerceIn(0, Prefs.walls.lastIndex)]

@Composable
private fun Swatches(colors: List<Color>, selected: Int, onPick: (Int) -> Unit) {
    Row(Modifier.padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        colors.forEachIndexed { index, color ->
            Box(
                Modifier.size(34.dp).clip(CircleShape).background(color.copy(alpha = 1f))
                    .border(if (selected == index) 3.dp else 0.dp,
                        if (selected == index) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                    .clickable { onPick(index) }
            )
        }
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(value, onChange)
    }
}

@Composable
fun ChatSettings() {
    val context = LocalContext.current
    Text("Tampilan chat", color = MaterialTheme.colorScheme.primary)
    Text("Ukuran teks pesan: ${Prefs.textSize}")
    Slider(Prefs.textSize.toFloat(), { Prefs.textSize = it.toInt() }, valueRange = 12f..24f,
        onValueChangeFinished = { Prefs.save(context) })
    Text("Sudut gelembung: ${Prefs.corner}")
    Slider(Prefs.corner.toFloat(), { Prefs.corner = it.toInt() }, valueRange = 4f..22f,
        onValueChangeFinished = { Prefs.save(context) })
    Text("Warna aksen")
    Swatches(Prefs.accents, Prefs.accent) { Prefs.accent = it; Prefs.save(context) }
    Text("Latar chat (pertama = polos)")
    Swatches(listOf(Color.Gray) + Prefs.walls.drop(1), Prefs.wall) { Prefs.wall = it; Prefs.save(context) }
    Toggle("Enter untuk kirim", "Tombol Enter keyboard mengirim pesan", Prefs.enterSends) {
        Prefs.enterSends = it
        Prefs.save(context)
    }
    HorizontalDivider(Modifier.padding(vertical = 12.dp))
    Text("Privasi", color = MaterialTheme.colorScheme.primary)
    Toggle("Sembunyikan terakhir dilihat", "Status online kamu tidak dikirim", Prefs.hideSeen) {
        Prefs.hideSeen = it
        Prefs.save(context)
        auth.currentUser?.uid?.let { uid -> heartbeat(uid) }
    }
}

// ---------- balas, edit, teruskan ----------

class ComposeState {
    var reply by mutableStateOf<DocumentSnapshot?>(null)
    var edit by mutableStateOf<DocumentSnapshot?>(null)
    var jumpTo by mutableStateOf<String?>(null)

    fun replyTo(doc: DocumentSnapshot) { edit = null; reply = doc }
    fun startEdit(doc: DocumentSnapshot) { reply = null; edit = doc }
    fun clear() { reply = null; edit = null }

    /** Field `reply` untuk pesan berikutnya, lalu status balas dikosongkan. */
    fun takeReply(): Map<String, Any> {
        val doc = reply ?: return emptyMap()
        reply = null
        return mapOf("reply" to mapOf("id" to doc.id, "from" to (doc.getString("from") ?: ""), "text" to snippet(doc)))
    }
}

private fun snippet(doc: DocumentSnapshot): String = when (doc.getString("type") ?: "text") {
    "image" -> "Foto"
    "video" -> "Video"
    "voice" -> "Pesan suara"
    else -> (doc.getString("text") ?: "").replace('\n', ' ').take(90)
}

@Composable
fun ComposeBanner(compose: ComposeState, onCancel: () -> Unit) {
    val doc = compose.edit ?: compose.reply ?: return
    Row(Modifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(if (compose.edit != null) "Edit pesan" else "Balas pesan",
                color = MaterialTheme.colorScheme.primary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(snippet(doc), maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp)
        }
        TextButton(onCancel) { Text("Batal") }
    }
}

fun editMessage(context: Context, doc: DocumentSnapshot, text: String, body: String? = null) {
    val data = mutableMapOf<String, Any>("text" to text, "edited" to FieldValue.serverTimestamp())
    if (body != null) data["body"] = body
    doc.reference.update(data).addOnFailureListener { context.toast(explain(it)) }
}

@Composable
fun MessageHeader(doc: DocumentSnapshot, onJump: (String) -> Unit) {
    val fwd = doc.getString("fwd")
    if (fwd != null) Text("Diteruskan dari $fwd", fontSize = 12.sp, fontStyle = FontStyle.Italic, color = MaterialTheme.colorScheme.primary)
    val reply = doc.get("reply") as? Map<*, *> ?: return
    val from = reply["from"] as? String ?: ""
    Column(
        Modifier.padding(bottom = 4.dp).clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f))
            .clickable { (reply["id"] as? String)?.let(onJump) }
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Text(userOf(from)?.title ?: "...", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
        EmojiText(reply["text"] as? String ?: "", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private class Target(val collection: String, val id: String, val title: String)

fun openSaved(context: Context, me: User, done: (String) -> Unit) = openPrivateChat(context, me, me, done)

private fun forward(context: Context, source: DocumentSnapshot, target: Dest) {
    val type = source.getString("type") ?: "text"
    val origin = source.getString("from") ?: ""
    val name = source.getString("fwd") ?: Users.cache[origin]?.title ?: "pengguna"
    val extra = mutableMapOf<String, Any>("fwd" to name.take(64))
    if (type == "poll") source.get("options")?.let { extra["options"] = it }
    if (type == "article") extra["body"] = source.getString("body") ?: ""
    if (type == "file") {
        extra["name"] = source.getString("name") ?: "file"
        extra["size"] = source.getLong("size") ?: 0L
    }
    sendOutgoing(
        context, target, Outgoing(
            type, source.getString("text") ?: "", source.getString("media") ?: "", source.getString("thumb") ?: "",
            (source.getLong("dur") ?: 0L).toInt(), (source.getLong("w") ?: 0L).toInt(), (source.getLong("h") ?: 0L).toInt(), extra
        )
    )
}

@Composable
fun ForwardDialog(source: DocumentSnapshot, me: String, onClose: () -> Unit) {
    val context = LocalContext.current
    var targets by remember { mutableStateOf<List<Target>>(emptyList()) }
    LaunchedEffect(Unit) {
        userOfNow(source.getString("from") ?: "")
        db.collection("chats").whereArrayContains("members", me).get().addOnSuccessListener { snap ->
            for (doc in snap.documents) {
                val other = doc.stringList("members").firstOrNull { it != me } ?: continue
                val old = (doc.get("names") as? Map<*, *>)?.get(other) as? String
                targets = targets + Target("chats", doc.id, Users.cache[other]?.title ?: old ?: "Chat")
            }
        }
        db.collection("rooms").whereArrayContains("members", me).get().addOnSuccessListener { snap ->
            targets = targets + snap.documents.map { it.toRoom() }
                .filter { !it.isChannel || it.owner == me }
                .map { Target("rooms", it.id, it.title) }
        }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Teruskan ke") },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                item {
                    Text(SAVED_TITLE, Modifier.fillMaxWidth().clickable {
                        val user = Users.cache[me]
                        if (user != null) openSaved(context, user) { forward(context, source, Dest("chats", it, me)) }
                        onClose()
                    }.padding(vertical = 12.dp), color = MaterialTheme.colorScheme.primary)
                }
                items(targets, key = { it.collection + it.id }) { t ->
                    Text(t.title, Modifier.fillMaxWidth().clickable {
                        forward(context, source, Dest(t.collection, t.id, me))
                        context.toast("Diteruskan ke ${t.title}")
                        onClose()
                    }.padding(vertical = 12.dp))
                }
            }
        },
        confirmButton = { TextButton(onClose) { Text("Batal") } }
    )
}

private fun userOfNow(uid: String) = Users.load(uid)

// ---------- reaksi ----------

private fun reactionsOf(doc: DocumentSnapshot): Map<*, *> = doc.get("reactions") as? Map<*, *> ?: emptyMap<String, String>()

private fun react(context: Context, doc: DocumentSnapshot, me: String, emoji: String) {
    val value: Any = if (reactionsOf(doc)[me] == emoji) FieldValue.delete() else emoji
    doc.reference.update(FieldPath.of("reactions", me), value).addOnFailureListener { context.toast(explain(it)) }
}

@Composable
fun ReactionPicker(doc: DocumentSnapshot, me: String, onDone: () -> Unit) {
    val context = LocalContext.current
    Row(Modifier.padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        REACTIONS.forEach { emoji ->
            EmojiText(emoji, Modifier.clickable { react(context, doc, me, emoji); onDone() }.padding(4.dp), fontSize = 20.sp)
        }
    }
}

@Composable
fun ReactionRow(doc: DocumentSnapshot, me: String) {
    val context = LocalContext.current
    val all = reactionsOf(doc)
    if (all.isEmpty()) return
    val counts = all.values.filterIsInstance<String>().groupingBy { it }.eachCount()
    Row(Modifier.padding(top = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        counts.forEach { (emoji, count) ->
            Row(
                Modifier.clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = if (all[me] == emoji) 0.35f else 0.12f))
                    .clickable { react(context, doc, me, emoji) }.padding(horizontal = 8.dp, vertical = 2.dp)
            ) {
                EmojiText(emoji, fontSize = 13.sp)
                Text(" $count", fontSize = 13.sp)
            }
        }
    }
}

// ---------- polling ----------

@Composable
fun PollBody(doc: DocumentSnapshot, me: String) {
    val context = LocalContext.current
    val options = doc.stringList("options")
    val votes = doc.get("votes") as? Map<*, *> ?: emptyMap<String, Long>()
    val mine = (votes[me] as? Number)?.toInt()
    Column(Modifier.width(250.dp)) {
        EmojiText(doc.getString("text") ?: "", fontWeight = FontWeight.Bold)
        Text("Polling · ${votes.size} suara", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        options.forEachIndexed { index, option ->
            val count = votes.values.count { (it as? Number)?.toInt() == index }
            val share = if (votes.isEmpty()) 0f else count.toFloat() / votes.size
            Column(Modifier.fillMaxWidth().clickable {
                val value: Any = if (mine == index) FieldValue.delete() else index
                doc.reference.update(FieldPath.of("votes", me), value).addOnFailureListener { context.toast(explain(it)) }
            }.padding(vertical = 6.dp)) {
                Row {
                    EmojiText((if (mine == index) "● " else "○ ") + option, Modifier.weight(1f))
                    if (mine != null) Text("${(share * 100).toInt()}%", fontSize = 13.sp)
                }
                if (mine != null) LinearProgressIndicator(progress = { share }, modifier = Modifier.fillMaxWidth().padding(top = 3.dp))
            }
        }
    }
}

@Composable
fun PollDialog(onClose: () -> Unit, onCreate: (String, List<String>) -> Unit) {
    var question by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(listOf("", "")) }
    val filled = options.map { it.trim() }.filter { it.isNotEmpty() }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("Polling baru") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(question, { question = it.take(300) }, label = { Text("Pertanyaan") })
                options.forEachIndexed { index, value ->
                    OutlinedTextField(value, { new -> options = options.mapIndexed { i, old -> if (i == index) new.take(100) else old } },
                        label = { Text("Pilihan ${index + 1}") }, singleLine = true)
                }
                if (options.size < 10) TextButton({ options = options + "" }) { Text("Tambah pilihan") }
            }
        },
        confirmButton = { TextButton({ onCreate(question.trim(), filled) }, enabled = question.isNotBlank() && filled.size >= 2) { Text("Kirim") } },
        dismissButton = { TextButton(onClose) { Text("Batal") } }
    )
}

// ---------- artikel ----------

@Composable
fun ArticleCard(doc: DocumentSnapshot, onLong: () -> Unit, onOpen: () -> Unit) {
    Column(Modifier.width(260.dp).combinedClickable(onClick = onOpen, onLongClick = onLong)) {
        Text("ARTIKEL", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        EmojiText(doc.getString("text") ?: "", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        EmojiText(doc.getString("body") ?: "", maxLines = 3, overflow = TextOverflow.Ellipsis, fontSize = 14.sp)
        Text("Baca selengkapnya", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
fun ArticleReader(doc: DocumentSnapshot, onClose: () -> Unit) {
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                BackBar("Artikel", onClose)
                Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp)) {
                    Text(doc.getString("text") ?: "", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                    val author = userOf(doc.getString("from") ?: "")?.title ?: ""
                    Text("$author  ${dayLabel(doc.time("at"))}", color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp))
                    ArticleBody((doc.getString("body") ?: "").split("\n"))
                }
            }
        }
    }
}

/** Gambar isi artikel per blok. Blok toggle: baris ">> Judul", isinya, lalu baris "<<". */
@Composable
private fun ArticleBody(lines: List<String>) {
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        if (line.startsWith(">> ")) {
            var end = i + 1
            while (end < lines.size && lines[end].trim() != "<<") end++
            ToggleBlock(line.drop(3), lines.subList(i + 1, end))
            i = end + 1
        } else if (line.startsWith("|")) {
            var end = i
            while (end < lines.size && lines[end].startsWith("|")) end++
            TableBlock(lines.subList(i, end))
            i = end
        } else {
            ArticleLine(line)
            i++
        }
    }
}

@Composable
private fun ArticleLine(line: String) {
    when {
        line.startsWith("# ") -> Heading(line.drop(2), 24)
        line.startsWith("## ") -> Heading(line.drop(3), 20)
        line.startsWith("### ") -> Heading(line.drop(4), 17)
        line.startsWith("- [ ] ") -> CheckLine(line.drop(6), false)
        line.startsWith("- [x] ", true) -> CheckLine(line.drop(6), true)
        line.startsWith("> ") -> Row(Modifier.padding(vertical = 4.dp).height(IntrinsicSize.Min)) {
            Box(Modifier.width(3.dp).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
            Text(formatted(line.drop(2), true), Modifier.padding(start = 10.dp), fontStyle = FontStyle.Italic)
        }
        line.startsWith("- ") -> Text(formatted("•  " + line.drop(2), true), Modifier.padding(vertical = 2.dp))
        line.trim() == "---" -> HorizontalDivider(Modifier.padding(vertical = 10.dp))
        else -> Text(formatted(line, true), Modifier.padding(vertical = 3.dp), fontSize = (Prefs.textSize + 1).sp)
    }
}

@Composable
private fun Heading(text: String, size: Int) {
    Text(formatted(text, true), Modifier.padding(top = 10.dp, bottom = 4.dp), fontSize = size.sp,
        lineHeight = (size + 6).sp, fontWeight = FontWeight.Bold)
}

/** Centang oleh pembaca hanya berlaku selama artikel terbuka, tidak disimpan. */
@Composable
private fun CheckLine(text: String, initial: Boolean) {
    var done by remember(text, initial) { mutableStateOf(initial) }
    Row(Modifier.fillMaxWidth().clickable { done = !done }.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(done, null)
        Text(formatted(text, true), Modifier.padding(start = 8.dp),
            textDecoration = if (done) TextDecoration.LineThrough else null)
    }
}

@Composable
private fun ToggleBlock(title: String, content: List<String>) {
    var open by remember(title) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Text(formatted((if (open) "▼  " else "▶  ") + title, true),
            Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 8.dp), fontWeight = FontWeight.SemiBold)
        if (open) Column(Modifier.padding(start = 20.dp)) { content.forEach { ArticleLine(it) } }
    }
}

/** Baris pertama jadi judul kolom; baris pemisah seperti |---|---| dilewati. Maks 8 kolom. */
@Composable
private fun TableBlock(lines: List<String>) {
    val rows = lines.map { line -> line.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() } }
        .filterNot { cells -> cells.all { it.isNotEmpty() && it.all { c -> c == '-' || c == ':' } } }
    val columns = minOf(rows.maxOfOrNull { it.size } ?: 0, 8)
    val border = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
    Column(Modifier.padding(vertical = 8.dp).horizontalScroll(rememberScrollState())) {
        rows.forEachIndexed { index, cells ->
            Row(Modifier.height(IntrinsicSize.Min)) {
                repeat(columns) { column ->
                    Text(
                        formatted(cells.getOrElse(column) { "" }, true),
                        Modifier.width(120.dp).fillMaxHeight()
                            .background(if (index == 0) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
                            .border(0.5.dp, border).padding(8.dp),
                        fontWeight = if (index == 0) FontWeight.Bold else null, fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
fun ArticleEditor(initialTitle: String, initialBody: String, onClose: () -> Unit, onDone: (String, String) -> Unit) {
    var title by remember { mutableStateOf(initialTitle) }
    var field by remember { mutableStateOf(TextFieldValue(initialBody)) }
    val body = field.text
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column {
                BackBar("Tulis artikel", onClose)
                Column(Modifier.verticalScroll(rememberScrollState()).imePadding().padding(16.dp)) {
                    OutlinedTextField(title, { title = it.take(120) }, Modifier.fillMaxWidth(), label = { Text("Judul") })
                    FormatBar(field) { if (it.text.length <= 20000) field = it }
                    OutlinedTextField(field, { if (it.text.length <= 20000) field = it }, Modifier.fillMaxWidth().heightIn(min = 240.dp),
                        label = { Text("Isi") },
                        supportingText = { Text("Pakai tombol di atas untuk format, tabel, toggle, dan checklist") })
                    Button({ onDone(title.trim(), body.trim()) }, Modifier.fillMaxWidth().padding(top = 12.dp),
                        enabled = title.isNotBlank() && body.isNotBlank()) { Text("Terbitkan") }
                }
            }
        }
    }
}

// ---------- tombol format cepat ----------

/** Apit teks terpilih dengan tanda format; tanpa pilihan, kursor ditaruh di antara tanda. */
private fun wrap(value: TextFieldValue, mark: String): TextFieldValue {
    val start = value.selection.min
    val end = value.selection.max
    val text = value.text.substring(0, start) + mark + value.text.substring(start, end) + mark + value.text.substring(end)
    return TextFieldValue(text, TextRange(start + mark.length, end + mark.length))
}

/** Pasang tanda di awal baris tempat kursor berada. */
private fun prefixLine(value: TextFieldValue, mark: String): TextFieldValue {
    val cursor = value.selection.min
    val start = value.text.substring(0, cursor).lastIndexOf('\n') + 1
    val text = value.text.substring(0, start) + mark + value.text.substring(start)
    return TextFieldValue(text, TextRange(value.selection.min + mark.length, value.selection.max + mark.length))
}

/** Sisipkan blok di baris tersendiri pada posisi kursor. */
private fun insertBlock(value: TextFieldValue, block: String): TextFieldValue {
    val cursor = value.selection.max
    val before = value.text.substring(0, cursor)
    val head = if (before.isEmpty() || before.endsWith("\n")) before else before + "\n"
    val done = head + block + "\n"
    return TextFieldValue(done + value.text.substring(cursor), TextRange(done.length))
}

@Composable
private fun FormatBar(value: TextFieldValue, onChange: (TextFieldValue) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp).horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf("Tebal" to "**", "Miring" to "__", "Coret" to "~~", "Kode" to "`", "Spoiler" to "||").forEach { (label, mark) ->
            AssistChip({ onChange(wrap(value, mark)) }, { Text(label) })
        }
        listOf(
            "Tabel" to "| Kolom 1 | Kolom 2 |\n|---|---|\n| isi | isi |",
            "Toggle" to ">> Judul toggle\nIsi tersembunyi\n<<",
            "Pemisah" to "---"
        ).forEach { (label, block) ->
            AssistChip({ onChange(insertBlock(value, block)) }, { Text(label) })
        }
        listOf("Judul" to "# ", "Subjudul" to "## ", "Judul kecil" to "### ", "Checklist" to "- [ ] ", "Kutipan" to "> ", "Daftar" to "- ").forEach { (label, mark) ->
            AssistChip({ onChange(prefixLine(value, mark)) }, { Text(label) })
        }
    }
}

// ---------- format teks ----------

private val MARKUP = Regex("\\*\\*(.+?)\\*\\*|__(.+?)__|~~(.+?)~~|`(.+?)`|\\|\\|(.+?)\\|\\|")

private fun formatted(text: String, reveal: Boolean): AnnotatedString = buildAnnotatedString {
    var last = 0
    for (m in MARKUP.findAll(text)) {
        append(text.substring(last, m.range.first))
        val index = (1..5).first { m.groups[it] != null }
        val style = when (index) {
            1 -> SpanStyle(fontWeight = FontWeight.Bold)
            2 -> SpanStyle(fontStyle = FontStyle.Italic)
            3 -> SpanStyle(textDecoration = TextDecoration.LineThrough)
            4 -> SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x33888888))
            else -> if (reveal) SpanStyle() else SpanStyle(color = Color.Transparent, background = Color(0xFF888888))
        }
        withStyle(style) { append(m.groupValues[index]) }
        last = m.range.last + 1
    }
    append(text.substring(last))
}

/** Teks pesan. Emoji dirender memakai font Apple Color Emoji jika tersedia. Spoiler dibuka dengan ketuk. */
@Composable
fun RichText(text: String, onLong: () -> Unit) {
    if (!MARKUP.containsMatchIn(text)) EmojiText(text, fontSize = Prefs.textSize.sp)
    else {
        val context = LocalContext.current
        var reveal by remember(text) { mutableStateOf(false) }
        var emojiFamily by remember { mutableStateOf<FontFamily?>(null) }
        LaunchedEffect(text) {
            if (Emoji.split(text) != null && emojiFamily == null) {
                emojiFamily = withContext(Dispatchers.IO) { Emoji.loadFontFamily(context) }
            }
        }
        val content = remember(text, reveal, emojiFamily) {
            val formattedText = formatted(text, reveal)
            if (emojiFamily != null) Emoji.applyFont(formattedText, emojiFamily!!) else formattedText
        }
        Text(content, Modifier.combinedClickable(onClick = { reveal = !reveal }, onLongClick = onLong),
            fontSize = Prefs.textSize.sp)
    }
}

// ---------- file ----------

@Composable
fun FileBody(doc: DocumentSnapshot, onLong: () -> Unit) {
    val context = LocalContext.current
    val name = doc.getString("name") ?: "file"
    val size = doc.getLong("size") ?: 0L
    Column(Modifier.combinedClickable(onClick = {
        val url = mediaUrl(doc.getString("media") ?: "") + "?n=" + Uri.encode(name)
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: Exception) {
            context.toast("Tidak ada aplikasi untuk membuka file")
        }
    }, onLongClick = onLong).padding(vertical = 4.dp)) {
        Text(name, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        Text("${(size + 1023) / 1024} KB · ketuk untuk unduh", fontSize = 12.sp)
    }
}

// ---------- tanggal, cari, mengetik ----------

fun dayLabel(date: Date?): String = if (date == null) "" else SimpleDateFormat("d MMMM yyyy", Locale("id", "ID")).format(date)

@Composable
fun DaySeparator(label: String) {
    if (label.isEmpty()) return
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(label, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 3.dp))
    }
}

@Composable
fun ChatSearchField(query: String, onChange: (String) -> Unit) {
    OutlinedTextField(query, onChange, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        placeholder = { Text("Cari di 1000 pesan terakhir") }, singleLine = true)
}

fun sendTyping(t: Dest) {
    db.collection(t.collection).document(t.id)
        .set(mapOf("typing" to mapOf(t.uid to FieldValue.serverTimestamp())), SetOptions.merge())
}

fun typingStamps(doc: DocumentSnapshot?, me: String): Map<String, Long> {
    val map = doc?.get("typing") as? Map<*, *> ?: return emptyMap()
    return map.entries.mapNotNull { e ->
        val uid = e.key as? String
        val at = (e.value as? com.google.firebase.Timestamp)?.toDate()?.time
        if (uid == null || uid == me || at == null) null else uid to at
    }.toMap()
}

/** UID yang sedang mengetik. Dihitung dari perubahan cap waktu, jadi tidak tergantung jam HP. */
@Composable
fun typingUser(stamps: Map<String, Long>): String? {
    var seen by remember { mutableStateOf<Map<String, Long>?>(null) }
    var active by remember { mutableStateOf<String?>(null) }
    var round by remember { mutableIntStateOf(0) }
    LaunchedEffect(stamps) {
        val before = seen
        if (before == null) {
            // snapshot pertama hanya jadi patokan
            if (stamps.isNotEmpty()) seen = stamps
        } else {
            val changed = stamps.entries.firstOrNull { before[it.key] != it.value }
            seen = stamps
            if (changed != null) {
                active = changed.key
                round++
            }
        }
    }
    LaunchedEffect(round) {
        if (active != null) {
            delay(6000)
            active = null
        }
    }
    return active
}

// ---------- feed berita dari channel yang diikuti ----------

private class Post(val room: Room, val doc: DocumentSnapshot)

@Composable
fun NewsFeed(nav: Nav, me: User) {
    var posts by remember { mutableStateOf<List<Post>>(emptyList()) }
    var status by remember { mutableStateOf("Memuat...") }
    var round by remember { mutableIntStateOf(0) }
    var reading by remember { mutableStateOf<DocumentSnapshot?>(null) }
    LaunchedEffect(round) {
        posts = emptyList()
        status = "Memuat..."
        db.collection("rooms").whereArrayContains("members", me.id).get()
            .addOnSuccessListener { snap ->
                val channels = snap.documents.map { it.toRoom() }.filter { it.isChannel }
                status = "Belum ada postingan. Gabung ke channel untuk mengisi feed."
                channels.forEach { room ->
                    db.collection("rooms").document(room.id).collection("messages")
                        .orderBy("at", Query.Direction.DESCENDING).limit(10).get()
                        .addOnSuccessListener { result ->
                            val fresh = result.documents.filterNot { Hidden.has(it.id) }.map { Post(room, it) }
                            posts = (posts.filterNot { it.room.id == room.id } + fresh)
                                .sortedByDescending { it.doc.time("at")?.time ?: 0L }
                        }
                }
            }
            .addOnFailureListener { status = explain(it) }
    }
    LazyColumn(Modifier.fillMaxSize()) {
        item { TextButton({ round++ }, Modifier.padding(horizontal = 8.dp)) { Text("Muat ulang") } }
        if (posts.isEmpty()) item { Hint(status) }
        items(posts, key = { it.room.id + it.doc.id }) { post ->
            val type = post.doc.getString("type") ?: "text"
            Card(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).clickable {
                if (type == "article") reading = post.doc else nav.go(Screen.Group(post.room.id))
            }) {
                Column(Modifier.padding(14.dp)) {
                    Text(post.room.title, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Text(dayLabel(post.doc.time("at")) + "  " + clock(post.doc.time("at")), fontSize = 11.sp)
                    val label = when (type) {
                        "image" -> "Foto"
                        "video" -> "Video"
                        "voice" -> "Pesan suara"
                        "file" -> "File: "
                        "poll" -> "Polling: "
                        "article" -> "Artikel: "
                        else -> ""
                    }
                    val body = if (type in listOf("image", "video", "voice")) label else label + (post.doc.getString("text") ?: "")
                    EmojiText(body, maxLines = 6, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
    reading?.let { ArticleReader(it) { reading = null } }
}

// ---------- panel emoji ----------

private val PANEL_EMOJI = ("😀 😃 😄 😁 😆 😅 😂 🤣 😊 😇 🙂 😉 😍 🥰 😘 😋 😜 🤪 🤨 🧐 🤓 😎 🥳 😏 " +
    "😒 😞 😔 😟 😕 🙁 😣 😖 😫 😩 🥺 😢 😭 😤 😠 😡 🤯 😳 🥵 🥶 😱 😨 🤗 🤔 " +
    "🤭 🤫 😶 😐 😑 🙄 😴 🤤 🤢 🤮 🤧 😷 👍 👎 👌 🤞 🤟 🤘 👏 🙌 🤝 🙏 💪 👀 " +
    "❤️ 🧡 💛 💚 💙 💜 🖤 💔 💯 🔥 ✨ 🎉 🎁 🌙 ⭐ ☕ 🍕 💀").split(" ")

@Composable
fun EmojiPanel(onPick: (String) -> Unit) {
    LazyColumn(Modifier.fillMaxWidth().height(220.dp).padding(horizontal = 8.dp)) {
        items(PANEL_EMOJI.chunked(8)) { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { glyph ->
                    Box(Modifier.weight(1f).clickable { onPick(glyph) }.padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                        EmojiText(glyph, fontSize = 24.sp)
                    }
                }
                repeat(8 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
