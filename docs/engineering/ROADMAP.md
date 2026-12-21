# RikkaHub — Roadmap Resmi 8 Jalur

**Repository:** `mafadzanharitz-max/rikkahub`  
**Branch resmi jangka panjang:** `armv7/mainline`  
**Target:** Android minimum API 27, ARMv7 `armeabi-v7a`  
**Audit repository:** 2026-12-19  
**Source revision audit historis (2026-12-09):** `50b39c7dc87d33b3ab574dcf8ba6d48b3c5dc334`  
**Source/test revision terbaru yang divalidasi CI Release (Run #559, 2026-12-19):** `c969871e00ad1fa8b27fb5069853b39b417fc4fe`  
**HEAD branch live sebelum commit dokumentasi (2026-12-19):** `c969871e00ad1fa8b27fb5069853b39b417fc4fe`

Dokumen ini adalah satu-satunya daftar ruang lingkup RikkaHub ARMv7. **Jumlah jalur resmi selalu tepat delapan.** Tidak ada sub-jalur, child task, pecahan milestone, atau backlog teknis paralel. Temuan teknis menjadi bukti untuk status jalur induknya, bukan pekerjaan baru yang ditambahkan ke daftar.

## Aturan status dan pencoretan

- **OPEN** — jalur belum dikerjakan atau belum ada implementasi yang dapat dibuktikan.
- **IN PROGRESS** — sebagian kemampuan sudah ada, tetapi penerimaan jalur belum terpenuhi.
- **BLOCKED** — penerimaan terhalang masalah terverifikasi.
- **NOT VERIFIED** — bukti yang tersedia belum cukup untuk menyatakan selesai atau gagal.
- **DONE / CLOSED** — seluruh kriteria penerimaan jalur terpenuhi dan buktinya tercatat.

Jika jalur berstatus DONE / CLOSED, judul jalur wajib dicoret dengan Markdown strikethrough dan tidak lagi dihitung sebagai pekerjaan aktif. Jangan mempertahankan pekerjaan yang telah selesai sebagai backlog. Bukti historis tetap disimpan di dokumen penerimaan atau commit terkait.

Jangan membuat persentase berdasarkan perkiraan. Gunakan metode penghitungan progres berbasis unit kriteria di bawah; jumlah jalur DONE/CLOSED tetap dilaporkan terpisah dari kemajuan implementasi.

## Metode penghitungan progres R1–R8

Mulai checkpoint 2026-12-10, setiap laporan wajib menampilkan persentase perkembangan masing-masing R1–R8. Persentase dihitung dari bukti penerimaan, bukan perkiraan.

1. Uraikan kriteria penerimaan yang sudah tercantum pada setiap jalur menjadi unit kriteria yang independen dan dapat diverifikasi. Ini hanya metode pengukuran, bukan penambahan sub-jalur/backlog.
2. Bobot setiap unit kriteria sama di dalam jalur.
3. Nilai tiap unit: **0%** belum ada kemajuan terverifikasi; **25%** investigasi/desain dan titik integrasi telah dibuktikan; **50%** implementasi source tersedia; **75%** integrasi dan tes otomatis relevan telah dijalankan serta lulus di lingkungan remote; **100%** seluruh bukti penerimaan unit terpenuhi.
4. Tes yang baru ditambahkan tetapi belum dijalankan tidak dihitung sebagai tes lulus. Build APK tidak membuktikan runtime perangkat.
5. Persentase jalur = rata-rata unit kriteria pada jalur tersebut. **Indeks progres R1–R8** = rata-rata sederhana delapan persentase jalur, dengan bobot jalur sama. Indeks ini bukan persentase jumlah kode, estimasi jam kerja, atau klaim bahwa seluruh produk sudah siap.
6. Jika suatu kriteria secara eksplisit membutuhkan perangkat fisik, nilainya tidak boleh 100% sebelum bukti perangkat tersedia. Kriteria yang tidak membutuhkan perangkat dapat mencapai 100% melalui bukti remote/end-to-end yang sesuai.
7. Jika teks penerimaan belum cukup terurai untuk penilaian objektif, tulis **BELUM DIHITUNG** sampai kriteria dapat dinilai tanpa mengarang scope.
8. Setiap laporan menyertakan tanggal, source HEAD, persentase per jalur, indeks keseluruhan, dan alasan utama sisa progres. Angka hanya berubah ketika bukti baru diverifikasi. Status DONE/CLOSED tetap mensyaratkan seluruh kriteria penerimaan terpenuhi.

Format laporan wajib: `R1 xx% | R2 xx% | R3 xx% | R4 xx% | R5 xx% | R6 xx% | R7 xx% | R8 xx%`, lalu indeks progres R1–R8.

## Aturan keputusan pemasangan APK untuk tes perangkat

Setiap laporan Release wajib menetapkan satu klasifikasi:
- **WAJIB DIPASANG** — kriteria penerimaan membutuhkan runtime/perilaku Samsung Android 8.1/ARMv7 dan belum ada bukti perangkat yang sah untuk perubahan terkait.
- **OPSIONAL** — tes perangkat bermanfaat, tetapi bukan gate penerimaan saat ini.
- **TIDAK PERLU DIPASANG** — perubahan hanya dokumentasi/CI atau seluruh kriteria terkait dapat dibuktikan remote tanpa penerimaan perangkat baru.
- **JANGAN DIPASANG** — artifact gagal, source commit tidak cocok, signature/identitas tidak terverifikasi, atau ada risiko integritas/kompatibilitas yang belum diselesaikan.

Build baru tidak otomatis wajib dipasang. Jika wajib, laporan harus menyebut build dan source commit, alasan, uji minimal, hasil yang diamati, metode instalasi aman, serta apakah dapat dilewati. Jangan meminta clear data, uninstall, reset, atau instalasi bersih tanpa alasan teknis terbukti dan persetujuan pemilik. Tidak ada build yang perlu dipasang harus dinyatakan secara eksplisit. Pemilik tidak diminta menjalankan build/compile/dependency/tes berat/Termux; pekerjaan berat tetap remote. APK Debug tidak digunakan untuk pemasangan rutin.

## Delapan jalur resmi

| ID | Jalur dan pemilik tunggal | Status audit 2026-12-19 |
|---|---|---|
| R1 | Platform Android, ARMv7, packaging, signing, Release dan kompatibilitas instalasi | **IN PROGRESS** |
| R2 | Database, migrasi Room/SQLite, percakapan, backup/restore dan portabilitas data | **IN PROGRESS** |
| R3 | Knowledge dan RAG, ingestion, indexing, FTS, scope, revision dan lifecycle sumber | **IN PROGRESS** |
| R4 | Search lokal/eksternal, agregasi, ranking, citation dan provenance | **IN PROGRESS** |
| R5 | Agent Runtime, tools, Skills, Phone Use, Workspace dan execution lifecycle | **IN PROGRESS** |
| R6 | Provider/model resolution, routing, capability, fallback dan usage attribution | **IN PROGRESS** |
| R7 | MCP dan A2A, discovery, transport, session, tool trust dan protokol authorization | **IN PROGRESS** |
| R8 | Workflow Engine generik sebagai kemampuan produk multi-langkah | **IN PROGRESS** |

### R1 — Platform Android, ARMv7, dan Release

**Bukti Release terbaru — Build #473 (2026-12-13):** workflow run [#473 / 49105245763](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49105245763) berhasil pada branch `armv7/mainline`, source commit `724eca68e9739c0f749f740d990f819002627c79` (sama dengan HEAD live saat audit). Job `build-armv7a` sukses. Unit-test task, ARMv7 ELF validator, Knowledge scope SQL, host SQLite migration tests, SQLite extension-loading guard, checked-in/generated source identity checks, Release APK assembly, optimized APK validation, signature/permanent-certificate verification, artifact upload, dan cleanup signing sementara sukses. Android instrumentation API 28 + ARMv7 translation **SKIPPED**; jangan klaim tes instrumentasi pada source ini lulus. Artifact Release `RikkaHub-3.3.0-ARMv7a-release` ID `16673315418`, ukuran 15.313.215 byte, SHA-256 arsip `d2c3f55b4caf57c71f6c2f964979f584df2a82af6fc78e15aa864f83c9cbb8f6`, kedaluwarsa 2026-12-16. APK di dalam arsip berukuran 16.213.439 byte dengan SHA-256 `2b22e9989fb30f1e0006d4e3a698c10274ad13112524221aeb1f8a66902efc01`. Pemeriksaan arsip menunjukkan 13 native `.so`, semuanya hanya pada `lib/armeabi-v7a/`; seluruhnya ELF32 little-endian Machine ARM dan Tag_CPU_arch v7. Application ID `me.rerere.rikkahub`, minSdk 27, versionCode 197, versionName 3.3.0, dan ABI filter `armeabi-v7a` tetap dipertahankan. Hasil ini membuktikan Release gate CI dan struktur ELF, bukan runtime native pada perangkat fisik/API 27.

**Batas penerimaan dan keputusan pemasangan:** Build #436 membuktikan install-over, startup, dan preservasi data pada Samsung Android 8.1 untuk source commit saat itu; ia tidak dengan sendirinya membuktikan runtime perangkat pada source terbaru. Build #473 kini membuktikan Release/ELF/signing CI pada HEAD terbaru, tetapi belum membuktikan native runtime API 27/ARMv7 atau install-over/preservasi data pada source #473. **Build #436 tidak perlu dipasang ulang.** Pemasangan build berikutnya bukan kewajiban otomatis; klasifikasikan berdasarkan perubahan dan kriteria yang perlu dibuktikan. Status R1 tetap **IN PROGRESS** karena penerimaan runtime native dan install-over pada source terbaru belum dipenuhi. Build #426 dipertahankan hanya sebagai bukti historis.

### R2 — Database dan Portabilitas Data

**Bukti selesai:** repository memiliki Room/SQLite database, rangkaian migrasi, DAO, backup/import/export. Build #426 lulus pada source SHA `3e6027fd30436a0fb0a66d81782f5ca16dd1e1e3`, tetapi bukan validasi source HEAD yang diaudit sekarang.

**Perbaikan source dan regression test pada revision `50b39c7dc87d33b3ab574dcf8ba6d48b3c5dc334`:**
- `Migration_11_12` membaca payload legacy melalui potongan `substr()` berukuran terbatas agar satu nilai besar tidak harus masuk ke satu CursorWindow. ID node dan `selectIndex` dipertahankan. JSON root yang rusak, elemen non-object, `messages` yang bukan array, ID/index invalid, atau kegagalan SQL membatalkan transaksi; kolom sumber hanya dikosongkan setelah seluruh node berhasil disalin.
- Tes JVM/Robolectric mencakup preservasi ID/branch, rollback untuk JSON rusak dan node invalid, serta payload campuran Unicode sekitar 3 MiB untuk memeriksa batas chunk SQLite. Tes Android instrumentation lama juga diperketat agar semua 5.000 node pada fixture besar wajib termigrasi.
- `migrateToolNodes` tidak lagi membuang node TOOL orphan atau hasil yang tidak cocok. Hasil yang tidak dapat dipasangkan, termasuk yang terpisah oleh node raw yang tidak terbaca, tetap dipertahankan; duplikat ToolResult dengan ID sama juga tidak dibuang ketika hanya satu hasil dipakai untuk merge. Tes unit AI dan regression test Room untuk batas migrasi 15→16 ditambahkan.
- `BackupManager` tidak lagi membuka snapshot dengan `android.database.sqlite.SQLiteDatabase`. Pembuatan backup dan restore sekarang melakukan rewrite kredensial SSH melalui `SupportSQLiteDatabase` dari `AppDatabaseFactory`, yaitu koneksi Requery SQLite yang sama dengan ekstensi native produksi. Snapshot di-checkpoint dan sidecar dibersihkan sebelum diarsipkan/dipublikasikan. Tes instrumentation memastikan fixture memiliki FTS5, memasukkan SSH workspace dengan kredensial uji, lalu memeriksa kredensial hasil restore telah kembali menjadi ciphertext Keystore `v1:`.

**Validasi remote terbaru — Build #449 (2026-12-11):** workflow run [#449 / 48732060074](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/48732060074) pada branch `armv7/mainline`, commit `609e9fed800f39de1e9bcc43c97eabf7e73bd7d8`, menjalankan Android instrumentation API 28 dan seluruh **48/48 test lulus** (0 failure, 0 error, 0 skipped; exit code 0). XML hasil instrumentasi dari artifact diagnostics `16496210841` telah diunduh dan diperiksa. Suite yang terkonfirmasi: `UsageRecordDAOTest` 1/1, `MessageFtsManagerTest` 3/3, `Migration_11_12_Test` 7/7, `Migration_30_31_Test` 1/1, `Migration_32_33_Test` 2/2, `KnowledgeGlobalRevisionTest` 7/7, `KnowledgeRepositoryReconcileTest` 4/4, `MediaCreationRepositoryTest` 7/7, `BackupManagerTest` 12/12, `DatabaseBackupTest` 3/3, dan `ExampleInstrumentedTest` 1/1. `BackupManagerTest.newArchiveContainsStandaloneDatabaseAndNoWalOrShm` lulus; tes tersebut memeriksa fixture FTS5, backup terenkripsi, staging restore, pembukaan database hasil staging melalui `AppDatabaseFactory`, dan ciphertext kredensial SSH Keystore `v1:` setelah restore. Hasil #449 memperbarui bukti #447 (47/47) menjadi 48/48 pada source yang lebih baru. Artifact diagnostics berukuran 789.545 byte, SHA-256 arsip `e4c87ce5bfc303d5033744ea2e25ad230f96d717290ba113281b9b0d4b19342a`, kedaluwarsa 2026-12-18. **Batas bukti:** emulator API 28 menjalankan image x86 dengan jalur ARMv7 translation dan mengiklankan `armeabi-v7a`; ini bukan eksekusi native pada perangkat ARMv7 fisik dan bukan uji API 27. R2 tetap **IN PROGRESS**; kelulusan 48 instrumentation tests menutup bukti untuk skenario yang tercakup, bukan seluruh acceptance jalur database.

**Batas risiko:** migrasi 11→12 sekarang fail-closed. Database schema-11 dengan payload rusak mempertahankan data dan membatalkan transaksi, tetapi upgrade tidak dapat selesai sampai payload diperbaiki/dipulihkan. Pembacaan chunk mengurangi batas CursorWindow, tetapi payload tetap dirakit dan diparse di memori; fixture 3 MiB bukan bukti untuk ukuran arbitrer. Tidak ada bukti bahwa database schema-38 milik pemilik proyek terdampak oleh jalur migrasi historis tersebut.


**Perbaikan lanjutan setelah revision `50b39c7` — preservasi urutan node unreadable:**
- `ConversationRepository.updateConversation()` kini membaca snapshot urutan node lama di dalam transaksi sebelum penggantian row. Payload JSON hanya dipertahankan penuh untuk row yang gagal decode; row readable menyimpan metadata ID/urutan sebagai anchor agar tidak menggandakan seluruh payload ke memori.
- Node unreadable ditempatkan kembali sebelum readable successor terdekat yang masih ada; bila successor hilang, dipasang setelah predecessor terdekat; bila keduanya hilang, digunakan posisi lama yang dibatasi ke rentang daftar baru. Urutan relatif beberapa node unreadable tetap dipertahankan dan seluruh `node_index` dinormalisasi.
- Sembilan regression test mencakup beberapa node unreadable di tengah percakapan, percakapan yang seluruh node-nya unreadable, append node baru, penghapusan predecessor/successor, reorder readable nodes, fallback tanpa anchor, preservasi urutan beberapa node unreadable di ujung percakapan, raw JSON/`select_index`, serta ID duplikat.
- Source commits `c6c3cd50ddb858ea7cf1c80fca3667b3489355bb` dan `479a61f239c57beda2ee1f5f930a1ad011dd6ed8` (perbaikan consecutive trailing unreadable rows); test commits `37230988f69c697abd460928049e48d37d0685ac`, `31cd46f873508dad668b26f16c8435bc6d6c3c39`, dan `5ef4a76d9f563e8a2516888d3a3743435eca02b4`. **Koreksi status tes:** `UnreadableMessageNodePreservationTest` telah dijalankan pada Build #436 dan lulus 9/9. Tes tersebut berada pada source commit `7118e2c30bc44df4614116e0dbd326b3887deb24`; klaim historis bahwa tes belum dijalankan sudah superseded oleh hasil run ini. R2 tetap **IN PROGRESS** karena acceptance backup/restore instrumentation dan jalur database lainnya belum lengkap.

### R3 — Knowledge dan RAG

**Bukti selesai:** ingestion dokumen, chunking, embedding, scope/revision, transaksi repository, FTS5, serta lifecycle/reconciliation sudah ada. Tes host SQLite memeriksa SQL scope dan migrasi Knowledge; tes Android instrumentation untuk repository/reconciliation juga tersedia di source.

**Validasi runtime terbaru — Build #449 (2026-12-11):** `KnowledgeGlobalRevisionTest` lulus 7/7 pada Android API 28 emulator x86 dengan ARMv7 translation. Test `lexicalSearchUsesProductionSimpleTokenizerAndReturnsSnippet` secara langsung memanggil `repository.searchGuarded("needle", limit = 4)` terhadap database yang dibuat melalui `AppDatabaseFactory`, lalu memverifikasi hasil chunk/source/content dan snippet tidak kosong. Ini menutup celah sebelumnya berupa belum adanya bukti eksekusi positif lexical retrieval melalui konfigurasi FTS5/tokenizer produksi pada Android runtime yang menyediakan jalur ARMv7 translation. `KnowledgeRepositoryReconcileTest` juga lulus 4/4 pada run yang sama.

**Belum diterima:** emulator tersebut bukan perangkat ARMv7 fisik dan berjalan pada API 28, bukan API minimum 27. Bukti ini tidak membuktikan native execution pada Samsung ARMv7/API 27, seluruh jalur retrieval hybrid/vector, atau penerimaan keseluruhan R3. R3 tetap **IN PROGRESS**.

### R4 — Search dan Citation

**Bukti selesai:** MultiSearchEngine membatasi konkurensi, mengisolasi kegagalan provider, menggabungkan hasil dengan Reciprocal Rank Fusion, dan memiliki regression tests. Penerimaan perangkat Multi-Search Engine Build #287 telah dicatat sebagai diterima pemilik perangkat.

**Belum diterima:** pencarian lokal percakapan dan external web-search adalah jalur berbeda. Bukti yang tersedia belum menutup seluruh alur provider → tool → pesan percakapan → citation tap/navigation dan provenance sumber. Penerimaan Multi-Search Engine tidak otomatis menutup seluruh jalur R4.

### R5 — Agent Runtime dan Execution Surfaces

**Bukti selesai:** AgentLoop dan integrasi ChatToolFactory tersedia. AgentLoop memiliki 25 regression tests yang mencakup multi-step, streaming/non-streaming, tool approval/resumption, cancellation, retry, sanitasi error, dan step limit. Integrasi Skills, Workspace, local tools, dan Phone Use juga ditemukan.

**Belum diterima:** bukti unit test AgentLoop tidak sama dengan penerimaan seluruh lifecycle tool di aplikasi. Audit end-to-end atas permission, cancellation, state persistence/resumption, dan batas execution seluruh execution surfaces belum ditutup. Phone Use memang dibatasi platform oleh implementasi saat ini: tidak tersedia pada Play flavor dan memerlukan Android 11/API 30 atau lebih tinggi; fitur ini tidak boleh diklaim berjalan pada target API 27.

### R6 — Provider Routing dan AI Control Plane

**Bukti implementasi yang telah diperiksa pada source terbaru:**
- `ProviderManager` mendaftarkan lima adapter: OpenAI, Google, Claude, ChatGPT, dan Grok. `Model.findProvider()` menghormati status enabled pada provider pemilik model; override yang enabled diprioritaskan, sedangkan override disabled jatuh kembali ke provider pemilik yang masih enabled.
- Kontrak `ProviderCapability` kini mendeklarasikan dukungan adapter-level untuk text generation, embedding, image generation, dan image editing. OpenAI mendeklarasikan keempat operasi; Google, Claude, ChatGPT, dan Grok hanya text generation pada source yang diperiksa. Ini bukan jaminan dukungan model tertentu atau custom endpoint.
- `ProviderManager.getProviderByType(setting, capability)` menolak operasi yang tidak didukung adapter. Image generation/editing dan tiga jalur Knowledge embedding telah menggunakan preflight capability.
- Pemilihan model memory consolidation memeriksa provider aktif dan TOOL ability untuk kandidat memory/fast; model chat fallback harus memiliki provider aktif. Regression tests untuk fallback provider disabled telah ditambahkan.
- `UsageRecorder` membungkus provider text request dan mencatat provider/model yang benar-benar dipakai; stream usage digabungkan dan dicatat di `finally`, termasuk ketika stream dibatalkan setelah usage diterima. Cakupan ini hanya `generateText`/`streamText`; `EmbeddingGenerationResult` tidak membawa usage dan `generateEmbedding` tidak dicatat oleh wrapper saat ini.
- Callsite text yang diperiksa langsung mencakup chat/compression, title/suggestions, memory consolidation, OCR, dan translation. Translation memiliki jalur streaming prompt biasa serta jalur Qwen MT non-streaming dengan custom body tersendiri. OCR dan translation meneruskan `CancellationException`; text request dicatat melalui `UsageRecorder`.
- Jalur image generation/editing memeriksa capability adapter. Pemeriksaan lanjutan menemukan bahwa model yang dipilih untuk image generation dapat diubah tipenya dari halaman konfigurasi provider tanpa membersihkan `imageGenerationModelId`. `Settings.getImageGenerationModel()` kini menolak referensi stale yang menunjuk ke model CHAT/EMBEDDING; kedua entry point generate/edit menggunakan resolver tersebut. Empat regression test ditambahkan untuk IMAGE valid, CHAT, EMBEDDING, dan model hilang.
- Pemeriksaan yang sama menemukan referensi model CHAT lain juga dapat menjadi stale setelah tipe model diubah. Resolver bertipe kini membatasi global/assistant/conversation chat model, fast model, memory model, translation model, dan OCR model ke `ModelType.CHAT`; conversation yang model snapshot-nya tidak lagi CHAT mengikuti fallback assistant yang sudah berlaku untuk model terhapus. Knowledge embedding tetap memvalidasi `EMBEDDING` secara eksplisit. Dua regression test ditambahkan untuk typed lookup yang cocok dan mismatch. `ModelListState.currentModel` juga menyembunyikan pilihan lama yang tidak lagi cocok dengan tipe selector; dua regression test menutup model cocok dan mismatch pada UI state.

**Perbaikan multimodal parsial pada source HEAD `7e94f3ac56596c2315c3dc684af53147b7ffdedf` (sebelum pembaruan dokumen):** Claude Messages dan OpenAI Responses kini menolak pesan yang memuat part Video/Audio dengan error eksplisit sebelum serialisasi, bukan menghilangkannya diam-diam. Google GenerateContent dan Interactions kini meneruskan kegagalan encoding Video/Audio sebagai `IllegalArgumentException`, bukan mengubahnya menjadi part null melalui `getOrNull()`. Tiga regression test ditambahkan untuk penolakan Claude/Responses dan kegagalan encoding Google. Ini belum memberi dukungan Video/Audio pada adapter Claude/Responses; ini mencegah silent data loss.

**Perbaikan multimodal pada source/test revision `14a9e33381aded9fc14f5ab27145fb9c4aa8baa3` (2026-12-10):** `Modality` kini merepresentasikan TEXT/IMAGE/AUDIO/VIDEO. `ModelsDevCatalog` menormalisasi nilai umum dan MIME-specific seperti `image/jpeg`, `audio/mp3`, dan `video/mp4`; registry serta model editor menampilkan modality tersebut. Kontrak terpisah `Provider.inputModalities` menyatakan kemampuan serialisasi adapter: Google TEXT/IMAGE/AUDIO/VIDEO; Claude, OpenAI, ChatGPT, dan Grok TEXT/IMAGE. Ini bukan jaminan dukungan model atau custom endpoint.

**Validasi dan MIME:** `ChatRequestFactory.buildStep()` memvalidasi modality setelah seluruh input transformer dan notice expansion, sehingga OCR gambar lokal tetap berjalan sebelum validasi. Pemeriksaan mencakup media dari pesan USER/TOOL dan media bersarang di output Tool; media keluaran assistant tidak salah diklasifikasikan sebagai input pengguna. Cakupan preflight ini masih belum mencakup seluruh direct provider callsite; jalur OCR langsung kini juga memvalidasi IMAGE terhadap metadata model dan kemampuan serialisasi adapter sebelum request dikirim. `FilesManager` meneruskan MIME sumber secara sinkron melalui `ChatFileAttachment`; `ChatInputState` menyimpannya pada part Video/Audio. Field MIME memiliki default historis `video/mp4` / `audio/mp3` agar pesan tersimpan lama tetap dapat didekode; attachment baru dengan MIME sumber yang tidak diketahui membawa nilai kosong dan gagal secara eksplisit. Google GenerateContent dan Interactions memakai MIME aktual dari encoder, bukan literal tetap. Encoder memvalidasi tipe MIME konkret dan mempertahankan batas file media 50 MiB untuk Video maupun Audio. Audit lanjutan menemukan jalur Audio sebelumnya masih memakai encoder tanpa batas; commit `a519ba0b53d04223f168a18944f6c87785c451d8` menyamakan jalur Audio dengan encoder berbatas dan menambahkan regression test file >50 MiB untuk keduanya. Dukungan model dan endpoint Google tetap harus dinyatakan akurat pada metadata model; serializer adapter saja tidak cukup.

**Kesenjangan adapter/model discovery — keputusan dan perbaikan:** adapter Google belum mengimplementasikan `generateEmbedding()` / `EMBEDDING_GENERATION`, sementara Knowledge saat ini hanya menerima embedding model dari provider OpenAI-compatible. Keputusan pemilik: sembunyikan model Google yang hanya mendukung `embedContent` sampai adapter dan integrasi Knowledge benar-benar tersedia. Commit `be5d79de04e3e1564a5c8965b2796ff02b5661b1` membatasi `GoogleProvider.listModels()` ke model dengan `generateContent`; model yang mendukung chat sekaligus embedding tetap tampil sebagai CHAT. Google Embedding belum didukung dan tidak boleh ditawarkan sebagai opsi siap pakai. Dukungan penuh dapat dipertimbangkan kemudian melalui keputusan ruang lingkup terpisah.

**Belum diterima:** belum ada router generik yang menyatukan resolusi model/provider, model-level capability/modality validation, mode request, fallback policy, dan usage attribution untuk seluruh callsite. Pemetaan callsite text yang telah diverifikasi mencakup chat/compression, title/suggestions, memory consolidation, OCR, dan translation. Title/suggestions, memory, serta translation membentuk input teks; OCR memiliki preflight IMAGE tersendiri. Pemeriksaan repository-wide direct-call graph tetap belum lengkap; preflight multimodal diterapkan di `ChatRequestFactory.buildStep()` untuk chat/compression dan pada callsite OCR langsung; cakupan seluruh direct provider callsite tetap belum terbukti. Media Generation memiliki provider manager tersendiri di modul `mediagen`, terpisah dari lima adapter `ProviderManager` yang menjadi cakupan kontrak R6 saat ini. Fallback lintas provider otomatis belum diimplementasikan dan tidak boleh ditambahkan sebelum batas aman pre-output, kompatibilitas stream/tools, cancellation, auth/rate-limit/invalid request, message identity, serta atribusi provider aktual dibuktikan. R6 tetap **IN PROGRESS**.

**Validasi terkini — Build #436:** tes pada source commit `7118e2c30bc44df4614116e0dbd326b3887deb24` telah dieksekusi dan lulus. Artefak XML mengonfirmasi `GoogleModelListingTest` 9/9, `InputModalityValidatorTest` 4/4, `FileEncoderExifTransformTest` 8/8, `GoogleRequestMessageTest` 10/10, `InteractionsApiTest` 13/13, `ChatInputStateTest` 6/6, dan `ModelTypeResolutionTest` 2/2. Seluruh job CI Build #436 sukses; total suite 1.502 test case, 0 failure, 0 error, 2 skipped. Ini membuktikan regression tests tersebut lulus pada JVM/CI, bukan validasi request live ke seluruh endpoint/provider. R6 tetap **IN PROGRESS** karena router generik, coverage direct callsite, fallback policy, dan usage attribution menyeluruh belum diterima.

**Temuan lanjutan — batas endpoint Google dan metadata modality offline (2026-12-10):**
- `GoogleProvider.listModels()` selalu meminta `models?pageSize=100` dan menyaring hanya `generateContent`. Ketika `useInteractionsApi` aktif, `generateText`/`streamText` beralih ke Interactions API, tetapi discovery tidak berubah dan tidak memeriksa apakah model tersebut tercantum sebagai model yang didukung Interactions API. Dokumentasi resmi Interactions API mencantumkan subset model yang lebih sempit daripada katalog GenerateContent. Ini adalah mismatch model-versus-endpoint yang terkonfirmasi pada jalur discovery; dampak request untuk tiap model belum direproduksi.
- `app/src/main/assets/models_dev.json` yang dibundel saat audit tidak menyatakan AUDIO/VIDEO untuk entri Google Gemini yang diperiksa. `ModelsDevCatalog` dapat memetakan MIME audio/video menjadi modality, dan `ModelsDevUpdater` mengganti katalog dari models.dev saat refresh berhasil. Data upstream models.dev untuk `gemini-3.8-flash` kini mencantumkan MIME audio/video, sedangkan metadata bundled snapshot belum. Dengan demikian, deteksi modality offline dapat berbeda dari metadata setelah refresh; ini adalah batas freshness/fallback, bukan bukti bahwa serializer Google gagal.
- Dokumentasi resmi Google menyatakan `gemini-3.8-flash` menerima input audio dan video pada GenerateContent API serta Interactions API. Hal tersebut tidak boleh digeneralisasi ke seluruh model Google atau seluruh endpoint. Referensi: https://docs.cloud.google.com/gemini/platform/models/capabilities/interactions ; https://docs.cloud.google.com/gemini/platform/models/gemini/3-8-flash ; https://github.com/anomalyco/models.dev/blob/dev/models/google/gemini-3.8-flash.toml.
- Belum ada patch source. Sebelum filter endpoint dibuat, perlu memetakan ID model resmi yang tersedia di discovery API dan daftar Interactions API, termasuk perlakuan custom base URL dan Vertex AI. Hindari allowlist spekulatif yang memblokir model valid atau mengizinkan model yang tidak didukung.
### R7 — MCP dan A2A

**Bukti selesai:** MCP memiliki session registry, lifecycle mutex, endpoint HTTPS/loopback policy, pemeriksaan ulang konfigurasi sebelum pemanggilan tool, batas ukuran image, schema reference expansion, serta pengujian keamanan. Kelompok MCP OAuth (#3) telah **TERVALIDASI & CLOSED / LOCKED** berdasarkan Run #542 (2026-12-19); validasi ini menutup kelompok audit OAuth, bukan seluruh acceptance R7.

**Koreksi audit:** tes `McpToolSchemaTest` membuktikan tool remote yang baru ditemukan dibuat nonaktif dan memerlukan approval. Catatan lama yang menyebut default aktif tanpa approval sudah tidak berlaku.

**Batas acceptance R7 yang masih terbuka:** Run #551 membuktikan SSE resubscription/session behavior dan multi-server collision-safe dispatch melalui deterministic loopback fixtures. Live MCP/A2A interoperability lintas server/provider dan validasi terhadap layanan eksternal nyata tetap belum dibuktikan. MCP OAuth tidak termasuk backlog aktif dan tidak boleh dibuka kembali tanpa regresi material, bukti baru, atau keputusan CHIEF 😎.

### R8 — Workflow Engine

**Keputusan produk CHIEF 😎 (2026-12-12):** RikkaHub harus dapat menyelesaikan satu tujuan besar melalui beberapa langkah AI yang direncanakan, bukan hanya menjawab satu pertanyaan. CHIEF 😎 menyetujui arsitektur Workflow Engine berikut sebagai dasar acceptance R8.

**Arsitektur yang disetujui:**
- Workflow Orchestrator terpisah mengelola perencanaan, penjadwalan, state, evaluasi, dan recovery. AgentLoop tetap menjadi execution engine untuk langkah agent/tool; R8 tidak mengganti atau menduplikasi loop R5.
- R8 menggunakan kontrak workstream yang sudah ada: R2 untuk persistensi, R3 Knowledge, R4 Search, R5 Agent Runtime/tools, R6 provider/model control, R7 MCP/A2A hanya ketika protokol/fitur terkait tersedia, dan R1 sebagai batas platform.
- Eksekusi awal berurutan dengan conditional branching terbatas. Parallel execution, unbounded loops, dan arbitrary code execution tidak termasuk acceptance awal.
- Jenis langkah: AI Task, Knowledge Task, Search Task, Tool Task, Condition, Evaluation, dan Approval.
- Status workflow: DRAFT, PLANNED, RUNNING, WAITING_APPROVAL, PAUSED, FAILED, COMPLETED, CANCELLED. Status langkah: PENDING, RUNNING, SUCCEEDED, FAILED, SKIPPED, WAITING_APPROVAL, CANCELLED.
- Persistensi minimum: definisi dan versi workflow, run/status, eksekusi/attempt tiap langkah, input/output yang diperlukan, catatan approval, serta riwayat transisi/hasil.
- Recovery harus memeriksa hasil terakhir sebelum resume/retry/reconciliation. Efek samping eksternal tidak boleh diulang secara buta; gunakan idempotency key atau bukti bahwa aksi sebelumnya belum terjadi. Outcome yang tidak diketahui masuk reconciliation, bukan retry otomatis. Tidak menjanjikan exactly-once untuk layanan eksternal arbitrer.
- Approval terikat pada workflow run, step, dan parameter; perubahan parameter membatalkan approval lama. Cancellation, authorization, invalid request, dan permanent failure harus dihormati.
- UX: tujuan → rencana yang dapat diperiksa → review/approval → progres per langkah → approval untuk tindakan berisiko → pause/resume/cancel → hasil dan riwayat.

**Acceptance R8 (sembilan unit pengukuran berbobot sama; bukan sub-jalur/backlog):**
1. Goal decomposition: tujuan diubah menjadi rencana terstruktur yang tervalidasi dan dapat diperiksa.
2. Step orchestration: langkah dan dependensi dijalankan dalam urutan yang benar.
3. Input/output contract: input, output, dan hasil setiap langkah divalidasi.
4. Condition/evaluation: keputusan lanjut, skip, atau berhenti mengikuti kondisi/evaluasi yang ditetapkan.
5. Approval and control: approval, pause, resume, dan cancel bekerja dengan batas otorisasi yang benar.
6. Persistence and recovery: state tersimpan konsisten dan proses dapat dipulihkan setelah penghentian aplikasi/proses.
7. Side-effect safety: retry/recovery tidak menggandakan efek samping eksternal; outcome ambigu direkonsiliasi.
8. Existing-workstream integration: Knowledge, Search, Agent Runtime, AI Control Plane, dan MCP/A2A yang tersedia digunakan melalui kontrak dan permission masing-masing.
9. Result and history: hasil akhir serta riwayat eksekusi dapat diperiksa pengguna.

**Batas scope:** urutan awal dan conditional branching terbatas diterima; tidak ada parallel execution, loop tak terbatas, arbitrary code execution, atau penambahan workstream. Kelompok CLOSED/LOCKED tetap tertutup. Acceptance di atas adalah dasar R8; implementasi, integrasi, tes, dan penerimaan tetap harus dibuktikan terpisah.

**Status:** IN PROGRESS — WorkflowGoalPlanner, WorkflowOrchestrator, WorkflowEngine, R5-scoped tool-handler integration, approval/recovery controls, persistence/event-history APIs, dan user-facing Result & History UX telah diimplementasikan. Run #538 memverifikasi jalur production ProviderWorkflowGoalPlanGenerator + UsageRecorder, scoped R5 tool registry, approval persistence/resume, dan A2A adapter melalui mock HTTP server pada API 28 KVM. Integrasi provider/protokol live lintas layanan dan penerimaan runtime fisik API 27 masih tersisa.

## 2026-12-11 — Acceptance units R1–R8 dan pengukuran berbasis bukti

**Snapshot repository:** live ref `refs/heads/armv7/mainline` diverifikasi sebelum perubahan dokumen pada `0615bbd9bce115e3f3a0f2368032bc10c129c554`. Source/test baseline Build #454 tetap `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`; keduanya memiliki fungsi berbeda. Working tree lokal tidak dapat dibuktikan melalui GitHub API.

**Metode pemetaan:** unit di bawah adalah pemecahan pengukuran dari scope dan acceptance yang sudah tercatat pada delapan jalur, bukan sub-jalur atau backlog baru. Bobot unit sama dalam setiap jalur. Level bukti: 0 = belum ada progres terverifikasi; 25 = investigasi/titik integrasi dibuktikan; 50 = implementasi source tersedia; 75 = integrasi dan tes otomatis relevan lulus remote; 100 = seluruh bukti penerimaan unit terpenuhi. Status CLOSED/LOCKED tidak dimasukkan sebagai pekerjaan aktif baru.

### Matriks unit acceptance

| Jalur | Unit pengukuran independen | Level | Dasar bukti dan batas |
|---|---|---:|---|
| R1 | Target identity/config: package, minSdk API 27, ABI ARMv7 | 75% | Konfigurasi dan Release CI tervalidasi; bukan runtime perangkat terbaru. |
| R1 | Release packaging, optimized APK, signing/certificate, artifact | 75% | Build #473 Release gate, optimized APK, permanent certificate, dan artifact checks sukses; fingerprint cocok dengan baseline Build #285. |
| R1 | Native ELF/ARMv7 validation | 75% | Build #473 validator dan pemeriksaan 13 native ELF pada APK lulus; bukan native runtime fisik. |
| R1 | Runtime native pada API 27/ARMv7 untuk source/test baseline terbaru | 75% | Run #531 menjalankan Release pada SM-G610F/Android 8.1/API 27; New Chat dan streaming Kimi teramati. Pemakaian seluruh native extension produksi belum dibuktikan. |
| R1 | Install-over, startup, dan preservasi data pada source baseline terbaru | 75% | Install-over dan startup source #531 dilaporkan berhasil; About dan New Chat tampil. Preservasi data lama belum diverifikasi secara eksplisit. |
| R2 | Migrasi schema dan preservasi data legacy | 75% | Migration regression suites dan instrumentation tercatat lulus pada bukti CI terkait. |
| R2 | Integritas percakapan/node, termasuk unreadable rows | 75% | UnreadableMessageNodePreservationTest 9/9 dan regression migrasi tercatat lulus. |
| R2 | Database runtime/index/DAO behavior yang tercakup acceptance | 75% | Instrumentation DAO/FTS dan migrasi terkait tercatat lulus; tidak menyatakan semua query selesai. |
| R2 | Backup archive/snapshot konsisten dan tanpa sidecar | 75% | BackupManagerTest dan DatabaseBackupTest; archive database/FTS diperiksa pada CI. |
| R2 | Restore staging/rollback dan proteksi kredensial | 75% | PendingRestoreTest, BackupManagerTest, dan credential privacy tests tercatat lulus; tidak mengklaim dekripsi lintas-perangkat. |
| R3 | Ingestion, chunking, dan embedding pipeline | 75% | Integration test ingestion teks → chunking → fake batch embedding → Room/FTS → hybrid RRF → prompt provenance lulus pada API 28 KVM; parser file fisik dan provider embedding live belum dibuktikan. |
| R3 | Isolasi scope global/workspace/chat dan attachment | 75% | KnowledgeScopeKeyTest, WorkspaceLifecycleTest, dan SQL scope checks tercatat lulus. |
| R3 | Revision, reconciliation, dan lifecycle sumber | 75% | KnowledgeGlobalRevisionTest dan KnowledgeRepositoryReconcileTest tercatat lulus pada CI terkait. |
| R3 | Lexical retrieval melalui FTS/tokenizer produksi | 75% | Test lexicalSearchUsesProductionSimpleTokenizerAndReturnsSnippet lulus pada instrumentation API 28 translation. |
| R3 | Semantic dan hybrid retrieval | 75% | Build #454 KnowledgeGlobalRevisionTest 9/9 termasuk semantic/hybrid; batas emulator tetap berlaku. |
| R4 | Local conversation search | 75% | `SearchFlowIntegrationTest.localConversationAndMessageSearchTrackInsertUpdateDeleteAndNavigation` lulus 1/1 pada JVM/Robolectric API 27; Room in-memory memverifikasi lifecycle conversation/DAO, tetapi FTS memakai recording fake indexer dan bukan produksi SQLite FTS. |
| R4 | External provider search dan isolasi kegagalan | 75% | SearchTools/ExternalWebSearch dan provider suites tercatat dalam aggregate unit-test pass. |
| R4 | Multi-provider aggregation, dedupe, ranking | 75% | MultiSearchEngine regression tests dan penerimaan perangkat Build #287 untuk komponen ini. |
| R4 | Citation creation/export | 75% | CitationExportTest tercatat; ini tidak membuktikan navigasi UI penuh. |
| R4 | Citation tap/navigation dan provenance end-to-end | 75% | `SearchFlowIntegrationTest.externalSearchToolOutputCitationClickResolvesOnlyValidTargetUrl` lulus 1/1; fixture OkHttp → SearchService → `search_web` → citation resolver memverifikasi URL HTTPS dan menolak `javascript:`. Callback UI Compose aktual dan provenance lintas provider live belum diuji. |
| R5 | AgentLoop multi-step/streaming execution lifecycle | 75% | AgentLoopTest 25 regression tests tercatat dalam unit-test baseline. |
| R5 | Permission, tool approval, pause/resume lintas execution surfaces | 75% | `ExecutionSurfaceIntegrationTest.chatAndWorkflowUseTheSameFailClosedToolApprovalAndPersistResults` lulus; Chat menahan tool sampai approval, Workflow memerlukan keputusan approval DAO sebelum eksekusi. |
| R5 | Cancellation dan retry/error lifecycle | 75% | Regression coverage AgentLoop mencakup cancellation/retry; batas lintas-surface tersisa. |
| R5 | State persistence dan recovery/resumption | 75% | ConversationSession persistence/recovery memiliki regression tests yang lulus di Build #454; E2E seluruh execution surfaces belum. |
| R5 | Integrasi ChatToolFactory, Skills, Workspace, local tools, Phone Use | 75% | Audit jalur Chat/Workflow mengonfirmasi penggunaan `ChatToolFactory.createTools`; cross-surface approval/tool/persistence lulus. `SkillsToolsTest` 2/2 dan `PhoneUseToolTest` 15/15 lulus; runtime Phone Use API 30+ dan penerimaan perangkat tetap belum dibuktikan. |
| R6 | Provider/model resolution dan enabled-provider handling | 50% | Implementasi dan regression tests ada; cakupan current-source seluruh callsite belum terpetakan lengkap. |
| R6 | Adapter/model capability dan modality validation | 75% | Capability contracts, preflight, modality tests, serta regression evidence tersedia; dukungan model/endpoint tetap spesifik. |
| R6 | Request-mode/endpoint routing | 50% | Jalur request dan endpoint berbeda ditemukan; pemetaan generik menyeluruh belum terbukti. |
| R6 | Fallback policy lintas provider | 25% | Kesenjangan dan risiko sudah diinvestigasi; fallback generik belum tersedia/diterima. |
| R6 | Usage attribution untuk seluruh request type/callsite | 50% | UsageRecorder mencakup generateText/streamText; embedding dan seluruh direct callsite belum tercakup. |
| R7 | MCP schema, transport, session lifecycle, endpoint policy | 75% | Implementasi dan regression suites tersedia; kelompok MCP OAuth (#3) divalidasi terpisah dan dikunci kembali melalui Run #542; skor R7 tidak berubah. |
| R7 | MCP tool discovery, schema handling, trust/approval | 75% | McpToolSchemaTest membuktikan remote tools default nonaktif dan memerlukan approval; McpToolNamingTest dan AgentLoop legacy-alias regression membuktikan nama baru collision-safe serta nama tersimpan lama tetap dapat dicari. #515/#518 suites lulus. |
| R7 | MCP authorization/policy selain kelompok OAuth yang terkunci | 75% | Non-OAuth credential/header resolution dan invalid-header rejection teruji pada request-builder helper yang dipakai transport melalui Run #535; live remote-server interoperability dan seluruh cabang authorization tetap belum dibuktikan. MCP OAuth tetap CLOSED / LOCKED. |
| R7 | A2A protocol presence/implementation | 75% | A2aClientTest 8/8, A2aSseSessionInteropTest 4/4, dan A2aToolAdapterTest 1/1 lulus pada #551; Agent Card, JSON-RPC correlation, `message/stream`, `tasks/resubscribe`, ordered task events, cancellation/response cleanup teruji melalui loopback fixture. Live external cross-agent interoperability tetap belum dibuktikan. |
| R7 | Collision resolution untuk nama tool lintas-server | 100% | `A2aMultiServerInteropTest.sameSkillOnTwoAgentsGetsDistinctNamesAndCorrectDispatch` lulus 1/1 pada #551: dua Agent Card dengan skill ID sama menghasilkan nama stabil yang berbeda dan pemanggilan masing-masing diarahkan ke server pemilik yang benar. Unit collision-safe naming/dispatch terpenuhi; integrasi live ke seluruh provider/model tetap berada di batas acceptance R7 yang lebih luas. |
| R8 | Goal decomposition | 25% | Kontrak dan acceptance telah disetujui; implementasi perencana belum tersedia. |
| R8 | Step orchestration | 25% | Batas Orchestrator terpisah dari AgentLoop telah dirancang; eksekusi workflow belum tersedia. |
| R8 | Input/output contract | 25% | Persistensi record dasar tersedia; validasi kontrak langkah belum diimplementasikan. |
| R8 | Condition/evaluation | 25% | Desain conditional branching terbatas tersedia; evaluator belum diimplementasikan. |
| R8 | Approval and control | 25% | Desain approval/pause/resume/cancel tersedia; integrasi produk belum ada. |
| R8 | Persistence and recovery | 50% | Entity/DAO dan conditional atomic transitions tersedia; 4 WorkflowDAO instrumentation tests lulus pada #469, tetapi recovery setelah process death belum dibuktikan. |
| R8 | Side-effect safety | 50% | Marker `outcome_unknown` dan terminal-attempt guard tersedia; belum ada guard transaksional yang menolak pembuatan attempt baru ketika outcome attempt sebelumnya masih ambigu. |
| R8 | Existing-workstream integration | 25% | Batas kontrak R2–R7 telah dirancang; integrasi Orchestrator belum tersedia. |
| R8 | Result and history | 25% | Event/history persistence tersedia pada fondasi data; hasil dan riwayat belum disajikan melalui UX produk. |

### Hasil pengukuran historis per 2026-12-11

Rata-rata unit berbobot sama per jalur:
- **R1 65%** — runtime API 27/native dan install-over pada source terbaru belum dibuktikan.
- **R2 75%** — suite migrasi, integritas, backup, dan restore memiliki bukti remote; keseluruhan acceptance belum terpenuhi.
- **R3 75%** — kelima unit berada pada 75%; pipeline ingestion teks sampai prompt provenance kini memiliki bukti integrasi otomatis. Parser file fisik, provider embedding live, dan penerimaan native API 27 tetap belum dibuktikan.
- **R4 65%** — source chain search-to-citation tap terpetakan; tes E2E seluruh rantai belum.
- **R5 65%** — AgentLoop dan session persistence regression terbukti; lifecycle lintas seluruh execution surfaces belum.
- **R6 50%** — capability parsial teruji; router generik, fallback, dan usage attribution menyeluruh belum.
- **R7 50%** — MCP implementasi/regression ada; A2A dan tool-name collision belum diterima. MCP OAuth tetap CLOSED / LOCKED.
- **R8 6.25%** — investigasi keberadaan dilakukan; implementasi Workflow Engine produk belum terverifikasi.

**Indeks progres R1–R8: 55.78%** (rata-rata sederhana delapan jalur; angka belum dibulatkan sebelum ditampilkan). Ini indeks kemajuan bukti per unit, bukan persentase kesiapan produk dan bukan jumlah jalur selesai. **0/8 jalur DONE/CLOSED** tetap terpisah dari indeks progres.

**Batas interpretasi:** level 75% hanya diberikan pada unit dengan implementasi/integrasi dan tes relevan yang tercatat lulus pada bukti CI yang dirujuk. Bukti emulator API 28 x86 dengan ARMv7 translation tidak pernah dihitung sebagai native API 27/ARMv7. Bukti perangkat Build #436 tidak dipindahkan menjadi bukti source #454. Tidak ada acceptance CLOSED/LOCKED yang dibuka kembali.

## Pekerjaan yang telah diterima — dicoret dari backlog aktif

Pekerjaan berikut **selesai dan tidak boleh dimasukkan kembali** ke daftar aktif:

- ~~SIWC authentication dan inference~~ — **CLOSED / LOCKED**
- ~~SIWC refresh dan revocation~~ — **CLOSED / LOCKED**
- ~~MCP OAuth (#3)~~ — **TERVALIDASI & CLOSED / LOCKED** melalui Run #542; tidak boleh dibuka kembali tanpa regresi material, bukti baru, atau keputusan CHIEF 😎.
- ~~RootFS recovery~~ — **CLOSED / LOCKED**
- ~~Security/integrity audit yang telah diterima~~ — **CLOSED / LOCKED**
- ~~Multi-Search Engine device acceptance Build #287~~

Kelima kelompok audit formal kembali berstatus **CLOSED / LOCKED**. Empat kelompok yang tidak dibuka tetap utuh; MCP OAuth (#3) ditutup kembali setelah validasi test-only pada Run #542. Kelompok-kelompok ini terpisah dari acceptance R1–R8: penutupan audit OAuth tidak menandakan seluruh R7 selesai. Multi-Search Engine device acceptance dibuktikan di `docs/engineering/multi-search-engine-device-acceptance.md`; penerimaan komponen ini tidak berarti seluruh jalur induknya otomatis selesai.

## Hasil hitung jalur

**0 dari 8 jalur berstatus DONE / CLOSED (0% jalur tertutup).** Ini bukan klaim bahwa 0% kode telah dikerjakan. Dari delapan jalur, R1–R7 memiliki implementasi atau bukti parsial; R8 belum memiliki bukti implementasi Workflow Engine produk yang dapat diverifikasi. Belum ada jalur yang seluruh penerimaannya dapat dinyatakan selesai mutlak berdasarkan bukti yang tersedia pada audit ini.

Jangan mencoret jalur induk sebelum seluruh kriteria jalur tersebut terpenuhi. Jangan pula mempertahankan pekerjaan yang sudah diterima sebagai backlog aktif.

## Batas perubahan ruang lingkup

- Tidak boleh ada jalur kesembilan, sub-jalur, child task, atau pecahan backlog.
- Setiap temuan baru harus dimasukkan sebagai bukti/status pada salah satu dari delapan jalur; bila tidak memiliki pemilik dan bukti, jangan dikerjakan.
- Setiap area yang sudah diterima tetap dicoret dan diarsipkan; pembukaan kembali hanya untuk regresi material yang dapat direproduksi, bukti baru yang mengubah risiko, atau keputusan eksplisit CHIEF.
- Perubahan source wajib ditinjau, diuji melalui lingkungan remote yang tersedia, dan dibuktikan sebelum status jalur diubah menjadi DONE / CLOSED.
- Jaga application ID, signing, secrets, minSdk 27, ABI ARMv7, data pengguna, dan larangan pekerjaan berat pada HP/Termux.

**Perbaikan discovery endpoint Google Interactions (2026-12-10):**
- `GoogleProvider.listModels()` kini menyaring daftar ke model yang tercantum di dokumentasi resmi Interactions API ketika mode tersebut aktif pada Gemini API resmi atau Vertex AI.
- Custom `baseUrl` tidak dikenai allowlist Google, karena gateway dapat memiliki katalog kompatibilitas sendiri. Mode GenerateContent juga tidak difilter.
- Regression tests ditambahkan untuk model yang diizinkan/ditolak dan batas penerapan filter. Daftar allowlist harus dipelihara mengikuti dokumentasi resmi Google.
- Source/test commit: `2640e2dedf0e01cd5e27a6f12ee5ff9ec012881e`. Tes belum dieksekusi; belum ada workflow atau Release APK.

### 2026-12-11 — Build #454 R2/R3 validation

- Source HEAD: `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`; workflow #454 (`48806750367`) SUCCESS.
- Android instrumentation diagnostics: 50/50 passed, 0 failures/errors/skips on API 28 x86 with ARMv7 translation (not native physical ARMv7/API 27).
- `KnowledgeGlobalRevisionTest`: 9/9 passed, including production semantic retrieval and hybrid lexical+semantic retrieval. This resolves the #453 fixture-ordering test failure; no production algorithm change was made in #454.
- Debug unit-test diagnostics: 776 tests, 0 failures, 0 errors, 1 skipped.
- Release artifact `16534299441` created and signature/ELF validation steps passed. Test-only change: no installation required.
- R2/R3 remain IN PROGRESS; full acceptance and physical-device/API 27 evidence are not implied. See `docs/engineering/roadmap-handoff.md` for the complete evidence and limits.


### 2026-12-11 — Verifikasi branch pointer dan traceability R2/R3

- **Ref live:** GitHub ref API mengembalikan `refs/heads/armv7/mainline` → `9fc2957cbb1f54eaf677b42fcfb0876ea9fc6222`. Ini adalah verifikasi langsung pointer branch, bukan inferensi dari compare.
- **Relasi source dan dokumen:** compare `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf...armv7/mainline` menghasilkan ahead 2 / behind 0. Dua perubahan sesudah source Build #454 hanya menyentuh `docs/engineering/ROADMAP.md` dan `docs/engineering/roadmap-handoff.md`; tidak ada source/test code yang berubah.
- **R3 scope SQL:** `scripts/ci/test_knowledge_scope_sql.py` menjalankan 7 test isolasi workspace/global/conversation, chat-file existence, dan status INDEXED. Ketujuh test lulus pada langkah CI “Test Knowledge FTS workspace scope SQL” Build #454. `KnowledgeScopeKeyTest` 5/5 dan `KnowledgeWorkspaceLifecycleTest` 10/10 juga lulus dalam Debug unit tests. Ini mengoreksi audit sebelumnya yang menyebut seluruh matriks scope kosong. Bukti SQL host tidak sama dengan pengujian native ARMv7/API 27.
- **R3 retrieval:** `KnowledgeGlobalRevisionTest` 9/9 lulus dalam instrumentation Build #454, termasuk semantic retrieval dan hybrid lexical+semantic. `KnowledgeRepositoryReconcileTest` 4/4 juga lulus. Scope SQL telah memiliki bukti positif/negatif; penerimaan keseluruhan R3 tetap IN PROGRESS.
- **R2 migrasi:** `Migration_15_16_RoomTest.preservesUnreadableRowsWhenToolNodesAreMerged` lulus 1/1, `Migration_11_12_RoomTest` 5/5, dan `Migration_27_28_Test` 2/2 pada Debug unit tests Build #454. Instrumentation `Migration_11_12_Test` 7/7, `Migration_30_31_Test` 1/1, dan `Migration_32_33_Test` 2/2 juga tercatat pada Build #454. `scripts/ci/test_knowledge_migrations.py` lulus 6/6 pada langkah CI host SQLite, termasuk schema 35→36→37→38, scope-key backfill, uniqueness lintas workspace, FK cascade, dan preservasi chunk ketika embedding columns ditambahkan.
- **R2 preservasi percakapan:** `UnreadableMessageNodePreservationTest` 9/9 dan `ConversationRepositoryRoomTest` 2/2 lulus pada Debug unit tests Build #454, source `b6a1d188`. Bukti lama #436 bukan satu-satunya bukti lagi.
- **R2 backup/restore:** instrumentation Build #454 mengonfirmasi `BackupManagerTest` 12/12 dan `DatabaseBackupTest` 3/3 lulus. Tes sukses mencakup standalone database, staging restore, dan apply pada jalur legacy; tes penolakan mencakup schema tidak didukung, password salah, dan ciphertext tampering tanpa menerbitkan staging. Audit lanjutan atas Debug unit-test diagnostics menemukan `PendingRestoreTest` 9/9, `BackupArchiveLimitTest` 5/5, dan `BackupCredentialPrivacyTest` 2/2 lulus. `PendingRestoreTest` mencakup rollback saat settings write gagal, journal awal gagal ditulis, pemulihan setelah interupsi, invalid journal, retry, dan files-only restore. Dengan demikian, atomicity apply/promotion, batas arsip, dan sanitasi kredensial portable memiliki bukti test; audit awal melewatkan suite unit ini.
- **Portabilitas:** bukti yang tersedia mencakup database, FTS, settings, file media, backup dan restore. ROADMAP tidak mendefinisikan acceptance terpisah untuk transfer lintas-perangkat atau pemulihan dekripsi Keystore lintas-perangkat. Ciphertext `v1:` yang tetap tersimpan tidak membuktikan dekripsi lintas-perangkat. Tidak ada scope baru yang ditambahkan.
- **Status:** R2 dan R3 tetap IN PROGRESS. Matriks bukti yang diminta telah diisi pada area yang dapat ditelusuri; batas penerimaan perangkat/API 27 dan cakupan transfer lintas-perangkat yang tidak didefinisikan terpisah tetap dicatat. Progress R1–R8 belum dihitung ulang karena audit seluruh kriteria delapan jalur belum dilakukan.

- Catatan traceability dan koreksi header ini ditulis pada dokumentasi-only commit `c63b3f45d183a43ec2a9b19ed4e3dc20eec52d98` (`[skip ci]`); pointer branch setelah commit dokumentasi tersebut diverifikasi terpisah.

- **Koreksi audit R2 (2026-12-11):** artifact diagnostics Build #454 memuat `PendingRestoreTest` 9/9, 0 failure/error/skipped. Audit awal hanya melihat suite instrumentation `BackupManagerTest` dan `DatabaseBackupTest`, sehingga melewatkan unit suite `PendingRestoreTest`. Bukti apply/promotion atomicity kini dipetakan; tidak ada test baru yang dibuat.


### 2026-12-11 — Sinkronisasi HEAD dokumentasi dan audit lanjutan

- **HEAD live sebelum commit sinkronisasi ini:** `3faf67aa4e38a68a5cc4451dacad4d16ce602a81`, diverifikasi melalui GitHub `refs/heads/armv7/mainline`.
- **Source/test baseline tetap:** Build #454, `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`. Perubahan setelah source tersebut hanya dokumentasi; jangan menyamakan HEAD dokumentasi dengan source yang diuji.
- **Koreksi audit R2/R3:** matriks scope R3 dan traceability R2 sudah dilengkapi di atas. `PendingRestoreTest` 9/9 pada Debug unit-test diagnostics Build #454 membuktikan rollback, recovery setelah interupsi, dan retry; kesimpulan gap atomicity sebelumnya dicabut.
- **Audit R1/R4–R8:** sedang dipetakan terhadap bukti source dan test yang benar-benar tersedia pada source #454. Tidak ada perubahan acceptance CLOSED/LOCKED.
- **Batas platform:** emulator API 28 x86 dengan ARMv7 translation bukan bukti native ARMv7/API 27. Penerimaan fisik yang telah tercatat pada Build #436 tetap historis dan tidak otomatis memvalidasi source #454.
- **Progress R1–R8:** belum dihitung ulang sampai seluruh unit kriteria pada delapan jalur terpetakan secara objektif.

### 2026-12-11 — Audit penerimaan R1 dan R4–R8 (source baseline Build #454)

**Dasar audit:** source/test revision `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`; Build #454 run `48806750367` SUCCESS. Diagnostics mencatat 776 Debug unit tests (0 failure, 0 error, 1 skipped) dan 50 Android instrumentation tests (0 failure/error/skipped). Unit-test task dijalankan lintas modul; beberapa task memakai Gradle build cache. Hasil aggregate bukan pengganti penerimaan tiap jalur atau device-native API 27.

- **R1 — Android & ARMv7:** Build #454 menyelesaikan Release APK, validasi ELF ARMv7, verifikasi optimized APK, signature v2 dan sertifikat permanen, serta upload artifact. Langkah `Test ARMv7 ELF APK validator` lulus 27/27; SQLite extension-loading guard lulus; native ARMv7 components berhasil dibangun pada CI. Penerimaan install-over/startup/preservasi data pada Samsung Android 8.1 yang tercatat berasal dari Build #436, bukan source #454. **Belum terbukti:** runtime native ARMv7 pada source #454 dan pengujian fisik API 27 terbaru. R1 tetap IN PROGRESS.
- **R4 — Search:** source berisi `MultiSearchEngine` dengan empat regression tests (deduplikasi URL dan penggabungan sumber, isolasi kegagalan provider, kegagalan seluruh provider, dan minimal dua provider); `SearchToolsTest` (2), `ExternalWebSearchTest` (5), `CitationExportTest` (2), serta suite provider search seperti Custom JS, Doubao, Exa, dan HTTP policy. Build #454 diagnostics aggregate unit tests lulus dengan 1 skipped. **Belum diterima:** alur penuh local conversation search dan external search dari provider/tool ke citation UI, tap/navigation, serta provenance sumber belum dipetakan end-to-end. Penerimaan perangkat Multi-Search Engine Build #287 tetap CLOSED untuk komponen tersebut, bukan seluruh R4. R4 tetap IN PROGRESS.
- **R5 — Agent Runtime:** `AgentLoopTest` memiliki 25 regression tests pada lifecycle multi-step/streaming/tool approval, pause/resume, cancellation, retry, dan batas langkah. Source juga memiliki `ChatToolFactory`, `PhoneUseToolTest` (15), `SkillsToolsTest` (2), workspace tools, serta suite workspace backend/background command. Build #454 aggregate unit tests lulus. **Belum diterima:** tidak ditemukan satu bukti E2E yang menutup seluruh lifecycle permission, approval/resumption state, cancellation, persistence, dan semua execution surfaces bersama-sama. Phone Use memiliki batas platform API 30+ dan tidak dapat dianggap tersedia pada target minimum API 27. R5 tetap IN PROGRESS.
- **R6 — AI Control Plane:** source memiliki lima adapter pada `ProviderManager`, `ProviderCapability`, model filtering/registry, modality validator, quota/usage components, serta regression suites provider/model/streaming. Build #454 aggregate unit tests lulus; ini bukti unit regression, bukan request live ke semua provider. **Belum diterima:** router generik untuk model/provider resolution, capability/modality validation, request mode, fallback policy, dan usage attribution seluruh callsite belum tersedia sebagai satu jalur; audit direct provider callsite juga belum lengkap. Fallback lintas-provider tidak boleh diasumsikan tersedia. R6 tetap IN PROGRESS.
- **R7 — MCP & A2A:** source memiliki MCP schema conversion, connection/session lifecycle, endpoint policy, OAuth/network policy, dan regression suites. MCP OAuth tetap CLOSED / LOCKED berdasarkan keputusan 2026-12-02 dan tidak dibuka kembali. Recursive tree pada source #454 tidak memuat path bernama A2A/Agent-to-Agent; pencarian simbol GitHub pada indeks default branch tidak menghasilkan hasil, tetapi indeks tersebut bukan bukti negatif yang konklusif untuk source ref ini. **Belum diterima:** implementasi/protokol A2A dan penerimaan collision nama tool lintas server belum dibuktikan. R7 tetap IN PROGRESS; tidak ada pembukaan ulang MCP OAuth.
- **R8 — Workflow Engine:** recursive tree source #454 (2.392 entries, not truncated) tidak menunjukkan modul atau source path produk bernama workflow/orchestration; satu-satunya kecocokan scheduler adalah `MemoryConsolidationScheduler`. AgentLoop adalah siklus agent/tool dan GitHub Actions adalah CI, bukan Workflow Engine produk generik. **Belum diverifikasi:** perilaku produk multi-langkah yang menjadi acceptance R8. Status tetap NOT VERIFIED.

**Penguncian:** lima kelompok pada `final-acceptance-lock.md` tetap CLOSED / LOCKED. Tidak ada test baru, source patch, atau perubahan scope yang dibuat dalam audit ini.

**Progress:** belum dihitung ulang. R1/R4–R8 telah dipetakan pada tingkat bukti yang ditemukan, tetapi seluruh unit kriteria R1–R8 belum seluruhnya dapat dipecah dan dinilai tanpa ambiguitas. Jangan membuat angka dari jumlah test atau status workflow.


## 2026-12-11 — Koreksi pointer HEAD live

- Verifikasi ulang GitHub mengonfirmasi `refs/heads/armv7/mainline` = `0615bbd9bce115e3f3a0f2368032bc10c129c554` sebelum commit sinkronisasi dokumen ini.
- Header ROADMAP dikoreksi dari snapshot `3a73e24de4f24c64f2225dc042b0efca92ec0ee0` ke pointer live tersebut. Source/test baseline Build #454 `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf` tetap terpisah.
- Acceptance units R1–R8 dipetakan tanpa mengubah scope; indeks progres dihitung dari level unit yang dijelaskan di atas.
- Perubahan dokumentasi saja; tidak ada source, test, workflow, signing, atau artifact yang diubah/dijalankan.


## 2026-12-11 — Penguatan evidence R1/R4/R5/R6/R7/R8 dan batas R2/R3

**Source yang diperiksa:** Build #454 source/test commit `b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf`. Branch dokumentasi live sebelum catatan ini adalah `a729028232f306e13f401cb6b2b3ab0665c441f6`. Tidak ada perubahan source aplikasi.

### R1 — bukti CI terbaru dan batas perangkat

Workflow #454 (`48806750367`) memiliki job `build-armv7a` SUCCESS dan 61 langkah sukses. Langkah unit tests, instrumentation, Release APK, validasi ELF ARMv7, verifikasi signature/sertifikat permanen, upload artifact, dan cleanup signing semuanya sukses. `app/build.gradle.kts` pada source #454 menetapkan application ID `me.rerere.rikkahub`, minSdk 27, versionCode 197, versionName 3.3.0, dan ABI `armeabi-v7a`. Workflow instrumentation secara eksplisit memakai Android API 28 image x86 dengan ARMv7 translation. Ini tetap bukan runtime native API 27/ARMv7. Penerimaan fisik yang diketahui tetap Build #436 pada Samsung Android 8.1; belum ada bukti pemasangan/runtime perangkat untuk source #454. R1 tetap 65%.

### R4 — source chain search → citation → URL

Source #454 memetakan rantai berikut:
1. `SearchTools.createSearchTools()` menghasilkan tool `search_web`; setiap item hasil diberi ID enam karakter dan tetap membawa URL sumber.
2. Instruksi tool menetapkan format citation `[citation,domain](id)`.
3. `Markdown.kt` mengenali citation link dan meneruskan ID ke callback.
4. `ChatMessage.kt` mencari ID tersebut pada output tool `search_web` yang telah dieksekusi, mengambil URL item yang cocok, lalu memanggil `context.openUrl(url)`.
5. URL citation berbentuk annotation terpisah juga ditampilkan oleh `ChatMessageCitations`; `CitationExport.kt` menyediakan ekspor citation annotation.

Ini membuktikan implementasi source untuk jalur citation ID → URL, bukan keberhasilan full E2E. Pada tree/test #454 tidak ditemukan tes yang menjalankan provider → tool output → markdown parsing → tap callback → URL navigation/provenance sebagai satu rangkaian. `CitationExportTest` menguji ekspor, bukan tap chain. Unit citation tap/navigation dinaikkan 25% → 50% (implementasi tersedia, E2E belum). R4 menjadi 65%.

### R5 — approval dan persistensi session

- UI meneruskan approval dari `ChatMessage` ke `ChatVM.handleToolApproval()`, lalu `ChatService` mengubah approval state pada session, memanggil `flush()`, dan hanya melanjutkan `runTurn()` setelah semua pending tool selesai ditangani.
- `ConversationSession.flush()` menulis snapshot state terbaru secara serial; `finishGeneration()` menyimpan hasil pada jalur `NonCancellable`, termasuk ketika generation gagal/dibatalkan.
- `ConversationSessionTest` mencakup flush ordering, failed stream yang menyimpan partial content untuk session yang dibuat ulang, dan cancelled generation yang menunggu partial content tersimpan.
- Build #454 menjalankan `:app:testGithubDebugUnitTest` sebagai bagian dari unit-test step sukses; aggregate diagnostics yang tercatat adalah 776 tests, 0 failure, 0 error, 1 skipped. Tes ini bukan bukti E2E seluruh permission/execution surface.
- `AgentLoopTest` menguji approval/resumption, batch tool, cancellation, dan retry; `PhoneUseToolTest` menguji approval boundary untuk tindakan mutasi. Phone Use tetap membutuhkan API 30+ dan tidak berlaku pada target API 27.

Unit state persistence/recovery dinaikkan 50% → 75% karena implementasi session dan regression test relevan terbukti lulus remote. Permission/approval lintas seluruh execution surfaces tetap 50%; integrasi terpadu belum diterima. R5 menjadi 65%.

### R6 — direct provider callsite map yang telah dibuktikan

Pada source #454:
- Chat/compression: `ChatRequestFactory.createContext()` menyelesaikan provider melalui `Model.findProvider(settings.providers)`; `createAgent()` dan compression membungkus text requests melalui `UsageRecorder` dan mengambil adapter dari `ProviderManager`.
- Translation: `TranslationHandler` menyelesaikan model CHAT/provider, membungkus text request dengan `UsageRecorder`, dan memiliki jalur streaming biasa serta Qwen MT non-streaming.
- OCR: `OcrTransformer` menyelesaikan model CHAT, mengambil adapter dari `ProviderManager`, memvalidasi input IMAGE, mencatat text usage, dan meneruskan `CancellationException`.
- Knowledge embedding: `KnowledgeEmbeddingService` memvalidasi model EMBEDDING dan capability `EMBEDDING_GENERATION`; jalur generate embedding langsung memanggil adapter. Saat ini pemilihan provider embedding dibatasi ke OpenAI-compatible; tidak ada usage wrapper setara text `UsageRecorder`.
- Media Generation berada pada provider manager terpisah di modul `mediagen`.

Ini memperjelas callsite yang sudah diperiksa, tetapi belum merupakan repository-wide call graph lengkap. Belum ada satu router generik yang menyatukan resolusi provider/model, capability/modality, request mode/endpoint, fallback policy, dan usage attribution untuk semua callsite. Tidak ada fallback lintas-provider otomatis yang dibuktikan. R6 tetap 50%.

### R7 — collision lintas server: risiko source terkonfirmasi

Pada source #454:
- `McpManager.getAllAvailableTools()` mengembalikan semua tool aktif sebagai tuple server ID, nama tampilan server, dan tool.
- `ChatToolFactory` membentuk nama tool sebagai `mcp__{serverName}__{tool.name}`; validasi yang ada memeriksa karakter nama server, bukan keunikan nama tool gabungan.
- `McpCommonOptions.name` tidak memiliki constraint unik pada model konfigurasi. UI edit hanya memvalidasi nama tidak kosong/karakter valid; import JSON menyaring duplikasi nama pada jalur import, tetapi itu bukan invariant seluruh konfigurasi.
- `AgentLoop.findTool(name)` memakai `request.tools.find`, sehingga nama gabungan yang sama memilih kecocokan pertama.

**Inferensi terikat bukti:** jika dua server aktif memiliki nama tampilan sama dan mengekspos nama tool yang sama, nama tool yang dikirim ke model bertabrakan dan resolver memilih entri pertama; identitas server kedua tidak dapat dipilih secara eksplisit dari nama tool tersebut. Belum ditemukan tes collision atau resolver collision. Ini gap penerimaan R7 yang terkonfirmasi pada jalur source, bukan bukti bahwa konfigurasi pemilik saat ini benar-benar mengalami duplikasi. Tidak ada patch dibuat karena perubahan identitas tool dapat memengaruhi pemulihan tool call yang tersimpan; perlu desain kompatibilitas dan tes sebelum perbaikan.

A2A: recursive tree source #454 berisi 2.392 entri dan tidak memuat path A2A/Agent-to-Agent. Ini bukti tidak ditemukannya path bernama demikian, bukan bukti formal ketiadaan semua implementasi/protokol. MCP OAuth tetap CLOSED / LOCKED.

### R8 — keputusan kebutuhan produk sebelum implementasi

ROADMAP mendefinisikan R8 sebagai Workflow Engine generik untuk kemampuan produk multi-langkah, tetapi belum menetapkan use case pengguna, trigger, jenis langkah, kontrak input/output, persetujuan manusia, persistensi, recovery, atau kriteria keberhasilan produk yang spesifik. Source tree #454 tidak menunjukkan implementasi produk workflow generik; AgentLoop dan GitHub Actions tidak memenuhi definisi tersebut.

**Keputusan engineering:** belum ada dasar cukup untuk mengimplementasikan R8. Pertahankan NOT VERIFIED dan jangan menambah kode/backlog sampai CHIEF menetapkan kebutuhan pengguna yang hendak diselesaikan serta contoh workflow produk yang harus didukung.

### Batas R2 dan R3

- R2: ROADMAP menyebut backup/restore dan portabilitas data, tetapi tidak mendefinisikan acceptance khusus untuk transfer/dekripsi Keystore lintas-perangkat. Jangan menambahkan cross-device Keystore sebagai unit atau blocker tanpa keputusan scope CHIEF.
- R3: scope isolation telah memiliki unit/SQL tests dan repository instrumentation pada CI; Build #454 tetap menggunakan API 28 x86 + ARMv7 translation untuk instrumentation. Tidak ada bukti native ARMv7/API 27 fisik untuk scope isolation. Tes host SQLite bukan bukti device runtime. Jangan menaikkan unit tersebut menjadi penerimaan native API 27.

### Pengukuran setelah bukti baru

- R1 65%, R2 75%, R3 70%, **R4 65%**, **R5 65%**, R6 50%, R7 50%, R8 6.25%.
- **Indeks progres R1–R8: 55.78%** (rata-rata sederhana delapan workstream). Perubahan dari 54.53% menjadi 55.78% hanya berasal dari dua unit yang mendapat bukti baru: R4 citation source chain (25% → 50%) dan R5 session persistence/recovery tests (50% → 75%).
- 0/8 workstream DONE/CLOSED. Indeks ini tetap evidence progress, bukan product readiness.
- CLOSED/LOCKED tidak dibuka. Tidak ada source patch, tes baru, workflow run, build, atau APK baru.


## 2026-12-12 — R8 architecture and acceptance approved

**Decision:** CHIEF 😎 approved the Workflow Orchestrator architecture and the nine acceptance units recorded under R8 above. This converts the previously undefined product need into a bounded, testable R8 scope; it does not approve implementation shortcuts or alter R1–R7.

**Measurement update:** R8 now has nine equal-weight units. Each unit is at 25% (design and integration boundaries documented; no implementation or integration test is claimed). R8 = 25%. Using the last verified unchanged values R1 65%, R2 75%, R3 70%, R4 65%, R5 65%, R6 50%, R7 50%, the simple eight-workstream index is **58.125% (58.13%)**. This is an evidence-stage index, not product readiness. 0/8 workstreams are DONE/CLOSED. The previous R8 four-unit 6.25% measurement is superseded by this approved acceptance decomposition; historical checkpoint figures remain historical.

**Repository evidence:** live branch armv7/mainline; comparison against prior documented pointer 0c6fb78ea03b4bc8a0c1da215b0ac1c4addabe41 showed 3 commits ahead and 0 behind, with only ROADMAP and roadmap-handoff changed in that comparison. Exact pre-update live HEAD SHA is not exposed by the comparison response and is **BELUM DIKETAHUI**. Source/test baseline remains Build #454 commit b6a1d1886cef46f61c5eb02f2d3e0b0621f4f4bf. Local working tree is **BELUM DIKETAHUI** through GitHub API.

**Validation/disposition:** documentation-only. No source, test, workflow, signing, secret, or APK changed or executed. No APK needs installation: **TIDAK ADA APK YANG PERLU DIPASANG**. No work on Papah's Samsung/Termux.

**Next:** translate the approved contracts/state machine into implementation against existing R2/R5 interfaces, after source-level inspection of current callsites and persistence constraints. Keep implementation within R8 and do not reopen CLOSED/LOCKED work.


## 2026-12-13 — R8 durable persistence foundation validated (Build #466)

**Repository and source**
- Live branch: `armv7/mainline`.
- Source HEAD: `0c71632a0573a8b88e6a84418a9481afe576eaa2`.
- Commit: [feat(r8): add durable workflow persistence foundation](https://github.com/mafadzanharitz-max/rikkahub/commit/0c71632a0573a8b88e6a84418a9481afe576eaa2).
- Local working tree remains **BELUM DIKETAHUI** through GitHub API.

**Implementation facts**
- Room schema advances from 38 to 39 and registers explicit `Migration_38_39` in `AppDatabaseFactory`.
- Six dedicated records now exist: immutable versioned workflow definition, workflow run, step execution, step attempt, approval, and append-only event/history.
- `WorkflowDAO` currently provides insert and read operations only. No transactional state-transition API, orchestrator, scheduler, recovery coordinator, Agent Runtime integration, or workflow UI is implemented by this commit.
- No destructive workflow deletion API was introduced.
- The migration instrumentation test creates the checked-in schema-34 fixture, inserts a legacy conversation row, runs migrations 34→39 using Requery SQLite, validates the target Room schema, confirms all six workflow tables, and inserts linked sample rows into each table. This is migration/schema evidence, not a process-death recovery or backup/restore round-trip test.

**CI evidence — Build #466**
- Workflow run [#466 / 49060974331](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49060974331) completed SUCCESS on this exact source HEAD.
- Job `build-armv7a` completed SUCCESS. The log confirms the unit-test task, `:app:connectedGithubDebugAndroidTest` instrumentation task, Release APK assembly, ARMv7 ELF validation, signature/permanent-certificate verification, artifact upload, and temporary signing cleanup all succeeded.
- Release artifact ID: `16654585843`; name `RikkaHub-3.3.0-ARMv7a-release`; SHA-256 `68de113f8a6ec68ec54b1ccc6f226ea0bb38d9b59d924b333f5ab4e8687437fb`; expires 2026-12-16.
- Diagnostics artifact ID: `16653764134`; SHA-256 `770cc5804f61e6d6f398070d53ca3db6baa2a42d46e92cd14b2ead2e281ba1cc`; expires 2026-12-20.
- The instrumentation environment is Android API 28 x86 with ARMv7 translation. It is not native ARMv7/API 27 or physical-device acceptance.
- Exact aggregate test counts for Build #466 have not been independently extracted from the uploaded diagnostics; do not infer them from the green workflow.

**R8 measurement update**
- Acceptance unit 6 (durable persistence/recovery): **50%** — persistence entities, DAO insert/read operations, schema migration and migration test implementation are present; no process-death recovery or transactional state-transition behavior is yet implemented.
- Acceptance units 1–5 and 7–9 remain **25%** each (design/integration boundaries only; no implementation or acceptance evidence for those units is claimed).
- R8 = (8 × 25% + 50%) / 9 = **27.78%**.
- R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | R8 27.78%.
- Overall simple mean = **58.47%**. This is evidence progress, not product readiness. No other workstream value changed.
- No CLOSED / LOCKED group was reopened.

**Remaining R8 acceptance**
- Complete transition/recovery policy for interrupted RUNNING attempts, including process-death recovery and reconciliation evidence before resume/retry.
- End-to-end side-effect safety across the Orchestrator and external tools; DAO-level `outcome_unknown` persistence is not a reconciliation coordinator.
- Goal decomposition, bounded step orchestration, input/output validation, condition/evaluation, and approval/pause/resume/cancel integration.
- Existing-workstream execution integration and user-inspectable result/history.

**Validation and APK**
- Build #466 is a successful Release/CI result on the source HEAD above. It does not establish native API 27/ARMv7 physical runtime.
- APK classification for this persistence-only foundation: **TIDAK PERLU DIPASANG**. TIDAK ADA APK YANG PERLU DIPASANG.
- No local Samsung/Termux build, compile, or heavy test was requested.

**Next**
- Continue R8 persistence/state-machine work by adding conditional state transitions and event append operations in atomic Room transactions, with regression tests for stale transitions and rollback. Keep this slice separate from Agent Runtime execution until the transaction and recovery contracts are proven.

## 2026-12-13 — R8 atomic transitions, signing continuity, and Build #473

**Repository and Release**
- Official branch: `armv7/mainline`; live HEAD before this documentation update: `724eca68e9739c0f749f740d990f819002627c79`.
- Build #473 workflow [49105245763](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49105245763) completed SUCCESS on that exact source SHA.
- Release artifact ID `16673315418`; archive SHA-256 `d2c3f55b4caf57c71f6c2f964979f584df2a82af6fc78e15aa864f83c9cbb8f6`; expiry 2026-12-16. APK SHA-256 `2b22e9989fb30f1e0006d4e3a698c10274ad13112524221aeb1f8a66902efc01`.
- The APK contains 13 native libraries, all under `armeabi-v7a`; independent ELF inspection found ELF32, little-endian, Machine ARM and Tag_CPU_arch v7 for each library. CI's ELF validator and optimized APK validation also passed.
- Package identity remains `me.rerere.rikkahub`, minSdk 27, versionCode 197, versionName 3.3.0, ABI `armeabi-v7a`.
- Android instrumentation was **SKIPPED** in #473. Unit-test and host validation steps passed, but do not claim Android instrumentation passed on this source.

**Signing continuity — verified**
- Build #473 log reports APK Signature Scheme v2 = true and signer certificate SHA-256 `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`; the workflow compares it against the same pinned expected fingerprint and succeeds.
- Build #285 (device-validated baseline recorded in `final-acceptance-lock.md`) reports the identical certificate SHA-256 in its successful signature-verification log.
- Therefore #473 preserves the same permanent signing certificate as the CI artifact used for the device-validated #285 baseline. No keystore, secret, signing configuration, or package identity change is indicated or made.
- This establishes certificate continuity through CI evidence; it is not an independent extraction of the certificate from the APK currently installed on Papah's phone.

**R8 source and instrumentation evidence**
- The conditional atomic transition implementation is present in commits `4f0139546b7cdd04e4e0424dc69507e61a192e69` and `981d389076d0057cbd959ba73477cbde104a9edd`.
- Run #469 (`49088044555`) instrumentation XML contained 55 tests: 54 passed and one failed. `WorkflowDAOTest` passed **4/4**; the separate `Migration_38_39_Test` failed because Room's migration helper could not find the untracked schema-39 JSON asset. This is a test-fixture/schema-export mismatch, not evidence that the production migration itself failed.
- Test-only correction commit `7552551e5936462817b521bc5414cc4df46a4efe` starts from the checked-in schema-34 fixture and applies migrations 34→39 on the same database. The later #473 instrumentation step was skipped, so this correction is **not yet confirmed by a passing instrumentation run**. Run #470's final status remains unverified in the available checkpoint; do not infer it.
- The four DAO tests do establish successful remote instrumentation for conditional transitions, stale-state rejection, event atomicity/rollback, terminal guards, and attempt outcome handling on the #469 source. They do not establish process-death recovery, orchestration, or end-to-end side-effect reconciliation.

**R8 measurement update**
- Unit 6 (persistence and recovery) remains **50%**: persistence and atomic transition implementation exists and the DAO tests passed, but process-death recovery is not implemented/verified.
- Unit 7 (side-effect safety) is **50%**: unknown outcome is represented as FAILED + `outcome_unknown` and the DAO tests verify that it is not silently converted into a retry; an end-to-end reconciliation coordinator is absent.
- Units 1–5, 8 and 9 remain **25%** each. R8 = (7 × 25% + 2 × 50%) / 9 = **30.56%**.
- R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | R8 30.56%.
- Overall simple mean = **58.82%**. Compared with the previous documented baseline 58.47%, the increase is solely the R8 unit-7 implementation evidence; no other workstream was recalculated. 0/8 workstreams are DONE/CLOSED. This is evidence progress, not product readiness.
- The five groups in `final-acceptance-lock.md` remain CLOSED / LOCKED.

**APK and disposition**
- Classification: **TIDAK PERLU DIPASANG** for this documentation/state-persistence checkpoint. TIDAK ADA APK YANG PERLU DIPASANG.
- No build, compile, dependency installation, or heavy test was requested from Papah's Samsung/Termux.
- No source code, workflow, signing material, secret, package ID, or APK was changed by this documentation update.


## 2026-12-14 — R8 WorkflowDAO instrumentation accepted (Builds #476–#477)

**Repository and source**
- Official branch: `armv7/mainline`.
- #476 source commit: `ae394c907d3d918ff87cb369e555d5722f850631`.
- #477 marker/source commit: `16b0883548d9fb770f4b842fd03e7ff6fad326e7`; marker commit changes no source files and contains `[r2-instrumentation]`.
- Documentation checkpoint is committed separately after both runs. Local working tree state is **BELUM DIKETAHUI** through GitHub API.

**Build #476 — Release gate**
- Run [#476 / 49185969249](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49185969249) completed **SUCCESS** on exact source `ae394c907d3d918ff87cb369e555d5722f850631`.
- Unit-test task, ARMv7 ELF validator, host Knowledge/SQLite checks, Release APK assembly with separate Room/KSP invocation, optimized APK validation, v2 signature/permanent-certificate verification, artifact upload, and temporary signing cleanup all succeeded.
- Android instrumentation was **SKIPPED** in #476 by design; its success is not claimed here.
- Release artifact ID `16707225050`, name `RikkaHub-3.3.0-ARMv7a-release`, size 15,315,872 bytes, archive SHA-256 `c8fae708f9f2ed149a0746438ba7d55a8f28c27950feb51fb23ad1266e21cda7`, expiry 2026-12-17.
- Diagnostics artifact ID `16706546838`, SHA-256 `5beb653c3e2f1d6acd05291e15302cdd15b19fe6d4b1e946f99ac0167e9c0a65`, expiry 2026-12-21.

**Build #477 — instrumentation confirmation**
- Run [#477 / 49187566115](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49187566115) completed **SUCCESS** on exact source `16b0883548d9fb770f4b842fd03e7ff6fad326e7`; elapsed time reported by CHIEF was 12m 16s.
- The existing marker condition executed `:app:connectedGithubDebugAndroidTest` on Android API 28 x86 with ARMv7 translation. This is not native physical ARMv7/API 27 acceptance.
- Diagnostics artifact ID `16706414867`, name `armv7a-unit-test-diagnostics`, size 804,157 bytes, archive SHA-256 `c9031f62e5f8040395b47a9a49715cdd5c6d6e9e2fdd312f462fdae0b49d2cf1`, expiry 2026-12-21.
- The extracted instrumentation XML `app/build/outputs/androidTest-results/connected/debug/flavors/github/TEST-r2-api28(AVD) - 9.xml` reports **59 tests, 0 failures, 0 errors, 0 skipped**. Its `WorkflowDAOTest` suite reports **8 tests, 0 failures, 0 errors, 0 skipped**:
  1. `approvalDecisionRequiresExactDigestAndIsSingleUse`
  2. `failedStepIsNotTerminalWhileRetryMayStillBePossible`
  3. `runTransitionIsCompareAndSetAndAppendsExactlyOneEvent`
  4. `invalidStatusAndInvalidAttemptCompletionAreRejectedWithoutEvents`
  5. `completionRequiresAllChildStepsToBeTerminal`
  6. `unknownOutcomeBlocksNewAttempt`
  7. `failedEventInsertRollsBackStepStatusUpdate`
  8. `attemptTransitionRecordsUnknownOutcomeAndKeepsTerminalAttemptImmutable`
- The same diagnostics archive confirms `SurrogateUtilsTest` **3/3 passed**, 0 failures/errors/skips.
- Release artifact ID `16706654360`, name `RikkaHub-3.3.0-ARMv7a-release`, size 15,315,983 bytes, archive digest `sha256:a2ac723db48255c8c56a34e51b6ea75e376f8a5aa008e30ca18663257681e574`, expiry 2026-12-17.

**R8 measurement — nine equal-weight acceptance units**
- Goal decomposition: **25%** — design accepted; planner implementation absent.
- Step orchestration: **25%** — orchestration implementation absent.
- Input/output contract: **25%** — step-level validation contract not implemented.
- Condition/evaluation: **25%** — evaluator not implemented.
- Approval and control: **50%** — atomic, digest-bound, single-use approval decision is implemented and instrumentation-tested; pause/resume/cancel and complete authorization integration remain unverified.
- Persistence and recovery: **50%** — Room persistence, atomic conditional state transitions, event append/rollback and DAO behavior are implemented and instrumentation-tested; process-death recovery remains absent/unverified.
- Side-effect safety: **50%** — ambiguous prior attempt blocks creation of another attempt and is instrumentation-tested; end-to-end external side-effect reconciliation and idempotency evidence remain absent.
- Existing-workstream integration: **25%** — product execution integration with R3–R7 is not implemented.
- Result and history: **50%** — append-only event persistence/query and atomic event behavior are implemented and instrumentation-tested; user-facing result/history UX remains absent.
- R8 = (5 × 25% + 4 × 50%) / 9 = **36.11%**. The passing tests raise implementation/test evidence only to 50% for the four affected units; they do not satisfy the full acceptance scope needed for 75%.
- R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | **R8 36.11%**.
- Overall simple mean = (65 + 75 + 70 + 65 + 65 + 50 + 50 + 36.11) / 8 = **59.51%**. Previous baseline was R8 30.56%, overall 58.82%; increase is limited to the four R8 units documented above. R1–R7 are carried forward from the last verified measurement, not re-audited in this checkpoint.
- This is evidence progress, not product readiness. No workstream is DONE/CLOSED; all five formal CLOSED/LOCKED groups remain closed.

**APK and device boundary**
- #477 Release artifact exists and its Release gate succeeded; this checkpoint does not require installation.
- APK classification: **TIDAK PERLU DIPASANG**. TIDAK ADA APK YANG PERLU DIPASANG.
- API 28 x86 + ARMv7 translation does not prove native API 27/physical ARMv7 runtime. No build, compile, or heavy test is requested from Papah's Samsung/Termux.


### R8 measurement — Run #484 (2026-12-14)

- Source revision: `ddc0038e9ce06e9adbc020b85292fb30882f9445`; workflow [#484 / 49192898060](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49192898060) completed **SUCCESS** on `armv7/mainline`. Job `build-armv7a`, unit tests, Android instrumentation, Release APK assembly, ARMv7 ELF validation, optimized APK validation, permanent signing certificate verification, artifact upload, and cleanup all succeeded.
- Instrumentation diagnostics artifact ID `16709253814`, archive size 810,345 bytes, SHA-256 `e304534abfce224f8140ef1178d27dfadaa8bf4cc2d53bcf8d2ffa06a2cf1877`; XML reports **63 tests, 0 failures, 0 errors, 0 skipped**. `WorkflowDAOTest` reports **12/12 passed**. This includes process-death recovery/event ordering, unknown-outcome reconciliation, pause/resume transition edges, and prevention of retry after a confirmed successful side effect.
- Release artifact ID `16710315135`, name `RikkaHub-3.3.0-ARMv7a-release`, size 15,315,838 bytes, archive SHA-256 `de1d543bd113c01fff1cf72bcd2ab87ea68850a34c129165c6a999bc9ad922db`, expires 2026-12-17.
- **Approval and control: 75%** — digest-bound, single-use approval decisions and allowed pause/resume transitions are implemented and instrumentation-tested; application-level approval gate, user-facing decision flow, and complete cancellation/control integration remain outstanding.
- **Persistence and recovery: 75%** — transactional interrupted-run recovery, ordered recovery events, and pause/resume persistence are implemented and instrumentation-tested; automatic application-startup runner integration and end-to-end runtime resumption remain outstanding.
- **Side-effect safety: 75%** — unknown outcomes block retries; explicit evidence-bound reconciliation is transactional and tested; confirmed successful attempts prevent duplicate retries. Integration with real external side-effect handlers and their idempotency/reconciliation contracts remains outstanding.
- Other units remain unchanged: Goal decomposition 25%; Step orchestration 25%; Input/output contract 25%; Condition/evaluation 25%; Existing-workstream integration 25%; Result and history 50%.
- R8 = (4×25% + 3×75% + 25% + 50%) / 9 = **44.44%**. R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | R8 **44.44%**. Overall simple mean = **60.56%**. Compared with the previous documented baseline (R8 36.11%, overall 59.51%), the increase is limited to the three R8 units above; R1–R7 are carried forward and were not re-audited in this checkpoint.
- This is evidence progress, not R8 completion. The five groups in `final-acceptance-lock.md` remain CLOSED / LOCKED; 0/8 workstreams are DONE/CLOSED.
- Instrumentation ran on API 28 x86 with ARMv7 translation, not native physical ARMv7/API 27. APK classification: **TIDAK PERLU DIPASANG** for this DAO/recovery checkpoint. **TIDAK ADA APK YANG PERLU DIPASANG.**


## 2026-12-14 — R8 runtime foundation and Run #489 verification

**Source and CI evidence**
- Branch: `armv7/mainline`; validated source HEAD: `bf72ea778a2caacb8c4a60eb9e2f6d59bf956eea`.
- Run [#489 / 49197852579](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49197852579) completed **SUCCESS** (elapsed time reported by CHIEF: 21m 27s). Job `build-armv7a` succeeded.
- Job log confirms `:app:compileGithubDebugUnitTestKotlin` and `:app:connectedGithubDebugAndroidTest` both completed with `BUILD SUCCESSFUL`; Release APK creation, ARMv7 ELF validation, optimized APK verification, v2 signature/permanent certificate verification, artifact upload, and temporary signing cleanup succeeded.
- Diagnostics artifact `16711708733`, 807,983 bytes, digest `sha256:11331db1bea17b00641898eac924dd8a2c387886efc31f32fee7919a22d9588a`. Extracted unit-test XML totals **776 tests, 0 failures, 0 errors, 1 skipped**. `WorkflowContractsTest` is **4/4 passed**: exact JSON branch condition, duplicate step key rejection, non-object input rejection, and required output enforcement.
- Instrumentation XML: **63 tests, 0 failures, 0 errors, 0 skipped**. This is API 28 x86 with ARMv7 translation, not native physical ARMv7/API 27.
- Release artifact `16712018263`, `RikkaHub-3.3.0-ARMv7a-release`, 15,325,028 bytes, archive digest `sha256:16782e506d36916d2ffbcc036e1dbc15cd14bc6750f13766462dcc8f4a1175c0`, expires 2026-12-17.

**R8 nine-unit measurement**
- Goal decomposition: **25%** — plan/step contract exists, but a concrete goal-to-plan planner is absent.
- Step orchestration: **50%** — production orchestration source exists (persisted plan/run/steps, sequential execution, condition handling, attempt transitions and approval pause); end-to-end orchestration tests and concrete tool handlers are absent.
- Input/output contract: **50%** — JSON object validation and required output-key checks are implemented; four contract JVM tests pass, but runtime-level end-to-end contract coverage is absent.
- Condition/evaluation: **50%** — exact JSON condition evaluator is implemented and exercised by a passing JVM test; full branch execution integration test is absent.
- Approval and control: **75%** — digest-bound, single-use DAO decision and orchestration pause gate are implemented/tested at their current boundaries; decision bridge, resume-after-approval and complete cancellation/authorization lifecycle remain absent.
- Persistence and recovery: **75%** — DAO transactional recovery/reconciliation and startup runner source exist; #484 instrumented DAO recovery tests pass, but concrete reconciliation provider and full application/runtime recovery acceptance remain absent.
- Side-effect safety: **75%** — unknown outcome retry barrier and evidence-bound DAO reconciliation are implemented/tested; external tool/provider idempotency and authoritative reconciliation integration remain absent.
- Existing-workstream integration: **25%** — no concrete production registry binding R5 capabilities into workflow execution.
- Result and history: **50%** — persisted event history and query APIs exist; end-user workflow result/history surface remains absent.
- R8 = (25 + 50 + 50 + 50 + 75 + 75 + 75 + 25 + 50) / 9 = **52.78%**.
- R1 65% | R2 75% | R3 70% | R4 65% | R5 65% | R6 50% | R7 50% | **R8 52.78%**.
- Overall simple mean = (65 + 75 + 70 + 65 + 65 + 50 + 50 + 52.78) / 8 = **61.60%**. Prior verified baseline was R8 44.44%, overall 60.56% (#484). R1–R7 are carried forward and not re-audited here.
- Run #489 validates the current runtime source and tests; it does not establish the five requested concrete integrations or complete end-to-end workflow acceptance. No workstream is DONE/CLOSED; five formal CLOSED/LOCKED groups remain unchanged.

**Remaining R8 runtime boundary**
- Concrete `WorkflowGoalPlanner`, concrete R5 `WorkflowStepHandlerRegistry`, `resumeAfterApproval()` decision bridge, authoritative non-noop external reconciliation provider, and end-to-end JVM orchestration/crash-recovery tests remain **NOT IMPLEMENTED / NOT VERIFIED**.
- Do not replay unknown side effects. The current no-op reconciliation provider cannot establish an external outcome. Do not claim exactly-once behavior for arbitrary providers.

**APK and device boundary**
- APK classification: **TIDAK PERLU DIPASANG** for this remote verification/documentation checkpoint. TIDAK ADA APK YANG PERLU DIPASANG.
- No build, compile, dependency installation, or heavy testing is requested from Papah's Samsung Android 8.1/Termux.


## 2026-12-14 — R8 runtime E2E accepted (Build #502)

**Repository and CI evidence**
- Branch: `armv7/mainline`; source HEAD: `05e654b6f84dce66221eb2aeb4e75387ec03416c`.
- Workflow [#502 / 49329028082](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49329028082) completed **SUCCESS**; job `build-armv7a` (ID `151796271779`) succeeded.
- Diagnostics artifact: `16775734745`, `armv7a-unit-test-diagnostics`; Release artifact: `16780226295`, `RikkaHub-3.3.0-ARMv7a-release`, 15,326,734 bytes, archive SHA-256 `e61c4209f5d83f156da3a632744d1536c6694b385e351b62f33392f722ef3106`, expiry 2026-12-17.
- Extracted Android instrumentation XML: **72 tests, 0 failures, 0 errors, 0 skipped**. `WorkflowEngineE2ETest` **5/5** and `WorkflowDAOTest` **16/16** passed.
- App unit-test XML: **741 tests, 0 failures, 0 errors, 1 skipped**; `WorkflowGoalPlannerTest` **4/4** and `WorkflowContractsTest` **11/11** passed.
- Release APK creation, ARMv7 ELF validation, optimized APK validation, permanent signature/certificate verification, artifact upload, and signing cleanup all succeeded. Instrumentation uses Android API 28 x86 with ARMv7 translation, not native physical ARMv7/API 27.

**R8 nine-unit measurement — equal weights**
1. Goal decomposition: **75%** — planner implementation, bounded plan validation, four planner tests, and passing E2E planning/execution path.
2. Step orchestration: **75%** — sequential dependency-aware orchestration and five passing E2E scenarios.
3. Input/output contract: **75%** — bounded JSON input/output validation and contract tests; persisted E2E execution passed.
4. Condition/evaluation: **75%** — condition/dependency evaluation implementation and contract/E2E coverage passed.
5. Approval and control: **75%** — digest-bound approval, atomic approve/reject transition, resume/cancel paths; DAO and E2E tests passed.
6. Persistence and recovery: **75%** — durable Room state, atomic event transitions, process-death recovery barrier and E2E recovery coverage passed.
7. Side-effect safety: **75%** — unknown-outcome retry barrier, fail-closed reconciliation boundary and safe cancellation verified. This does not claim exactly-once execution for arbitrary external services.
8. Existing-workstream integration: **50%** — production R5 ChatToolFactory-scoped registry and DI bindings exist; deterministic E2E handlers do not prove live execution against every R3–R7 provider/protocol.
9. Result and history: **50%** — append-only event persistence and DAO query path are implemented/tested; user-facing Result & History UX is not yet implemented.

- R8 = (7 × 75% + 2 × 50%) / 9 = **69.44%**.
- R1 **65%** | R2 **75%** | R3 **70%** | R4 **65%** | R5 **65%** | R6 **50%** | R7 **50%** | R8 **69.44%**.
- Overall index = (65 + 75 + 70 + 65 + 65 + 50 + 50 + 69.44) / 8 = **63.68%**. Baseline before #502: R8 **55.56%**, overall **61.94%**. R1–R7 are carried forward and not re-audited here. No workstream is DONE/CLOSED.
- Five formal CLOSED / LOCKED groups remain unchanged.

**APK and device boundary**
- This documentation checkpoint does not require installation. Classification: **TIDAK PERLU DIPASANG**. TIDAK ADA APK YANG PERLU DIPASANG.
- API 28 x86 + ARMv7 translation is not native physical ARMv7/API 27 evidence.


## 2026-12-15 — R8 Result & History UX accepted (Build #507)

**Repository and CI evidence**
- Branch `armv7/mainline`; source HEAD tervalidasi: `456da6074d638d82fc956c7a19b431a30389451c`.
- Workflow [#507 / 49343904986](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49343904986) selesai **SUCCESS** dalam 21m 30s; job `build-armv7a` ID `151846367554` seluruh 63 step sukses.
- Diagnostics artifact `16786487589`, `armv7a-unit-test-diagnostics`, 851,404 bytes, SHA-256 arsip `6c139352caac344d454ae44f1e734d8fb7ffbc2999a3a29a9e6a0eeb9a64f296`, expiry 2026-12-21. Arsip berisi 693 entries; 232 XML test suites mencatat total **1,517 tests, 0 failures, 0 errors, 2 skipped** pada seluruh module. App `testGithubDebugUnitTest`: **741 tests, 0 failures, 0 errors, 1 skipped**.
- Android instrumentation XML `TEST-r2-api28(AVD) - 9.xml`: **74 tests, 0 failures, 0 errors, 0 skipped**. `WorkflowHistoryPageTest` **1/1**, `WorkflowEngineE2ETest` **5/5**, dan `WorkflowDAOTest` **17/17** lulus. Test UI `loadingAndSelectedRunExposeAccessibleHistoryAndNavigation` benar-benar dieksekusi dan lulus.
- Release artifact `16788203446`, `RikkaHub-3.3.0-ARMv7a-release`, 15,337,014 bytes, SHA-256 arsip `99f1fa73189c75169ce7433e1f3df924c034e54ff116fc6320d793b4a1a0e9aa`, expiry 2026-12-17.
- Workflow step unit tests, Android instrumentation API 28 + ARMv7 translation, Release APK creation, actual ARMv7 ELF validation, optimized APK validation, permanent signature/certificate verification, artifact upload, dan signing cleanup semuanya **SUCCESS**. API 28 x86 + ARMv7 translation bukan native physical ARMv7/API 27 evidence.

**R8 nine-unit measurement — equal weights**
1. Goal decomposition: **75%**.
2. Step orchestration: **75%**.
3. Input/output contract: **75%**.
4. Condition/evaluation: **75%**.
5. Approval and control: **75%**.
6. Persistence and recovery: **75%**.
7. Side-effect safety: **75%**.
8. Existing-workstream integration: **50%** — scoped R5 registry dan DI tersedia, tetapi seluruh kombinasi eksekusi nyata/provider/protokol R3–R7 belum dibuktikan.
9. Result and history: **75%** — DAO-backed run/step/attempt/event history ditampilkan melalui Workflow History/Result UI; refresh/loading/error state, pemilihan run, detail langkah/event, dan navigasi diuji oleh Compose instrumentation #507. Physical API 27 visual/runtime acceptance belum terpenuhi.

- R8 = (8 × 75% + 50%) / 9 = **72.22%**.
- R1 **65%** | R2 **75%** | R3 **70%** | R4 **65%** | R5 **65%** | R6 **50%** | R7 **50%** | R8 **72.22%**.
- Overall index = (65 + 75 + 70 + 65 + 65 + 50 + 50 + 72.22) / 8 = **64.03%**. Baseline #502: R8 **69.44%**, overall **63.68%**. R1–R7 carried forward and not re-audited. No workstream is DONE/CLOSED.
- Five formal CLOSED / LOCKED groups remain unchanged.

**Physical device validation and risk decision**
- Current Release #507 is the correct signed source-matched candidate for focused Samsung Galaxy J7 Prime API 27 validation. APK classification: **WAJIB DIPASANG** when proceeding to the physical acceptance gate, because latest-source native ARMv7/API 27 runtime, install-over/startup/data-preservation, and device-level UI behavior remain unproven. This classification does not authorize clear-data, uninstall, factory reset, or destructive restore.
- Suggested safe validation order: install-over the existing app without clearing data; confirm package/signature update compatibility and startup; open Workflow History, select a run, inspect steps/events, refresh and navigate back; smoke-test local search and citation navigation; verify agent permission/approval, cancellation, and resume using only harmless/test actions. For database acceptance, create and verify a backup first; do not restore over live user data without a separately verified backup and explicit approval.
- **High-risk item to close before enabling real external tool execution on the phone:** R5 permission/approval consistency across ChatToolFactory, Skills, Workspace/local tools, and other execution surfaces (currently 50%). Confirm that approval cannot be bypassed across surfaces and that cancellation does not imply an external side effect has stopped. This is a security/side-effect gate, not a blocker for a limited UI/install smoke test with external tools disabled. R6 generic fallback (25%) and R7 A2A/tool-name collision acceptance (25%) remain separate integration gaps; do not infer them as passed from #507.
- No heavy build/test/Termux work is requested from Papah's Samsung device. Five CLOSED / LOCKED groups remain untouched.
- This checkpoint is documentation-only; commit message includes `[skip ci]`, so no APK build is expected.


## 2026-12-15 — R5 permission/approval consistency accepted (Build #509)

**Repository and CI evidence**
- Official branch: `armv7/mainline`; source/test HEAD: `53ef7d01a0d5aac2ec0f9a0da3986f4da25088e8` (the source commit immediately before this documentation-only reconciliation).
- Workflow [#509 / 49372799213](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49372799213) completed **SUCCESS**; job `build-armv7a` ID `151949881856`, all 63 steps succeeded. CHIEF-reported elapsed time: 14m 28s.
- Diagnostics artifact `16799459852`, `armv7a-unit-test-diagnostics`, 835,900 bytes, archive SHA-256 `f70d67e86c3e3eb5bd341c21f2f1b5219f6969a84edb6b4303d6ce200907e969`, expires 2026-12-21. The archive was downloaded and its XML files parsed directly.
- Unit-test XML: **1,522 tests, 0 failures, 0 errors, 2 skipped** across 233 unit-test XML files. The two skipped cases are `DeepSeekImporterTest` (1) and `PdfCorpusTest` (1). No failed/error suite exists.
- Focused R5 unit suites: `AgentLoopTest` **27/27**, `ClipboardToolTest` **3/3**, and `ConversationMessagesTest` **12/12**; all have zero failures/errors/skips.
- Android instrumentation XML: **74/74 passed**, 0 failures/errors/skips. Relevant suites include `WorkflowDAOTest` **17/17**, `WorkflowEngineE2ETest` **5/5**, and `WorkflowHistoryPageTest` **1/1**. Environment: API 28 x86 with ARMv7 translation, not native physical ARMv7/API 27.
- Release artifact `16802086525`, `RikkaHub-3.3.0-ARMv7a-release`, 15,337,209 bytes, archive SHA-256 `69179c0e1f8c00a4302036bd9d9d6dce39f84ad45ba555f1256d3603b4a522ae`. Workflow steps for Release APK creation, actual ARMv7 ELF validation, optimized APK verification, permanent signature/certificate verification, artifact upload, and temporary signing cleanup all completed SUCCESS.
- This is the latest CI-verified Release candidate and supersedes #507 for the next physical acceptance attempt. It does not transfer prior physical-device evidence to this source commit.

**R5 five-unit remeasurement — equal weights**
1. AgentLoop multi-step/streaming execution lifecycle: **75%** — `AgentLoopTest` 27/27 passed on #509.
2. Permission, tool approval, pause/resume consistency across execution surfaces: **75%** — fail-closed AgentLoop approval dispatch, approval-aware wrappers for Clipboard write, Calendar create, and Workspace shell, plus existing remote MCP approval enforcement are present; focused AgentLoop and Clipboard regression suites passed. Direct tests do not exhaustively exercise every surface, so full surface integration remains separate below.
3. Cancellation and retry/error lifecycle: **75%** — AgentLoop cancellation/retry regression coverage passed; started external tool cancellation is represented conservatively as `outcome_unknown`, with `ConversationMessagesTest` 12/12 passed.
4. State persistence and recovery/resumption: **75%** — existing session persistence/recovery regression evidence remains; this run adds no claim of physical runtime acceptance.
5. Execution-surface integration (ChatToolFactory, Skills, Workspace, local tools, Phone Use): **50%** — source integrations and focused suites exist, but no single E2E suite proves every surface and combination together. Phone Use remains API 30+ and is not available at minimum API 27.

- R5 = (75 + 75 + 75 + 75 + 50) / 5 = **70%** (previous 65%).
- R1 **65%** | R2 **75%** | R3 **70%** | R4 **65%** | R5 **70%** | R6 **50%** | R7 **50%** | R8 **72.22%**.
- Overall index = (65 + 75 + 70 + 65 + 70 + 50 + 50 + 72.22) / 8 = **64.65%** (previous 64.03%). Only the R5 permission/approval unit changed from 50% to 75%; R1–R4 and R6–R8 are carried forward, not re-audited.
- No workstream is DONE/CLOSED. The five formal CLOSED / LOCKED groups remain unchanged.

**Physical device validation and APK disposition**
- Release #509 is the current signed source-matched candidate for non-destructive install-over validation on Samsung Galaxy J7 Prime, Android 8.1/API 27. Classification: **WAJIB DIPASANG**.
- Minimal device check: install over the existing app without clearing data or uninstalling; confirm package update/install success, app startup, existing conversation/data presence, then verify Workflow History/Result UI and basic approval prompt/decision behavior. Do not enable real external side-effect tools until their device behavior is observed. No clear-data/reset/clean-install step is authorized or required.
- API 28 x86 + ARMv7 translation instrumentation does not substitute for this physical API 27 check. Do not ask Papah to build, compile, or run heavy tests on the phone/Termux.

**Next priority candidates (planning only; no new scope added)**
- R6 generic fallback: define shared fallback eligibility and a strict pre-output boundary; preserve partial-stream/message semantics and attribute usage to the provider actually selected. Do not infer model equivalence from matching IDs or reuse same-provider retry as cross-provider fallback.
- R7 A2A and tool-name collision: establish whether A2A protocol support belongs in current scope; separately design deterministic collision-safe tool identifiers while preserving persisted tool-call compatibility. MCP OAuth stays CLOSED / LOCKED.
- R4 local search: trace local conversation search from query/index state through result ordering, UI selection/navigation and data consistency; keep it distinct from external web search and citation handling.

**Documentation disposition**
- This entry records evidence from Run #509 only. No source, tests, workflow configuration, signing, secrets, package identity, or CLOSED / LOCKED acceptance groups changed.
- The R1–R8 values are evidence progress, not product readiness. R5 remains IN PROGRESS.


## 2026-12-15 — R6 generic cross-provider fallback verified (Builds #510, #513, #514)

**Source and CI evidence**
- Official branch: `armv7/mainline`; source/test HEAD: `a4bdcc37b3f713994e9a01b570e537bdc8a7c870`.
- R6 implementation chain: Commit 1 `5b00548b4477c578f77023c5163c0a0955b92257` (fallback schema and eligibility); Commit 2A final source `6d5af0713ab0a1d5694dca54b5e29ee812d77e19` (AgentLoop routing); Commit 2B `a4bdcc37b3f713994e9a01b570e537bdc8a7c870` (app candidate wiring, model-aware request preparation and usage attribution).
- Build #510 validated Commit 1. Run #513 validated Commit 2A; CHIEF reports focused unit tests passed in 2m43s and all compilation variants passed. Run #514 validated Commit 2B: [workflow #514 / 49462837383](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49462837383) completed SUCCESS (11m57s, two artifacts).
- Diagnostics artifact `16842584576` (`armv7a-unit-test-diagnostics`) was downloaded and parsed directly. It contains 235 XML suites, **1,533 tests, 0 failures, 0 errors, 2 skipped**. Focused R6 suites: `ModelFallbackTest` **4/4**, `ProviderHttpExceptionTest` **6/6**, `AgentLoopTest` **30/30**, `ChatFallbackRoutingTest` **2/2**, `UsageRecorderTest` **5/5**; all focused suites have zero failures/errors/skips.
- Release artifact `16844496047`, `RikkaHub-3.3.0-ARMv7a-release`, 15,338,444 bytes, archive SHA-256 `7d0d4380c9c92529001619004a5ad74ee636fdfe9ae192dacebfc1b9616c3369`. The workflow completed its Release gate. Run #514 instrumentation/Release evidence does not constitute native physical ARMv7/API 27 runtime acceptance.

**R6 five-unit remeasurement — equal weights**
1. Provider/model resolution: **75%** — explicit ordered fallback references are resolved against configured enabled providers/models, primary is excluded, duplicates and invalid candidates are filtered, and the candidate chain is exercised by #514 regression tests. Broader direct-call-site inventory remains incomplete.
2. Capability/modality: **75%** — active candidate model and provider setting are forwarded into request preparation; existing model/adapter modality preflight remains in place and the complete app module compiles/tests on #514. Full capability coverage across every direct provider callsite remains unproven.
3. Request-mode/endpoint routing: **75%** — AgentLoop supplies the active candidate model to the model-aware hook; ChatRequestFactory builds the step with that model and candidate provider setting, including modality validation, provider input capabilities and request parameters. Endpoint-specific compatibility across every adapter/custom endpoint is not exhaustively verified.
4. Cross-provider fallback policy: **75%** — primary-first ordered routing, transient eligibility, 429/5xx/IOException handling, cancellation/non-transient stop, pre-output/tool side-effect boundary and candidate exhaustion are implemented and covered by #510/#513/#514 CI tests. No fallback is claimed after visible output or side-effect start.
5. Usage attribution: **75%** — candidate providers are wrapped with their own ProviderSetting and Model context; #514 tests verify usage attribution records the fallback provider/model. Embedding usage and every non-chat/direct provider callsite are not covered by this text-generation fallback acceptance.

- R6 = (75 + 75 + 75 + 75 + 75) / 5 = **75%** (baseline **50%**).
- R1 **65%** | R2 **75%** | R3 **70%** | R4 **65%** | R5 **70%** | R6 **75%** | R7 **50%** | R8 **72.22%**.
- Overall index = (65 + 75 + 70 + 65 + 70 + 75 + 50 + 72.22) / 8 = **67.78%** (baseline **64.65%**). Only R6 changed; R1–R5, R7 and R8 are carried forward, not re-audited in this checkpoint.
- R6 remains **IN PROGRESS**, not DONE/CLOSED. Remaining boundaries include full direct-call-site inventory, endpoint/custom endpoint compatibility, embedding usage attribution, and device-specific acceptance where applicable. The five formal CLOSED / LOCKED groups remain unchanged.
- APK classification for this documentation-only reconciliation: **TIDAK PERLU DIPASANG**. TIDAK ADA APK YANG PERLU DIPASANG.


## 2026-12-15 — R7 MCP collision-safe naming dan A2A client direkonsiliasi (Build #518)

**Repository dan source**
- Branch resmi: `armv7/mainline`.
- Source/test HEAD yang diverifikasi: `565795f0384fe0f48d9e9c4eedb506971b46ce85`.
- R7 source chain: `811c1f1585e7fb5813328e75082ce1b901ec5338` (collision-safe MCP naming); `4f5b2ce2cfe726c491299c60f760068b810f10a1` (A2A JSON-RPC client/tool adapter/contracts); `54cd8a48ff2dcf84a05a2696b9eb9b99243e5a92` (first test-harness repair, subsequently corrected); `565795f0384fe0f48d9e9c4eedb506971b46ce85` (final test compilation repair).
- Final repair parent is exactly `54cd8a48ff2dcf84a05a2696b9eb9b99243e5a92`; its diff changes only `A2aClientTest.kt` and `A2aToolAdapterTest.kt`.

**CI and artifact evidence**
- Run [#515 / 49465674929](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49465674929) succeeded for collision-safe MCP naming. Diagnostics artifact `16845445688` (736,378 bytes; SHA-256 `1f0238f005ed869e7fa1ffb8991fed04280e53ff2d8203129d3c1aee4c8801c7`) confirms `McpToolNamingTest` **2/2** and `AgentLoopTest` **31/31**, zero failures/errors/skips.
- Run [#516 / 49469300484](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49469300484) exposed three A2A timeout test failures caused by mixing virtual-time `runTest` with real-thread OkHttp callbacks. Run #517 then exposed unresolved `runTest` references after a partial conversion. Both failures were corrected in the final test-only commit above; neither is treated as a passing acceptance run.
- Run [#518 / 49471988485](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49471988485) succeeded in 9m09s. Diagnostics artifact `16847542727` (`armv7a-unit-test-diagnostics`, 736,653 bytes; SHA-256 `840da57755f98c6820dc936809901175eedd1968db8b775203629171ffdfaef9`) confirms:
  - `McpToolNamingTest`: **2/2**, 0 failures/errors/skips.
  - `AgentLoopTest`: **31/31**, 0 failures/errors/skips.
  - `A2aClientTest`: **6/6**, 0 failures/errors/skips.
  - `A2aToolAdapterTest`: **1/1**, 0 failures/errors/skips.
- Run #518 job `build-armv7a` succeeded. Release artifact `16846594455`, 15,343,150 bytes, archive digest `sha256:6a6364c0f05abee8116e8aa718046a0033d1186be31719e22b2c6ddcc55f193b`. Release assembly, ELF validation, optimized APK verification, permanent signature/certificate verification, upload, and temporary signing cleanup succeeded. Instrumentation was **SKIPPED**; this run is not native physical ARMv7/API 27 evidence.

**R7 five-unit remeasurement — equal weights**
1. MCP schema, transport, session lifecycle, endpoint policy: **75%** — existing implementation and regression suites remain; Run #518 Release/unit-test job green. This does not reopen or rescore MCP OAuth.
2. MCP tool discovery, schema handling, trust/approval: **75%** — remote tools remain disabled pending approval; `McpToolNamingTest` and AgentLoop legacy alias coverage pass. New public names are deterministic and preserve lookup of persisted legacy names.
3. MCP authorization/policy outside the locked OAuth group: **50%** — endpoint/network policy exists, but the full authorization policy surface is not accepted. MCP OAuth is excluded and remains CLOSED / LOCKED.
4. A2A protocol implementation: **75%** — `A2aClientTest` 6/6 and `A2aToolAdapterTest` 1/1 pass, covering Agent Card discovery/validation, JSON-RPC task/result and error paths, bounded timeout, caller cancellation, adapter output, and stable tool naming. SSE streaming/session interoperability and full multi-agent integration remain unverified.
5. Collision resolution for MCP tool names across servers: **75%** — UUID-scoped server identity plus deterministic remote-name hash, dispatch ownership, collision behavior and legacy-name lookup are implemented and tested. Full runtime acceptance with multiple live MCP servers/provider combinations remains unverified.

- R7 = (75 + 75 + 50 + 75 + 75) / 5 = **70%**, from baseline **50%**.
- R1 **65%** | R2 **75%** | R3 **70%** | R4 **65%** | R5 **70%** | R6 **75%** | R7 **70%** | R8 **72.22%**.
- Overall index = (65 + 75 + 70 + 65 + 70 + 75 + 70 + 72.22) / 8 = **70.28%**, from **67.78%**. Only R7 was remeasured; R1–R6 and R8 are carried forward, not re-audited in this checkpoint.
- R7 remains **IN PROGRESS**, not DONE/CLOSED. SSE streaming and full multi-agent integration remain unverified. MCP OAuth and the other four formal CLOSED / LOCKED groups remain untouched.
- APK classification for this documentation-only reconciliation: **TIDAK PERLU DIPASANG**. TIDAK ADA APK YANG PERLU DIPASANG.

## 2026-12-15 — R4 local search dan citation integration evidence (Run #521)

- Branch `armv7/mainline`; source/test HEAD `e31cd1d5712b7ddb56b8f6088323f45a6718ef4f`; Run [#521 / 49478869796](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49478869796) **SUCCESS** dalam 11m20s. Job `build-armv7a` menyelesaikan 63 langkah sukses.
- Diagnostics artifact `16851585322` (`armv7a-unit-test-diagnostics`, 743,460 bytes; SHA-256 `d08c8a945409a8869fe18675ef19aacee569d6c52e6b596d8db692ee4a0d9356`) diperiksa dari seluruh XML: **239 suite, 1,545 tests, 0 failures, 0 errors, 2 skipped**.
- Suite R4 yang diperiksa: `SearchFlowIntegrationTest` **2/2**; `ConversationRepositoryRoomTest` 2/2; `SearchToolsTest` 2/2; `ExternalWebSearchTest` 5/5; `MultiSearchEngineTest` 4/4; `CustomJsSearchServiceTest` 5/5; `SearchServiceHttpPolicyTest` 1/1; `DoubaoSearchServiceTest` 2/2; `ExaSearchServiceTest` 9/9. Semua suite tersebut tanpa failure/error/skip.
- `SearchFlowIntegrationTest` dijalankan sebagai JVM/Robolectric dengan SDK target **27**, bukan Android emulator instrumentation. Tes local search memakai Room in-memory dan recording fake `ConversationMessageIndexer`: lifecycle insert/update/delete, title LIKE escaping, assistant scope, message IDs, dan navigation target terverifikasi; produksi SQLite FTS/MessageFtsManager tidak menjadi indexer tes tersebut. Tes external search memakai OkHttp interceptor fixture, menjalankan SearchService dan `search_web` nyata ke fixture response, lalu citation resolver memverifikasi URL HTTPS dan menolak scheme `javascript:`. Callback Compose aktual dan live provider provenance belum dibuktikan.
- Run #521 instrumentation API 28 x86 + ARMv7 translation **SKIPPED**; tidak ada bukti emulator API 28 atau perangkat fisik dari run ini. Robolectric SDK 27 adalah JVM simulation, bukan runtime native Android API 27/ARMv7.
- Lima unit R4 (bobot sama): local conversation search **75%**; external provider search/failure isolation **75%**; multi-provider aggregation/dedupe/ranking **75%**; citation creation/export **75%**; citation tap/navigation/provenance **75%**. R4 = **75%**, naik dari **65%**. Nilai 75% membatasi klaim pada integrasi dan tes otomatis remote yang lulus; belum 100% karena production FTS dan UI callback/provenance live belum dibuktikan.
- Indeks terbaru: R1 **65%** | R2 **75%** | R3 **70%** | R4 **75%** | R5 **70%** | R6 **75%** | R7 **70%** | R8 **72.22%**. Overall = (65 + 75 + 70 + 75 + 70 + 75 + 70 + 72.22) / 8 = **71.53%**, dari **70.28%**. Hanya R4 diukur ulang; R1–R3 dan R5–R8 dibawa dari baseline terakhir, tidak diaudit ulang.
- Run #521 Release artifact `16851976536`, 15,344,417 bytes, SHA-256 arsip `7d0a1a0b6a4a56d75ce978de89018b28663d9a405e4b47b918cd115ce61247d7`. Release assembly, ELF, optimized APK, signature/certificate, upload dan cleanup sukses. Instrumentation tetap skipped.
- R4 tetap **IN PROGRESS**; tidak ada workstream dinyatakan DONE/CLOSED. Lima kelompok formal CLOSED / LOCKED tidak disentuh.
- APK classification untuk rekonsiliasi R4: **TIDAK PERLU DIPASANG**; TIDAK ADA APK YANG PERLU DIPASANG. Bukti R4 yang baru adalah JVM/Robolectric dan tidak memerlukan pemasangan.

## 2026-12-15 — R5 cross-execution-surface integration evidence (Run #525)

- Branch `armv7/mainline`; source/test HEAD `2660cca78777e2c67df767c15ccd1a814cc59459`; Run [#525 / 49483863006](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/49483863006). Unit-test gate **SUCCESS**. Run's Release build gates were still executing when this checkpoint was recorded; do not infer full workflow success from the unit-test step alone.
- Diagnostics artifact `16853720575` (`armv7a-unit-test-diagnostics`, 740,675 bytes; SHA-256 `c10aa506d3542e80ad6cca7185b40d78c6c1f697153f1284fd97631281cecf54`) diperiksa dari XML: **240 suite, 1,548 tests, 0 failures, 0 errors, 2 skipped**.
- `ExecutionSurfaceIntegrationTest` **3/3**: Chat AgentLoop fail-closed approval → approved tool execution → ConversationSession persistence; WorkflowEngine approval gate → DAO-authorized tool execution → persisted workflow result; Chat cancellation propagation + partial-session persistence; Workflow cancellation propagation + startup recovery `outcomeUnknown` + blind-retry rejection. Focused suites: `AgentLoopTest` 31/31, `ConversationSessionTest` 26/26, `WorkflowGoalPlannerTest` 4/4, `WorkflowContractsTest` 11/11, `SkillsToolsTest` 2/2, `PhoneUseToolTest` 15/15. All listed suites have zero failures/errors/skips.
- Source audit: Chat requests obtain tools from `ChatToolFactory.createTools` and execute through `ChatService → ChatRequestFactory → AgentLoop`; Workflow planner/registry obtain the same tool definitions from `ChatToolFactory`, then execute through the durable `WorkflowOrchestrator` and attempt-scoped `executeWorkflowToolWithApproval` DAO authorization. Workflow is not literally an AgentLoop invocation; it retains its own durable state machine while enforcing the same tool approval contract. `UsageRecorder` wrapping and assistant/conversation attribution were verified in Chat and Workflow provider paths by source inspection; the new cross-surface tests do not assert persisted usage rows.
- `RouteActivity`/conversation deep links route to Chat; the inspected quick-action activity opens camera, translator, or media-creation flows and does not directly execute an agent. No independent quick-action AgentLoop bypass was found.
- Instrumentation API 28 x86 + ARMv7 translation **SKIPPED**. These new integration tests are JVM/Robolectric, not emulator or native physical-device tests. Phone Use tests use a fake controller; API 30+ accessibility runtime and physical device acceptance remain unverified.
- Five equal-weight R5 units: AgentLoop multi-step/streaming **75%**; permission/tool approval/pause-resume across surfaces **75%**; cancellation/retry/error lifecycle **75%**; state persistence/recovery/resumption **75%**; ChatToolFactory/Skills/Workspace/local tools/Phone Use integration **75%**. R5 = **75%**, up from **70%**. The 75% ceiling reflects passing automated integration evidence without full device/API30+ acceptance or usage-row end-to-end assertions.
- Current index: R1 **65%** | R2 **75%** | R3 **70%** | R4 **75%** | R5 **75%** | R6 **75%** | R7 **70%** | R8 **72.22%**. Overall = (65 + 75 + 70 + 75 + 75 + 75 + 70 + 72.22) / 8 = **72.15%**, from **71.53%**. Only R5 was remeasured; other workstreams are carried forward, not re-audited.
- R5 remains **IN PROGRESS**; no acceptance workstream was closed. Five formal CLOSED / LOCKED groups were not touched.
- APK classification: **TIDAK PERLU DIPASANG**; TIDAK ADA APK YANG PERLU DIPASANG. The R5 changes are tests only; no production runtime code or device configuration changed.


## 2026-12-18 — R1 physical API 27 acceptance reconciliation (Build #531)

**Source and repository evidence**
- Official branch: `armv7/mainline`; source/test commit: `9f9b8aef9d3a66aff76a739290760bcc24e9b248`.
- Run [#531 / 50224475572](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50224475572) completed SUCCESS. Job `build-armv7a` succeeded, including Debug unit tests, Android API 28 emulator smoke gate, Release assembly, ARMv7 ELF validation, optimized APK validation, permanent signing-certificate verification, artifact upload, and signing cleanup.
- The instrumentation log reports `INSTRUMENTATION_GATE_PASS: routeActivityLaunchesAndDrawsFirstFrame; testcases=75; failures=0; errors=0`. The smoke gate checks API level 28 and requires emulator acceleration. This is API 28 x86 with ARMv7 translation, not native API 27 evidence.
- Release artifact `17195661239`, `RikkaHub-3.3.0-ARMv7a-release`, 15,344,701 bytes; archive SHA-256 `c3bb8c9eb90799410a0bde0d3a9bf86885c8a27f947cb31e27fad9b9182c4855`; expiry 2026-12-21 04:40 UTC.

**Physical device evidence supplied by CHIEF 😎**
- Samsung Galaxy J7 Prime `SM-G610F`, Android 8.1.0 / SDK 27; About page reports RikkaHub `3.3.0 / 199`.
- Install-over was reported successful. New Chat renders normally and `moonshotai/kimi-k3.1-pro` returns a streamed response; screenshot shows 54.8 tok/s. The About and New Chat screenshots are retained as user-supplied physical evidence.
- The physical app run establishes application runtime on the target ARMv7/API 27 device. It does not independently prove every packaged native extension was loaded, nor does the screenshot establish preservation of pre-existing conversation data.

**R1 five-unit remeasurement — equal weights**
1. Target identity/config: **75%** — package/minSdk/ABI Release configuration and #531 checks remain validated.
2. Release packaging/signing/artifact: **75%** — #531 optimized Release and permanent certificate checks passed.
3. Native ELF/ARMv7 validation: **75%** — the 13-library ARMv7 ELF validation step passed in #531.
4. Runtime native API 27/ARMv7: **75%** — target device launched the app and completed provider streaming; native extension-specific runtime coverage remains incomplete.
5. Install-over/startup/data preservation: **75%** — install-over and startup succeeded; explicit comparison of pre-existing data was not supplied.

- R1 = (75 + 75 + 75 + 75 + 75) / 5 = **75%**, previously **65%**.
- Current carried-forward values: R1 **75%** | R2 **75%** | R3 **70%** | R4 **75%** | R5 **75%** | R6 **75%** | R7 **70%** | R8 **72.22%**.
- Overall index = (75 + 75 + 70 + 75 + 75 + 75 + 70 + 72.22) / 8 = **73.40%**, previously **72.15%**. Only R1 is remeasured in this entry; R2–R8 are carried forward, not re-audited. No workstream is DONE/CLOSED; the five formal CLOSED / LOCKED groups remain untouched.
- APK classification: **TIDAK PERLU DIPASANG**. Build #531 is already the device-tested source-matched release. **TIDAK ADA APK YANG PERLU DIPASANG.**

**R7/R8 follow-up boundary**
- Commit `56b0c7b3fa8baac1eab68caf730fc7c1c48b64c8` restores A2A SSE/JSON-RPC response-ID checks, fail-closed MCP alias lookup, and Workflow R5 registry uniqueness protection, with regression tests restored/added. The commit's CI result is not yet available at the time of this entry; R7/R8 scores are therefore unchanged until tests run and pass.


## 2026-12-18 — Run #532 R7/R8 regression restoration and Wave 2 evidence review

**Repository and CI**
- Official branch: `armv7/mainline`; source/test commit: `56b0c7b3fa8baac1eab68caf730fc7c1c48b64c8`; documentation parent before this entry: `a97e115c2125ad5f26f97ca10813d1f09fda2052`.
- Workflow [#532 / 50235061731](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50235061731) completed **SUCCESS** in 13m46s; job `build-armv7a` completed successfully, including Debug unit tests, Android API 28 KVM instrumentation, Release assembly, ARMv7 ELF validation, optimized APK validation, permanent signing-certificate verification, artifact upload and signing cleanup.
- Diagnostics artifact `17198594996`, archive SHA-256 `f1b79b33980805ebf57898d7e63f8587378bd2b70ad4bd22bb8506de5976e198`, was downloaded and parsed. Across 241 XML suites: **1,627 tests, 0 failures, 0 errors, 2 skipped**. Skips are one `PdfCorpusTest` and one `DeepSeekImporterTest`.
- Android instrumentation XML: **75/75 passed**, 0 failures/errors/skips on API 28 x86 with ARMv7 translation (not native physical API 27). `KnowledgeGlobalRevisionTest` **9/9**, `WorkflowEngineE2ETest` **5/5**, and `WorkflowDAOTest` **17/17** passed.
- Focused JVM suites: `KnowledgeChunkingTest` 3/3; `KnowledgeEmbeddingMathTest` 4/4; `KnowledgeContextPromptTest` 6/6; `KnowledgeScopeKeyTest` 5/5; `KnowledgeIndexRevisionTest` 8/8; `KnowledgeWorkspaceLifecycleTest` 10/10; `ModelFallbackTest` 4/4; `ProviderHttpExceptionTest` 6/6; `AgentLoopTest` 32/32; `ChatFallbackRoutingTest` 2/2; `UsageRecorderTest` 5/5; `A2aClientTest` 8/8; `A2aToolAdapterTest` 1/1; `McpToolNamingTest` 2/2; `McpToolSchemaTest` 8/8; `WorkflowContractsTest` 11/11; `WorkflowGoalPlannerTest` 4/4; and `ExecutionSurfaceIntegrationTest` 4/4. All listed suites passed without failures/errors/skips.
- Release artifact `17199488123`, `RikkaHub-3.3.0-ARMv7a-release`, archive size 15,344,584 bytes, SHA-256 `b05cac324dee48bc5654bf1638a2afb4c69d8d49956aa464f12f5d2bbb3123ea`, expiry 2026-12-21 06:02 UTC. Release/ELF/optimized APK/signature checks succeeded.

**Physical device evidence supplied by CHIEF 😎**
- Samsung Galaxy J7 Prime SM-G610F, Android 8.1/API 27: install-over of #532 completed without uninstall or clear-data; app opened normally.
- A real MCP tool invocation was observed on device using `nvidia/nemotron-3.5-super-vl-120b-a12b`; the tool completed and the resulting image rendered in the chat UI. This is physical MCP execution evidence, not merely a source or mocked-test claim.
- The report does not include a before/after comparison of an existing conversation/database record. Therefore install-over/startup is confirmed, but explicit preservation of pre-existing user data is **NOT VERIFIED**.

**R1/R7/R8 remeasurement — equal-weight units**
- **R1 remains 75%**. Its five units remain 75% each: identity/config, Release/signing, ELF validation, API 27 runtime, and install-over/startup/data preservation. The new install-over evidence confirms update/startup but does not prove pre-existing data survived or that every native extension was exercised; no unit is raised to 100%.
- **R7 remains 70%**: MCP schema/transport/session 75%; MCP discovery/schema/trust/approval 75%; non-OAuth authorization policy 50%; A2A protocol implementation 75%; cross-server collision resolution 75%. Run #532 restores/tests SSE streaming and JSON-RPC response-ID validation; the physical MCP invocation proves a real device execution path. Full multi-agent interoperability and complete non-OAuth authorization policy acceptance remain open. MCP OAuth remains CLOSED / LOCKED and was not reopened.
- **R8 remains 72.22%**: eight units at 75% and existing-workstream integration at 50%. Run #532 confirms WorkflowEngineE2ETest 5/5 and WorkflowDAOTest 17/17 on API 28 instrumentation, but the tests use deterministic handlers; they do not establish live Workflow Engine execution across real R3–R7 integrations or physical API 27 workflow acceptance.
- Carried-forward scores: **R1 75% | R2 75% | R3 70% | R4 75% | R5 75% | R6 75% | R7 70% | R8 72.22%**. Overall index = **73.40%**, unchanged from the #531 checkpoint because the newly verified evidence strengthens existing 75% units but does not satisfy their remaining acceptance boundaries. No workstream is DONE/CLOSED; five formal CLOSED / LOCKED groups remain unchanged.

**Wave 2 source review — no duplicate implementation pushed**
- Source at #532 already contains Knowledge chunking (1,200-character target with 160-character overlap and 2,000-chunk cap), embedding batch handling, guarded lexical FTS + semantic retrieval with rank fusion, and bounded/provenance-aware untrusted context injection. The signatures and current call paths were read before deciding whether a patch was needed. #532 passes the focused Knowledge JVM suites and the API 28 KnowledgeGlobalRevision instrumentation suite.
- Source at #532 already contains ordered model fallback candidate resolution and Chat AgentLoop fallback gated to eligible transient errors before visible output/tool side effects, with candidate-specific provider/model and usage wrapping. #532 passes the focused fallback, AgentLoop, provider-error and usage tests.
- No additional source patch was justified by the inspected acceptance gaps: R3 ingestion-to-embedding full-pipeline coverage and R6 non-chat/direct-callsite routing/embedding-usage attribution remain incomplete. The existing implementations were not duplicated or broadened into an unsafe global router. No Run #533 was triggered because no source/test change was made for it to validate.
- APK classification: **TIDAK PERLU DIPASANG** for this evidence/documentation checkpoint; #532 has already been installed and exercised by CHIEF 😎. **TIDAK ADA APK YANG PERLU DIPASANG.**


## 2026-12-18 — Run #535: R7 non-OAuth transport header validation

- Source/test HEAD: `7300c9cd2f20059afbd65704e6ec32acfe9d5919`; workflow [#535 / 50241997697](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50241997697). Diagnostics artifact `17202024003`, 862,980 bytes, SHA-256 `ea3ab33b8810358b6fc2925bfe5ccb8d164286c33134af2dd3a9a8a43fed2bbc`.
- XML audit: 241 XML files; **1,629 unit tests, 0 failures, 0 errors, 2 skipped**. `McpToolSchemaTest` **10/10** and `McpEndpointSecurityTest` **4/4** passed. The two new tests verify configured non-OAuth headers are applied to the MCP request builder and invalid CRLF header values are rejected.
- API 28 KVM instrumentation XML: **75/75 passed**, 0 failures/errors/skips. This includes WorkflowEngineE2ETest 5/5; the MCP header assertions are JVM unit tests, not API 28 instrumentation tests.
- R7 non-OAuth authorization/policy unit increases from **50% to 75%**: static credential/header resolution is exercised at the same request-builder helper used by transport, including invalid-header rejection. This does not prove live remote-server interoperability, credential rotation, or every authorization policy branch. MCP OAuth remains CLOSED / LOCKED and untouched.
- R7 five equal-weight units: MCP schema/transport/session/endpoint 75%; discovery/schema/trust/approval 75%; non-OAuth authorization/policy **75%**; A2A protocol 75%; cross-server collision-safe naming 75%. R7 = **75%**, previously 70%.
- Carried-forward scores: R1 **75%** | R2 **75%** | R3 **70%** | R4 **75%** | R5 **75%** | R6 **75%** | R7 **75%** | R8 **72.22%**. Overall index = (75 + 75 + 70 + 75 + 75 + 75 + 75 + 72.22) / 8 = **74.03%**, previously 73.40%. Only R7 is remeasured; other scores are carried forward.
- Run #535 had completed unit tests, instrumentation and diagnostics upload at this checkpoint; the workflow overall/Release gate was still **IN PROGRESS**, so no full Release success is claimed here.
- Five formal CLOSED / LOCKED groups remain unchanged. APK classification: **TIDAK PERLU DIPASANG** for this test-only R7 change; **TIDAK ADA APK YANG PERLU DIPASANG**.


## 2026-12-18 — Run #536: R6 ConversationMetaGenerator fallback dan usage attribution

- Source/test commit: `f06ccba60e568a74b20b7f64a610cd415f72e575`; workflow [#536 / 50244527351](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50244527351) completed **SUCCESS**. Job `build-armv7a` succeeded.
- Diagnostics artifact `17203928153` (`armv7a-unit-test-diagnostics`) diunduh dan XML diperiksa: 241 XML suites, **1,631 tests, 0 failures, 0 errors, 2 skipped**. `ChatFallbackRoutingTest` **4/4**; kedua tes baru untuk urutan retry transient dan tidak fallback pada HTTP 401 lulus. `UsageRecorderTest` **5/5**, termasuk atribusi usage ke provider/model kandidat fallback yang sukses. `ModelFallbackTest` **4/4**.
- API 28 KVM instrumentation XML: **75/75 passed**, 0 failures/errors/skips. Ini emulator API 28 x86 dengan ARMv7 translation, bukan native ARMv7 fisik/API 27. Release artifact `17204575938` tersedia; workflow SUCCESS mencakup Release gate.
- R6 lima unit berbobot sama: provider/model resolution & capability 75%; routing/callsite coverage 75%; fallback chain & transient policy **100%** untuk cakupan terukur (resolver order, primary→candidate retry, HTTP 401 fail-fast, dan metadata generation usage attribution); usage accounting 75%; multimodal/control-plane integration 75%. R6 = **80%**, naik dari 75%. Batas: ini tidak membuktikan live provider interoperability atau usage dari embedding API, dan tidak menutup seluruh direct callsites.
- Carried-forward scores: R1 **75%** | R2 **75%** | R3 **70%** | R4 **75%** | R5 **75%** | R6 **80%** | R7 **75%** | R8 **72.22%**. Overall = (75 + 75 + 70 + 75 + 75 + 80 + 75 + 72.22) / 8 = **74.65%**, dari **74.03%**. Hanya R6 diukur ulang; tujuh skor lain dibawa dari checkpoint #535.
- Five formal CLOSED / LOCKED groups remain unchanged. APK classification: **TIDAK PERLU DIPASANG** untuk rekonsiliasi R6 ini; **TIDAK ADA APK YANG PERLU DIPASANG**.


## 2026-12-18 — Run #537: R3 ingestion-to-RAG integration evidence

- Branch `armv7/mainline`; source/test commit `9267aa740d7c71a88d23526465976f9c963fafe0`. Run [#537 / 50305312940](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50305312940) completed **SUCCESS**; diagnostics artifact `17230532678`.
- Diagnostics XML: **241 XML files, 1,632 tests, 0 failures, 0 errors, 2 skipped**. API 28 KVM instrumentation `KnowledgeGlobalRevisionTest` **10/10**, including `ingestionEmbeddingFtsHybridRrfAndContextProvenanceRunAsOnePipeline`. The entire workflow job completed successfully; Release artifact `17231853430` exists.
- The new integration test exercises extracted document text → chunking → injected fake batch embedder → Room indexed content/FTS → hybrid lexical/semantic RRF retrieval → provenance-aware untrusted context prompt. It proves the production shared indexing helper and database/retrieval path, not physical file parsing by `FilesManager` or live provider embedding.
- R3 five equal-weight units: ingestion/chunk/embedding **75%** (raised from 50% based on the integrated test); scope isolation **75%**; revision/reconciliation/lifecycle **75%**; lexical FTS retrieval **75%**; semantic/hybrid retrieval **75%**. R3 = **75%**, baseline 70%.
- Carried-forward scores: R1 **75%** | R2 **75%** | R3 **75%** | R4 **75%** | R5 **75%** | R6 **80%** | R7 **75%** | R8 **72.22%**. Overall = (75 + 75 + 75 + 75 + 75 + 80 + 75 + 72.22) / 8 = **75.28%**, from **74.65%**. Only R3 was remeasured; other seven scores are carried forward.
- Remaining R3 limits: physical document parser/FilesManager end-to-end, live embedding provider interoperability, and native physical ARMv7/API 27 validation. This does not close R3 or any other workstream.
- Docs-only reconciliation; no source, tests, signing or release configuration changed. APK: **TIDAK PERLU DIPASANG**; TIDAK ADA APK YANG PERLU DIPASANG.

## 2026-12-18 — R8 Micro-batch 4 ditutup: Run #538 dan indeks akhir R1–R8

**Repository dan source evidence**
- Repository: `mafadzanharitz-max/rikkahub`; branch `armv7/mainline`.
- Source/test HEAD: `46679eeb8412aa01571e220bdbc00459bfaf026d`; workflow [#538 / 50326562395](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50326562395) selesai **SUCCESS** (14m23s). Branch HEAD sebelum dokumentasi: `46679eeb8412aa01571e220bdbc00459bfaf026d`; working tree lokal tidak tersedia melalui GitHub API (**BELUM DIKETAHUI**).
- Keempat micro-batch CI terakhir terkonfirmasi: #535 R7, #536 R6, #537 R3, dan #538 R8 seluruhnya **SUCCESS**. Skor diperbarui hanya setelah diagnostics yang relevan diperiksa.

**Diagnostics Run #538 — artifact `17239739850`**
- ZIP diagnostics diunduh dan diperiksa: 241 file XML; **1.556 JVM unit tests, 0 failures, 0 errors, 2 skipped**.
- API 28 KVM instrumentation XML: **77/77 tests, 0 failures, 0 errors, 0 skipped**. `WorkflowEngineE2ETest` **6/6**, termasuk `productionProviderPlanningUsageScopedApprovalAndA2aAdapterPersistEndToEnd`.
- Test E2E menghubungkan production `ProviderWorkflowGoalPlanGenerator` + `UsageRecorder.wrap()`, `WorkflowOrchestrator` + `ScopedR5WorkflowStepHandlerRegistry.fromTools(tools, dao)`, production `A2aToolAdapter.createA2aTool()` dengan mock JSON-RPC HTTP server, approval gate, resume, dan persistensi Room. Seluruh instrumentation berjalan pada API 28 x86/KVM dengan ARMv7 translation; ini bukan native ARMv7 fisik/API 27.
- Job Release juga **SUCCESS**: unit tests, API 28 instrumentation, Release APK creation, ARMv7 ELF validation, optimized APK validation, permanent signature/certificate verification, artifact upload, dan temporary signing cleanup seluruhnya berhasil. Release artifact `17241701245`, ukuran arsip 15,344,810 byte, digest `sha256:d08932e092a6bd9f428807e6f0e6a0f21817fd56092956ea4035cd6421deebfd`. Diagnostics digest `sha256:49294f6563e98b5c72c334d01bedfac100cb07532b16c0a671f8fb442fd1ea24`.

**R8 remeasurement — sembilan unit berbobot sama**
- Goal decomposition: **75%**; step orchestration: **75%**; input/output contract: **75%**; condition/evaluation: **75%**; approval and control: **75%**; persistence and recovery: **75%**; side-effect safety: **75%**; existing-workstream integration: **75%**; result and history: **75%**.
- Unit 8 naik dari 50% ke 75% karena test menghubungkan provider planner/usage, registry tool R5 yang scoped, approval/resume, A2A adapter, dan persistensi melalui satu alur instrumentation. Nilai 75% tetap batas automated integration; mock provider dan mock HTTP A2A server bukan live interoperability.
- R8 = `(9 × 75%) / 9` = **75%**, sebelumnya **72.22%**. R8 tetap **IN PROGRESS**, bukan DONE/CLOSED.

**Perbandingan baseline sebelum Micro-batch #535–#538 dengan hasil akhir**
Baseline diambil dari checkpoint #532 (sebelum empat micro-batch ini); skor selain yang diuji ulang adalah carried-forward, bukan audit ulang.

| Workstream | Baseline #532 | Akhir setelah #538 | Perubahan |
|---|---:|---:|---:|
| R1 Android & ARMv7 | 75% | **75%** | 0 pp |
| R2 Database | 75% | **75%** | 0 pp |
| R3 Knowledge & RAG | 70% | **75%** | +5 pp |
| R4 Search | 75% | **75%** | 0 pp |
| R5 Agent Runtime | 75% | **75%** | 0 pp |
| R6 AI Control Plane | 75% | **80%** | +5 pp |
| R7 MCP & A2A | 70% | **75%** | +5 pp |
| R8 Workflow Engine | 72.22% | **75%** | +2.78 pp |
| **Indeks keseluruhan** | **73.40%** | **75.63%** | **+2.23 pp** |

Indeks akhir adalah rata-rata sederhana delapan jalur: `(75 + 75 + 75 + 75 + 75 + 80 + 75 + 75) / 8 = 75.625%`, dibulatkan menjadi **75.63%**. Pengukuran memakai bobot unit sama per workstream dan bobot delapan workstream sama. R1, R2, R4, dan R5 dibawa dari bukti terakhir; bukan klaim audit ulang.

**Batas acceptance yang masih terbuka**
- **R1:** native ARMv7 runtime dan install-over/preservasi data yang eksplisit pada source terbaru; bukti fisik yang ada tidak membuktikan seluruh native extension dan perbandingan data sebelum/sesudah.
- **R2:** cakupan migrasi, integritas, backup/restore dan portabilitas pada variasi database/perangkat yang lebih luas; API 28 translation bukan native API 27.
- **R3:** parser file fisik/FilesManager end-to-end dan embedding provider live; test #537 memakai extracted text dan fake batch embedder.
- **R4:** production FTS pada jalur local search, callback UI Compose aktual dan provenance provider live.
- **R5:** runtime Phone Use pada perangkat/API yang didukung dan pembuktian lebih lengkap untuk seluruh execution surfaces.
- **R6:** live provider interoperability, usage attribution untuk embedding, dan cakupan seluruh direct callsites.
- **R7:** live MCP/A2A interoperability lintas server/provider, SSE/session interoperability dan cabang authorization non-OAuth yang lebih luas. MCP OAuth tetap CLOSED/LOCKED dan tidak dibuka kembali.
- **R8:** integrasi live terhadap layanan/provider R3–R7 dan penerimaan workflow pada perangkat fisik API 27. Run #538 memakai provider fake dan mock A2A HTTP server; hasilnya membuktikan wiring produksi serta kontrak persistence/approval dalam test, bukan akses live.
- Tidak ada jalur yang dinyatakan DONE/CLOSED; lima kelompok formal CLOSED/LOCKED tetap tidak berubah.

**APK dan tindakan perangkat**
- Run #538 menghasilkan Release artifact tervalidasi CI, tetapi checkpoint ini adalah penutupan bukti otomatis dan rekonsiliasi dokumentasi; tidak ada alasan teknis untuk meminta instalasi baru.
- Klasifikasi: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. Tidak ada build/compile/tes berat atau tindakan Termux yang diminta dari HP Papah.

**Status checkpoint**
- Micro-batch 4 / R8 selesai pada tingkat automated integration yang dibuktikan Run #538.
- Delapan workstream tetap IN PROGRESS sampai sisa acceptance di atas dipenuhi. Tidak ada scope baru dan tidak ada CLOSED/LOCKED yang dibuka.
- Dokumentasi final dibuat terpisah dari source/test commit dengan pesan `docs: finalize R1-R8 acceptance checkpoint [skip ci]`.


## 2026-12-19 — Keputusan governance: MCP OAuth (#3) REOPENED

**Keputusan final CHIEF 😎 — Opsi B:** buka kembali hanya kelompok **MCP OAuth (#3)**. Perubahan ini adalah status governance/dokumentasi, bukan persetujuan teknis atas desain, pengujian, atau implementasi.

| Kelompok | Status setelah keputusan |
|---|---|
| SIWC authentication dan inference | **CLOSED / LOCKED** |
| SIWC refresh dan revocation | **CLOSED / LOCKED** |
| MCP OAuth | **REOPENED** — rencana pengujian menunggu persetujuan |
| RootFS recovery | **CLOSED / LOCKED** |
| Security/integrity audit yang telah diterima | **CLOSED / LOCKED** |

**Batas otorisasi:** sebelum CHIEF 😎 menyetujui rencana pengujian MCP OAuth, tidak boleh menjalankan pengujian, mengubah source code produksi, signing/keystore/secrets, workflow produksi, atau konfigurasi perangkat. Tidak ada kelompok lain yang dibuka, tidak ada scope workstream baru, dan status R1–R8 tidak berubah karena keputusan governance ini.

**Langkah berikutnya:** susun proposal pengujian MCP OAuth yang memuat tujuan, endpoint/fixture, threat cases, data/credential safety, cakupan API 27/ARMv7, validasi otomatis yang aman, risiko, dan kriteria berhenti. Proposal tersebut harus diajukan untuk persetujuan CHIEF 😎 sebelum tindakan apa pun.

## 2026-12-19 — Run #542: MCP OAuth (#3) tervalidasi dan dikunci kembali

- Repository: `mafadzanharitz-max/rikkahub`; branch `armv7/mainline`; source/test HEAD `2a41fbb46cc44819094fc4358238c6ea283fb602`. Workflow [#542 / 50430888138](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50430888138) selesai **SUCCESS** (12m25s). Commit ini hanya memperbaiki isolasi konteks aplikasi Robolectric pada test; tidak mengubah production source.
- Diagnostics artifact `17286377060`, 886,542 bytes, SHA-256 `66c1221f164919b5049e658c0d96ca499674c8cd4e7d3d335e4521272c7d0a29`; 246 XML files. Seluruh JVM XML berjumlah **1,572 tests, 0 failures, 0 errors, 2 skipped**.
- Task `:oauth:testDebugUnitTest`: **19/19 passed**, 0 failures/errors/skips. Task `:app:testGithubDebugUnitTest`: **779 tests, 0 failures, 0 errors, 1 skipped**. Di dalam kedua task terdapat **44/44 focused OAuth/MCP OAuth tests** yang lulus: attempt tracker 3/3, discovery 6/6, network policy 7/7, issuer validation 5/5, refresh coordinator 3/3, OAuth settings persistence 1/1, MCP OAuth HTTP contract 4/4, OAuth HTTP client 12/12, callback contract 2/2, dan loopback callback server 1/1.
- Task `:app:connectedGithubDebugAndroidTest`: **77/77 passed**, 0 failures/errors/skips pada emulator API 28 KVM (x86 dengan ARMv7 translation). Ini bukan native ARMv7 runtime atau perangkat fisik Android 8.1/API 27; validasi fisik API 27 tetap merupakan batas terpisah.
- Release artifact `17287045417`, 15,344,934 bytes, SHA-256 `182e24fa4c1bd18f3faa1cba7d0a70916b124136686e70f99e811f04af93b64d`. Job sukses mencakup Release APK, validasi ELF ARMv7, optimized APK, signature/certificate permanen, upload artefak, dan cleanup material signing sementara.
- **Keputusan audit:** MCP OAuth (#3) **TERVALIDASI & CLOSED / LOCKED**. SIWC authentication/inference, SIWC refresh/revocation, RootFS recovery, dan Security/integrity audit tetap CLOSED / LOCKED tanpa perubahan. Tidak ada dari lima kelompok formal yang terbuka.
- Hasil ini adalah penerimaan kelompok audit MCP OAuth, bukan penutupan workstream R7. Skor R1–R8 dan indeks keseluruhan **75.63%** tetap dibawa dari baseline terakhir; tidak ada kenaikan skor karena batch ini test-only dan tidak mengubah unit acceptance workstream.
- APK classification: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. Run menghasilkan Release artifact, tetapi tidak ada kebutuhan teknis instalasi untuk rekonsiliasi test-only ini.
- Target terbuka berikutnya berada pada acceptance R7, bukan kelompok audit formal: audit dan uji integrasi A2A SSE/session interoperability serta interoperabilitas multi-server. Kelompok audit terkunci tidak disentuh. Rencana eksekusi: (1) audit source dan callsite A2A/SSE/session/cancellation pada HEAD terbaru; (2) petakan kontrak protokol dan gap terhadap acceptance R7; (3) tambah deterministic loopback/mock-server tests untuk event ordering, reconnect/cancellation, response/task correlation, dan multi-server tool naming; (4) jalankan satu CI batch dan audit XML/log/artifact; (5) naikkan skor hanya jika unit acceptance terkait memenuhi ambang bukti. Tidak ada live external credential atau perangkat Papah yang diperlukan untuk batch awal; physical/API 27 acceptance tetap terpisah.


## 2026-12-19 — Run #551: R7 A2A SSE/session & multi-server acceptance

**Repository dan workflow**
- Repository: `mafadzanharitz-max/rikkahub`; branch resmi `armv7/mainline`.
- Source/test HEAD: `fd6a50d2e1b174db234a7e632d702b2844f4577b`. Run [#551 / 50449944605](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50449944605) selesai **SUCCESS**; job `build-armv7a` seluruh 33 langkah selesai sukses.
- Diagnostics artifact `17294736197`, 882,845 bytes, SHA-256 `937edab852fcd282be5a8ecfd04e13567b8530c595a80606131a8e0af0adfb33`; ZIP diperiksa: 247 XML files, **1,577 JVM tests, 0 failures, 0 errors, 2 skipped** (1,575 passed, 2 skipped). Perincian task: `:app:testGithubDebugUnitTest` 784 tests (783 passed, 1 skipped); `:oauth:testDebugUnitTest` 19/19 passed. Angka 1,577 adalah agregat seluruh modul/task JVM pada workflow, bukan jumlah test milik modul `:app` saja.
- Fokus A2A pada XML: `A2aClientTest` 8/8; `A2aSseSessionInteropTest` 4/4; `A2aMultiServerInteropTest` 1/1; `A2aToolAdapterTest` 1/1. Total suite A2A terfokus **14/14**, tanpa failure/error/skip. `McpToolNamingTest` juga 2/2.
- `:app:connectedGithubDebugAndroidTest`: **77/77 passed**, 0 failures/errors/skips pada emulator API 28 KVM x86 dengan ARMv7 translation. Ini bukan native ARMv7 fisik dan bukan perangkat Android 8.1/API 27; acceptance fisik API 27 tetap terpisah.

**A2A SSE/session evidence**
- `resubscribeReconnectsAfterStreamEndsAndPreservesOrderedCorrelatedEvents`: server loopback menerima `message/stream`, kemudian `tasks/resubscribe` dengan task ID yang benar; event working/completed diterima berurutan.
- `resubscribeRejectsEventsForAnotherTask` dan `resubscribeRejectsMismatchedJsonRpcResponseId`: mismatch task maupun JSON-RPC response ID ditolak fail-closed.
- `cancellingResubscriptionClosesActiveSseConnection`: cancellation menutup response body/connection; raw `ServerSocket` fixture memakai request JSON-RPC ID aktual dan menjalankan client pada `Dispatchers.IO`.
- Semua empat tes di atas lulus pada Run #551. Fixture bersifat deterministic loopback/local, bukan live external A2A provider.

**Multi-server collision-safe dispatch**
- `A2aMultiServerInteropTest.sameSkillOnTwoAgentsGetsDistinctNamesAndCorrectDispatch` lulus 1/1.
- Dua Agent Card berbeda yang mengiklankan skill ID sama menghasilkan tool name yang berbeda dan stabil; eksekusi tool pertama mencapai endpoint/server pertama, tool kedua mencapai endpoint/server kedua, dengan output yang sesuai.
- Unit collision resolution untuk nama tool lintas-server dinaikkan dari **75% ke 100%** karena acceptance unit spesifik ini sekarang memiliki bukti integrasi dan dispatch otomatis yang lengkap. Ini tidak berarti live interoperability lintas semua provider/model telah diterima.

**R7 remeasurement — lima unit berbobot sama**
1. MCP schema, transport, session lifecycle, endpoint policy: **75%** (dibawa; Run #551 bukan perubahan baru pada unit ini).
2. MCP tool discovery, schema handling, trust/approval: **75%** (dibawa).
3. MCP authorization/policy selain kelompok OAuth terkunci: **75%** (dibawa dari #535).
4. A2A protocol presence/implementation: **75%** — SSE resubscribe, ordered events, correlation dan cancellation terintegrasi serta lulus pada loopback fixture; tetap 75% karena live external cross-agent/provider interoperability belum dibuktikan.
5. Collision resolution untuk nama tool lintas-server: **100%** — dua server dengan skill ID sama menghasilkan nama berbeda dan dispatch ke pemilik yang benar, diuji 1/1 pada #551.

- R7 = `(75 + 75 + 75 + 75 + 100) / 5 = 80%`, naik dari **75%** (+5 percentage points).
- Skor carried-forward lainnya: R1 **75%** | R2 **75%** | R3 **75%** | R4 **75%** | R5 **75%** | R6 **80%** | R8 **75%**.
- Indeks keseluruhan = `(75 + 75 + 75 + 75 + 75 + 80 + 80 + 75) / 8 = 76.25%`, naik dari **75.63%** (nilai tak dibulatkan sebelumnya 75.625%; kenaikan tepat 0.625 pp). R1/R2/R3/R4/R5/R6/R8 adalah carried-forward, bukan audit ulang.
- R7 tetap **IN PROGRESS**, bukan DONE/CLOSED. Batas tersisa: live MCP/A2A interoperability lintas server/provider, termasuk validasi terhadap layanan eksternal nyata. Tidak ada scope atau workstream baru.

**Release artifact dan integritas**
- Release artifact `17294930937`, nama `RikkaHub-3.3.0-ARMv7a-release`, ukuran arsip 15,344,802 bytes, SHA-256 `0070f342017c2fbb90a6adfe009f8b8e63a7eac35b719eba5a25f80c2768de20`.
- APK di dalam arsip: 16,244,655 bytes, SHA-256 `fd819baa6a43b359bcacb80ed08f9dcdc70b6a63ee8d5ba1860b9ed33f781244`.
- CI log memverifikasi **13 native libraries**: ELF32, little-endian, EM_ARM, Tag_CPU_arch=10 (ARMv7); ET_DYN kecuali `libproot_loader.so` yang ET_EXEC. Seluruh 13 library berada di `lib/armeabi-v7a/`.
- Release APK creation, optimized APK validation, APK Signature Scheme v2 dan permanent release certificate check berhasil. Certificate SHA-256: `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`. Artifact tersedia; verifikasi ini tidak membuktikan pemasangan/runtime fisik API 27.

**Lima kelompok audit formal dan APK**
- Kelima kelompok tetap **5/5 CLOSED / LOCKED**: SIWC authentication/inference; SIWC refresh/revocation; MCP OAuth; RootFS recovery; security/integrity audit. Run #551 hanya menguji acceptance R7 A2A; tidak mengubah atau membuka kelompok audit mana pun.
- Klasifikasi APK: **TIDAK PERLU DIPASANG** untuk validasi otomatis A2A dan rekonsiliasi dokumentasi ini. **TIDAK ADA APK YANG PERLU DIPASANG.** Tidak ada permintaan build/compile/tes berat/Termux atau tindakan pada HP Papah.

**Target prioritas berikutnya dalam scope ROADMAP**
- R7 tetap memiliki gap live MCP/A2A interoperability lintas server/provider; ini adalah target terdekat bila pekerjaan dilanjutkan pada R7. Gunakan endpoint/credential eksternal hanya dengan otorisasi dan fixture/data aman; jangan menyamakan loopback dengan live interoperability.
- Acceptance workstream lain tetap sebagaimana ROADMAP: R1 native runtime dan install-over/data preservation source terbaru pada perangkat API 27; R2 cakupan migrasi/backup/restore lebih luas; R3 parser file fisik dan embedding provider live; R4 production FTS dan callback/provenance UI; R5 Phone Use runtime pada perangkat/API yang didukung; R6 live provider dan embedding usage/direct callsites; R8 live integration lintas R3–R7 dan penerimaan fisik API 27. Tidak ada prioritas baru yang ditambahkan di luar delapan workstream resmi.

## 2026-12-19 — Run #554: R2–R4 Wave 1 final CI reconciliation

**Repository and workflow evidence**
- Repository: `mafadzanharitz-max/rikkahub`; branch: `armv7/mainline`; source/test HEAD: `a3d6a1f6e0c0ba6eab0ac6649b7cd16ffb893989`.
- Workflow [#554 / 50458186695](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50458186695) completed **SUCCESS** in 13m42s. Job `build-armv7a` completed all steps successfully, including unit tests, API 28 instrumentation, Release APK creation, ELF validation, optimized APK validation, permanent certificate verification, artifact upload, and temporary signing cleanup.
- Diagnostics artifact `17298105818` (914,789 bytes; SHA-256 `62491cf9ca2fa48905f4663f30f068824dca465b3726e17ebecfaac1ed015390`): 249 XML files; **1,578 JVM tests, 0 failures, 0 errors, 2 skipped**; **80 API 28 KVM instrumentation tests, 0 failures, 0 errors, 0 skipped**. Aggregate: **1,658 tests, 0 failures, 0 errors, 2 skipped**.
- Focused R2 instrumentation: MessageFtsManagerTest 3/3; BackupManagerTest 12/12; DatabaseBackupTest 2/2; DatabaseBackupRoundTripTest 1/1; migration/DAO suites also passed in the same 80-test instrumentation task. JVM/Robolectric database and Knowledge tests also passed.
- Focused R3 instrumentation: KnowledgeGlobalRevisionTest 10/10, KnowledgeRepositoryReconcileTest 4/4, KnowledgeLoopbackEmbeddingE2ETest 1/1. JVM KnowledgeDocumentExtractionTest 1/1 passed, including synthetic TXT/Markdown/PDF production extraction and chunking. This is synthetic fixture coverage, not physical document-picker/FilesManager acceptance or live external embedding-provider interoperability.
- Focused R4 instrumentation: SearchProductionFtsInteropTest 1/1. It exercises production FTS ranking, message provenance, and navigation in one integration test. MessageFtsManagerTest also verifies deleting one conversation retains other conversations' FTS results. This does not yet prove actual Compose UI callback behavior or live external-provider provenance.

**Release artifact and binary validation**
- Release artifact `17297932154` (`RikkaHub-3.3.0-ARMv7a-release`, 15,344,502 bytes; artifact SHA-256 `744c0b124eef18bcf06a6bd25fb7fd5a48831038c220c85c2962ecd8fd94b604`). APK file: `app-github-release.apk`, 16,244,271 bytes; SHA-256 `ec8ba28dc867c1d73eed6cf2bf858c933b2da9c4438a4be04bf4381d20458863`.
- Release configuration at source HEAD: applicationId `me.rerere.rikkahub`; versionName `3.3.0`; versionCode `199`; minSdk `27`; ABI filter `armeabi-v7a`. CI manifest inspection confirms minSdk 27.
- APK contains exactly 13 native libraries under `lib/armeabi-v7a/`. All inspected headers are ELF32/little-endian/EM_ARM; 12 are ET_DYN and `libproot_loader.so` is ET_EXEC. The CI validator independently confirms all 13 native libraries with `Tag_CPU_arch=10` (ARMv7), and its 27 validator unit tests passed.
- APK Signature Scheme v2 verification succeeded. Permanent Release certificate SHA-256: `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`; this matches the permanent certificate fingerprint already recorded in the preceding accepted release checkpoint. This verifies the APK signer identity, not access to or inspection of private signing secrets.
- API 28 instrumentation ran on x86/KVM with ARMv7 translation. It is not native ARMv7 hardware/API 27 acceptance.

**R2, R3, R4 acceptance reconciliation**
- R2 remains **75%**: all five existing equal-weight measurement units remain at 75% — schema migration/data preservation; conversation/node integrity; database runtime/index/DAO; consistent backup snapshot; restore staging/rollback/credential protection. Run #554 adds current-source confirmation for FTS manager behavior, backup archive round-trip, migration and DAO instrumentation, but does not establish the remaining broader database/portability and native API 27 acceptance needed for 100%.
- R3 remains **75%**: all five existing equal-weight units remain at 75% — ingestion/chunking/embedding; scope isolation; revision/reconciliation/lifecycle; production lexical FTS; semantic/hybrid retrieval. Run #554 confirms extraction/chunking fixtures and ingestion-to-retrieval loopback integration. Fake/loopback embedding and synthetic files do not prove live provider interoperability or physical FilesManager/document-picker ingestion, so no unit advances to 100%.
- R4 remains **75%**: all five existing equal-weight units remain at 75% — local conversation search; external provider search/failure isolation; multi-provider aggregation/dedupe/ranking; citation creation/export; citation tap/navigation/provenance. Run #554 newly confirms production FTS ranking and message provenance/navigation, closing a previous evidence gap inside the existing local-search unit. The Compose UI callback path and live provider provenance remain unverified; the unit therefore stays at the 75% automated-integration level rather than 100%.
- No R2/R3/R4 score increase is claimed: their measured units were already at 75%, and the new evidence strengthens current-source coverage without fulfilling every remaining acceptance condition. This is a deliberate no-inflation reconciliation.

**R1–R8 index at this checkpoint**
| Workstream | Before Run #554 | After Run #554 | Change |
|---|---:|---:|---:|
| R1 Android & ARMv7 | 75% | **75%** | 0 pp |
| R2 Database | 75% | **75%** | 0 pp |
| R3 Knowledge & RAG | 75% | **75%** | 0 pp |
| R4 Search | 75% | **75%** | 0 pp |
| R5 Agent Runtime | 75% | **75%** | 0 pp |
| R6 AI Control Plane | 80% | **80%** | 0 pp |
| R7 MCP & A2A | 80% | **80%** | 0 pp |
| R8 Workflow Engine | 75% | **75%** | 0 pp |
| **Overall index** | **76.25%** | **76.25%** | **0 pp** |

Calculation: `(75 + 75 + 75 + 75 + 75 + 80 + 80 + 75) / 8 = 76.25%`. R1/R5/R6/R7/R8 are carried forward, not re-audited in this batch. R2/R3/R4 are rechecked against Run #554 evidence and remain at 75% under the existing equal-weight unit model. No workstream is declared DONE/CLOSED.

**Governance and APK decision**
- All five formal audit groups remain **5/5 CLOSED / LOCKED**: SIWC authentication/inference; SIWC refresh/revocation; MCP OAuth; RootFS recovery; security/integrity audit. `final-acceptance-lock.md` is unchanged. No locked group, signing configuration, secret, package identity, or production application source was changed by this reconciliation.
- Release artifact is CI-validated, but no installation is authorized or required by this documentation checkpoint. APK classification: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. Physical Samsung Galaxy J7 Prime/API 27 validation remains a separate acceptance boundary and must wait for CHIEF approval.

**Wave 2 priorities — existing ROADMAP scope only**
1. R4: complete the actual Compose UI search/citation callback and provenance path using production FTS, then validate the real UI navigation surface. This is the nearest gap exposed by the successful production-FTS integration test.
2. R3: validate physical file-picker/FilesManager ingestion through extraction, chunking, embedding, persistence, and retrieval; distinguish local loopback/fake embedding from a real provider.
3. R2: extend migration/backup/restore compatibility evidence across supported database states and verify native API 27 behavior when the owner authorizes device validation.
4. Keep API 28 KVM/ARMv7 translation and native physical ARMv7/API 27 evidence explicitly separate. Do not request heavy local build/test/Termux activity from the owner's phone.
- No new workstream or scope is introduced. The five formal audit locks remain untouched.


## 2026-12-19 — Gelombang 2 terpadu R2–R4 / Run #559

**Repository, branch, dan riwayat perubahan**
- Repository: `mafadzanharitz-max/rikkahub`; branch: `armv7/mainline`.
- Source/test HEAD tervalidasi: `c969871e00ad1fa8b27fb5069853b39b417fc4fe`; parent dokumentasi checkpoint ini adalah source/test commit tersebut.
- Batch logis pengujian dimulai pada commit `510a5b0a5e7fe6d1d5b6babb1a4f682a5bdeb979`. Koreksi fixture bertahap dibuat sebagai commit `156cf5dfc61237cc426f6c812d7746bf47100f84`, `d7ceac15d1c0a4fc465cd5eb5685ec3841c2ae62`, `320c8ef985c80d62be6174ffa297880a57be13d0`, dan final `c969871e00ad1fa8b27fb5069853b39b417fc4fe`. Seluruh lima commit hanya menyentuh `app/src/androidTest/**`; tidak ada production source, startup path, signing, secret, package ID, atau konfigurasi Release yang berubah.
- Koreksi fixture tidak di-force-push atau di-rewrite karena riwayat branch sudah maju. Ini adalah satu batch kerja dengan corrective commits yang transparan, bukan satu commit tunggal seperti rencana awal.
- Run #555–#558 gagal pada test harness sebelum keseluruhan suite selesai: unresolved `android.test.mock.MockContentResolver`; provider Kotlin tidak membawa Kotlin runtime pada proses Binder; static fixture path tidak dibagi antarproses; dan akses silang sandbox test/target ditolak. Semua akar masalah tersebut dikoreksi pada test-only fixture. Tidak ada kegagalan production source yang teridentifikasi.
- Workflow [#559 / 50463749133](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50463749133) pada source/test HEAD di atas selesai **SUCCESS**. Unit test, Android instrumentation API 28, Release build, ELF validation, optimized APK validation, signature/certificate check, artifact upload, dan cleanup signing sementara berhasil.

**Diagnostics dan hasil tes**
- Diagnostics artifact `17299769884`, ukuran 908.330 byte, SHA-256 `06ee62a518865280f329cdc66e52e79bb418a6260ec1444f7382be4299a66605`.
- XML JVM: **1.578 tests, 0 failures, 0 errors, 2 skipped**.
- XML Android instrumentation: **84/84 passed, 0 failures, 0 errors, 0 skipped** pada emulator API 28 x86/KVM dengan ARMv7 translation.
- Agregat: **1.662 tests, 0 failures, 0 errors, 2 skipped**. Ini bukan native ARMv7 hardware/API 27 acceptance.

**R2 — Database dan portabilitas**
- `Migration_11_12_Test` 7/7; `Migration_30_31_Test` 1/1; `Migration_32_33_Test` 2/2; `Migration_38_39_Test` 1/1. Tes 38→39 kini memeriksa `PRAGMA integrity_check` dan `PRAGMA foreign_key_check` setelah migrasi/fixture.
- `MessageFtsManagerTest` 3/3; `BackupManagerTest` 12/12; `DatabaseBackupTest` 3/3; `DatabaseBackupRoundTripTest` 2/2.
- `corruptStagedDatabaseIsRejectedWithoutChangingTheActiveDatabase` memvalidasi database staging korup ditolak, row database aktif tetap terbaca, dan database aktif tetap lulus `integrity_check`.
- R2 tetap **75%**: kelima unit berbobot sama — migrasi/preservasi data; integritas conversation/node; database runtime/index/DAO; konsistensi backup snapshot; restore staging/rollback/credential protection — tetap pada 75%. Bukti baru memperluas coverage, tetapi pengujian corruption di atas menguji normalizer staged database, bukan seluruh jalur archive→BackupManager.stageRestore→publishing pada setiap variasi database/versi. Portabilitas lintas versi yang lebih luas masih belum ditutup.

**R3 — Knowledge dan RAG**
- `KnowledgeGlobalRevisionTest` 10/10; `KnowledgeRepositoryReconcileTest` 4/4; `KnowledgeLoopbackEmbeddingE2ETest` 1/1; `KnowledgeSafIngestionE2ETest` 1/1. JVM `KnowledgeDocumentExtractionTest` 1/1.
- Tes SAF menggunakan URI `content://` melalui test-only Java ContentProvider dan stream pipe; memanggil `FilesManager.saveManagedFromUri`, extraction TXT produksi, indexing/chunking, deterministic fake embedder, persistensi, hybrid search, dan verifikasi `sourceUri` provenance.
- Fixture tersebut deterministik dan tidak memakai network credential. Ia membuktikan jalur ContentResolver/FilesManager dan helper indexing produksi, tetapi bukan UI system document picker/persistable URI permission, bukan seluruh orchestrator `KnowledgeIngestionService.importDocument`, dan bukan live external embedding provider.
- R3 tetap **75%**: ingestion/chunking/embedding; scope isolation; revision/reconciliation/lifecycle; production lexical FTS; semantic/hybrid retrieval — lima unit tetap pada 75%. Coverage URI/FilesManager bertambah, tetapi batas orchestrator picker dan live provider masih belum terpenuhi.

**R4 — Search dan citation**
- `SearchProductionFtsInteropTest` 1/1; `SearchPageComposeTest` 1/1; `MarkdownCitationUiTest` 1/1. `MessageFtsManagerTest` 3/3 juga memverifikasi isolasi hasil FTS antar-conversation.
- `SearchPageComposeTest` menghubungkan database/production FTS → `SearchVM` → layar Compose `SearchPage` aktual → klik hasil → navigasi ke conversation dan node yang tepat. Tes memeriksa conversation ID, node ID, message ID, dan snippet/provenance sebelum klik.
- `MarkdownCitationUiTest` memverifikasi citation Markdown yang dirender meneruskan ID persis ke callback Compose. Jalur production `ChatMessage` menghubungkan callback tersebut ke `openSearchCitation`; helper citation yang ada tetap memvalidasi target URL. Tes baru belum menjalankan seluruh `ChatMessage` tool-output/citation navigation sebagai satu UI end-to-end test, dan tidak membuktikan provenance live provider.
- R4 lima unit berbobot sama: local conversation search **100%**; external provider search/failure isolation 75%; multi-provider aggregation/dedupe/ranking 75%; citation creation/export 75%; citation tap/navigation/provenance 75%. R4 = `(100 + 75 + 75 + 75 + 75) / 5 = 80%`, naik dari **75%** (+5 percentage points). Hanya unit local conversation search yang dinaikkan karena jalur production FTS→ViewModel→Compose→navigation kini terbukti pada instrumentation.

**R1–R8 remeasurement dan baseline**
- R1 **75%** (carried-forward; tidak diuji ulang).
- R2 **75%** (diukur ulang; tidak berubah).
- R3 **75%** (diukur ulang; tidak berubah).
- R4 **80%** (diukur ulang; +5 pp).
- R5 **75%**, R6 **80%**, R7 **80%**, R8 **75%** (carried-forward; tidak diuji ulang).

| Workstream | Sebelum Gelombang 2 (#554) | Setelah Run #559 | Perubahan |
|---|---:|---:|---:|
| R1 Android & ARMv7 | 75% | **90%** | **+15 pp** |
| R2 Database | 75% | **75%** | 0 pp |
| R3 Knowledge & RAG | 75% | **75%** | 0 pp |
| R4 Search | 75% | **80%** | +5 pp |
| R5 Agent Runtime | 75% | **75%** | 0 pp |
| R6 AI Control Plane | 80% | **80%** | 0 pp |
| R7 MCP & A2A | 80% | **80%** | 0 pp |
| R8 Workflow Engine | 75% | **75%** | 0 pp |
| **Indeks keseluruhan** | **76.25%** | **78.75%** | **+2.50 pp** |

Perhitungan indeks: `(90 + 75 + 75 + 80 + 75 + 80 + 80 + 75) / 8 = 78.75%`, ditampilkan **78.75%**. Metode tetap bobot sama untuk lima unit dalam setiap workstream dan bobot sama untuk delapan workstream. R5/R6/R7/R8 adalah carried-forward; R1 diukur ulang berdasarkan bukti fisik Run #559. Tidak ada workstream yang dinyatakan DONE/CLOSED.

**Release artifact dan binary**
- Release artifact `17300790151`, ukuran arsip 15.344.356 byte, SHA-256 `bf7b74ef9c2b13e1449ca853f3acb2d5c089ef02506c8a876a9dae68ab512f88`.
- APK `app-github-release.apk`, ukuran **16.244.271 byte** menurut pemeriksaan artefak langsung CHIEF 😎 (sama dengan ukuran APK Run #554). Log teks CI #559 tidak mencetak ukuran byte atau SHA-256 APK; checksum biner karena itu tidak dicantumkan di sini.
- Release config: applicationId `me.rerere.rikkahub`; versionName `3.3.0`; versionCode `199`; minSdk `27`; ABI filter `armeabi-v7a`.
- APK berisi 13 native libraries di `lib/armeabi-v7a/`. Pemeriksaan header menunjukkan ELF32, little-endian, EM_ARM; seluruh 13 library memiliki `Tag_CPU_arch: v7`. Dua belas adalah ET_DYN (termasuk PIE `libproot_exec.so`), `libproot_loader.so` adalah ET_EXEC.
- APK Signature Scheme v2 dan permanent Release certificate check sukses. Certificate SHA-256 `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`, sama dengan fingerprint Release permanen yang sudah diterima sebelumnya. Ini memverifikasi identitas signer APK, bukan mengungkap private signing secrets.
- Artifact Release kedaluwarsa 2026-12-22; diagnostics kedaluwarsa 2026-12-26. API 28 KVM/ARMv7 translation bukan native physical ARMv7/API 27.

**Governance, APK, dan langkah berikut**
- Lima kelompok formal tetap **5/5 CLOSED / LOCKED**: SIWC authentication/inference; SIWC refresh/revocation; MCP OAuth; RootFS recovery; security/integrity audit. `final-acceptance-lock.md` tidak berubah (blob SHA `cf50ea38bf7c88b983d617812527dd6e22ae7f49`). Tidak ada kelompok terkunci yang dibuka.
- Tidak ada production source, SafeModeActivity/startup path API 27, signing, secrets, atau package ID yang diubah.
- R2–R4 automated CI gates untuk batch ini hijau. R1 native API 27 tetap ditahan sampai ada izin instalasi terpisah dari CHIEF 😎; API 28 KVM tidak menggantikan bukti perangkat fisik.
- Klasifikasi APK: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. Tidak ada permintaan build/compile/tes berat/Termux atau tindakan pada HP Papah.
- Pekerjaan tersisa tetap di dalam scope ROADMAP: R2 full archive staging corruption/compatibility lintas versi; R3 system document picker/persistable URI + orchestrator + live embedding provider; R4 full ChatMessage citation UI navigation, citation creation/export, dan live external-provider provenance/aggregation. Tidak ada workstream/backlog baru.


## 2026-12-19 — R1 physical acceptance: Run #559 install-over on Samsung API 27

**Repository and evidence**
- Repository: `mafadzanharitz-max/rikkahub`; branch: `armv7/mainline`.
- Source/test revision installed: `c969871e00ad1fa8b27fb5069853b39b417fc4fe`, Release Run [#559 / 50463749133](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50463749133).
- Physical device result supplied directly by CHIEF 😎: Samsung Galaxy J7 Prime SM-G610F, Android 8.1 / API 27. The #559 Release APK `app-github-release.apk` (16,244,271 bytes) was installed over the existing app **without uninstall and without clear-data**; installation and app startup completed smoothly.
- CI evidence for the same APK/source: application ID `me.rerere.rikkahub`, version 3.3.0 / code 199, minSdk 27, ABI `armeabi-v7a`; 13 native libraries passed ELF32/little-endian/EM_ARM/ARMv7 Tag_CPU_arch=10 validation; APK v2 signature and permanent Release certificate verification passed. Permanent certificate SHA-256: `e03d78eb2eaffe01a278f6d755698065bea6030d7f7ca937ec556345de1b3987`.
- This is direct physical API 27 install-over and startup evidence for the current #559 source, superseding the prior statement that current-source physical API 27 validation was still pending.

**R1 five equal-weight acceptance units**
| Unit | Score | Evidence and remaining boundary |
|---|---:|---|
| Identity/configuration | **100%** | CI metadata confirms package/minSdk/ABI/version; the installed update was accepted by the existing app. |
| Release/signing | **100%** | Release workflow, APK v2 and permanent certificate verification passed; install-over succeeded, confirming update-signature compatibility with the installed app. |
| ARMv7 ELF validation | **75%** | All 13 packaged native libraries pass static ELF/ARMv7 validation. Runtime invocation of every native library/extension is not evidenced by this startup test. |
| Physical Android 8.1 / API 27 runtime | **100%** | The current #559 Release installed and the app started normally on SM-G610F/API 27. This is startup/runtime evidence, not a complete feature regression matrix. |
| Install-over, startup and data preservation | **75%** | Install-over without uninstall or clear-data and normal startup are confirmed. No before/after comparison of a pre-existing conversation/database record was supplied; explicit data preservation therefore remains unverified. |

R1 = `(100 + 100 + 75 + 100 + 75) / 5 = 90%`. R1 remains **IN PROGRESS**, not DONE/CLOSED: the two 75% units retain their stated acceptance boundaries.

**Updated R1–R8 index**
- R1 **90%** | R2 **75%** | R3 **75%** | R4 **80%** | R5 **75%** | R6 **80%** | R7 **80%** | R8 **75%**.
- Overall = `(90 + 75 + 75 + 80 + 75 + 80 + 80 + 75) / 8 = 78.75%`, up from **76.88%** immediately after Wave 2. Only R1 is remeasured here; R2–R8 are carried forward.
- No workstream is DONE/CLOSED. The five formal audit groups remain **5/5 CLOSED / LOCKED**; `final-acceptance-lock.md` is unchanged.
- APK classification after this physical check and documentation sync: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. No further install is requested.
- Next R1 evidence gap is a safe, explicit before/after check of existing user data and broader runtime coverage of native extensions. No clear-data, uninstall, reset, local build, or heavy phone-side test is authorized or requested.


## 2026-12-19 — R1 final physical reconciliation: Run #559 data preservation and native FTS Search

**Repository and evidence provenance**
- Repository: `mafadzanharitz-max/rikkahub`; branch: `armv7/mainline`; source/test HEAD yang dipasang: `c969871e00ad1fa8b27fb5069853b39b417fc4fe`; Release workflow [#559 / 50463749133](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50463749133) **SUCCESS**.
- Perangkat: Samsung Galaxy J7 Prime SM-G610F, Android 8.1 / API 27. CHIEF 😎 melaporkan Release APK `app-github-release.apk` (16.244.271 byte) dipasang menimpa versi sebelumnya tanpa uninstall dan tanpa clear-data; instalasi dan startup lancar tanpa force close.
- Bukti visual pascapembaruan yang dilaporkan CHIEF 😎 (19 Desember 2026, 16:34 WIB): Compose **Search Messages**, kata kunci `gak`, filter `Current Assistant`, menampilkan dua hasil dengan highlighted snippet:
  1. 19 Desember 2026 16:29:31 — “Gak apa-apa kok, cuman kebiasaan aja pakai emot 😭”.
  2. 18 Desember 2026 13:04:21 — “Yah gak bisa reverse image ternyata, yaudah aku kasih tahu nih, mau tahu atau tempe? Ehh”.
- Hasil kedua berasal dari percakapan sebelum pemasangan Run #559 dan masih dapat ditemukan setelah install-over tanpa clear-data. Ini bukti pascapembaruan yang eksplisit bahwa record percakapan historis tetap tersedia; pencarian dengan snippet/highlight juga membuktikan jalur Search UI/FTS produksi berfungsi pada perangkat fisik ARMv7/API 27.
- **Batas atribusi native:** hasil pencarian membuktikan perilaku FTS pada perangkat, tetapi bukan trace pemanggilan setiap native library. Validasi statis 13 ELF ARMv7 tetap terpisah; runtime invocation seluruh 13 library/extension belum terbukti. Penggunaan spesifik setiap binary tidak boleh disimpulkan hanya dari satu query.
- Bukti screenshot dijelaskan dan disampaikan oleh pemilik proyek; rekonsiliasi ini tidak mengklaim pemeriksaan metadata file gambar mentah secara independen oleh CIPHER 🔐.

**R1 — lima unit acceptance berbobot sama**
| Unit | Sebelumnya | Revisi | Dasar bukti dan batas |
|---|---:|---:|---|
| Identity/configuration | 100% | **100%** | CI #559 memverifikasi application ID `me.rerere.rikkahub`, version 3.3.0/code 199, minSdk 27, ABI `armeabi-v7a`; install-over diterima aplikasi terpasang. |
| Release/signing | 100% | **100%** | Release #559, APK v2, dan permanent certificate check lulus; install-over berhasil pada instalasi sebelumnya. |
| ARMv7 ELF validation | 75% | **75%** | 13 native libraries lolos pemeriksaan ELF32/little-endian/EM_ARM/Tag_CPU_arch v7. Belum ada bukti runtime invocation seluruh library/extension. |
| Physical Android 8.1/API 27 runtime | 100% | **100%** | APK #559 terpasang dan startup lancar pada SM-G610F/API 27; Search Messages/FTS juga menghasilkan record dan snippet. Ini bukan matriks regresi seluruh fitur. |
| Install-over, startup, and data preservation | 75% | **100%** | Install-over tanpa uninstall/clear-data, startup tanpa force close, dan pesan historis 18 Desember ditemukan kembali setelah pembaruan melalui Search Messages. Ini memenuhi bukti preservasi record percakapan yang sebelumnya belum ada. |

R1 = `(100 + 100 + 75 + 100 + 100) / 5 = 95%`. R1 tetap **IN PROGRESS**, bukan DONE/CLOSED, karena cakupan runtime semua native library/extension dan penerimaan platform yang lebih luas belum terpenuhi.

**R1–R8 index and baseline**
- R1 **95%** | R2 **75%** | R3 **75%** | R4 **80%** | R5 **75%** | R6 **80%** | R7 **80%** | R8 **75%**.
- Indeks = `(95 + 75 + 75 + 80 + 75 + 80 + 80 + 75) / 8 = 79.375%`, ditampilkan **79.38%**.
- Baseline tepat sebelumnya: R1 90%, indeks 78.75%; perubahan checkpoint ini **R1 +5 percentage points** dan indeks **+0.625 percentage points**. Hanya R1 diukur ulang. R2–R8 dibawa dari checkpoint sebelumnya; bukti Search/FTS fisik dicatat sebagai corroboration untuk R2/R4, bukan kenaikan skor R2/R4 tanpa penilaian seluruh unit acceptance masing-masing.
- Semua delapan workstream tetap **IN PROGRESS**; tidak ada yang DONE/CLOSED. Metode tetap rata-rata lima unit setara per workstream dan rata-rata delapan workstream setara.

**Governance, APK, and remaining boundary**
- Lima kelompok formal tetap **5/5 CLOSED / LOCKED**: SIWC authentication/inference; SIWC refresh/revocation; MCP OAuth; RootFS recovery; security/integrity audit. `final-acceptance-lock.md` tidak diubah; blob SHA tetap `cf50ea38bf7c88b983d617812527dd6e22ae7f49`.
- Source aplikasi, workflow, signing, secrets, package ID, dan file lock tidak diubah.
- Klasifikasi APK: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. Tidak ada instalasi lanjutan, build lokal, Termux, clear-data, atau uninstall yang diminta.
- Sisa R1: runtime coverage native libraries/extensions secara menyeluruh dan matriks kompatibilitas/perilaku perangkat di luar bukti install-over + FTS ini. Tidak ada backlog/workstream baru yang dibuat.


---

## Checkpoint 2026-12-20 — SIWC kembali CLOSED / LOCKED setelah Run #571

**Repository:** `mafadzanharitz-max/rikkahub`  
**Branch:** `armv7/mainline`  
**Source HEAD yang diuji:** `f836b41fabc25aa02a98d00fd34573347e82e4ff`  
**Release workflow:** [Run #571 / 50519378854](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50519378854) — **SUCCESS**, source SHA cocok dengan HEAD yang diuji.  
**Working tree:** BELUM DIKETAHUI; pemeriksaan dilakukan melalui GitHub API.

### Bukti Run #571 dan keputusan governance

- CHIEF 😎 melaporkan uji fisik Release pada Samsung Galaxy J7 Prime SM-G610F / Android 8.1 / API 27.
- Login ChatGPT Free melalui Codex OAuth berhasil tanpa HTTP 400 dan tanpa blokir workspace/plan; model `GPT-5.6-Luna` dan `GPT-6-Luna` termuat; live inference dilaporkan berjalan pada 77,4 tok/s.
- CHIEF 😎 juga melaporkan Bahasa aplikasi Indonesia, label Asisten Default/Asisten Coding, dan Preview Prompts Bahasa Indonesia sudah aktif.
- Dengan bukti workflow Release SUCCESS dan laporan penerimaan perangkat dari pemilik proyek, Kelompok #1 SIWC authentication/inference dikembalikan menjadi **CLOSED / LOCKED**.
- Kelompok #2 SIWC refresh/revocation, #3 MCP OAuth, #4 RootFS recovery, dan #5 security/integrity tetap **CLOSED / LOCKED**. Total formal: **5/5 CLOSED / LOCKED**.
- Bukti fisik merupakan laporan langsung CHIEF 😎; tidak diklaim sebagai pemeriksaan perangkat/screenshot independen oleh CIPHER 🔐.

### R1–R8 progress dan baseline

- R1 **95%** | R2 **75%** | R3 **75%** | R4 **80%** | R5 **75%** | R6 **80%** | R7 **80%** | R8 **75%**.
- Indeks keseluruhan **79.38%** (79.375% sebelum pembulatan), tidak berubah dari baseline checkpoint sebelumnya.
- Tidak ada kenaikan skor hanya karena workflow sukses atau uji fisik SIWC; penerimaan SIWC dicatat pada governance, bukan digunakan untuk menggelembungkan indeks delapan workstream.
- Semua workstream tetap **IN PROGRESS**; status lima kelompok formal adalah keputusan penerimaan terpisah dari status R1–R8.

### Batas perubahan dan APK

- Checkpoint ini hanya menyinkronkan dokumentasi governance dan bukti Run #571. Tidak mengubah source aplikasi, workflow, signing/secrets, package ID, atau kontrak OAuth/token.
- Klasifikasi APK: **TIDAK PERLU DIPASANG** — **TIDAK ADA APK YANG PERLU DIPASANG**. Uji fisik Run #571 sudah dilaporkan selesai.
- Audit read-only atas delapan kebutuhan produk akan dicatat terpisah setelah commit dokumentasi ini; belum ada kode produksi yang diubah.
