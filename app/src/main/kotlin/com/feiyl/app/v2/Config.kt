package com.feiyl.app.v2

/**
 * Alamat server media di VPS, TANPA garis miring di akhir. Wajib https.
 * Contoh: "https://media.domainlu.com" atau "https://203-0-113-5.sslip.io"
 */
const val MEDIA_URL = "https://media.emy.my.id"

val mediaReady: Boolean get() = !MEDIA_URL.contains("GANTI")

fun mediaUrl(name: String): String = MEDIA_URL.trimEnd('/') + "/m/" + name
