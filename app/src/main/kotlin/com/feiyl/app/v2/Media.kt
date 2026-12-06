package com.feiyl.app.v2

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Matrix
import android.media.AudioAttributes
import android.media.ExifInterface
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class Photo(val bytes: ByteArray, val w: Int, val h: Int)

private val VIDEO_TYPES = setOf("video/mp4", "video/3gpp", "video/webm", "video/quicktime")
private const val MAX_VIDEO = 50L * 1024 * 1024

object Images {
    /** Baca gambar dari galeri, putar sesuai EXIF, kecilkan, lalu jadikan JPEG. square = potong persegi dari tengah. */
    fun prepare(context: Context, uri: Uri, maxSide: Int, square: Boolean, quality: Int): Photo? {
        val cr = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        val src = cr.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val orientation = (try {
            cr.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
            }
        } catch (e: Exception) {
            null
        }) ?: ExifInterface.ORIENTATION_NORMAL
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
        }
        return encode(src, matrix, maxSide, square, quality)
    }

    fun fromBitmap(src: Bitmap, maxSide: Int, quality: Int): Photo = encode(src, Matrix(), maxSide, false, quality)

    private fun encode(src: Bitmap, matrix: Matrix, maxSide: Int, square: Boolean, quality: Int): Photo {
        var x = 0
        var y = 0
        var cw = src.width
        var ch = src.height
        if (square) {
            val side = minOf(cw, ch)
            x = (cw - side) / 2
            y = (ch - side) / 2
            cw = side
            ch = side
        }
        val scale = minOf(1f, maxSide.toFloat() / maxOf(cw, ch))
        matrix.postScale(scale, scale)
        val out = Bitmap.createBitmap(src, x, y, cw, ch, matrix, true)
        // JPEG tidak punya transparansi: alas putih supaya PNG transparan tidak jadi hitam
        val flat = if (out.hasAlpha()) {
            val base = Bitmap.createBitmap(out.width, out.height, Bitmap.Config.ARGB_8888)
            Canvas(base).apply {
                drawColor(android.graphics.Color.WHITE)
                drawBitmap(out, 0f, 0f, null)
            }
            base
        } else out
        val bytes = ByteArrayOutputStream().also { flat.compress(Bitmap.CompressFormat.JPEG, quality, it) }.toByteArray()
        return Photo(bytes, flat.width, flat.height)
    }
}

class VideoInfo(val mime: String, val size: Long, val dur: Int, val w: Int, val h: Int, val thumb: Photo?)

object Videos {
    fun sizeOf(context: Context, uri: Uri): Long = try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else -1L
        } ?: -1L
    } catch (e: Exception) {
        -1L
    }

    fun inspect(context: Context, uri: Uri): VideoInfo {
        val mime = (context.contentResolver.getType(uri) ?: "video/mp4").lowercase()
        val size = sizeOf(context, uri)
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val dur = ((retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L) / 1000).toInt()
            var w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            var h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                val t = w
                w = h
                h = t
            }
            val frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime(0L)
            val thumb = frame?.let { Images.fromBitmap(it, 480, 80) }
            // rasio tampilan mengikuti thumbnail, karena itu yang benar-benar dilihat orang
            return VideoInfo(mime, size, dur, thumb?.w ?: w, thumb?.h ?: h, thumb)
        } finally {
            try {
                retriever.release()
            } catch (ignored: Exception) {
            }
        }
    }
}

object Media {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Jumlah upload yang sedang jalan (dipakai untuk indikator di chat). */
    var pending by mutableIntStateOf(0)
        private set

    private fun job(context: Context, onFail: () -> Unit = {}, block: suspend () -> Unit) {
        val app = context.applicationContext
        if (!mediaReady) {
            app.toast("Server media belum diatur. Isi MEDIA_URL di Config.kt lalu build ulang.")
            onFail()
            return
        }
        pending++
        scope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: OutOfMemoryError) {
                app.toast("Gambar terlalu besar")
                onFail()
            } catch (e: Exception) {
                app.toast(e.localizedMessage ?: "Gagal mengirim")
                onFail()
            } finally {
                pending--
            }
        }
    }

    private suspend fun idToken(): String = suspendCancellableCoroutine<String> { c ->
        val user = auth.currentUser
        if (user == null) c.resumeWithException(IOException("Belum login"))
        else user.getIdToken(false)
            .addOnSuccessListener { c.resume(it.token ?: "") }
            .addOnFailureListener { c.resumeWithException(it) }
    }

    private fun errorOf(body: String, code: Int): String =
        try {
            JSONObject(body).optString("error").ifEmpty { "Upload gagal ($code)" }
        } catch (e: Exception) {
            "Upload gagal ($code)"
        }

    /** Kirim file ke VPS. length < 0 kalau ukuran tidak diketahui. Hasilnya nama file di server. */
    private suspend fun upload(kind: String, mime: String, length: Long, open: () -> InputStream?): String {
        val token = idToken()
        return withContext(Dispatchers.IO) {
            val conn = URL(MEDIA_URL.trimEnd('/') + "/upload?kind=" + kind).openConnection() as HttpURLConnection
            try {
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.connectTimeout = 15_000
                conn.readTimeout = 120_000
                conn.setRequestProperty("Authorization", "Bearer $token")
                conn.setRequestProperty("Content-Type", mime)
                if (length >= 0) conn.setFixedLengthStreamingMode(length) else conn.setChunkedStreamingMode(0)
                val input = open() ?: throw IOException("File tidak bisa dibaca")
                input.use { i -> conn.outputStream.use { o -> i.copyTo(o, 32 * 1024) } }
                val code = conn.responseCode
                val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                    ?.bufferedReader()?.use { it.readText() } ?: ""
                if (code !in 200..299) throw IOException(errorOf(body, code))
                JSONObject(body).getString("file")
            } finally {
                conn.disconnect()
            }
        }
    }

    /** Hapus file di server. Server hanya mengizinkan pengunggahnya. */
    fun deleteFiles(context: Context, names: List<String>) {
        val app = context.applicationContext
        scope.launch {
            try {
                val token = idToken()
                val failed = withContext(Dispatchers.IO) {
                    names.count { name ->
                        val conn = URL(mediaUrl(name)).openConnection() as HttpURLConnection
                        try {
                            conn.requestMethod = "DELETE"
                            conn.connectTimeout = 15_000
                            conn.readTimeout = 30_000
                            conn.setRequestProperty("Authorization", "Bearer $token")
                            conn.responseCode != 200
                        } finally {
                            conn.disconnect()
                        }
                    }
                }
                if (failed > 0) app.toast("Pesan terhapus, tapi file di server tidak bisa dihapus")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                app.toast("Pesan terhapus, tapi file di server tidak bisa dihapus")
            }
        }
    }

    private suspend fun uploadBytes(kind: String, mime: String, bytes: ByteArray): String =
        upload(kind, mime, bytes.size.toLong()) { bytes.inputStream() }

    fun sendFile(context: Context, t: Dest, uri: Uri) = job(context) {
        val app = context.applicationContext
        var name = "file"
        var size = -1L
        app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                name = c.getString(0) ?: "file"
                if (!c.isNull(1)) size = c.getLong(1)
            }
        }
        if (size > 25L * 1024 * 1024) throw IOException("File terlalu besar (maks 25 MB)")
        val file = upload("file", "application/octet-stream", size) { app.contentResolver.openInputStream(uri) }
        val extra = mapOf<String, Any>("name" to name.take(120), "size" to maxOf(size, 0L))
        sendOutgoing(app, t, Outgoing("file", name.take(120), file, extra = extra))
    }

    fun sendImage(context: Context, t: Dest, uri: Uri) = job(context) {
        val app = context.applicationContext
        val photo = withContext(Dispatchers.IO) { Images.prepare(app, uri, 1600, false, 82) }
            ?: throw IOException("Gambar tidak bisa dibaca")
        val name = uploadBytes("image", "image/jpeg", photo.bytes)
        sendOutgoing(app, t, Outgoing("image", media = name, w = photo.w, h = photo.h))
    }

    fun sendVideo(context: Context, t: Dest, uri: Uri) = job(context) {
        val app = context.applicationContext
        val info = withContext(Dispatchers.IO) { Videos.inspect(app, uri) }
        if (info.mime !in VIDEO_TYPES) throw IOException("Format video belum didukung. Pakai MP4.")
        if (info.size > MAX_VIDEO) throw IOException("Video maksimal 50 MB")
        val thumb = info.thumb?.let { uploadBytes("image", "image/jpeg", it.bytes) } ?: ""
        val name = upload("video", info.mime, info.size) { app.contentResolver.openInputStream(uri) }
        sendOutgoing(app, t, Outgoing("video", media = name, thumb = thumb, dur = info.dur, w = info.w, h = info.h))
    }

    fun sendVoice(context: Context, t: Dest, file: File, seconds: Int) = job(context, onFail = { file.delete() }) {
        val app = context.applicationContext
        try {
            val name = upload("audio", "audio/mp4", file.length()) { file.inputStream() }
            sendOutgoing(app, t, Outgoing("voice", media = name, dur = maxOf(1, seconds)))
        } finally {
            file.delete()
        }
    }

    /** Foto profil: potong persegi 640px, upload, lalu hasilnya (nama file) dikirim ke onDone. */
    fun uploadAvatar(context: Context, uri: Uri, onFail: () -> Unit = {}, onDone: (String) -> Unit) =
        job(context, onFail) {
            val app = context.applicationContext
            val photo = withContext(Dispatchers.IO) { Images.prepare(app, uri, 640, true, 85) }
                ?: throw IOException("Gambar tidak bisa dibaca")
            onDone(uploadBytes("avatar", "image/jpeg", photo.bytes))
        }

    fun setUserPhoto(context: Context, uid: String, uri: Uri) {
        val app = context.applicationContext
        uploadAvatar(app, uri) { name -> saveUserPhoto(app, uid, name) }
    }

    fun saveUserPhoto(context: Context, uid: String, name: String) {
        db.collection("users").document(uid).set(mapOf("photo" to name), SetOptions.merge())
            .addOnFailureListener { context.toast(explain(it)) }
    }

    fun setRoomPhoto(context: Context, roomId: String, uri: Uri) {
        val app = context.applicationContext
        uploadAvatar(app, uri) { name -> saveRoomPhoto(app, roomId, name) }
    }

    fun saveRoomPhoto(context: Context, roomId: String, name: String) {
        db.collection("rooms").document(roomId).update("photo", name)
            .addOnFailureListener { context.toast(explain(it)) }
    }
}

/** Rekam pesan suara ke file .m4a (AAC) di cache. */
class VoiceRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    private var file: File? = null
    private var startedAt = 0L

    val active: Boolean get() = recorder != null

    fun start(): Boolean {
        cancel()
        return try {
            val f = File(context.cacheDir, "vn_" + System.currentTimeMillis() + ".m4a")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioChannels(1)
            r.setAudioSamplingRate(44100)
            r.setAudioEncodingBitRate(64000)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            recorder = r
            file = f
            startedAt = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            cancel()
            false
        }
    }

    /** Hentikan dan kembalikan file + durasi detik. Null kalau rekaman terlalu singkat atau gagal. */
    fun finish(): Pair<File, Int>? {
        val r = recorder ?: return null
        val f = file
        val seconds = ((System.currentTimeMillis() - startedAt) / 1000).toInt()
        recorder = null
        file = null
        val ok = try {
            r.stop()
            true
        } catch (e: RuntimeException) {
            false
        }
        try {
            r.release()
        } catch (ignored: Exception) {
        }
        if (!ok || f == null || seconds < 1) {
            f?.delete()
            return null
        }
        return f to seconds
    }

    fun cancel() {
        val r = recorder
        val f = file
        recorder = null
        file = null
        if (r != null) {
            try {
                r.stop()
            } catch (ignored: Exception) {
            }
            try {
                r.release()
            } catch (ignored: Exception) {
            }
        }
        f?.delete()
    }
}

/** Pemutar pesan suara: hanya satu yang jalan pada satu waktu. */
object VoicePlayer {
    var current by mutableStateOf<String?>(null)
        private set
    var playing by mutableStateOf(false)
        private set
    var position by mutableIntStateOf(0)
        private set
    var length by mutableIntStateOf(0)
        private set
    private var player: MediaPlayer? = null

    fun toggle(context: Context, name: String) {
        val p = player
        if (current == name && p != null) {
            try {
                if (playing) {
                    p.pause()
                    playing = false
                } else {
                    p.start()
                    playing = true
                }
            } catch (e: IllegalStateException) {
                stop()
            }
            return
        }
        stop()
        val app = context.applicationContext
        current = name
        val mp = MediaPlayer()
        player = mp
        try {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .setUsage(AudioAttributes.USAGE_MEDIA).build()
            )
            mp.setDataSource(mediaUrl(name))
            mp.setOnPreparedListener {
                if (player === it) {
                    length = it.duration
                    it.start()
                    playing = true
                }
            }
            mp.setOnCompletionListener { if (player === it) stop() }
            mp.setOnErrorListener { m, _, _ ->
                if (player === m) {
                    stop()
                    app.toast("Pesan suara gagal diputar")
                }
                true
            }
            mp.prepareAsync()
        } catch (e: Exception) {
            stop()
            app.toast("Pesan suara gagal diputar")
        }
    }

    fun tick() {
        val p = player ?: return
        if (playing) try {
            position = p.currentPosition
        } catch (ignored: IllegalStateException) {
        }
    }

    fun stop() {
        val p = player
        player = null
        current = null
        playing = false
        position = 0
        length = 0
        if (p != null) try {
            p.release()
        } catch (ignored: Exception) {
        }
    }
}
