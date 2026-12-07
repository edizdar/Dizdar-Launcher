<p align="center">
  <img src="app/src/main/res/drawable/ic_launcher.png" alt="Dizdar Launcher Logo" width="110" />
</p>

<h1 align="center">Dizdar Launcher (v2.5.1)</h1>

<p align="center">
  <strong>Android TV, Google TV ve Android Box cihazlar için ultra hafif, reklamsız, hızlı ve modern başlatıcı (Launcher) + TV Tarayıcısı, TV Dosya Yöneticisi &amp; Dizdar Mağaza</strong><br/>
  <em>Ultra-lightweight, ad-free, fast, and modern home launcher + removable TV Web Browser, TV File Manager &amp; Dizdar Store for Android TV, Google TV, and Android Box devices</em>
</p>

<p align="center">
  <a href="#türkçe">TR — Türkçe</a> •
  <a href="#english">EN — English</a> •
  <a href="https://github.com/edizdar/Dizdar-Launcher/releases/latest">⬇️ İndir / Download (v2.5.1)</a>
</p>

<p align="center">
  <img src="t4.png" alt="Dizdar Launcher TV Home Screen" width="820" />
</p>

---

<a name="türkçe"></a>
## Türkçe (TR)

### Neden Dizdar Launcher?
Dizdar Launcher, reklam ve öneri karmaşasıyla yavaşlayan standart Android TV / Google TV arayüzlerinin yerine geçmek üzere tasarlanmış, **sıfır arka plan yüküne sahip**, kumanda (D-pad) odaklı ve modern bir TV başlatıcısıdır.

### Öne Çıkan Özellikler (`v2.5.1`)
- **Android TV Tarzı Kategorili Ayarlar & Dahili Özel DNS (DNS-over-TLS — YENİ!):**
  - 7 düzenli ana kategori (*Görünüm & Tema, Uygulamalar & Mağaza, Ekran Koruyucu, Özel DNS (DoT), Dil, Sistem & Varsayılan, Güncelleme & Hakkında*) ve tek basışta anlık Geri dönüş.
  - **Dahili Özel DNS Yöneticisi:** Cloudflare (`one.one.one.one`), AdGuard, Google, Quad9, Mullvad, özel DoT sunucu ve TCP 853 hız testi.
- **Otomatik Media Viewer Kontrolü & Kurulumu (YENİ!):** Launcher açıldığında cihazda [Media Viewer](https://github.com/edizdar/MediaViewer) kurulu değilse otomatik öneri penceresiyle son sürümü tek tıkla indirip kurmanızı sağlar.
- **Evrensel Cihaz Uyumluluğu (Android 7.0 – 16):** Android TV, Google TV, Xiaomi Mi Box/TV, Sony, Philips, TCL, Vestel, Arçelik, Beko, Nvidia Shield, Fire TV ve tüm Amlogic/Rockchip Android Box cihazlarla tam uyumludur.
- **Stok Launcher Kalkanı (Zero Flash):** Android'in `stopAppSwitches()` 5 saniye kilidini ve yeni Google TV güncellemelerini aşan akıllı erişilebilirlik yönlendirmesi + `TYPE_ACCESSIBILITY_OVERLAY` geçiş kalkanı sayesinde HOME tuşuna basıldığında stok launcher araya girmez.
- **Otomatik Güncelleme Bildirimi (Ana Ekran Banner'ı — YENİ!):**
  - Açılışta tek seferlik, sistemi yormayan sessiz kontrol yapar; GitHub'da daha yeni bir sürüm varsa ana ekranın üstünde kapatılabilir bildirim çubuğu ve tek tıkla **İndir & Kur** düğmesi gösterir.
- **Dizdar Mağaza — Erol Dizdar GitHub APK Uygulamaları (YENİ!):**
  - Ana ekranda özel **16:9 TV Banner** kartıyla ve *Launcher Ayarları* içinde yer alır.
  - `github.com/edizdar` üzerindeki APK yayınlı tüm uygulamaları dinamik olarak tarayıp listeler; tek tıkla son sürümü indirip kurabilirsiniz.
- **Kaldırılabilir TV Dosya Yöneticisi (Dizdar Dosya):**
  - Ayrı `:files` sürecinde çalışır; kapattığınızda **Launcher'da 0 MB RAM** bırakır.
  - **Tek Ekrana Sığan 6 Sütunlu TV Dashboard & Sabit Sol Menü:** Dahili Depolama + USB, Tüm APK'lar, İndirilenler, Resimler, Videolar (`.m3u` / `.m3u8` dahil), Müzik, Belgeler, Sıkıştırılmış (ZIP), **Kategori Bazlı Depolama Analizi** (dosya adedi + toplam boyut + oran çubukları + en büyük 25 dosya), Uzaktan Yönetim, Dahili Bluetooth Paneli, Bulut Sürücü (kurulu uygulama öncelikli) ve Geri Dönüşüm Kutusu (`.DizdarTrash/`).
  - **Gerçek Gezinme Geçmişi (Back Stack):** Tüm menü ve alt klasör geçişlerinde kumanda **Geri** tuşu adım adım bir önceki ekrana döner.
  - **Gerçek Resim & Video Önizlemeleri (Thumbnail) + Dahili Tam Ekran Resim Görüntüleyici:** Izgara ve Liste görünümünde düşük bellekli LRU önbellekli gerçek önizlemeler; harici uygulamaya çıkmadan kumandadan **Sol / Sağ** ile fotoğraflar arasında geçiş.
  - **Streaming Web Transfer (`http://TV-IP:8080`) & Pasif FTP Sunucusu (`ftp://TV-IP:2121`).**
- **Kaldırılabilir Yerleşik TV Tarayıcısı (Dizdar Browser):**
  - Ayrı `:browser` sürecinde çalışır; kapattığınızda **Launcher'da 0 MB RAM** bırakır.
  - **TV Kumanda Sanal Fare İmleci**, **`⌂` Ana Sayfa**, **`🧹` Tek Tıkla Geçmiş/Çerez/Önbellek Temizleyici**, sistem geneli **`http`/`https` (`ACTION_VIEW`) & doğrudan APK indirme desteği**, oturum bazlı **SSL Sertifika Uyarısı**, 3. parti çerez desteği, Google Arama & Adres Çubuğu (`⌫`), kullanıcı Yer İmleri (`☆ / ★`), hafif reklam/popup engelleyici, **M3U8 / MP4 / IPTV Akış Yakalama** ve **Media3 ExoPlayer** (kalite seçici, hız `0.5x – 2.0x`, `-10s / +10s` sarma).
- **Tam Ekran 16:9 Özel TV Banner'ları:** Dizdar Browser, Dizdar Dosya ve Dizdar Mağaza için ana ekran kartlarını kenardan kenara dolduran, ilk bakışta ayırt edilen özel vektör TV Banner'ları.
- **Dizin Seçimli Hafif Ekran Koruyucu, Media Viewer Akıllı Entegrasyonu & Çift Dil (TR / EN).**

### Kurulum ve Kullanım Kılavuzu
1. [Son Sürüm (v2.5.1) APK](https://github.com/edizdar/Dizdar-Launcher/releases/latest) dosyasını indirin ve TV/Box cihazınıza kurun.
2. Uygulamayı açtığınızda üstte beliren **"Varsayılan Yap"** uyarısına (veya *Launcher Ayarları → Dizdar Launcher'ı Varsayılan Yap*) tıklayın.
3. TV Ayarları → **Erişilebilirlik (Accessibility)** menüsünden **Dizdar Launcher** servisini **AÇIK** konuma getirin.
   - *Android 13+ cihazlarda "Kısıtlanmış Ayar" uyarısı çıkarsa: Ayarlar → Uygulamalar → Dizdar Launcher → Kısıtlanmış ayarlara izin ver.*
4. Herhangi bir uygulama kartı üzerinde **OK tuşuna uzun basarak** (veya **MENU** tuşuyla) *Favorilere Ekle, Taşı, Uygulama Bilgisi, Kaldır* menüsüne erişebilirsiniz.

---

<a name="english"></a>
## English (EN)

### Why Dizdar Launcher?
Dizdar Launcher is an **ultra-lightweight, zero-background-bloat**, D-pad-first launcher designed to replace cluttered, ad-heavy stock Android TV and Google TV home screens.

### Key Features (`v2.5.1`)
- **Android TV-Style Categorized Settings & Built-in Private DNS (DoT — NEW!):** 7 clean top-level categories with instant single-press Back navigation, plus built-in DNS-over-TLS switching (`Cloudflare one.one.one.one`, `AdGuard`, `Google`, `Quad9`, `Mullvad`, custom DoT, and TCP 853 latency test).
- **Automatic Media Viewer Check & One-Click Install Prompt (NEW!):** Prompts first-time users to install the latest [Media Viewer](https://github.com/edizdar/MediaViewer) directly from GitHub if not yet installed.
- **Universal TV & Box Compatibility (Android 7.0 – 16):** Works seamlessly across Android TV, Google TV, Xiaomi Mi Box/TV, Sony, Philips, TCL, Hisense, Nvidia Shield, Fire TV, and generic Amlogic/Rockchip Android Boxes.
- **Stock Launcher Shield:** Combines `PendingIntent` (Android 14–16 BAL), smart retry, boot-reconnect check, and a `TYPE_ACCESSIBILITY_OVERLAY` transition shield so the stock launcher never flashes in front of you.
- **Automatic Startup Update Notification Banner (NEW!):** One-shot, non-blocking check on launch (zero background polling) that shows a dismissible top banner with one-click **Download & Install** whenever a newer release is published on GitHub.
- **Dizdar Store — Erol Dizdar GitHub APK Catalog (NEW!):** Accessible directly from the Home Screen via its dedicated **16:9 TV Banner** card (and in Launcher Settings). Dynamically discovers all public `.apk` releases from `github.com/edizdar` for one-click download and installation.
- **Removable Built-in TV File Manager (Dizdar Dosya):**
  - Runs in an isolated `:files` process (0 MB RAM when closed).
  - **Compact 6-Column TV Dashboard & Persistent Left Sidebar**, **Category-Breakdown Storage Analysis** (file counts, total sizes, usage bars, and Top 25 largest files), **Full Navigation Back Stack**, **LRU-Cached Image & Video Thumbnails**, **Built-in Full-Screen Image Viewer**, **Disk-Streamed Web Transfer (`http://TV-IP:8080`)**, **Passive FTP Server (`ftp://TV-IP:2121`)**, **In-App Bluetooth Panel**, **Smart Cloud Launcher**, **`.DizdarTrash/` Recycle Bin**, and **Zip-Slip-Safe Unzip**.
- **Removable Built-in TV Web Browser (Dizdar Browser):** Isolated `:browser` process with D-pad Virtual Mouse Cursor, `⌂` Home button, `🧹` one-click history/cookies/cache cleaner, system-wide `http`/`https` `ACTION_VIEW` & direct APK download handler, per-session SSL warning dialog, 3rd-party cookies, M3U8/MP4/IPTV stream sniffing, and **Media3 ExoPlayer** (quality selector, playback speed `0.5x – 2.0x`, seek).
- **Full-Bleed 16:9 Custom TV Banners** for Dizdar Browser, Dizdar Dosya, and Dizdar Store.
- **Folder-Based Photo & OLED Screensaver**, **Smart Media Viewer Integration**, and **Bilingual UI (TR / EN)**.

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
