# Alya Lembut 2.1.1 — teman ngobrol di HP

> **Bisa berdampingan dengan versi lama.** Versi ini sengaja memakai identitas berbeda supaya tidak bentrok/timpa-menimpa saat dipasang bersama versi sebelumnya:
> - Nama di launcher: **Alya Lembut** (versi lama: `Alya`)
> - Package / applicationId: `com.craftkal.alyalembut` (lama: `com.craftkal.alya`)
> - Penyimpanan: file SharedPreferences `alya_lembut_v21` dengan awalan kunci `alya_lembut_v21_` (lama memakai nama & kunci berbeda), termasuk riwayat chat per mode.
>
> Jadi kedua APK bisa terpasang sekaligus di HP yang sama, masing-masing dengan data sendiri.

Alya Lembut adalah aplikasi Android native Kotlin (Jetpack Compose) dengan tiga mode pikiran:

- **Asisten** — sigap dan rapi. Di mode ini ada tombol **“Hey Alya”**: saat aktif, bilang *“Hey Alya, …”* dan Alya langsung menjawab sebagai asisten (kata panggilnya dibuang, sisanya jadi pertanyaan, jawabannya dibacakan). Kata panggil hanya didengarkan saat aplikasi terbuka.
- **Expert** — mendalam dan terstruktur untuk membedah masalah.
- **My Girlfriend** — hangat, manja manis, dan menenangkan untuk yang lagi kesepian. Tidak posesif, tidak membuat rasa bersalah, dan selalu mendorong hubungan sehat dengan orang sungguhan.

Tiap mode punya riwayat chat sendiri yang tersimpan hanya di HP. Ada juga tombol **Suara** untuk bicara sekali tekan di semua mode.

## Otak: OpenCode tanpa key, key gratis, atau Server PC

Di **Atur → Sambungan otak Alya** ada tiga pilihan:

1. **Tanpa key (Gratis)** — bawaan. Alya mencoba model gratis OpenCode Zen bergantian
   (`big-pickle`, `deepseek-v4.1-flash-free`, `mimo-v2.6-flash-free`, `muse-ember-1.1-free`, dll.)
   lewat `https://opencode.ai/zen/v1/chat/completions` dengan `Bearer public`.
   Kuota model gratis OpenCode bisa habis sewaktu-waktu; kalau itu terjadi Alya **tetap menjawab**
   dari otak offline lembut di dalam HP (khususnya untuk rasa sepi/capek) dan memberi tahu kamu di bawah jawabannya.
2. **Key gratis** — buat key di https://opencode.ai/auth lalu tempel di Atur. Biasanya paling stabil.
3. **Server PC-ku** — tanpa key di HP sama sekali: jalankan OpenCode di PC satu WiFi:

   PowerShell:
   ```
   $env:OPENCODE_SERVER_PASSWORD="ganti-ini"
   opencode serve --hostname 0.0.0.0 --port 4096
   ```

   Lalu isi `http://<IP-PC>:4096` dan passwordnya di Atur. Pakai hanya di WiFi rumah.
   Semua tool OpenCode dimatikan di jalur ini supaya chat tidak bisa menyentuh file di PC.

## Build APK (GitHub Actions)

Sudah ada di `.github/workflows/build.yml`. Setiap push / jalankan manual dari tab **Actions**,
artifact **`alya-lembut-apk`** (`app-debug.apk`, isinya Alya Lembut) siap diunduh. Untuk rilis, jalankan:

```
gradle assembleRelease
```

## Catatan kecil

- Alya adalah AI, bukan orang sungguhan. Kalau kamu lagi dalam keadaan darurat atau ingin menyakiti diri,
  hubungi orang terpercaya, darurat 112, atau hotline kesehatan jiwa 119 ext 8.
- Izin mikrofon hanya dipakai untuk “Hey Alya” dan tombol Suara, saat kamu memintanya.

Dibuat dengan sayang oleh CraftKal.
