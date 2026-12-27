<p align="center">
  <img src="app/src/main/res/drawable/ic_launcher.png" alt="Dizdar Launcher Logo" width="110" />
</p>

<h1 align="center">Dizdar Launcher (v2.5.12)</h1>

<p align="center">
  <strong>Android TV, Google TV, Android Box ve mobil/tablet cihazlar için ultra hafif, reklamsız, güvenli, hızlı ve modern başlatıcı (Launcher) + TV Tarayıcısı, TV Dosya Yöneticisi &amp; Dizdar Mağaza</strong><br/>
  <em>Ultra-lightweight, ad-free, hardened, fast, and modern home launcher + removable TV Web Browser, TV File Manager &amp; Dizdar Store for Android TV, Google TV, Android Box, and mobile/tablet devices</em>
</p>

<p align="center">
  <a href="#türkçe">TR — Türkçe</a> •
  <a href="#english">EN — English</a> •
  <a href="https://github.com/edizdar/Dizdar-Launcher/wiki">📖 Wiki / Kullanım Rehberi</a> •
  <a href="https://github.com/edizdar/Dizdar-Launcher/releases/latest">⬇️ İndir / Download (v2.5.12)</a>
</p>

<p align="center">
  <img src="screenshots/google_search.png" alt="Dizdar Launcher Google Search in Dizdar Browser" width="820" />
</p>

<p align="center">
  <img src="screenshots/browser_1080p.png" alt="Dizdar Browser 1080p Toolbar" width="405" />
  &nbsp;
  <img src="screenshots/files_home.png" alt="Dizdar Dosya TV File Manager" width="405" />
</p>

---

<a name="türkçe"></a>
## Türkçe (TR)

### Neden Dizdar Launcher?
Dizdar Launcher, reklam ve öneri karmaşasıyla yavaşlayan standart Android TV / Google TV arayüzlerinin yerine geçmek üzere tasarlanmış, **sıfır arka plan yüküne sahip**, kumanda (D-pad) ve dokunmatik uyumlu modern bir başlatıcıdır.

### Öne Çıkan Özellikler (`v2.5.12`)
- **Dahili Ekran Koruyucu Sistemi — `DreamService` & Çift Kaynak (YENİ!):** Android TV *Ayarlar → Cihaz Tercihleri → Ekran Koruyucu* üzerinden seçilebilir sistem ekran koruyucusu (`DreamService`) ve Launcher bekleme zamanlayıcısı tek motorda birleşti. *Launcher Ayarları → Ekran Koruyucu* menüsünden açılır (ana ekranda yer kaplamaz) ve yalnızca seçili kaynağı gösterir:
  - **Yerel Klasör:** Otomatik oluşturulan `/sdcard/Pictures/DizdarEkranKoruyucu` dizinindeki görseller.
  - **Google Fotoğraflar Paylaşılan Albümü:** Telefondan QR okutarak yerel web sayfasıyla albüm linki gönderme (`photos.app.goo.gl/...` veya `photos.google.com/share/...`), otomatik yerel önbellek (~60 MB / 100 görsel) ve periyodik yenileme.
  - **Sadece OLED Saat:** Saf siyah arka plan ve yanık korumalı piksel kaydırmalı saat (seçili kaynak boşsa diğer kaynağa geçmeden bu moda düşer).
  - Slayt süresi (`10 / 15 / 30 / 60 sn`), ölçekleme (`Crop / Fit`), sıralama (`Sıralı / Karışık`) ve saat katmanı açma/kapatma.
- **Ana Ekrandan Doğrudan Google Arama → Dizdar Browser (YENİ!):** Üst çubuktaki büyüteç simgesiyle Google'da arama yapın veya doğrudan web adresi yazıp tek tıkla Dizdar Browser'da açın.
- **Özel Klasörler & Kategoriler (YENİ!):** Uygulamaları kendi klasörlerinize (*Spor, Filmler, Oyunlar* vb.) ayırın; klasör oluşturulduğunda ana ekranda sade yatay filtre çubuğu belirir (klasör yokken ana ekran sade kalır). Ayarlar ve uygulama uzun basma menüsünden yönetilebilir ve JSON yedeğine dahildir.
- **Sade Ana Ekran & %100 Şeffaf Uygulama Etiketleri (YENİ!):** Ana ekran üst çubuğu tamamen sadeleştirildi; uygulama adları arka plan kutusu olmadan yalnızca net beyaz yazı + yumuşak gölgeyle görünür.
- **Ayarlar Durum Şeridi & Bluetooth Kumanda Pil Göstergesi (YENİ!):** Wi-Fi/LAN, Özel DNS (DoT), USB ve bağlı Bluetooth kumanda pil yüzdesi Ayarlar çekmecesinde düzenli bir durum şeridinde gösterilir.
- **R8 Release Küçültme & Kaynak Optimizasyonu (YENİ!):** Yayın (release) derlemelerinde `isMinifyEnabled = true` ve `isShrinkResources = true` ile daha küçük APK ve hızlı çalışma.
- **Tam Çift Dil (TR / EN) & Erişilebilirlik Desteği:** Başlatıcı, Ayarlar, Ekran Koruyucu, Dahili Tarayıcı, Video Oynatıcı ve Dosya Yöneticisinin tamamı Türkçe ve İngilizce destekler; tüm ikon düğmeleri TalkBack erişilebilirlik etiketlerine sahiptir.
- **Akıllı Ana Ekran Kontrolleri & Yedekleme:**
  - **Ayar / Düzen Yedekleme / Geri Yükleme (JSON)** (favoriler, uygulama sırası, özel klasörler, gizli uygulamalar, tema ve ekran koruyucu).
  - **Çoklu Ekran & Dokunmatik Uyumu:** TV overscan güvenli kenar boşlukları, telefon/tablet/TV için otomatik uyarlanan ızgara sütunları, çalışan ikon/kart boyutu ölçekleme, dokunmatik uzun basma (`combinedClickable`) ve karanlık başlangıç teması (beyaz ekran flaşı yok).
  - **Yıkıcı İşlem Onayları & Net D-pad Odak Halkaları:** Kalıcı silme, veri temizleme, modül kaldırma ve stok başlatıcıya dönüş öncesinde güvenli onay penceresi; her menüde belirgin yüksek kontrastlı odak çerçevesi.
- **Android TV Tarzı Kategorili Ayarlar & Dahili Özel DNS (DNS-over-TLS):**
  - 7 düzenli ana kategori (*Görünüm & Tema, Uygulamalar & Mağaza, Ekran Koruyucu, Özel DNS (DoT), Dil, Sistem & Varsayılan, Güncelleme & Hakkında*) ve tek basışta anlık Geri dönüş.
  - **Dahili Özel DNS Yöneticisi:** Cloudflare (`one.one.one.one`), AdGuard, Google, Quad9, Mullvad, doğrulanmış özel DoT sunucu ve TCP 853 hız testi.
- **Otomatik Media Viewer Kontrolü & Kurulumu:** Cihazda [Media Viewer](https://github.com/edizdar/MediaViewer) kurulu değilse tek seferlik kalıcı kapatılabilir öneri penceresiyle son sürümü indirip kurmanızı sağlar.
- **Evrensel Cihaz Uyumluluğu (Android 7.0 – 16):** Android TV, Google TV, Xiaomi Mi Box/TV, Sony, Philips, TCL, Vestel, Arçelik, Beko, Nvidia Shield, Fire TV, Amlogic/Rockchip Android Box, tablet ve telefonlarla tam uyumludur (`RoleManager` + Erişilebilirlik Kalkanı destekli).
- **Stok Launcher Kalkanı (Zero Flash):** Android'in `stopAppSwitches()` 5 saniye kilidini aşan akıllı erişilebilirlik yönlendirmesi + `TYPE_ACCESSIBILITY_OVERLAY` geçiş kalkanı sayesinde HOME tuşuna basıldığında stok launcher araya girmez.
- **Otomatik Güncelleme Bildirimi (Ana Ekran Banner'ı):** Açılışta tek seferlik, D-pad ile doğrudan erişilebilir güncelleme çubuğu ve tek tıkla **İndir & Kur**.
- **Dizdar Mağaza — Erol Dizdar GitHub APK Uygulamaları:** `github.com/edizdar` üzerindeki APK yayınlı tüm uygulamaları dinamik olarak tarayıp listeler; tek tıkla son sürümü indirip kurabilirsiniz.
- **Güvenli, Kaldırılabilir TV Dosya Yöneticisi (Dizdar Dosya):**
  - Ayrı `:files` sürecinde çalışır.
  - **Uyarlanabilir TV Dashboard & Sabit Sol Menü:** Dahili Depolama + USB, Tüm APK'lar, İndirilenler, Resimler, Videolar, Müzik, Belgeler, ZIP, **Depolama Analizi**, **Dosya Arama**, **QR Kodlu Doğrudan Web Transfer (`:8080`) & Şifresiz Pasif FTP (`:2121`)**, Bluetooth Paneli, Bulut Sürücü, `.DizdarTrash/` Geri Dönüşüm Kutusu ve Zip-Bomb/Zip-Slip korumalı Unzip.
- **Güvenli, Kaldırılabilir TV Tarayıcısı (Dizdar Browser):**
  - İzole `:browser` sürecinde (API 28+ çoklu süreç WebView uyumlu, `singleTask` ile anlık `ACTION_VIEW` yükleme).
  - **DPI Ölçekli Sanal Fare İmleci**, **`⌂` Ana Sayfa**, onaylı **`🧹` Veri Temizleyici**, drive-by APK indirme onayı, sıkılaştırılmış WebView/SSL güvenliği, Yer İmleri, IPTV/M3U8/MP4/DASH akış yakalama ve **Media3 ExoPlayer** (kalite seçici, hız `0.5x – 2.0x`, etkileşimli zaman çubuğu, dokunmatik + D-pad kontrolü).
- **OLED Yanma Korumalı Ekran Koruyucu:** Hem saf siyah OLED saat hem de fotoğraf slayt modunda piksel kaydırma ile panel koruması.

### Kurulum ve Kullanım Kılavuzu
1. [Son Sürüm (v2.5.12) APK](https://github.com/edizdar/Dizdar-Launcher/releases/latest) dosyasını indirin ve cihazınıza kurun.
2. Uygulamayı açtığınızda üstte beliren **"Varsayılan Yap"** uyarısına (veya *Launcher Ayarları → Sistem & Varsayılan*) tıklayın.
3. TV Ayarları → **Erişilebilirlik (Accessibility)** menüsünden **Dizdar Launcher** servisini **AÇIK** konuma getirin.
   - *Android 13+ cihazlarda "Kısıtlanmış Ayar" uyarısı çıkarsa: Ayarlar → Uygulamalar → Dizdar Launcher → Kısıtlanmış ayarlara izin ver.*
4. Herhangi bir uygulama kartı üzerinde **OK tuşuna uzun basarak** (veya **MENU** tuşu / dokunmatik uzun basma ile) *Favorilere Ekle, Taşı, Uygulama Bilgisi, Kaldır* menüsüne erişebilirsiniz.

---

<a name="english"></a>
## English (EN)

### Why Dizdar Launcher?
Dizdar Launcher is an **ultra-lightweight, ad-free, hardened**, D-pad and touch-friendly home launcher built to replace cluttered stock Android TV and Google TV home screens.

### Key Features (`v2.5.12`)
- **Built-in Screensaver — System `DreamService` & Dual Isolated Sources (NEW!):** Unified system-wide Android TV screensaver (`DreamService`) and Launcher idle timer, accessible cleanly from *Launcher Settings → Screensaver* (zero home screen clutter). Strictly shows images from the single selected source:
  - **Local Folder:** Automatically created `/sdcard/Pictures/DizdarEkranKoruyucu` directory.
  - **Google Photos Shared Album:** Send a shared album URL (`photos.app.goo.gl/...` or `photos.google.com/share/...`) from your phone via QR code + local web page, with local disk cache (~60 MB / 100 photos) and periodic refresh.
  - **OLED Clock Only:** Pure-black burn-in protected pixel-shifting clock (empty source falls back here instead of mixing sources).
  - Slide interval (`10 / 15 / 30 / 60 s`), scale mode (`Crop / Fit`), sequential/shuffle order, and clock overlay toggle.
- **Home Screen Google Search → Dizdar Browser (NEW!):** Search Google or enter any URL directly from the top-bar search button and launch straight into Dizdar Browser.
- **Custom Folders & Categories (NEW!):** Organize apps into custom folders (*Streaming, Sports, Games*, etc.) via Settings or app long-press menu; a minimal folder chip row appears on Home only when folders exist, and folders are included in JSON backups.
- **Uncluttered Home & 100% Transparent App Labels (NEW!):** Clean top bar with zero status pill clutter and crisp transparent-background app titles using a subtle drop shadow.
- **Settings Status Strip & Bluetooth Remote Battery (NEW!):** Network (`LAN`/`Wi-Fi`), Private DNS (`DoT`), `USB`, and connected Bluetooth remote battery percentage displayed cleanly inside the Settings drawer.
- **R8 Release Minification & Resource Shrinking (NEW!):** Optimized release builds with `isMinifyEnabled = true` and `isShrinkResources = true`.
- **Complete Bilingual UI (TR / EN) & Accessibility:** Every screen across Launcher, Settings, Screensaver, Built-in Browser, Stream Player, and File Manager supports Turkish and English, with localized TalkBack `contentDescription` labels on all icon buttons.
- **Smart Home Controls & Backup:**
  - **JSON Layout & Settings Backup / Restore** (favorites, custom app order, custom folders, hidden apps, themes, and screensaver).
  - **Multi-Screen & Touch Support:** TV overscan-safe margins, responsive grid columns for phones/tablets/TVs, working icon/card size scaling, touch long-press (`combinedClickable`), and dark startup window theme (no white cold-start flash).
  - **Destructive Action Confirmations & Crisp Focus Rings:** Confirmation prompts before permanent deletes, data clears, module removals, and restoring stock launcher, paired with high-contrast D-pad focus borders everywhere.
- **Android TV-Style Categorized Settings & Built-in Private DNS (DoT):** 7 clean top-level categories with consistent Back navigation, DNS-over-TLS presets (`Cloudflare`, `AdGuard`, `Google`, `Quad9`, `Mullvad`), validated custom DoT hostnames, and TCP 853 latency test.
- **Universal Device Compatibility (Android 7.0 – 16):** Works across Android TV, Google TV, Nvidia Shield, Xiaomi, Sony, Philips, TCL, Fire TV, Amlogic/Rockchip boxes, tablets, and phones (supporting both `RoleManager.ROLE_HOME` and Accessibility Home Shield).
- **Automatic Startup Update Banner & Dizdar Store:** D-pad reachable startup update banner and dynamic `github.com/edizdar` APK release catalog.
- **Built-in TV File Manager (Dizdar Dosya):** Isolated `:files` process with responsive dashboard, persistent sidebar, storage analysis, file search, **QR Code direct LAN Web Transfer (`:8080`) & passwordless Passive FTP (`:2121`)**, Bluetooth panel, Cloud launcher, `.DizdarTrash/` Recycle Bin, and Zip-Slip/Zip-Bomb-safe Unzip.
- **Hardened Built-in TV Web Browser (Dizdar Browser):** Isolated `:browser` process (`singleTask` + API 28+ multi-process WebView suffix), DPI-scaled virtual cursor, confirmed data cleaner & APK downloads, M3U8/MP4/DASH/IPTV stream sniffing, and **Media3 ExoPlayer** with interactive seekbar, speed & quality controls.
- **OLED Burn-in Protected Screensaver:** Pixel-shifting clock in both pure-black OLED and photo slideshow modes.

### Quick Setup
1. Download and install the latest APK from [GitHub Releases](https://github.com/edizdar/Dizdar-Launcher/releases/latest).
2. Open Dizdar Launcher and select **"Set as Default"** (or *Launcher Settings → System & Default*).
3. Enable **Dizdar Launcher** under Android TV **Settings → Accessibility**.
   - *On Android 13+, if "Restricted Setting" appears, go to Settings → Apps → Dizdar Launcher → Allow restricted settings.*
4. **Long-press OK** (or press **MENU** / touch long-press) on any app card for *Favorite, Move, App Info, or Uninstall*.

---

## Geliştirici & Lisans / Developer & License

- **Geliştirici / Developer:** **Erol Dizdar**
- **Web Sitesi / Website:** [https://www.eroldizdar.tr](https://www.eroldizdar.tr)
- **Lisans / License:** [MIT License](LICENSE) — © 2026 Erol Dizdar
