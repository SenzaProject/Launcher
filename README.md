# Senza Launcher

Launcher Android clean-room (kode ditulis ulang, identitas SenzaProject) dengan alur seperti XOS Launcher,
ditambah fitur kustomisasi. Tanpa dependensi pihak ketiga (hanya framework Android + Kotlin stdlib).

## Tampilan ala XOS Launcher
- Layar utama multi-halaman + titik indikator, efek balik halaman (geser/kubus/kartu/zoom)
- Kisi Standar atau Kisi Sarang Lebah, ukuran 4x5 / 4x6 / 5x5 / 5x6
- Folder besar 2x2 (isi 3x3) atau kecil 1x1; jam XOS raksasa tembus pandang
- Mode edit: tahan ikon lalu seret; bilah atas (Kelompokkan / Hapus / Uninstal), panel bawah (Wallpaper / Widget / Ikon / Pengaturan)
- Seret ke ikon lain = buat folder; seret ke tepi layar = pindah halaman
- Sheet Tambahkan Widget (Unggulan / Semua) mendukung widget Android asli (AppWidgetHost)
- Sheet Gaya Ikon: bentuk (asli/bulat/squircle/kotak bulat) dan ukuran
- Pengaturan bergaya kartu (terang/gelap), XHide, aplikasi sering digunakan, pulihkan tata letak

## Fitur
- Icon pack engine (appfilter.xml ADW/Nova/Apex) + ganti ikon per aplikasi
- Warna dinamis (wallpaper / aksen sistem / manual)
- Blur & Liquid Glass untuk dock, folder, laci, dialog (blur jendela butuh Android 12+)
- Font dan ukuran label, bayangan teks
- Laci aplikasi: A-Z / kategori otomatis, grid / list, sidebar huruf
- Gestur: swipe atas/bawah, ketuk dua kali, cubit, dua jari ke bawah
- Animasi transisi: 5 preset kurva + durasi
- Badge notifikasi: angka/titik, warna, posisi
- Backup / restore layout dan pengaturan (JSON)
- Widget: jam, baterai, cuaca (Open-Meteo, isi lintang/bujur di Pengaturan)
- Pencarian: aplikasi, kontak, web (Google/DuckDuckGo/Bing/Brave)

## Build (APK tanpa tanda tangan, tanpa R8/obfuscation)
GitHub Actions: push ke repo lalu jalankan workflow "Build APK (unsigned)", unduh artifact.
Lokal: `gradle :app:assembleRelease` -> `app/build/outputs/apk/release/app-release-unsigned.apk`

## Setelah dipasang
Pengaturan > Aplikasi default > Aplikasi layar utama > Senza Launcher.
Untuk badge: beri akses notifikasi. Untuk kunci layar dan panel notifikasi: aktifkan layanan Senza di Aksesibilitas.
