<p align="center">
  <img src="app/src/main/res/drawable/ic_launcher.png" alt="Dizdar Launcher Logo" width="110" />
</p>

<h1 align="center">Dizdar Launcher (v2.3.0)</h1>

<p align="center">
  <strong>Android TV, Google TV ve Android Box cihazlar için ultra hafif, reklamsız, hızlı ve modern başlatıcı (Launcher) + kaldırılabilir TV Tarayıcısı &amp; TV Dosya Yöneticisi</strong><br/>
  <em>Ultra-lightweight, ad-free, fast, and modern home launcher + removable TV Web Browser &amp; TV File Manager for Android TV, Google TV, and Android Box devices</em>
</p>

<p align="center">
  <a href="#türkçe">TR — Türkçe</a> •
  <a href="#english">EN — English</a> •
  <a href="https://github.com/edizdar/Dizdar-Launcher/releases/latest">⬇️ İndir / Download (v2.3.0)</a>
</p>

<p align="center">
  <img src="t4.png" alt="Dizdar Launcher TV Home Screen" width="820" />
</p>

---

<a name="türkçe"></a>
## Türkçe (TR)

### Neden Dizdar Launcher?
Dizdar Launcher, reklam ve öneri karmaşasıyla yavaşlayan standart Android TV / Google TV arayüzlerinin yerine geçmek üzere tasarlanmış, **sıfır arka plan yüküne sahip**, kumanda (D-pad) odaklı ve modern bir TV başlatıcısıdır.

### Öne Çıkan Özellikler (`v2.3.0`)
- **Evrensel Cihaz Uyumluluğu (Android 7.0 – 16):** Android TV, Google TV, Xiaomi Mi Box/TV, Sony, Philips, TCL, Vestel, Arçelik, Beko, Nvidia Shield, Fire TV ve tüm Amlogic/Rockchip Android Box cihazlarla tam uyumludur.
- **Stok Launcher Kalkanı (Zero Flash):** Android'in `stopAppSwitches()` 5 saniye kilidini ve yeni Google TV güncellemelerini aşan akıllı erişilebilirlik yönlendirmesi + `TYPE_ACCESSIBILITY_OVERLAY` geçiş kalkanı sayesinde HOME tuşuna basıldığında stok launcher araya girmez.
- **Kaldırılabilir TV Dosya Yöneticisi (Dizdar Dosya — YENİ!):**
  - Ayrı `:files` sürecinde çalışır; kapattığınızda **Launcher'da 0 MB RAM** bırakır. İstediğinizde tek tıkla kaldırıp geri yükleyebilirsiniz.
  - **Tek Ekrana Sığan Renkli 6 Sütunlu TV Dashboard:** Dahili Depolama + USB sürücülerinin alan özeti, **Tüm APK'lar**, **İndirilenler**, **Resimler**, **Videolar** (`.m3u` / `.m3u8` dahil), **Müzik**, **Belgeler**, **Sıkıştırılmış (ZIP)**, **Analiz (En Büyük Dosyalar)**, **Uzaktan Yönetim**, **Bluetooth**, **Bulut Sürücü** ve **Geri Dönüşüm Kutusu**.
  - **Sabit Sol Menü & `⌂ Ana Sayfa`:** Herhangi bir klasöre veya kategoriye girdiğinizde soldaki sabit menüden ana sayfaya dönmeden diğer kategorilere anında geçebilirsiniz.
  - **Gerçek Resim & Video Önizlemeleri (Thumbnail) + Dahili Tam Ekran Resim Görüntüleyici:** Izgara ve Liste görünümünde düşük bellekli LRU önbellekli gerçek önizlemeler; harici uygulamaya çıkmadan kumandadan **Sol / Sağ** ile fotoğraflar arasında geçiş ve **Geri** ile tam kaldığınız yere anında dönüş.
  - **Uzaktan Yönetim (Streaming Web Transfer & FTP Sunucusu):** Ekstra kütüphane olmadan telefon veya bilgisayardan tarayıcıyla (`http://TV-IP:8080`, doğrudan diske akışlı OOM-korumalı yükleme) veya Windows Gezgini / FileZilla (`ftp://TV-IP:2121`) ile dosya aktarımı.
  - **Dahili Bluetooth Paneli, Geri Dönüşüm Kutusu (`.DizdarTrash/`), ZIP Çıkarma, Çoklu Seçim ve Sıralama (Ad / Boyut / Tarih).**
- **Kaldırılabilir Yerleşik TV Tarayıcısı (Dizdar Browser):**
  - Ayrı `:browser` sürecinde çalışır; kapattığınızda **Launcher'da 0 MB RAM** bırakır.
  - **TV Kumanda Sanal Fare İmleci**, **`⌂` Ana Sayfa**, akıllı **Google Arama & Adres Çubuğu** (`⌫` tek tıkla temizleme), kendi eklediğiniz **Yer İmleri (`☆ / ★`)**, hafif reklam/popup engelleyici ve doğrudan **APK indirme & kurma** desteği.
  - **BrowseHere Tarzı M3U8 / MP4 / IPTV Akış Yakalama & Media3 ExoPlayer:** Gezindiğiniz sitede video akışı yakalandığında sağda otomatik seçim paneli açılır (*Sadece Videoyu Oynat* veya *Siteden Devam Et*). Yerleşik **Media3 ExoPlayer** ile reklamsız tam ekran izleme, **Oynatma Kalitesi (`Otomatik / 1080p / 720p...`)**, **Oynatma Hızı (`0.5x – 2.0x`)**, `-10s / +10s` sarma, **IPTV (M3U) listeleri** ve arka plandaki site oynatıcısını otomatik durdurma.
- **Ayrıştırılmış Özel Simgeler:** Dizdar Launcher, Dizdar Browser ve Dizdar Dosya için tasarım dili uyumlu, ilk bakışta ayırt edilebilen özel vektör ikonlar.
- **Dizin Seçimli Hafif Ekran Koruyucu:** Yerleşik **Dahili Depolama & USB D-pad Dizin Gezgini** ile fotoğraf slayt gösterisi veya saf siyah OLED saat ekran koruyucu (`Kapalı / 2 / 5 / 10 / 15 dk`).
- **Media Viewer Akıllı Entegrasyonu:** USB bellek takıldığında öncelikli olarak [Media Viewer](https://github.com/edizdar/MediaViewer) açılır; cihazda kurulu değilse Launcher Ayarları'ndan tek tıkla en güncel sürümü indirip kurabilirsiniz.
- **Çift Dil (TR / EN) & Manuel GitHub Güncelleme Kontrolü:** Ayarlardan anında Türkçe/İngilizce geçişi ve sıfır arka plan yüküyle tek tıkla güncelleme kontrolü.

### Kurulum ve Kullanım Kılavuzu
1. [Son Sürüm (v2.3.0) APK](https://github.com/edizdar/Dizdar-Launcher/releases/latest) dosyasını indirin ve TV/Box cihazınıza kurun.
2. Uygulamayı açtığınızda üstte beliren **"Varsayılan Yap"** uyarısına (veya *Launcher Ayarları → Dizdar Launcher'ı Varsayılan Yap*) tıklayın.
3. TV Ayarları → **Erişilebilirlik (Accessibility)** menüsünden **Dizdar Launcher** servisini **AÇIK** konuma getirin.
   - *Android 13+ cihazlarda "Kısıtlanmış Ayar" uyarısı çıkarsa: Ayarlar → Uygulamalar → Dizdar Launcher → Kısıtlanmış ayarlara izin ver.*
4. Herhangi bir uygulama kartı üzerinde **OK tuşuna uzun basarak** (veya **MENU** tuşuyla) *Favorilere Ekle, Taşı, Uygulama Bilgisi, Kaldır* menüsüne erişebilirsiniz.

---

<a name="english"></a>
## English (EN)

### Why Dizdar Launcher?
Dizdar Launcher is an **ultra-lightweight, zero-background-bloat**, D-pad-first launcher designed to replace cluttered, ad-heavy stock Android TV and Google TV home screens.

### Key Features (`v2.3.0`)
- **Universal TV & Box Compatibility (Android 7.0 – 16):** Works seamlessly across Android TV, Google TV, Xiaomi Mi Box/TV, Sony, Philips, TCL, Hisense, Nvidia Shield, Fire TV, and generic Amlogic/Rockchip Android Boxes.
- **Stock Launcher Shield:** Combines `PendingIntent` (Android 14–16 BAL), smart retry, boot-reconnect check, and a `TYPE_ACCESSIBILITY_OVERLAY` transition shield so the stock launcher never flashes in front of you.
- **Removable Built-in TV File Manager (Dizdar Dosya — NEW!):**
  - Runs in an isolated `:files` process (0 MB RAM left on the launcher when closed) with zero external library bloat and one-click remove/restore.
  - **Compact 6-Column Colorful TV Dashboard:** Fits cleanly on one TV screen with Internal + USB storage usage, **All APKs**, **Downloads**, **Images**, **Videos** (including `.m3u` / `.m3u8`), **Music**, **Documents**, **Archives (ZIP)**, **Storage Analysis (Largest Files)**, **Remote Management**, **Bluetooth**, **Cloud Drives**, and **Recycle Bin**.
  - **Persistent Left Sidebar & `⌂ Home`:** Switch directly between storage roots, categories, Web/FTP, Bluetooth, Cloud, and Recycle Bin from any inner view without returning to the dashboard.
  - **Real Image & Video Thumbnails + Built-in Full-Screen Image Viewer:** Memory-safe LRU-cached thumbnails in both Grid and List views, plus an instant D-pad Left/Right image viewer that returns to your exact folder on Back.
  - **Remote Management (Streaming Web Transfer & Passive FTP Server):** Transfer files from any PC or phone browser (`http://TV-IP:8080`, disk-streamed OOM-safe uploads) or FTP client (`ftp://TV-IP:2121`, Windows Explorer / FileZilla) with zero third-party dependencies.
  - **In-App Bluetooth Panel, `.DizdarTrash/` Recycle Bin, Zip-Slip-Safe Unzip, Multi-Select & Sort (Name / Size / Date).**
- **Removable Built-in TV Web Browser (Dizdar Browser):**
  - Runs in an isolated `:browser` process (0 MB RAM left on the launcher when closed).
  - **D-pad Virtual Mouse Cursor**, **`⌂` Home button**, native TV **Google Search & Address Bar** with one-click clear (`⌫`), user-managed **Bookmarks (`☆ / ★`)**, ad/popup blocking, and direct **APK download & install**.
  - **BrowseHere-style M3U8 / MP4 / IPTV Sniffing & Media3 ExoPlayer:** Automatic side prompt on stream detection, **Video Quality (`Auto / 1080p / 720p...`)**, **Playback Speed (`0.5x – 2.0x`)**, `-10s / +10s` seek, **IPTV (M3U) playlists**, and automatic background WebView pausing.
- **Distinct Custom Vector Icons** for Dizdar Launcher, Dizdar Browser, and Dizdar Dosya.
- **Folder-Based Photo & OLED Screensaver**, **Smart Media Viewer Integration**, **Bilingual UI (TR / EN)**, and **On-Demand GitHub Updater**.

### Quick Setup
1. Download and install the latest APK from [GitHub Releases](https://github.com/edizdar/Dizdar-Launcher/releases/latest).
2. Open Dizdar Launcher and select **"Set as Default"** (or *Launcher Settings → Set Dizdar Launcher as Default*).
3. Enable **Dizdar Launcher** under Android TV **Settings → Accessibility**.
   - *On Android 13+, if "Restricted Setting" appears, go to Settings → Apps → Dizdar Launcher → Allow restricted settings.*
4. **Long-press OK** (or press **MENU**) on any app card for *Favorite, Move, App Info, or Uninstall*.

---

## Geliştirici & Lisans / Developer & License

- **Geliştirici / Developer:** **Erol Dizdar**
- **Web Sitesi / Website:** [https://www.eroldizdar.tr](https://www.eroldizdar.tr)
- **Lisans / License:** [MIT License](LICENSE) — © 2026 Erol Dizdar
