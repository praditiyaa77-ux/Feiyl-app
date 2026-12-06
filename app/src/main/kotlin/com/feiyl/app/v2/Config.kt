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
 * ID numerik akun. Tiga akun owner memakai ID tetap; akun lain memakai ID acak.
 * ID owner baru hanya dipakai langsung setelah email terverifikasi. Jika belum,
 * akun mendapat ID sementara dan akan dimigrasikan setelah verifikasi.
 */
private val accountIdRandom = java.security.SecureRandom()
val OWNER_ACCOUNT_IDS: Map<String, String> = mapOf(
    "emypedia.id@gmail.com" to "1111",
    "praditiyaa6@gmail.com" to "2222",
    "praditiyaa77@gmail.com" to "4444"
)

fun newAccountId(email: String?): String {
    val normalized = email?.trim()?.lowercase().orEmpty()
    val fixed = OWNER_ACCOUNT_IDS[normalized]
    if (fixed != null && auth.currentUser?.isEmailVerified == true) return fixed
    return (10000000 + accountIdRandom.nextInt(90000000)).toString()
}
