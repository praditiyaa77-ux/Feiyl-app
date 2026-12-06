# Feiyl v2.7.0

## Perubahan v2.6
- Tampilan utama diperbarui ke arah Telegram iOS: top bar rata tengah, tab bawah custom, surface lebih lembut, dan sudut komponen lebih halus.
- Ikon navigasi dan peringatan menggunakan vector drawable/ImageVector, bukan karakter emoji. Emoji di pesan tetap didukung.
- Tag SCAM, FAKE, dan AUTHOR otomatis menampilkan keterangan pada profil sendiri, profil pengguna lain, dan informasi channel. Bio asli tidak ditimpa.
- SCAM dan FAKE menggunakan teks peringatan; AUTHOR menggunakan keterangan kreator/penulis.
- Tag tetap dikelola oleh tiga owner Feiyl terverifikasi.

## ID owner
- emypedia.id@gmail.com = 1111
- praditiyaa6@gmail.com = 2222
- praditiyaa77@gmail.com = 4444

## Build APK
1. Upload seluruh isi ZIP ke repository GitHub (replace source lama).
2. Pastikan secret `GOOGLE_SERVICES_JSON`, `FEIYL_KEYSTORE_B64`, dan `FEIYL_KEYSTORE_PASSWORD` sudah tersedia sesuai workflow.
3. Jalankan Actions → Build Feiyl APK → Run workflow.
4. Unduh artifact `feiyl-apk` setelah workflow berhasil.

Catatan: emoji di dalam pesan dan emoji picker internal tetap berupa emoji. Yang diganti ke vector adalah ikon antarmuka aplikasi. Keyboard sistem Android (misalnya Gboard) tetap dikendalikan aplikasi keyboard yang dipilih pengguna.

---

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


## ID tetap untuk akun owner (v2.5.2)

| Email | ID akun |
|---|---:|
| emypedia.id@gmail.com | 1111 |
| praditiyaa6@gmail.com | 2222 |
| praditiyaa77@gmail.com | 4444 |

Setelah memperbarui aplikasi, publish `firestore.rules` dari ZIP ini ke Firebase Console > Firestore Database > Rules. Login dengan masing-masing akun owner dan pastikan email Firebase sudah diverifikasi. Aplikasi akan mengganti ID numerik lama milik owner menjadi ID tetap secara otomatis. Akun biasa tetap memakai ID acak. Jika salah satu ID khusus sudah terpakai oleh akun lain di koleksi `accountIds`, migrasi akun owner tersebut akan ditolak dan perlu pemeriksaan manual di Firestore.


## v2.6.1 — label tag di samping nama
Tag FAKE, SCAM, dan AUTHOR sekarang dirender sebagai label outline ringkas tepat di samping nama, mengikuti pola label Telegram. FAKE/SCAM berwarna merah dan AUTHOR biru. Label diterapkan di daftar chat, header chat, pesan grup yang menampilkan nama pengirim, kontak, pencarian, profil pengguna, serta info channel. Detail peringatan tetap ditampilkan pada halaman informasi profil/channel. Tidak ada perubahan struktur koleksi atau field Firestore; gunakan rules yang sudah dipakai pada v2.6.0.


## v2.7.0 — iOS-inspired UI dan emoji picker
- Beranda chat memakai judul besar, tombol cari/tulis, segmented filter, bar navigasi bawah, dan pemisah daftar yang lebih mendekati Telegram iOS.
- Bubble pesan, composer, warna light/dark, dan header dibuat lebih konsisten dengan gaya iOS.
- Emoji picker internal memakai bottom sheet, kategori, grid, dan pencarian emoji yang bisa dipilih untuk dimasukkan ke pesan. Keyboard sistem (Gboard, dll.) tetap tidak diganti.
- Semua ikon fungsi tetap menggunakan ImageVector/SVG-style vector; emoji hanya untuk konten.
- ID owner tetap: 1111, 2222, 4444. Tidak ada perubahan skema Firestore, sehingga Firestore Rules tidak perlu diganti.

### Font Apple Emoji (opsional)
Source menyediakan titik integrasi opsional untuk file `app/src/main/assets/fonts/AppleColorEmoji.ttf`, tetapi tidak menyertakan font/artwork Apple. Repository `samuelngs/apple-emoji-ttf` memberi lisensi MIT pada kode konversinya, bukan pada artwork/font Apple. File TTF hasil build repository tersebut ditujukan untuk Linux/Windows; kompatibilitas Android harus diuji pada perangkat target. Jika font tidak ada atau gagal dibaca, Feiyl memakai Fluent Emoji lokal dan fallback emoji sistem. Lihat `app/src/main/assets/fonts/README.txt`.

### Build
1. Upload seluruh isi ZIP ke repository GitHub (replace source lama).
2. Pertahankan `GOOGLE_SERVICES_JSON`, `FEIYL_KEYSTORE_B64`, `FEIYL_KEYSTORE_PASSWORD`, dan `FEIYL_KEY_PASSWORD` di GitHub Secrets.
3. Jalankan Actions → Build Feiyl APK.
4. ZIP ini sudah diperiksa struktur dan file-nya; kompilasi Gradle tetap perlu diverifikasi oleh GitHub Actions.
