# Aplikasi Cuaca

Aplikasi ini sekarang sepenuhnya menggunakan Java untuk frontend dan backend. Server Java menampilkan halaman dashboard langsung di browser dan menyimpan daftar favorit di file lokal.

# Fitur
- Pencarian kota melalui API Open-Meteo
- Tampilan cuaca real-time untuk suhu, kelembapan, angin, dan tekanan
- Prakiraan 7 jam berikutnya
- Penyimpanan favorit melalui server Java
- Antarmuka web yang di-render langsung oleh Java

## Cara menjalankan
1. Pastikan JDK 17+ sudah terpasang.
2. Buka terminal di folder proyek atau jalankan file batch berikut:
   - `run-localhost-8080.bat`
3. Jika ingin menjalankan secara manual, gunakan:
   - `javac -d . src\WeatherServer.java src\WeatherDashboard.java`
   - `java -cp . src.WeatherServer`
4. Buka browser ke:
   - `http://localhost:8000`

## API yang digunakan
- Geocoding: `https://geocoding-api.open-meteo.com/`
- Forecast: `https://api.open-meteo.com/`

## Catatan
Tidak ada lagi frontend JavaScript atau HTML statis yang dipakai untuk alur utama aplikasi; semua halaman di-render oleh server Java.

