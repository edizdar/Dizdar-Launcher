<p align="center">
  <img src="app/src/main/res/drawable/ic_launcher.png" alt="Dizdar Launcher Logo" width="110" />
</p>

<h1 align="center">Dizdar Launcher (v2.1.0)</h1>

<p align="center">
  <strong>Android TV, Google TV ve Android Box cihazlar için ultra hafif, reklamsız, hızlı ve modern başlatıcı (Launcher)</strong><br/>
  <em>Ultra-lightweight, ad-free, fast, and modern home launcher for Android TV, Google TV, and Android Box devices</em>
</p>

<p align="center">
  <a href="#türkçe">🇹🇷 Türkçe</a> •
  <a href="#english">🇬🇧 English</a> •
  <a href="https://github.com/edizdar/Dizdar-Launcher/releases/latest">⬇️ İndir / Download (v2.1.0)</a>
</p>

<p align="center">
  <img src="t4.png" alt="Dizdar Launcher TV Home Screen" width="820" />
</p>

---

<a name="türkçe"></a>
## 🇹🇷 Türkçe

### Neden Dizdar Launcher?
Dizdar Launcher, reklam ve öneri karmaşasıyla yavaşlayan standart Android TV / Google TV arayüzlerinin yerine geçmek üzere tasarlanmış, **sıfır arka plan yüküne sahip**, kumanda (D-pad) odaklı ve modern bir TV başlatıcısıdır.

### Öne Çıkan Özellikler (`v2.1.0`)
- **Evrensel Cihaz Uyumluluğu (Android 7.0 – 16):** Android TV, Google TV, Xiaomi Mi Box/TV, Sony, Philips, TCL, Vestel, Arçelik, Beko, Nvidia Shield, Fire TV ve tüm Amlogic/Rockchip Android Box cihazlarla tam uyumludur.
- **Stok Launcher Kalkanı (Zero Flash):** Android'in `stopAppSwitches()` 5 saniye kilidini ve yeni Google TV güncellemelerini aşan akıllı erişilebilirlik yönlendirmesi + `TYPE_ACCESSIBILITY_OVERLAY` geçiş kalkanı sayesinde HOME tuşuna basıldığında stok launcher araya girmez.
- **Dizin Seçimli Hafif Ekran Koruyucu:**
  - Yerleşik **Dahili Depolama & USB D-pad Dizin Gezgini** ile harici dosya yöneticisine ihtiyaç duymadan cihazdaki herhangi bir fotoğraf klasörünü seçip bellek dostu slayt gösterisi başlatabilirsiniz.
  - Dizin seçilmezse OLED yanmasını önleyen, belirli aralıklarla konum değiştiren saf siyah saat ekran koruyucu devreye girer (`Kapalı / 2 / 5 / 10 / 15 dk`).
- **Çift Dil Desteği (TR / EN):** Launcher Ayarları'ndan tek tıkla **Türkçe** ve **İngilizce** arasında geçiş yapabilirsiniz.
- **Kişiselleştirilebilir Arayüz:** 6–11 sütunlu ızgara düzeni, 4 farklı ikon boyutu, favori uygulamalar satırı, manuel sürükle/taşı sıralama, uygulama gizleme, 5 hazır tema, özel degrade renk seçici ve özel duvar kağıdı.
- **TV Araçları:** HDMI/TV giriş kaynakları çekmecesi, ekran yansıtma kılavuzu, tek tıkla RAM/CPU temizliği ve USB bellek algılama.
- **Uygulama İçi Güncelleme Kontrolü:** Arka planda hiç kaynak tüketmeden, sadece siz istediğinizde GitHub Releases üzerinden yeni sürümü kontrol edip indirip kurabilirsiniz.

### Kurulum ve Kullanım Kılavuzu
1. [Son Sürüm (v2.1.0) APK](https://github.com/edizdar/Dizdar-Launcher/releases/latest) dosyasını indirin ve TV/Box cihazınıza kurun.
2. Uygulamayı açtığınızda üstte beliren **"Varsayılan Yap"** uyarısına (veya *Launcher Ayarları → Dizdar Launcher'ı Varsayılan Yap*) tıklayın.
3. TV Ayarları → **Erişilebilirlik (Accessibility)** menüsünden **Dizdar Launcher** servisini **AÇIK** konuma getirin.
   - *Android 13+ cihazlarda "Kısıtlanmış Ayar" uyarısı çıkarsa: Ayarlar → Uygulamalar → Dizdar Launcher → Kısıtlanmış ayarlara izin ver.*
4. Herhangi bir uygulama kartı üzerinde **OK tuşuna uzun basarak** (veya **MENU** tuşuyla) *Favorilere Ekle, Taşı, Uygulama Bilgisi, Kaldır* menüsüne erişebilirsiniz.
5. **Launcher Ayarları → Ekran Koruyucu → Fotoğraf Dizini** yolundan dahili depolama veya USB bellekteki fotoğraf klasörünüzü seçebilirsiniz.

---

<a name="english"></a>
## 🇬🇧 English

### Why Dizdar Launcher?
Dizdar Launcher is an **ultra-lightweight, zero-background-bloat**, D-pad-first launcher designed to replace cluttered, ad-heavy stock Android TV and Google TV home screens.

### Key Features (`v2.1.0`)
- **Universal TV & Box Compatibility (Android 7.0 – 16):** Works seamlessly across Android TV, Google TV, Xiaomi Mi Box/TV, Sony, Philips, TCL, Hisense, Nvidia Shield, Fire TV, and generic Amlogic/Rockchip Android Boxes.
- **Stock Launcher Shield:** Combines `PendingIntent` (with Android 14–16 BAL support), smart retry, boot-reconnect check, and a `TYPE_ACCESSIBILITY_OVERLAY` transition shield so the stock launcher never flashes in front of you.
- **Folder-Based Photo & OLED Screensaver:**
  - Includes a built-in **Internal Storage & USB D-pad Folder Browser** (works even on Google TV / Android TV devices without a system file picker) for lightweight downsampled photo slideshows.
  - Automatically falls back to a burn-in safe pure-black OLED clock screensaver (`Off / 2m / 5m / 10m / 15m`).
- **Bilingual UI (TR / EN):** Switch cleanly between Turkish and English inside Launcher Settings.
- **Deep Customization:** 6–11 grid columns, 4 icon sizes, Favorites row, manual D-pad app reordering, hide apps, 5 curated themes, custom gradient color picker, and custom wallpaper support.
- **TV Utilities:** HDMI/TV Inputs drawer, Screen Mirroring guide, one-click RAM/cache cleaner, and USB drive detection.
- **On-Demand GitHub Update Checker:** Zero background overhead — check for new releases manually from Settings and install directly.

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
