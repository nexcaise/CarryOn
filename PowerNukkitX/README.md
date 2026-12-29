# CarryOn untuk PowerNukkitX

Porting mod **CarryOn** (Minecraft Java Edition, oleh Tschipp & kontributor, LGPLv3) ke **PowerNukkitX** — software server Minecraft Bedrock Edition dengan API mirip Bukkit.

> Status: **versi pertama (source-level)**. Kode ditulis berdasarkan API PowerNukkitX 3.0.x (target rilis 3.0.8, Java 21) dan diverifikasi silang terhadap source PowerNukkitX. **Belum terkompilasi/teruji di server langsung** — silakan build dan uji; laporkan error runtime bila ada.

## Cara pakai

Di Bedrock tidak ada keybind klien; tombol carry diganti dengan **sneak**:

1. Kosongkan **kedua tangan** (main hand dan offhand).
2. **Sneak** (Shift di keyboard / tombol jongkok di mobile & controller) lalu **klik kanan** blok atau entity dalam jangkauan.
   - Blok tile-entity (chest, furnace, dll.) dan entity terangkat; entity yang terlalu besar, hostile (survival), atau masuk blacklist ditolak.
   - Player lain bisa diangkat bila pengaturan `pickup-players: true`.
3. Klik kanan lagi untuk menaruh — klik blok untuk menempatkan di sisi blok tersebut, klik tanah untuk menaruh blok yang dibawa, klik entity untuk menumpuk (stacking).
4. Saat membawa, hotbar terkunci dan kecepatan gerak berkurang (slowness). Menyerang/menghancurkan blok diblokir (kecuali `hit-while-carrying: true`).

Blok yang dibawa divisualkan dengan entity tiruan di atas kepala carrier (falling block untuk blok non-fallable, item display untuk blok fallable, salinan entity untuk entity). Player yang dibawa di-pin di atas kepala carrier.

## Command

| Command | Fungsi |
|---|---|
| `/carryon` | Info item di tangan utama |
| `/carryon debug [player]` | Debug data yang dibawa (butuh `carryon.admin`) |
| `/carryon clear [player]` | Menaruh/membersihkan carry; target player lain butuh `carryon.admin` |
| `/carryon place [player]` | Menaruh paksa bawaan ke dunia (butuh `carryon.admin`) |

Permission: `carryon.command` (default true), `carryon.admin` (default op).

## Konfigurasi

`plugins/CarryOn/config.yml` — key dan default mengikuti CarryConfig Java edition, dengan identifier Bedrock (`minecraft:…`); tambahkan awalan `minecraft:` bila perlu, wildcard `*` didukung, dan entri `#tag` didukung untuk blok.

Tambahan khusus PowerNukkitX:

| Key | Default | Keterangan |
|---|---|---|
| `settings.require-sneak-to-pickup` | `true` | Harus sneak (Shift) untuk mengangkat |
| `settings.action-cooldown-ticks` | `8` | Jeda antar aksi angkat/taruh (mencegah klik ditahan langsung mengangkat kembali) |
| `settings.display-entities` | `true` | Visualisasi bawaan di atas kepala |

Data bawaan tersimpan di `plugins/CarryOn/carried-data.yml` (Base64 NBT) sehingga tetap ada setelah restart server. Player yang sedang dibawa tidak dipersist (mereka dikeluarkan saat carrier disconnect).

## Perbedaan dengan versi Java

- **Tidak ada keybind klien / paket clientbound** — diganti sneak + klik kanan tangan kosong.
- **Rendering klien** (model 3D di atas kepala, pose lengan) diganti display entity server-side.
- **Scripting** (`use-scripts`, subcommand `scripting`) tidak diporting (fitur Java-edition yang bergantung pada datapack/GraalVM).
- **Carried player** tidak bisa memakai sistem riding Bedrock (player tidak rideable), jadi di-pin per-tick di atas carrier; mereka tidak bisa bergerak sendiri selama dibawa.
- **Data tags** (`#carryon:blacklisted_blocks` dst.) tidak ada di Bedrock; gunakan daftar blacklist/whitelist di `config.yml`.
- Permission per-blok `carryon.block.<id>` dan klien-config (facePlayer, dsb.) tidak ada padanannya.

## Build

Butuh JDK 21 dan Maven:

```bash
cd PowerNukkitX
mvn package
```

Hasil: `target/CarryOn-PNX-2.13.1-pnx.1.jar` — salin ke folder `plugins/` server PowerNukkitX 3.0.x.

```xml
<!-- dependency (sudah ada di pom.xml) -->
<repository>
    <id>powernukkitx-repo</id>
    <url>https://repo.powernukkitx.org/releases</url>
</repository>
<dependency>
    <groupId>org.powernukkitx</groupId>
    <artifactId>server</artifactId>
    <version>3.0.8-SNAPSHOT</version>
    <scope>provided</scope>
</dependency>
```

## Lisensi

Port ini adalah karya turunan dari [CarryOn](https://github.com/tschipp/CarryOn) oleh Tschipp dan kontributor, dilisensikan di bawah **GNU LGPLv3** — lisensi yang sama dengan proyek aslinya.
