# RikkaHub ARMv7 — Final Acceptance & Workstream Lock

**Keputusan awal:** 2026-12-02  
**Pembaruan governance:** 2026-12-19  
**Repository:** `mafadzanharitz-max/rikkahub`  
**Branch resmi jangka panjang:** `armv7/mainline`  
**Baseline perangkat tervalidasi:** Build #285  
**Baseline commit:** `cc42721513a05d9cdd51679ffe16a678f9efd78c`

## 1. Keputusan pemilik proyek

Pada 2026-12-02, pemilik proyek mengirim voting final untuk lima kelompok pekerjaan. Seluruh kelompok memperoleh pilihan **A — KUNCI SELESAI**.

| No. | Kelompok pekerjaan | Keputusan |
|---:|---|---|
| 1 | SIWC — autentikasi dan inference | **DITERIMA / CLOSED / LOCKED** |
| 2 | SIWC — refresh dan revocation | **DITERIMA / CLOSED / LOCKED** |
| 3 | MCP OAuth | **DITERIMA / CLOSED / LOCKED** |
| 4 | RootFS — recovery | **DITERIMA / CLOSED / LOCKED** |
| 5 | Audit keamanan dan integritas | **DITERIMA / CLOSED / LOCKED** |

Catatan eksplisit pemilik proyek:

> Kunci seluruh pekerjaan yang sudah pernah diselesaikan dan diterima. Jangan mengulang tanpa temuan baru.

**Status saat ini: 5/5 kelompok CLOSED / LOCKED.**

### Keputusan pemilik proyek — 2026-12-19

CHIEF 😎 secara eksplisit membuka kembali **hanya Kelompok #1 (SIWC authentication dan inference)** berdasarkan reproduksi kegagalan HTTP 400 pada `auth.openai.com/api/accounts/oauth/token` di Samsung Galaxy J7 Prime (Android 8.1 / API 27). Pembukaan kembali dibatasi untuk diagnosis dan perbaikan regresi token exchange serta jalur inference terkait. Ini bukan pembatalan seluruh penerimaan historis SIWC.

Kelompok #2 (SIWC refresh/revocation), #3 (MCP OAuth), #4 (RootFS recovery), dan #5 (Security/integrity audit) tetap **4/4 CLOSED / LOCKED** dan tidak termasuk izin ini. Tidak ada perubahan pada kelompok tersebut.

## 2. Makna penguncian

- Pekerjaan yang telah diselesaikan dan diterima tidak boleh dimasukkan kembali sebagai backlog aktif hanya karena catatan audit historis menyebut verifikasi terpisah.
- Tidak boleh mengulang implementasi, audit, build, atau pengujian yang sama tanpa alasan teknis baru.
- Penguncian ini adalah keputusan penerimaan dan pengelolaan ruang lingkup oleh pemilik proyek.
- Pemeliharaan rutin dan perbaikan bug baru tetap diperbolehkan jika didukung temuan konkret.
- Kelompok hanya boleh dibuka kembali jika terdapat regresi material, reproduksi kegagalan baru, bukti teknis baru yang mengubah penilaian risiko, atau keputusan eksplisit pemilik proyek.

## 3. Batas klaim dan bukti

Keputusan voting ini mengunci status penerimaan proyek. Voting bukan log CI, bukan hasil pengujian layanan eksternal baru, dan bukan pengganti instrumentasi teknis.

Bukti historis tetap dirujuk pada dokumentasi yang sudah ada:
- `docs/engineering/phase2-closeout.md` — keputusan Phase 2 CLOSED, bukti release, audit, serta batas verifikasi historis.
- `docs/security/SIWC_COMPATIBILITY_AUDIT.md` — implementasi dan cakupan pengujian SIWC/MCP yang tercatat.
- Build #285 — workflow run [46837855320](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/46837855320), commit `cc42721513a05d9cdd51679ffe16a678f9efd78c`.
- Validasi perangkat Build #285 — laporan pemilik perangkat 11/11 pemeriksaan dinyatakan bisa.

Tidak ada klaim bahwa voting menghasilkan pengujian live baru. Status penerimaan adalah keputusan pemilik proyek, sedangkan batas bukti historis tetap sebagaimana tercatat pada dokumen sumber.

## 4. Dampak operasional

- Kelompok #1 kembali menjadi ruang kerja aktif secara terbatas sesuai keputusan 2026-12-19.
- Kelompok #2–#5 tetap dikeluarkan dari daftar backlog aktif dan tidak boleh dibuka oleh pekerjaan ini.
- Tidak ada build atau workflow CI yang perlu dijalankan hanya untuk mencatat keputusan ini.
- Tidak ada perubahan source aplikasi, ABI, minSdk, application ID, signing, secrets, atau workflow.
- Build #285 tetap menjadi baseline perangkat tervalidasi sampai ada perubahan source yang memang memerlukan Release gate baru.
- Catatan ini melengkapi keputusan Phase 2 CLOSED; tidak membuka ulang Phase 2 dan tidak membuat klaim sertifikasi keamanan menyeluruh.

## 5. Kriteria pembukaan kembali

Penguncian hanya ditinjau ulang bila ada:
1. Regresi atau kegagalan material yang dapat direproduksi.
2. Bukti teknis baru yang secara nyata membatalkan penerimaan sebelumnya.
3. Keputusan eksplisit pemilik proyek untuk membuka kembali ruang lingkup tertentu.

Tanpa salah satu dasar tersebut, kelompok yang masih terkunci tetap **CLOSED / LOCKED**. Keputusan eksplisit 2026-12-19 merupakan dasar pembukaan terbatas Kelompok #1 saja; perubahan status kelompok lain memerlukan keputusan terpisah.


### Penutupan kembali Kelompok #1 — 2026-12-20

CHIEF 😎 melaporkan penerimaan fisik Release Run #571 pada Samsung Galaxy J7 Prime (SM-G610F, Android 8.1 / API 27), source commit `f836b41fabc25aa02a98d00fd34573347e82e4ff`. Laporan pemilik perangkat menyatakan:
- Login ChatGPT Free melalui Codex OAuth berhasil tanpa HTTP 400 atau pemblokiran workspace/plan.
- Daftar model `GPT-5.6-Luna` dan `GPT-6-Luna` termuat.
- Live chat inference berjalan; throughput yang dilaporkan 77,4 tok/s.
- Bahasa aplikasi Indonesia, pembedaan nama Asisten Default/Asisten Coding, dan Preview Prompts Bahasa Indonesia tampil aktif.

Workflow Release Run [#571 / 50519378854](https://github.com/mafadzanharitz-max/rikkahub/actions/runs/50519378854) pada source commit yang sama berstatus **SUCCESS**. Dengan keputusan penerimaan eksplisit CHIEF 😎 dan laporan uji fisik tersebut, ruang lingkup pembukaan terbatas Kelompok #1 dinyatakan selesai dan statusnya dikembalikan menjadi **CLOSED / LOCKED**.

**Status governance setelah checkpoint ini: 5/5 kelompok formal CLOSED / LOCKED.** Kelompok #2 SIWC refresh/revocation, #3 MCP OAuth, #4 RootFS recovery, dan #5 security/integrity tetap terkunci tanpa perubahan. Penutupan ini tidak mengubah kontrak login/token, tidak membuka kembali kelompok lain, dan tidak menyatakan seluruh matriks fitur aplikasi telah diuji pada perangkat.
