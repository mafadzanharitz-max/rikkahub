# RikkaHub — Roadmap Resmi

**Repository:** `mafadzanharitz-max/rikkahub`  
**Branch kerja resmi:** `hardening/rootfs-transactional-install`  
**Target:** Android minimum API 27, ARMv7 `armeabi-v7a`; perangkat penerimaan fisik CHIEF 😎 adalah Samsung Galaxy J7 Prime.  
**Status dokumen:** sumber tunggal ruang lingkup roadmap.

Dokumen ini menetapkan pekerjaan yang memang memiliki dasar pada keputusan proyek, fitur RikkaHub yang tercatat, atau temuan repository. Dokumen ini **bukan** klaim bahwa semua jalur telah diaudit atau selesai.

## 1. Aturan ruang lingkup

1. Setiap pekerjaan aktif wajib menunjuk ke salah satu jalur pada dokumen ini dan memiliki bukti konkret serta kriteria penerimaan.
2. Jangan menambahkan fitur, audit, refactor, milestone, atau dependency hanya karena dianggap menarik, lazim, atau mungkin berguna.
3. Jangan mengubah dugaan menjadi pekerjaan. Temuan yang belum terbukti diberi status **BELUM DIVERIFIKASI** atau **KEPUTUSAN DIPERLUKAN**, bukan dijadikan patch.
4. Setiap tanggung jawab mempunyai satu jalur pemilik. Jalur lain hanya menguji kontrak integrasi, tidak membuat backlog kedua untuk pekerjaan yang sama.
5. Kriteria keamanan, privasi, kompatibilitas, integritas, dan UX berlaku lintas jalur; kriteria tersebut bukan alasan membuat pekerjaan duplikat.
6. Fitur yang sudah tercantum di README adalah inventaris kemampuan produk, bukan bukti bahwa fitur tersebut belum selesai atau harus dibangun ulang.
7. Riwayat investigasi di `roadmap-handoff.md` adalah catatan historis. Catatan historis bukan backlog aktif dan tidak boleh mengalahkan status repository terkini.
8. Tidak ada persentase kemajuan tanpa definisi bobot dan bukti penerimaan yang disepakati.

## 2. Status pekerjaan

Gunakan hanya status berikut:

- **OPEN** — ada gap konkret dan pekerjaan berikutnya jelas.
- **IN PROGRESS** — perubahan sedang dikerjakan dan belum memenuhi penerimaan.
- **BLOCKED** — ada penghalang terverifikasi; sebutkan penghalang dan bukti.
- **DECISION REQUIRED** — implementasi bergantung pada keputusan produk/pemilik.
- **NOT VERIFIED** — implementasi atau perilaku belum dapat dipastikan; belum boleh dianggap rusak maupun selesai.
- **CLOSED / LOCKED** — diterima pemilik proyek; tidak masuk backlog aktif.
- **DONE** — acceptance criteria jalur terkait telah dipenuhi dengan bukti yang relevan.

Jangan memakai status **DONE** hanya karena kode ditemukan, inspeksi statis selesai, atau workflow lain berhasil.

## 3. Jalur roadmap — pemilik tunggal

### R1. Platform Android, ARMv7, dan Release

**Pemilik:** konfigurasi platform, packaging, native ABI, CI, signing, dan penerimaan rilis.

Cakupan:
- Android minimum API 27 dan ABI `armeabi-v7a`.
- Native libraries, ELF, dependency native, dan packaging APK.
- Application ID, signing permanen, install/upgrade compatibility, dan retensi data.
- Release workflow, tes yang relevan, provenance, checksum, dan artifact.

Bukti yang sudah tercatat:
- `app/build.gradle.kts` dan convention plugin pernah diperiksa dan dibatasi ke ARMv7.
- `.github/workflows/armv7a-ci.yml` menggunakan `workflow_dispatch`; commit tidak otomatis membuat APK.
- Build #426 berhasil pada commit sumber `3e6027fd30436a0fb0a66d81782f5ca16dd1e1e3`, dengan 1.449 tes, Release APK, pemeriksaan ELF ARMv7, dan signature v2. Build itu **tidak** menguji perubahan migrasi yang dibuat setelah commit sumbernya.
- Build #425 pernah dikonfirmasi CHIEF 😎 bekerja pada perangkat. Keberhasilan CI #426 bukan bukti pemasangan/perilaku fisik #426.

Pekerjaan aktif:
- **OPEN:** pastikan perubahan sumber setelah Build #426 memperoleh tes dan Release validation yang relevan sebelum dinyatakan layak rilis.
- **NOT VERIFIED:** penerimaan fisik hanya diperlukan bila perubahan berisiko tidak dapat dibuktikan memadai melalui CI; jangan meminta instalasi APK rutin.

Batas:
- Jangan mengubah package identity, signing, keystore, secrets, minSdk, atau ABI tanpa alasan dan otorisasi yang sesuai.
- Jangan membuat Debug APK untuk validasi rutin.

### R2. Database, Conversation Persistence, dan Portabilitas Data

**Pemilik:** database aplikasi, migrasi Room/SQLite, penyimpanan percakapan, backup/restore, serta alur impor/ekspor data.

Cakupan:
- Konsistensi transaksi, migrasi schema, rollback, pemulihan, dan retensi data.
- Conversation, MessageNode, metadata, attachment reference, dan data impor/ekspor.
- Backup/restore dan integritas database.

Bukti dan pekerjaan:
- **DONE untuk cakupan yang diuji pada Build #426:** dua tes Room/Robolectric repository membuktikan unreadable node dipertahankan saat update dan metadata rollback saat penggantian node gagal. Ini bukan bukti parity runtime SQLite produksi atau Android 8.1.
- **IN PROGRESS:** perubahan `Migration_15_16` untuk mempertahankan raw row unreadable beserta ID dan select index sudah di-commit; regression test ditambahkan tetapi belum dijalankan pada CI setelah perubahan tersebut.
- **OPEN:** `Migration_11_12` memiliki jalur historis yang mengubah payload legacy invalid/non-array menjadi array kosong, melewati elemen non-object, lalu mengosongkan kolom legacy. Perilaku ini berpotensi membuang data saat database lama menjalani migrasi tersebut. Belum ada patch yang tercatat.
- Risiko migrasi historis hanya berlaku untuk database yang benar-benar melewati migrasi terkait; tidak membuktikan database schema saat ini rusak.

Penerimaan:
- Uji payload top-level malformed, elemen malformed, data campuran valid/tidak valid, urutan, ID, raw JSON, select index, dan rollback.
- Jangan memperkenalkan sentinel atau format data baru tanpa membuktikan kompatibilitas pembaca dan migrasi.

### R3. Knowledge dan RAG

**Pemilik:** ingestion dokumen, chunking, embedding, Knowledge source/revision, FTS, scope, re-index, dan penghapusan sumber Knowledge.

Cakupan:
- PDF, DOCX, PPTX, EPUB, teks/kode sesuai dukungan yang ada.
- Workspace/global/conversation scope, revision consistency, indexing, retrieval, FTS, dan lifecycle sumber.
- Hubungan Knowledge dengan file Workspace dan attachment percakapan.

Bukti dan pekerjaan:
- Implementasi ingestion, chunking, scope/revision, Room transaction, dan FTS5 telah ditemukan dalam audit terdahulu.
- **NOT VERIFIED:** FTS5 dengan tokenizer native `simple` pada SQLite produksi ARMv7/API 27.
- **NOT VERIFIED:** migrasi Knowledge schema dan rollback pada SQLite produksi yang dipakai aplikasi.
- **DECISION REQUIRED hanya jika perubahan produk diminta:** Workspace Knowledge saat ini paling kuat didukung sebagai snapshot yang diindeks dan di-refresh secara eksplisit; belum ada kontrak produk yang membuktikan live synchronization. Jangan membuat watcher, auto-reindex, atau auto-delete tanpa keputusan dan desain yang mencakup seluruh jalur mutasi.
- **OPEN:** lifecycle persisted SAF URI grant memiliki kasus gagal/hapus yang belum diselesaikan; pelepasan grant harus memperhitungkan sumber lain dan operasi bersamaan. Jangan melakukan cleanup spekulatif.

Batas:
- Search eksternal dan ranking provider bukan pemilik jalur ini.
- Citation/provenance hasil web-search dimiliki R4; citation Knowledge tetap menjadi bagian kontrak retrieval Knowledge.

### R4. Search dan Citation

**Pemilik:** pencarian lokal percakapan, provider web-search, agregasi hasil, ranking, deduplikasi, provenance, dan navigasi citation.

Bukti:
- `MultiSearchEngine` tercatat menjalankan provider terpilih secara konkuren, mengisolasi kegagalan provider, mendeduplikasi URL, dan menggabungkan hasil dengan Reciprocal Rank Fusion.
- `SearchVM` untuk pencarian pesan percakapan merupakan jalur pencarian lokal yang berbeda dari external web-search.

Pekerjaan:
- **OPEN:** telusuri hasil dari provider sampai payload tool, rendering percakapan, citation tap/navigation, dan atribusi sumber.
- **NOT VERIFIED:** kebijakan relevance, fallback/health, serta perilaku end-to-end citation belum terbukti lengkap.

Batas:
- Ingestion, chunking, dan FTS Knowledge dimiliki R3.
- Jangan membuat ulang search engine atau menambah provider tanpa kebutuhan terukur dan persetujuan ruang lingkup.

### R5. Agent Runtime, Tools, dan Execution Surfaces

**Pemilik:** siklus eksekusi agent, pemanggilan tool, approval agent-level, cancellation, lifecycle, dan integrasi tool lokal.

Cakupan:
- AgentLoop, streaming/tool execution, Skills, Phone Use, Workspace/terminal tools, file-based memory, assistant customization, dan AI Translation sebagai kemampuan agent yang sudah ada.
- Konsistensi state, izin, cancellation, observability, dan batas eksekusi.

Bukti dan pekerjaan:
- AgentLoop dan tool execution telah ditemukan; implementasi dasar bukan bukti seluruh lifecycle telah diterima.
- **OPEN:** audit alur permission/cancellation/lifecycle untuk jalur tool yang belum memiliki bukti penerimaan end-to-end.
- **NOT VERIFIED:** cakupan observability dan pemulihan state eksekusi secara menyeluruh.
- Provider yang dipilih saat ini digunakan pada jalur AgentLoop yang diperiksa. Jangan menganggap klasifikasi `fallbackEligible` sebagai implementasi fallback.

Batas:
- Kebijakan pemilihan provider/model lintas permintaan dimiliki R6.
- MCP transport dan validasi remote tool dimiliki R7.
- Workspace file/terminal backend tetap satu implementasi; integrasi agent tidak boleh membuat backend kedua.

### R6. Provider Routing dan AI Control Plane

**Pemilik:** konfigurasi provider/model, resolusi model, kemampuan model, kebijakan routing, fallback, dan atribusi usage.

Cakupan:
- Provider/model selection dan provider overwrite.
- Capability matching dan kompatibilitas request.
- Routing policy, fallback yang aman, serta usage attribution.
- Integrasi provider untuk chat dan media generation yang sudah didukung.

Bukti dan pekerjaan:
- Resolusi provider/model dan override telah ditemukan.
- **NOT VERIFIED / BELUM ADA IMPLEMENTASI GENERIK YANG TERBUKTI:** router lintas provider yang terpusat.
- **OPEN:** sebelum implementasi, petakan seluruh pemanggil generation—chat streaming/non-streaming, compression, title, suggestions, dan background calls—serta definisikan kompatibilitas model, credential readiness, request mode, dan attribution.
- Fallback tidak boleh terjadi setelah output/tool side effect yang membuat pergantian provider tidak aman; cancellation, auth, invalid request, dan rate-limit tidak boleh diperlakukan sebagai kegagalan transient biasa.

Batas:
- AgentLoop tidak menjadi tempat untuk menanam seluruh kebijakan routing.
- Jangan menambahkan fallback otomatis sebelum kontrak bersama dan tes perilakunya disepakati.

### R7. Integrasi Protokol dan Ekosistem — MCP / A2A

**Pemilik:** protokol komunikasi agent eksternal, discovery, transport, session, dan authorization pada batas protokol.

Cakupan:
- MCP server/session/tool integration.
- A2A sebagai target roadmap yang perlu dibuktikan implementasi dan kebutuhan integrasinya.
- Discovery, transport, session lifecycle, trust boundary, dan authorization protokol.

Bukti dan pekerjaan:
- MCP session, endpoint checks, lifecycle revalidation, tool enablement, dan approval checks telah ditemukan dalam source audit.
- **CLOSED / LOCKED:** MCP OAuth; jangan mengulang implementasi atau audit yang sama.
- **DECISION REQUIRED:** kebijakan default untuk tool MCP baru yang ditemukan remote (saat ini catatan audit menyebut default enable tanpa approval). Jangan mengubah perilaku sebelum keputusan CHIEF 😎.
- **NOT VERIFIED:** validasi nama tool remote dan collision pada nama gabungan; perlu bukti constraint provider dan tes sebelum patch.
- **NOT VERIFIED:** A2A; pencarian nama file tidak cukup untuk menyatakan implementasi tidak ada atau ada.

Batas:
- Agent-level approval orchestration dimiliki R5.
- MCP OAuth yang telah diterima tidak masuk backlog.

### R8. Workflow Engine

**Pemilik:** orkestrasi workflow multi-langkah yang dapat didefinisikan dan dijalankan sebagai workflow produk.

Cakupan yang perlu dipenuhi jika diimplementasikan:
- Definisi dan validasi workflow.
- Eksekusi langkah, state/persistence, retry, cancellation, dan recovery.
- Integrasi agent/tools dengan batas permission yang jelas.

Status:
- **NOT VERIFIED:** audit terdahulu belum menemukan implementasi Workflow Engine produk yang lengkap.
- Workflow chat/AgentLoop, GitHub Actions CI, dan scheduler internal bukan bukti adanya Workflow Engine generik.
- Jangan membangun sebelum kebutuhan produk minimum dan batas integrasinya ditetapkan; jangan menduplikasi AgentLoop atau GitHub Actions.

## 4. Kriteria lintas jalur — bukan backlog terpisah

Kriteria ini wajib diperiksa ketika relevan dengan perubahan, tetapi tidak menjadi proyek duplikat:

- **Security dan trust:** least privilege, validasi input, secret handling, network boundary, approval, dan redaction.
- **Privacy dan governance:** consent, data scope, kontrol pengguna, retensi, serta transparansi penggunaan data.
- **Kompatibilitas:** Android API 27 dan ARMv7.
- **Integritas:** transaksi, rollback, backup/restore, concurrency, dan lifecycle.
- **UX:** navigasi, accessibility yang relevan, pesan error, dan perilaku fitur yang konsisten.
- **Verifikasi:** tes yang sesuai, bukti runtime bila perlu, provenance Release, dan regresi.

Temuan keamanan baru hanya menjadi pekerjaan bila konkret dan belum tercakup keputusan lock. Audit/implementasi yang sudah dikunci tidak boleh dibuka ulang tanpa dasar pengecualian di bagian 5.

## 5. Pekerjaan diterima dan dikunci — jangan dimasukkan kembali

Mengikuti keputusan pemilik proyek pada `docs/engineering/final-acceptance-lock.md` (2026-12-02), kelompok berikut **CLOSED / LOCKED**:

1. SIWC authentication dan inference.
2. SIWC refresh dan revocation.
3. MCP OAuth.
4. RootFS recovery.
5. Security/integrity audit yang telah diterima.

Pembukaan kembali hanya diizinkan bila ada regresi material yang dapat direproduksi, bukti teknis baru yang mengubah penilaian risiko, atau keputusan eksplisit CHIEF 😎. Pemeliharaan dan bugfix baru tetap boleh dilakukan tanpa mengulang pekerjaan yang sudah diterima.

## 6. Pemetaan fitur README — inventaris, bukan backlog baru

Fitur berikut sudah tercantum di README repository. Pemetaan ini hanya menetapkan pemilik ketika ada bug atau perubahan yang memang diperlukan; tidak menyatakan fitur tersebut belum selesai.

| Fitur yang tercatat | Pemilik roadmap |
|---|---|
| Workspace, PRoot, terminal, SSH | R5 |
| Phone Use, Skills, Agent customization | R5 |
| File-based memory | R5 |
| AI Translation | R5 |
| Multiple AI providers dan model | R6 |
| Media generation | R6 |
| MCP | R7 |
| Search providers | R4 |
| Embedded web access / web server | R1 (service/platform dan packaging); jangan membuat server kedua di jalur agent |
| TTS / ASR | R6 (integrasi capability/provider speech); implementasi modul speech tetap tunggal |
| QR provider import/export | R6 (konfigurasi provider dan portabilitas) |
| SillyTavern character-card import | R2 (impor data) |
| Markdown rendering dan prompt variables | R5 (kontrak konten/agent); UX sebagai kriteria penerimaan lintas jalur |

Fitur yang tidak disebut pada tabel tetap dimiliki modul sumbernya; tabel ini tidak memberi izin membuat ulang atau memindahkan implementasi.

## 7. Urutan eksekusi

Urutan berikut meminimalkan risiko dan menghindari pekerjaan yang belum diperlukan:

1. **R2 — lindungi migrasi data:** selesaikan desain dan tes Migration 11→12; jalankan tes regression Migration 15→16 yang sudah ditambahkan. Jangan menjalankan APK build hanya untuk tes migrasi bila workflow tes terarah tersedia.
2. **R3 + R2 — tutup bukti database/Knowledge:** verifikasi migration, rollback, FTS5 dan lifecycle berdasarkan risiko yang benar-benar tersisa.
3. **R1 — Release gate terarah:** jalankan Release workflow pada source yang sudah siap; cocokkan SHA, tes, ABI, signing, dan artifact. Perangkat hanya diuji bila perubahan membutuhkan bukti fisik.
4. **R4 + R5 — audit jalur Search dan Agent:** tutup citation/provenance serta permission/lifecycle yang memiliki gap konkret.
5. **R6 — tetapkan kontrak Control Plane:** audit call sites dan desain routing sebelum implementasi.
6. **R7 — selesaikan keputusan MCP yang masih terbuka dan verifikasi A2A.**
7. **R8 — tetapkan kebutuhan minimum Workflow Engine dan implementasikan hanya setelah kontrak R5/R7 jelas.**
8. **Integrasi akhir:** periksa kriteria lintas jalur dan fitur README yang benar-benar terdampak; jangan membuat fitur baru sebagai bonus.

Urutan dapat berubah hanya bila bukti baru menunjukkan dependency atau risiko yang lebih mendesak. Setiap perubahan urutan harus mencatat alasannya.

## 8. Definisi selesai

Satu pekerjaan hanya dapat ditutup jika:
- Masalah/kebutuhan dan acceptance criteria jelas.
- Pemilik jalur dan batas lintas jalur tidak tumpang tindih.
- Perubahan minimum yang diperlukan telah ditinjau.
- Tes yang relevan lulus atau keterbatasan verifikasi dinyatakan secara eksplisit.
- Tidak ada klaim runtime/device yang hanya didasarkan pada inspeksi source atau CI.
- Commit dan bukti terkait dapat ditelusuri.
- Dokumentasi roadmap dan handoff diperbarui tanpa menggandakan backlog.

**Tidak ada fitur, jalur, audit, atau milestone tambahan di luar dokumen ini tanpa bukti kebutuhan dan persetujuan ruang lingkup CHIEF 😎.**
