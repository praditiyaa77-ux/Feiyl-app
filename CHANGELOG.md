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
