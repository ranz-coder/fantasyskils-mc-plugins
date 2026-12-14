```markdown
# FantasyElements

**Revision:** v3.1  
**Version:** 1.2.1  
**Platform:** Minecraft Paper / Spigot  
**Java:** 21+  
**API Version:** 1.21  
**Main Class:** `ranzplugins.fantasy.Main`

FantasyElements adalah plugin Minecraft bertema elemental abilities dengan mekanisme permainan Hunter vs Speedrunner. Plugin menyediakan enam skill, pengelolaan role, sistem countdown dan survival match, scoreboard, cooldown, freeze, transform, serta perlindungan item skill.

## Features

### Elemental Skills

| Skill | Item | Description |
|---|---|---|
| Ice | Ice skill item | Membekukan target dalam radius tertentu dan memberikan Slowness setelah freeze selesai. |
| Bomb | Fire Charge | Bom dengan fuse, efek peringatan, damage, dan knockback. |
| Wind | Wind Charge | Mendorong Hunter dan mob serta memberikan boost kepada Speedrunner. |
| Sand | Sand | Sandstorm dengan Slowness, Blindness, tarikan ke pusat, dan damage berkala. |
| Water | Heart of the Sea | Gelombang air dengan damage, knockback, dan Slowness. |
| Transform | Amethyst Shard | Menyamarkan pemain menggunakan bentuk mob, blok, atau item dengan durasi terbatas. |

Skill dapat dikonfigurasi melalui `config.yml`, termasuk cooldown, durasi, radius, damage, suara, dan partikel.

### Match System

- Countdown sebelum match dimulai.
- Pengaturan durasi survival.
- Role Hunter, Speedrunner, dan none.
- Kit berbeda untuk setiap role.
- Eliminasi pemain melalui spectator mode selama match aktif.
- Kondisi kemenangan Hunter dan Speedrunner.
- Cleanup state saat match berakhir.
- Pengiriman item skill untuk Speedrunner selama match aktif.

### Visual and Utility Systems

- Scoreboard khusus Speedrunner.
- Warna nametag hijau untuk Speedrunner dan merah untuk Hunter.
- Glow berkala untuk Speedrunner.
- Action bar untuk menampilkan cooldown aktif.
- Efek suara dan partikel untuk skill.
- Perlindungan item skill dari drop dan duplikasi.
- Integrasi opsional dengan PacketEvents untuk sinkronisasi equipment saat transform.

## Requirements

- JDK 21 atau lebih baru untuk kompilasi.
- Apache Maven.
- Server Paper atau Spigot dengan API yang sesuai.
- Koneksi internet saat build pertama untuk mengunduh dependensi Maven.
- PacketEvents versi yang kompatibel apabila fitur penyaringan equipment melalui paket ingin digunakan.

Proyek menargetkan Java 21 dan `api-version: '1.21'`. Kompatibilitas runtime dengan setiap versi Minecraft, termasuk versi setelah 1.21, harus diverifikasi pada server yang bersangkutan. Versi Minecraft yang lebih baru mungkin memerlukan Java runtime yang lebih tinggi.

## Project Structure

```text
FantasyElements/
├── pom.xml
├── plugin.yml
├── config.yml
├── README.md
├── LICENSE
└── src/
    └── main/
        ├── java/
        │   └── ranzplugins/
        │       └── fantasy/
        │           ├── Main.java
        │           ├── game/
        │           ├── skills/
        │           ├── managers/
        │           ├── listeners/
        │           └── utils/
        └── resources/
            ├── plugin.yml
            └── config.yml
```

## Dependencies

| Dependency | Version / Scope | Purpose |
|---|---|---|
| Paper API | `1.21-R0.1-SNAPSHOT` / `provided` | Minecraft server API |
| XSeries | `14.0.0` / `compile` | Cross-version sound, particle, dan potion utilities |
| PacketEvents | `2.15.1` / `provided` | Equipment packet handling |

XSeries dikemas ke dalam JAR plugin melalui Maven Shade Plugin. PacketEvents tidak dikemas ke dalam JAR karena menggunakan scope `provided`.

## Building from Source

Pastikan JDK 21 dan Maven telah terpasang.

Periksa versi Java dan Maven:

```bash
java -version
mvn -version
```

Jalankan build dari direktori utama proyek:

```bash
mvn clean package
```

Jika build berhasil, file JAR akan tersedia di:

```text
target/FantasyElements-1.2.1.jar
```

Perintah tersebut hanya membangun plugin. ZIP source-only tidak menyertakan JAR hasil build atau skrip installer.

## Installation

1. Jalankan `mvn clean package`.
2. Pastikan file `target/FantasyElements-1.2.1.jar` berhasil dibuat.
3. Salin JAR tersebut ke direktori `plugins/` pada server.
4. Jika menggunakan PacketEvents, pasang versi PacketEvents yang kompatibel di direktori `plugins/` juga.
5. Jalankan server dan periksa log startup untuk mengetahui apakah plugin berhasil dimuat.
6. Sesuaikan konfigurasi pada `plugins/FantasyElements/config.yml`.

Lakukan pengujian terlebih dahulu di server pengembangan sebelum memasang plugin pada server produksi.

## Commands

### General Commands

| Command | Description |
|---|---|
| `/fskill gui` | Membuka Skills GUI. |
| `/skill gui` | Membuka Skills GUI melalui alias command. |
| `/skill freeze` | Mengakses skill Ice melalui command. |
| `/skill bomb` | Mengakses skill Bomb melalui command. |
| `/skill wind` | Mengakses skill Wind melalui command. |
| `/skill sand` | Mengakses skill Sand melalui command. |
| `/skill water` | Mengakses skill Water melalui command. |
| `/skill transform` | Mengakses skill Transform melalui command. |

Penggunaan skill dibatasi oleh role, izin, cooldown, dan status match sesuai implementasi plugin.

### Administrator Commands

| Command | Description |
|---|---|
| `/fskill role <player> <hunter|speedrunner|none>` | Mengubah role pemain. |
| `/fskill <player> <true|false>` | Mengatur izin kemampuan Speedrunner. |
| `/fskill kits give` | Memberikan kit sesuai role pemain. |
| `/fskill kits reset` | Mereset kit pemain sesuai implementasi command. |
| `/fskill start <countdown> <survive>` | Memulai match dengan countdown dan durasi survival. |
| `/fskill stop` | Menghentikan match. |
| `/fskill reload` | Memuat ulang konfigurasi. |

Command administrator yang sama juga tersedia melalui `/skill`.

### Duration Format

Durasi menerima satuan detik, menit, jam, dan hari.

```text
10s       = 10 seconds
5m        = 5 minutes
1h        = 1 hour
1d        = 1 day
30        = 30 seconds
1m30s     = 90 seconds
```

Contoh penggunaan:

```text
/fskill start 10s 5m
/fskill start 1m30s 2h
/fskill start 30 1d
```

Pastikan setidaknya terdapat satu Speedrunner online yang ditetapkan sebelum memulai match.

## Permissions

| Permission | Default | Description |
|---|---|---|
| `fantasy.admin` | Operator | Mengelola role, kit, GUI, ability permission, dan match. |
| `fantasy.use` | Semua pemain | Mengakses GUI atau skill yang diizinkan. |

Permission tambahan dapat diatur menggunakan sistem permission plugin server.

## Configuration

File konfigurasi utama:

```text
plugins/FantasyElements/config.yml
```

Pengaturan utama mencakup:

- `debug-effects`: mengaktifkan log diagnostik efek.
- `glow`: pengaturan glow Speedrunner.
- `teams`: warna nametag setiap role.
- `kits`: armor dan item awal.
- `skills`: durasi, cooldown, radius, damage, suara, dan partikel.
- `game`: suara countdown dan pengaturan match.

Setelah mengubah konfigurasi, jalankan:

```text
/fskill reload
```

Gunakan backup sebelum mengubah konfigurasi pada server yang sedang aktif.

## Verification and Testing

Build yang berhasil tidak otomatis menjamin plugin bebas bug. Sebelum digunakan pada server produksi, lakukan pengujian berikut:

- Build dengan `mvn clean package`.
- Pastikan plugin dimuat tanpa error pada log server.
- Uji startup dengan PacketEvents terpasang dan tidak terpasang.
- Periksa transform, penyembunyian equipment, dan pemulihan armor.
- Uji freeze selama 100 tick dan efek Slowness sesudahnya.
- Uji transisi countdown, pemberian skill item, cooldown, dan eliminasi.
- Uji friendly fire, perlindungan item, scoreboard, kondisi kemenangan, serta cleanup setelah match.
- Uji pemain keluar saat transform atau freeze berlangsung.
- Periksa kembali mode permainan dan inventaris setelah match berakhir.

Kompatibilitas dan status bebas bug hanya boleh dinyatakan setelah build serta pengujian runtime yang relevan berhasil.

## Source Distribution

Paket source-only berisi kode Java, `pom.xml`, `plugin.yml`, dan `config.yml`. Paket ini tidak berisi JAR hasil kompilasi, installer, atau skrip build otomatis.

## License

Proyek ini dilisensikan di bawah **MIT License**.

```
MIT License

Copyright (c) 2026 ranzplugins

Permission is hereby granted, free of charge, to any person obtaining a copy
of this software and associated documentation files (the "Software"), to deal
in the Software without restriction, including without limitation the rights
to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
copies of the Software, and to permit persons to whom the Software is
furnished to do so, subject to the following conditions:

The above copyright notice and this permission notice shall be included in all
copies or substantial portions of the Software.

THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN THE
SOFTWARE
```
