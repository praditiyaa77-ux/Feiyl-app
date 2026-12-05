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


/**
 * ID numerik akun. Dibuat acak; keunikan dijaga oleh dokumen accountIds di Firestore
 * dan mekanisme retry saat backfill. Email tidak dipakai sebagai sumber ID.
 */
private val accountIdRandom = java.security.SecureRandom()
fun newAccountId(email: String?): String = (10000000 + accountIdRandom.nextInt(90000000)).toString()

/**
 * Belum ada nomor ID owner yang ditetapkan di source project. Biarkan kosong agar
 * akun owner mendapatkan ID numerik acak seperti akun lainnya, bukan ID rekaan.
 */
val OWNER_ACCOUNT_IDS: Map<String, String> = emptyMap()
