# Panduan pasang Feiyl 2.4 (langkah demi langkah)

## A. Amankan kunci tanda tangan (sekali saja)
1. Ambil file `feiyl.keystore` lama kamu (dari zip lama). Simpan juga di tempat aman (flashdisk/password manager).
2. Di komputer: `base64 -w0 feiyl.keystore` (Mac: `base64 -i feiyl.keystore`). Salin hasilnya.
3. GitHub repo -> Settings -> Secrets and variables -> Actions -> New repository secret:
   - `FEIYL_KEYSTORE_B64` = hasil base64 tadi
   - `FEIYL_KEYSTORE_PASSWORD` = password keystore kamu
   - (opsional) `FEIYL_KEY_PASSWORD` kalau beda dari password keystore
4. Hapus `app/feiyl.keystore` dari repo kalau masih ada, lalu upload isi zip ini (timpa).
   Password lama pernah tertulis di source: anggap sudah bocor (lihat bagian F).

## B. Firestore rules
Firebase Console -> Firestore Database -> Rules -> tempel isi `firestore.rules` -> Publish.

## C. Build APK
GitHub -> Actions -> "Build Feiyl APK" -> Run workflow. Workflow mengunduh Fluent Emoji otomatis dan
memasukkannya ke APK. Kalau gagal di langkah "kunci tanda tangan", berarti secret belum diisi.
Build di PC/Android Studio: jalankan dulu `bash tools/fetch-fluent-emoji.sh`, simpan keystore di `app/`,
dan set `FEIYL_KEYSTORE_PASSWORD` di `~/.gradle/gradle.properties`.

## D. Aktifkan centang biru owner
1. Install APK, login dengan email owner (emypedia.id@gmail.com / praditiyaa6@gmail.com).
2. Kalau muncul pemberitahuan email belum terverifikasi: buka email dari Firebase, klik link.
3. Kembali ke app. Centang biru muncul otomatis.
   Cadangan manual: Firestore -> koleksi `verified` -> Add document, ID = UID owner, field `role` = `owner`.
   Cabut badge = hapus dokumen itu di Console.

## E. Server
`feiyl-server.zip`: hanya menghapus route emoji lama. Kalau server sudah jalan, tidak perlu di-update.

## F. Soal kunci lama
Siapa pun yang pernah melihat repo/zip lama bisa menandatangani APK dengan identitas yang sama.
Kalau repo pernah publik, buat keystore baru kapan pun siap. Konsekuensi: pengguna harus uninstall dan
install ulang (akun, chat, dan media aman karena ada di Firebase/server; hanya pengaturan lokal yang hilang).


## Tag Manager v2.5
1. Publish file `firestore.rules` terbaru ke Firebase Console > Firestore Database > Rules.
2. Login menggunakan salah satu dari tiga email owner yang tercantum pada `Config.kt`, dan pastikan email Firebase sudah diverifikasi.
3. Buka tab Pengaturan > Tag Manager.
4. Pilih Pengguna atau Channel, cari dengan username atau ID, centang tag, lalu tekan Simpan tag.
5. Tag yang tersedia: FAKE (merah), SCAM (oranye), AUTHOR (biru). Tag akun dan channel disimpan terpisah.

Penting: jangan hanya memperbarui APK. Firestore Rules terbaru wajib dipublish agar perubahan tag aman dan berfungsi. Backend media `feiyl-server-v2.3` tidak perlu diubah untuk fitur ini.
