# RikkaHub ARMv7 — Final Acceptance & Workstream Lock

**Tanggal keputusan:** 2026-12-02  
**Repository:** `mafadzanharitz-max/rikkahub`  
**Branch:** `hardening/rootfs-transactional-install`  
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

**Keputusan keseluruhan: 5/5 kelompok diterima dan dikunci.**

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

- Lima kelompok di atas dikeluarkan dari daftar backlog aktif.
- Tidak ada build atau workflow CI yang perlu dijalankan hanya untuk mencatat keputusan ini.
- Tidak ada perubahan source aplikasi, ABI, minSdk, application ID, signing, secrets, atau workflow.
- Build #285 tetap menjadi baseline perangkat tervalidasi sampai ada perubahan source yang memang memerlukan Release gate baru.
- Catatan ini melengkapi keputusan Phase 2 CLOSED; tidak membuka ulang Phase 2 dan tidak membuat klaim sertifikasi keamanan menyeluruh.

## 5. Kriteria pembukaan kembali

Penguncian hanya ditinjau ulang bila ada:
1. Regresi atau kegagalan material yang dapat direproduksi.
2. Bukti teknis baru yang secara nyata membatalkan penerimaan sebelumnya.
3. Keputusan eksplisit pemilik proyek untuk membuka kembali ruang lingkup tertentu.

Tanpa salah satu dasar tersebut, status kelima kelompok tetap **CLOSED / LOCKED**.
