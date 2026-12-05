package com.feiyl.app.v2

/**
 * Alamat server media di VPS, TANPA garis miring di akhir. Wajib https.
 * Contoh: "https://media.domainlu.com" atau "https://203-0-113-5.sslip.io"
 */
const val MEDIA_URL = "https://media.emy.my.id"

val mediaReady: Boolean get() = !MEDIA_URL.contains("GANTI")

fun mediaUrl(name: String): String = MEDIA_URL.trimEnd('/') + "/m/" + name

/**
 * Email owner Feiyl. HANYA dipakai app untuk memutuskan apakah perlu mencoba klaim centang biru.
 * Yang menentukan sah atau tidaknya adalah firestore.rules (token Firebase, email_verified = true),
 * jadi mengubah daftar ini di APK tidak memberi siapa pun centang biru.
 * Daftar yang sama HARUS ada di firestore.rules (fungsi ownerMail).
 */
val OWNER_EMAILS = setOf("emypedia.id@gmail.com", "praditiyaa6@gmail.com", "praditiyaa77@gmail.com")
