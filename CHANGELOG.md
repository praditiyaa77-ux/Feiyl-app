# Feiyl App Changelog

## v2.6.1
- Replaced stacked FAKE / SCAM / AUTHOR chips with compact, outlined Telegram-inspired labels placed directly beside account and channel names.
- FAKE and SCAM use red outlined labels; AUTHOR uses a blue outlined label.
- Labels are shown inline in chat headers, chat list, contacts, search results, sender names, personal profile, and channel information.
- Kept the warning details in profile / channel information, using the app's vector warning icon rather than an emoji glyph.
- Preserved existing Firestore tag fields and owner-only Tag Manager behavior.


## v2.6.0
- Refresh visual system toward Telegram iOS: centered navigation bars, softer iOS-like surfaces, rounded shapes, and custom bottom tab bar.
- Added custom Compose vector icons for navigation and warning indicators; no emoji glyphs are used as UI icons.
- Added automatic SCAM, FAKE, and AUTHOR information notices on personal profiles (including own profile) and channel information.
- Kept the original biography intact; notices are rendered separately from the user's bio.
- Kept owner ID mapping: 1111 / 2222 / 4444 and existing Firebase/Firestore data model.

## v2.5.2
- Menetapkan ID owner: emypedia.id@gmail.com = 1111, praditiyaa6@gmail.com = 2222, praditiyaa77@gmail.com = 4444.
- Akun owner lama dimigrasikan otomatis setelah email Firebase terverifikasi.
- Akun non-owner tetap menggunakan ID numerik acak.
- Firestore Rules membatasi pembuatan ID khusus hanya untuk owner yang cocok dan mengizinkan migrasi alias ID lama milik owner.

## 2.4 (versionCode 6)
- Profil dirapikan dengan hierarki ala Telegram/iOS, kartu informasi rounded, ID numerik, dan tag profil.
- ID owner: 1111 (emypedia.id@gmail.com), 2222 (praditiyaa6@gmail.com), 1122 (praditiyaa77@gmail.com).
- ID pengguna baru 7 digit pada 2026; panjang bertambah satu digit tiap tahun. Peluang ID berpola cantik 3,8%.
- Alias accountIds untuk pencarian ID numerik; ID yang sudah terbit tidak dapat diubah lewat aplikasi.
- Emoji picker di kolom chat; artwork lokal beralih ke Fluent Emoji 3D.
- Ikon fungsional tetap vector, bukan emoji Unicode.
- WAJIB publish firestore.rules terbaru sebelum update APK.

# Changelog

## 2.3 (versionCode 5)
- Centang biru: tambah akun admin praditiyaa77@gmail.com; status dan tombol cek ulang di tab Profil.
- Hapus pesan: untuk saya (lokal) atau untuk semua; media milik sendiri ikut dihapus dari server.
- Arsip chat (tekan lama di daftar chat).
- Server: endpoint DELETE /m/<file>, cache jadi private.
- WAJIB: publish ulang firestore.rules dan update server.

## 2.2 (versionCode 4)
- Emoji: artwork OpenMoji (CC BY-SA 4.0) dibundel lokal di APK, menggantikan emoji sistem di pesan, nama,
  bio, daftar chat, dan banner pin. Teks emoji asli tetap tersimpan di Firestore. Mendukung skin tone,
  bendera, keycap, dan urutan ZWJ. Layar "Lisensi dan atribusi" di tab Pengaturan.
- Centang biru: hanya dari dokumen verified/{uid}; dibuat khusus akun owner (token Firebase email_verified).
- Pin pesan: pin/unpin, banner, lompat ke pesan, realtime, izin per peran, pembersihan pin yang menggantung.
- Versi di Pengaturan dibaca dari build.gradle (sebelumnya tertulis manual "2.1").
- Keamanan: password keystore dihapus dari source; keystore tidak ikut repo; workflow memakai GitHub Secrets.


## v2.5
- Tambah Tag Manager khusus tiga akun owner Feiyl yang emailnya sudah diverifikasi.
- Owner dapat memberi/mencabut FAKE, SCAM, dan AUTHOR pada akun pengguna maupun channel, termasuk akun owner sendiri.
- Tag pengguna dan channel disimpan terpisah di Firestore.
- Badge berwarna tampil di profil, daftar chat, pengirim pesan, info channel, dan header percakapan.
- Migrasi tampilan typo lama SCAME menjadi SCAM.
- Perbarui Firestore Rules agar hanya tiga email owner terverifikasi yang dapat mengubah field tags.


## v2.7.0
- Redesain beranda dan daftar chat ke arah Telegram iOS.
- Perbarui tema light/dark, tab bawah, filter chat, bubble, dan composer.
- Tambahkan emoji picker internal dengan kategori dan grid.
- Tambahkan dukungan opsional font Apple Emoji dari asset lokal yang disediakan pemilik build; tidak menyertakan artwork/font Apple.
- Tidak ada perubahan struktur Firestore atau rules.
