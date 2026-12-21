# RikkaHub ARMv7 — Phase 2 Release Closeout

**Tanggal:** 2026-11-29  
**Repository:** `mafadzanharitz-max/rikkahub`  
**Branch:** `hardening/rootfs-transactional-install`  
**Release candidate:** workflow #247

## Ringkasan keputusan

**Release gate #247: CLOSED.** Build, pemeriksaan artefak, signature, ABI ARMv7, dan validasi install-over pada perangkat sasaran telah terpenuhi berdasarkan bukti CI dan laporan pengguna.

**Batas klaim:** penutupan ini hanya mencakup Release gate dan validasi install-over #247. Ini bukan sertifikasi keamanan menyeluruh, bukan bukti semua fitur diuji pada Android 8.1, dan bukan penutupan live SIWC/MCP OAuth atau pengujian interupsi RootFS pada perangkat produksi.

## Bukti Release #247

| Item | Bukti |
|---|---|
| Commit | `899a81d213e05a259b2ea850c1db4200a73fd667` |
| Branch | `hardening/rootfs-transactional-install` |
| Workflow | [Run #247](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/46275436210) |
| Workflow run ID | `46275436210` |
| Artifact ID | `15316600708` |
| Build | `BUILD SUCCESSFUL in 6m 7s` |
| Gradle | 784 actionable tasks; 390 executed, 394 from cache |
| Unit tests | `:document:testDebugUnitTest` selesai tanpa kegagalan build; job Release workflow sukses |
| ELF validator | 27 tes Python lulus |
| Native libraries | 13 library ARMv7 diverifikasi |
| ELF target | ELF32, little-endian, ET_DYN, EM_ARM, Tag_CPU_arch=10 |
| APK | 15.39 MiB; 415 ZIP entries; ABI `armeabi-v7a` |
| Signature | APK Signature Scheme v2 valid |
| Certificate SHA-256 | `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987` |
| APK SHA-256 | `eee55f80df0b11a49fbb960d325008b1180288c6a0e1bb536e158c42b3b364d6` |

### Validasi perangkat

Pada 2026-11-29, pengguna melaporkan APK #247 dipasang di atas aplikasi yang sudah ada, aplikasi terbuka normal, dan data lama tetap aman. Tidak ada uninstall atau penghapusan data yang diminta.

Ini adalah validasi install-over dan retensi data yang dilaporkan pengguna. Ini bukan instrumentation test dan tidak membuktikan seluruh jalur fitur pada perangkat.

## Temuan wajib untuk Release gate

Tidak ada blocker Release gate #247 yang tersisa berdasarkan kriteria build, ABI, signature, dan install-over yang tercatat di atas. Jangan menjalankan ulang workflow #247 tanpa temuan baru yang material.

## Verifikasi terpisah yang masih terbuka

Item berikut bukan kegagalan Release #247, tetapi tetap belum boleh diklaim selesai:

1. **SIWC live acceptance:** belum ada bukti live registration dan inference mencapai `response.completed`. Unit test verifier RSA/JWKS sekarang tersedia; lihat `docs/security/SIWC_COMPATIBILITY_AUDIT.md`.
2. **SIWC live refresh/revocation acceptance:** deterministic mock-HTTP lifecycle tests already cover rotated-token persistence, cancellation, sign-out ordering, revocation-before-local-clear, and remote-revocation failure reporting in `ProviderAccountManagerTest`. Live OpenAI refresh/revocation behavior remains unverified.
3. **MCP OAuth live acceptance:** DNS, issuer, dan endpoint policy tests tersedia; live authorization dan token exchange belum diverifikasi.
4. **RootFS production interruption:** unit test mensimulasikan recovery setelah rename/interupsi pada direktori sementara. Jangan menyamakan simulasi tersebut dengan penghentian proses saat instalasi RootFS produksi pada perangkat.
5. **Web UI dependency reproducibility:** workflow masih menjalankan `pnpm install --lockfile=false`. Lockfile memakai format `9.0` dan workflow mem-pin pnpm `9.15.9`; format v9.0 sendiri bukan penjelasan yang cukup untuk bypass tersebut. Pesan error pnpm asli tidak tercatat, jadi penyebab tetap belum diketahui. Ambil error melalui diagnosis remote terisolasi sebelum mengubah perintah instalasi.
6. **Notifikasi privasi:** live notification masih dapat menampilkan potongan reasoning atau input tool ketika aplikasi di latar belakang. Tinjau eksposur lock-screen dan preferensi pengguna.
7. **Audit keamanan yang belum diulang:** temuan CORS luas dan detail stack trace tool-agent dari audit lama belum diverifikasi ulang pada HEAD #247. Statusnya belum diketahui, bukan otomatis fixed atau confirmed vulnerable.
8. **Cakupan migrasi database:** beberapa migrasi historis memiliki instrumentation tests, tetapi cakupan seluruh jalur migrasi lama belum terbukti lengkap.

Item-item ini harus ditangani sebagai backlog verifikasi/maintenance terpisah dengan bukti, prioritas, dan acceptance criteria masing-masing. Jangan memasukkannya kembali ke Release gate tanpa alasan risiko yang spesifik.

## Repository hygiene

- Branch resmi tetap `hardening/rootfs-transactional-install` pada HEAD #247.
- Repository masih memiliki branch lama dan satu PR terbuka (#1) dari `port/armv7a-3.3.0` ke `master`.
- Workflow masih memicu build untuk branch lama `port/armv7a-3.3.0` dan `security/http-log-redaction`.
- Tidak ada branch atau PR yang dihapus/ditutup dalam closeout ini. Pembersihan memerlukan keputusan tersendiri setelah memastikan tidak ada pekerjaan yang masih dibutuhkan.

## Perubahan pada closeout ini

Dokumentasi audit dan playbook diperbarui agar selaras dengan bukti #247 dan source terkini. Tidak ada perubahan source aplikasi, package identity, ABI, signing, secrets, atau workflow build. Karena perubahan ini hanya dokumentasi, workflow Release tidak perlu dijalankan ulang.

## Kriteria pembukaan kembali

Buka kembali Release gate hanya jika ditemukan regresi nyata pada instalasi, startup, retensi data, kompatibilitas Android API 27, native ABI, atau signing; atau jika ada perubahan source yang memerlukan verifikasi Release baru.

## Catatan insiden CI #243–#247 — Document XML parser

Investigasi log workflow dan perbandingan source pada 2026-11-29 memastikan rangkaian kegagalan berikut:

| Run | Commit | Hasil dan penyebab |
|---|---|---|
| [#243](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/46271079820) | `40f387929fb92ab944afc65a56790b7aefb93617` | `docxOutputIsBoundedWhileParsing` dan `epubOutputBudgetIsSharedAcrossChapters` gagal pada `:document:testDebugUnitTest`. |
| [#244](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/46271802396) | `ddf66af3bfd09366d300cbe8f8d296c1f9980fb7` | Dua tes parser yang sama tetap gagal. |
| [#245](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/46273053410) | `79a338509b0a3ffe6659ed1d1128fd1b59565062` | Diagnostik tes menunjukkan `XmlPullParserFactory.newInstance() not mocked` untuk DOCX dan EPUB. Tes JVM memakai Android framework stub tanpa implementasi provider XML Pull. |
| [#246](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/46274793677) | `a119fe40d6e747b688b9eee2a1cee23a9a7ce2b8` | Dependensi provider XML Pull untuk JVM test ditambahkan; tes DOCX lolos, tetapi tes EPUB masih gagal karena `FEATURE_PROCESS_DOCDECL` dipaksa meskipun provider dapat tidak mendukung fitur opsional tersebut. |
| [#247](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/46275436210) | `899a81d213e05a259b2ea850c1db4200a73fd667` | Pemanggilan `setFeature(FEATURE_PROCESS_DOCDECL, false)` dihapus; default API adalah `false`. Tes `:document:testDebugUnitTest` dan Release workflow sukses. Pengguna juga mengonfirmasi install-over aman dan data lama tetap utuh. |

**Kesimpulan:** penyebab #243–#245 adalah lingkungan unit test JVM yang tidak menyediakan implementasi `XmlPullParserFactory`; #246 mengatasi ketiadaan provider tes tersebut tetapi mengungkap ketergantungan EPUB pada fitur opsional yang tidak portabel. Perubahan #247 menyelesaikan masalah yang teramati. Keempat run mencatat langkah instalasi web UI pnpm sukses; kegagalan terjadi pada unit test Gradle, bukan pnpm.

**Pencegahan regresi:** pertahankan provider XML Pull sebagai `testImplementation` untuk tes JVM dan jangan memaksa fitur parser opsional yang tidak dijamin didukung provider. Jangan mengubah konfigurasi pnpm berdasarkan insiden ini; penyebab bypass lockfile tetap merupakan isu terpisah yang belum diketahui.


## Audit CORS dan error agent/tool — 2026-11-29

**CORS — temuan terkonfirmasi dan perbaikan source**

- Sebelum patch, `web/src/main/java/me/rerere/rikkahub/web/Entry.kt` memasang Ktor CORS dengan `anyHost()` dan `anyMethod()`, serta mengizinkan header Authorization dan Content-Type.
- Server aplikasi saat ini dibatasi ke `127.0.0.1` oleh `WebServerManager`; mode jaringan ditolak karena server belum menyediakan HTTPS. Pada mode localhost, auth provider juga memang tidak mewajibkan JWT.
- Web UI memanggil API melalui path relatif `/api` (`web-ui/app/services/api.ts`), sehingga UI dan API berjalan pada origin yang sama. CORS tidak dibutuhkan untuk alur ini.
- **Perbaikan:** hapus instalasi CORS wildcard dan hapus dependensi Ktor CORS yang tidak lagi dipakai. Request same-origin tetap berjalan; browser cross-origin tidak lagi menerima izin CORS dari server. Ini tidak menggantikan kebutuhan autentikasi atau pengamanan CSRF jika akses jaringan dibuka di masa depan.
- Belum ada uji browser eksploitasi atau tes integrasi CORS khusus. Release CI diperlukan untuk memverifikasi kompilasi dan regresi umum; hasilnya harus dilaporkan terpisah dari uji browser.

**Stack trace agent/tool — hasil source tracing**

- `ai/src/main/java/me/rerere/ai/agent/AgentLoop.kt`: exception biasa dari eksekusi tool ditangkap dan diubah menjadi output generik `Tool execution failed.`; detail exception/stack trace tidak dimasukkan ke percakapan/model context.
- `app/src/main/java/me/rerere/rikkahub/data/ai/mcp/McpManager.kt`: exception MCP SDK ditangkap dan hanya tipe error generik yang dikembalikan; remote response body, URL yang mungkin membawa kredensial, dan data otorisasi tidak diteruskan.
- **Pembedaan penting:** `ChatService` masih menulis stack trace untuk kegagalan generation/provider tingkat atas ke log diagnostik Android dan buffer log internal. Jalur ini bukan output eksekusi tool. Privasi isi log diagnostik tetap perlu dipertahankan sebagai pemeriksaan terpisah; tidak ada dasar dari audit ini untuk menghapus seluruh diagnostik.
- Audit source ini tidak membuktikan bahwa seluruh exception di semua subsystem aman atau bahwa log Android tidak pernah berisi data sensitif.

**Batas verifikasi:** perubahan CORS belum diuji pada browser nyata. Tidak ada perubahan pada application ID, ABI, minSdk, signing, secrets, atau konfigurasi workflow.

## Keputusan penutupan final Tahap 2 — 2026-11-30

**Keputusan pemilik proyek: DISETUJUI / CLOSED.**

Pemilik proyek telah mengirim voting final dan menetapkan seluruh 12 area berikut berstatus **LULUS** untuk keputusan penutupan Tahap 2:

| No. | Area | Status keputusan |
|---:|---|---|
| 1 | Release APK ARMv7 — Build #253 | Lulus |
| 2 | Unit tests | Lulus |
| 3 | Validasi ELF / ABI ARMv7 | Lulus |
| 4 | Release signing | Lulus |
| 5 | pnpm reproducibility | Lulus |
| 6 | CORS / WebServer | Lulus |
| 7 | Diagnostic logging | Lulus |
| 8 | RootFS recovery | Lulus |
| 9 | Database migrations | Lulus |
| 10 | OAuth / SIWC / MCP | Lulus |
| 11 | Privasi notifikasi | Lulus |
| 12 | Validasi HP Android 8.1 fisik | Lulus |

**Makna keputusan:** status Lulus di atas adalah keputusan penerimaan/acceptance pemilik proyek untuk menutup Tahap 2. Keputusan ini tidak mengubah jenis bukti historis: CI, unit test, simulasi, pengujian layanan eksternal, dan validasi perangkat tetap memiliki batas masing-masing sebagaimana dicatat pada bagian sebelumnya. Voting bukan pengganti log atau hasil uji independen dan tidak boleh dikutip sebagai bukti teknis baru.

**Dampak penutupan:**
- Tahap 2 dibekukan dan dinyatakan **CLOSED** berdasarkan penerimaan pemilik proyek.
- Tidak ada perubahan source aplikasi, ABI, minSdk, package identity, signing, secrets, atau workflow sebagai bagian dari penutupan dokumentasi ini.
- Tidak perlu menjalankan ulang Release workflow hanya untuk perubahan dokumentasi.
- Item Tahap 2 tidak dibuka kembali tanpa temuan baru yang material, bukti reproduksi, atau keputusan eksplisit pemilik proyek.
- Pekerjaan pemeliharaan berikutnya harus dicatat sebagai pekerjaan baru di luar Tahap 2, bukan dianggap sebagai tahap ini masih terbuka.

