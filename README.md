<p align="center">
  <img src="app/src/main/res/drawable/ic_launcher.png" alt="Dizdar Launcher Logo" width="110" />
</p>

<h1 align="center">Dizdar Launcher (v2.2.0)</h1>

<p align="center">
  <strong>Android TV, Google TV ve Android Box cihazlar için ultra hafif, reklamsız, hızlı ve modern başlatıcı (Launcher) + kaldırılabilir TV Tarayıcısı</strong><br/>
  <em>Ultra-lightweight, ad-free, fast, and modern home launcher + removable TV Web Browser for Android TV, Google TV, and Android Box devices</em>
</p>

<p align="center">
  <a href="#türkçe">🇹🇷 Türkçe</a> •
  <a href="#english">🇬🇧 English</a> •
  <a href="https://github.com/edizdar/Dizdar-Launcher/releases/latest">⬇️ İndir / Download (v2.2.0)</a>
</p>

<p align="center">
  <img src="t4.png" alt="Dizdar Launcher TV Home Screen" width="820" />
</p>

---

<a name="türkçe"></a>
## 🇹🇷 Türkçe

### Neden Dizdar Launcher?
Dizdar Launcher, reklam ve öneri karmaşasıyla yavaşlayan standart Android TV / Google TV arayüzlerinin yerine geçmek üzere tasarlanmış, **sıfır arka plan yüküne sahip**, kumanda (D-pad) odaklı ve modern bir TV başlatıcısıdır.

### Öne Çıkan Özellikler (`v2.2.0`)
- **Evrensel Cihaz Uyumluluğu (Android 7.0 – 16):** Android TV, Google TV, Xiaomi Mi Box/TV, Sony, Philips, TCL, Vestel, Arçelik, Beko, Nvidia Shield, Fire TV ve tüm Amlogic/Rockchip Android Box cihazlarla tam uyumludur.
- **Stok Launcher Kalkanı (Zero Flash):** Android'in `stopAppSwitches()` 5 saniye kilidini ve yeni Google TV güncellemelerini aşan akıllı erişilebilirlik yönlendirmesi + `TYPE_ACCESSIBILITY_OVERLAY` geçiş kalkanı sayesinde HOME tuşuna basıldığında stok launcher araya girmez.
- **Kaldırılabilir Yerleşik TV Tarayıcısı (Dizdar Browser):**
  - Ayrı `:browser` sürecinde çalışır; kapattığınızda **Launcher'da 0 MB RAM** bırakır. İstediğinizde uzun basıp **Kaldır** veya *Launcher Ayarları* üzerinden tüm verileriyle tek tıkla kaldırıp geri yükleyebilirsiniz.
  - **TV Kumanda Sanal Fare İmleci**, akıllı **Google Arama & Adres Çubuğu** (`⌫` tek tıkla temizleme), kendi eklediğiniz **Yer İmleri (`☆ / ★`)**, hafif reklam/popup engelleyici ve doğrudan **APK indirme & kurma** desteği.
  - **BrowseHere Tarzı M3U8 / MP4 / IPTV Akış Yakalama & Media3 ExoPlayer:** Gezindiğiniz sitede video akışı yakalandığında sağda otomatik seçim paneli açılır (*Sadece Videoyu Oynat* veya *Siteden Devam Et*). Yerleşik **Media3 ExoPlayer** ile reklamsız tam ekran izleme, **Oynatma Kalitesi (`Otomatik / 1080p / 720p...`)**, **Oynatma Hızı (`0.5x – 2.0x`)**, `-10s / +10s` sarma, **IPTV (M3U) listeleri** ve arka plandaki site oynatıcısını otomatik durdurma.
- **Dizin Seçimli Hafif Ekran Koruyucu:**
  - Yerleşik **Dahili Depolama & USB D-pad Dizin Gezgini** ile harici dosya yöneticisine ihtiyaç duymadan cihazdaki herhangi bir fotoğraf klasörünü seçip bellek dostu slayt gösterisi başlatabilirsiniz.
  - Dizin seçilmezse OLED yanmasını önleyen saf siyah saat ekran koruyucu devreye girer (`Kapalı / 2 / 5 / 10 / 15 dk`).
- **Media Viewer Akıllı Entegrasyonu:** USB bellek takıldığında öncelikli olarak [Media Viewer](https://github.com/edizdar/MediaViewer) açılır; cihazda kurulu değilse Launcher Ayarları'ndan tek tıkla en güncel sürümü indirip kurabilirsiniz (0 MB APK şişmesi).
- **Yeni Logolu Koyu Obsidian Arka Plan & Kişiselleştirme:** Özel tasarlanmış koyu Obsidian-Cyan duvar kağıdı + logo filigranı, 6–11 sütun, 4 ikon boyutu, favori satırı, manuel sıralama, uygulama gizleme, 5 tema ve özel duvar kağıdı.
- **Çift Dil (TR / EN) & Manuel GitHub Güncelleme Kontrolü:** Ayarlardan anında Türkçe/İngilizce geçişi ve sıfır arka plan yüküyle tek tıkla güncelleme kontrolü.

### Kurulum ve Kullanım Kılavuzu
1. [Son Sürüm (v2.2.0) APK](https://github.com/edizdar/Dizdar-Launcher/releases/latest) dosyasını indirin ve TV/Box cihazınıza kurun.
2. Uygulamayı açtığınızda üstte beliren **"Varsayılan Yap"** uyarısına (veya *Launcher Ayarları → Dizdar Launcher'ı Varsayılan Yap*) tıklayın.
3. TV Ayarları → **Erişilebilirlik (Accessibility)** menüsünden **Dizdar Launcher** servisini **AÇIK** konuma getirin.
   - *Android 13+ cihazlarda "Kısıtlanmış Ayar" uyarısı çıkarsa: Ayarlar → Uygulamalar → Dizdar Launcher → Kısıtlanmış ayarlara izin ver.*
4. Herhangi bir uygulama kartı üzerinde **OK tuşuna uzun basarak** (veya **MENU** tuşuyla) *Favorilere Ekle, Taşı, Uygulama Bilgisi, Kaldır* menüsüne erişebilirsiniz.

---

<a name="english"></a>
## 🇬🇧 English

### Why Dizdar Launcher?
Dizdar Launcher is an **ultra-lightweight, zero-background-bloat**, D-pad-first launcher designed to replace cluttered, ad-heavy stock Android TV and Google TV home screens.

### Key Features (`v2.2.0`)
- **Universal TV & Box Compatibility (Android 7.0 – 16):** Works seamlessly across Android TV, Google TV, Xiaomi Mi Box/TV, Sony, Philips, TCL, Hisense, Nvidia Shield, Fire TV, and generic Amlogic/Rockchip Android Boxes.
- **Stock Launcher Shield:** Combines `PendingIntent` (Android 14–16 BAL), smart retry, boot-reconnect check, and a `TYPE_ACCESSIBILITY_OVERLAY` transition shield so the stock launcher never flashes in front of you.
- **Removable Built-in TV Web Browser (Dizdar Browser):**
  - Runs in an isolated `:browser` process (0 MB RAM left on the launcher when closed) and can be completely removed (clearing all data) or restored in one click.
  - **D-pad Virtual Mouse Cursor**, native TV **Google Search & Address Bar** with one-click clear (`⌫`), user-managed **Bookmarks (`☆ / ★`)**, ad/popup blocking, and direct **APK download & install**.
  - **BrowseHere-style M3U8 / MP4 / IPTV Sniffing & Media3 ExoPlayer:** Automatically shows a non-intrusive side prompt when a stream is detected (*Play Video Only* or *Continue on Site*). Built-in **Media3 ExoPlayer** supports **Video Quality selection (`Auto / 1080p / 720p...`)**, **Playback Speed (`0.5x – 2.0x`)**, `-10s / +10s` seek, **IPTV (M3U) playlists**, and automatic background WebView pausing so audio never overlaps.
- **Folder-Based Photo & OLED Screensaver:** Built-in **Internal Storage & USB D-pad Folder Browser** for downsampled photo slideshows, plus a burn-in safe pure-black OLED clock fallback (`Off / 2m / 5m / 10m / 15m`).
- **Smart Media Viewer Integration:** Prioritizes [Media Viewer](https://github.com/edizdar/MediaViewer) for USB drives and offers one-click latest-release installation from GitHub with zero APK bloat.
- **Default Dark Obsidian Logo Wallpaper, Bilingual UI (TR/EN) & On-Demand GitHub Updater.**

### Quick Setup
1. Download and install the latest APK from [GitHub Releases](https://github.com/edizdar/Dizdar-Launcher/releases/latest).
2. Open Dizdar Launcher and select **"Set as Default"** (or *Launcher Settings → Set Dizdar Launcher as Default*).
3. Enable **Dizdar Launcher** under Android TV **Settings → Accessibility**.
   - *On Android 13+, if "Restricted Setting" appears, go to Settings → Apps → Dizdar Launcher → Allow restricted settings.*
4. **Long-press OK** (or press **MENU**) on any app card for *Favorite, Move, App Info, or Uninstall*.

---

## 👨‍💻 Geliştirici & Lisans / Developer & License

- **Geliştirici / Developer:** **Erol Dizdar**
- **Web Sitesi / Website:** [https://www.eroldizdar.tr](https://www.eroldizdar.tr)
- **Lisans / License:** [MIT License](LICENSE) — © 2026 Erol Dizdar
