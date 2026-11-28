# 18. B2B & B2C Mode Switcher

## Tujuan

Buat satu sistem CRM Magnum dengan satu login dan satu aplikasi, yang memungkinkan Admin dan Staff berpindah antara mode B2C (Consumer Management) dan B2B (Business Management) sesuai hak akses masing-masing.

## Tampilan Tombol

Sediakan segmented switch atau tab modern di bagian atas halaman CRM dengan dua pilihan:

- **B2C – Consumer Management**
- **B2B – Business Management**

Gunakan tema dark luxury hitam dan emas sesuai identitas Magnum. Mode aktif harus memiliki penanda visual yang jelas. Pastikan kontrol mudah digunakan di HP maupun desktop.

## Fungsi Utama

1. Admin dan Staff dapat berpindah antara mode B2B dan B2C dengan satu klik, sesuai hak akses.
2. Saat B2C dipilih, tampilkan menu, dashboard, navigasi, dan fitur khusus B2C.
3. Saat B2B dipilih, tampilkan menu, dashboard, navigasi, dan fitur khusus B2B.
4. Berikan penanda visual yang jelas pada mode yang sedang aktif.
5. Pisahkan data pelanggan, transaksi, dan aktivitas B2B dari data B2C. Jangan mencampurkan kedua jenis data.
6. Dashboard utama Admin tetap dapat menampilkan ringkasan gabungan B2B dan B2C tanpa menggabungkan atau mengubah data sumber.
7. Perpindahan mode tidak boleh menghapus, mengubah, atau menduplikasi data.
8. Simpan mode terakhir yang dipilih agar tetap aktif ketika pengguna berpindah halaman atau membuka kembali CRM. Terapkan penyimpanan dengan mekanisme yang sesuai dan aman untuk sesi serta akun pengguna.
9. Pastikan switcher responsif dan berfungsi baik di HP maupun desktop.
10. Gunakan satu aplikasi CRM dan satu sistem login, bukan dua aplikasi terpisah.

## Ketentuan Desain dan Navigasi

- Letakkan switcher di bagian atas CRM agar mudah ditemukan.
- Gunakan tema dark luxury hitam dan emas sesuai identitas Magnum.
- Mode aktif harus terlihat jelas.
- Navigasi dan isi halaman berubah mengikuti mode yang dipilih.
- Pertahankan desain, struktur, dan fungsi sidebar utama yang sudah ada; jangan merusak atau menggantinya tanpa kebutuhan.
- Jangan tampilkan menu yang tidak relevan dengan mode aktif.
- Jangan tampilkan pilihan mode atau menu yang tidak diizinkan oleh role pengguna.

## Hak Akses

- Admin dapat mengakses kedua mode dan dashboard ringkasan gabungan.
- Staff hanya dapat mengakses mode dan data yang diizinkan oleh permission/role yang sudah berlaku.
- Validasi hak akses harus dilakukan pada sisi aplikasi dan tidak hanya dengan menyembunyikan tombol di antarmuka.
- Jangan mengubah sistem login, role, atau permission yang sudah ada tanpa alasan teknis yang jelas.

## Ketentuan Implementasi

- Periksa arsitektur, struktur navigasi, sistem login, role/permission, dan penyimpanan data yang sudah ada sebelum mengubah kode.
- Integrasikan switcher ke CRM yang sudah ada; jangan membuat aplikasi atau sistem login baru.
- Gunakan data dan database yang sudah ada. Jangan membuat data dummy atau mengarang data.
- Pertahankan kompatibilitas dengan fitur B2B dan B2C yang sudah berjalan.
- Pastikan perubahan mode hanya mengubah konteks tampilan dan navigasi, bukan memindahkan atau mengubah data.
- Hindari perubahan besar pada sidebar dan komponen lain di luar kebutuhan fitur ini.

## Pengujian dan Kriteria Penerimaan

1. Uji perpindahan dari B2B ke B2C.
2. Uji perpindahan dari B2C ke B2B.
3. Pastikan menu, navigasi, dan dashboard berubah sesuai mode aktif.
4. Pastikan data kedua mode tetap terpisah.
5. Pastikan dashboard Admin dapat menampilkan ringkasan gabungan tanpa mencampur data sumber.
6. Pastikan mode terakhir tersimpan setelah berpindah halaman dan saat CRM dibuka kembali.
7. Pastikan Admin dan Staff mendapatkan akses sesuai role masing-masing.
8. Pastikan Staff tidak dapat membuka mode atau data yang tidak diizinkan hanya dengan mengakses URL secara langsung.
9. Pastikan perpindahan mode tidak menghapus, mengubah, atau menduplikasi data.
10. Uji tampilan dan fungsi pada perangkat mobile dan desktop.
11. Pastikan sidebar utama dan fitur CRM yang sudah ada tetap berfungsi.

## Batas Pekerjaan Dokumen Ini

Dokumen ini mencatat spesifikasi/permintaan fitur. Menambahkan dokumen ini ke repository **tidak berarti** switcher sudah diimplementasikan. Implementasi kode, pengujian, dan Pull Request harus dilakukan sebagai pekerjaan terpisah.
