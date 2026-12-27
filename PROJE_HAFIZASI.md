# PROJE HAFIZASI — Dizdar Launcher
Son güncelleme: 2026-12-27 | Sürüm: v2.5.10 (versionCode 57) | Branch: main

## 1. Amaç
Android TV, Google TV, Android Box ve mobil/tablet (Android 7.0–16) cihazlar için reklamsız, ultra hafif, güvenli, kumanda (D-pad) + dokunmatik uyumlu başlatıcı. Dahili kaldırılabilir TV Tarayıcısı, TV Dosya Yöneticisi, Özel DNS (DoT) yöneticisi, OLED/fotoğraf ekran koruyucu ve GitHub APK Mağazası içerir.

## 2. Teknoloji ve Çalıştırma
- Teknoloji: Kotlin 2.3.20, Jetpack Compose (BOM 2026.03.01), AGP 9.0.1, Media3 ExoPlayer 1.5.1 (HLS + DASH), minSdk 24 / targetSdk 36, JDK 17.
- Repo: `https://github.com/edizdar/Dizdar-Launcher` | Geliştirici: Erol Dizdar (`https://www.eroldizdar.tr`) | Lisans: MIT.
- Derle & test: `.\gradlew.bat compileDebugKotlin compileDebugAndroidTestKotlin testDebugUnitTest lintDebug assembleDebug`
- APK çıktısı: `app\build\outputs\apk\debug\DizdarLauncher-v2.5.10.apk` (dinamik `versionName`; release derlemelerinde R8 `isMinifyEnabled = true` + `isShrinkResources = true`)
- ADB yolu (PATH'te değil): `C:\Users\Dizdar\AppData\Local\Android\Sdk\platform-tools\adb.exe`
- Test cihazı: Android Box (`KM1`, Android 10 / API 29), ağ üzerinden ADB.

## 3. Dosya Haritası
| Dosya / Klasör | Görevi |
|---|---|
| `app/src/main/java/com/example/tvlauncher/MainActivity.kt` | Ana Activity, foreground takibi, `onNewIntent` HOME sıfırlama sinyali, koyu edge-to-edge sistem çubukları |
| `services/LauncherAccessibilityService.kt` | HOME tuşu yakalama, Android 14–16 BAL, `repeatCount` filtresi, 5 sn `stopAppSwitches()` retry ve sistem diyaloğu dostu `TYPE_ACCESSIBILITY_OVERLAY` kalkanı |
| `BootReceiver.kt` | Cihaz açılışında Launcher başlatma (Android 14–16 BAL güvenli) |
| `data/DataRepository.kt` | Yüklü uygulamalar + sanal dahili uygulamalar + bağımsız APK tekilleştirme + `Locale.ROOT` sistem kara listesi |
| `data/UpdateChecker.kt` | Dinamik sürüm kontrolü, atomic `.tmp` APK indirme + `canRequestPackageInstalls()` koruması, önbellekli `edizdar` GitHub APK mağazası |
| `data/PrivateDnsManager.kt` | Android 9+ Özel DNS (`private_dns_mode`/`specifier`) okuma-yazma, IP/hostname doğrulama ve TCP 853 gecikme testi |
| `data/ScreensaverMediaLoader.kt` | Dahili/USB dizin gezgini (IO thread) ve bellek dostu fotoğraf yükleyici |
| `ui/main/MainScreen.kt` & `MainScreenViewModel.kt` | Sade üst çubuklu uyarlanabilir ızgara, %100 şeffaf gölgeli uygulama etiketleri, ana ekrandan Google Arama → Dizdar Browser, özel klasörler/kategoriler (ana ekran filtre çubuğu + uzun basma klasör atama), gerçek ölçeklenen kart/ikon boyutu, favoriler, Bluetooth kumanda pil düzeyi, D-pad erişilebilir güncelleme banner'ı, JSON yedekleme/geri yükleme, `RoleManager` desteği, yıkıcı işlem onayları, tam TR/EN ve TalkBack |
| `ui/main/components/LauncherExtraSettingsSections.kt` | Ayarlar durum şeridi (LAN/Wi-Fi, DoT DNS, USB, Bluetooth kumanda pil %), 8 kategorili menü, Özel Klasörler yönetimi, yüksek kontrast odak çerçeveleri, Özel DNS, Ekran Koruyucu (IO-güvenli dizin gezgini), GitHub Mağaza, Dil (TR/EN), Hakkında |
| `ui/main/components/OledScreensaverOverlay.kt` | Saf siyah OLED + fotoğraf slayt ekran koruyucu; her iki modda OLED piksel kaydırma, `BackHandler` + dokunma + OK-wake koruması, TR/EN |
| `browser/` (`TvBrowserActivity.kt`, `StreamPlayerOverlay.kt`, `StreamSniffer.kt`, `BrowserDownloader.kt`, `BrowserPrefs.kt`, `BrowserOverlays.kt`) | İzole `:browser` sürecinde (`WebView.setDataDirectorySuffix`, `singleTask`), DPI ölçekli sanal fare, drive-by APK onayı, sıkılaştırılmış WebView/SSL, M3U8/MP4/DASH/IPTV yakalama, Media3 ExoPlayer (Play/Pause ilk odak, etkileşimli seekbar, dokunmatik kontroller), tam TR/EN |
| `files/` (`TvFileManagerActivity.kt`, `FileOperationsHelper.kt`, `LocalWifiFileServer.kt`, `LocalFtpServer.kt`, `FileManagerPrefs.kt`) | İzole `:files` sürecinde uyarlanabilir TV Dashboard, sol menü, dosya arama, Depolama Analizi, QR kodlu doğrudan LAN Web Transfer (`:8080`) & şifresiz pasif FTP (`:2121`), Zip-Bomb/Zip-Slip korumalı Unzip, çakışma korumalı kopyala/taşı, kalıcı silme onayı, tam TR/EN |
| `res/drawable/banner_tv_launcher.xml`, `banner_dizdar_*.xml`, `ic_launcher.png` | Gerçek PNG uygulama ikonu, 16:9 Launcher TV banner'ı ve dahili modül 16:9 vektör banner'ları; koyu `Theme.Material.NoActionBar` başlangıç teması |
| `res/values/strings.xml` & `res/values-en/strings.xml` | Türkçe ve İngilizce sistem/erişilebilirlik metinleri |

## 4. Alınan Kritik Kararlar
- İzole süreçler (`:browser`, `:files`, ayrı `taskAffinity`, `Process.killProcess` kaldırıldı — temiz yaşam döngüsü + API 28+ WebView suffix).
- Sıfır harici sunucu/SDK yükü — HTTP/FTP sunucuları saf Java socket, yalnızca LAN arayüzüne bağlanır, PIN/şifre olmadan doğrudan erişilir (path-traversal, gizli klasör ve özyinelemeli `DELE` korumalıdır).
- Bağımsız APK projeleri ayrıca oluşturuldu: `D:\Projeler\Projeler\DizdarDns`, `D:\Projeler\Projeler\DizdarDosya`, `D:\Projeler\Projeler\DizdarTvBrowser`. Bağımsız APK kurulursa Launcher kendi dahili kopyasını otomatik gizler.
- Özel DNS (`WRITE_SECURE_SETTINGS`) root gerektirmez; yeni cihazlarda tek seferlik `adb shell pm grant com.example.tvlauncher android.permission.WRITE_SECURE_SETTINGS` gerekir.

## 5. Mevcut Durum
- `v2.5.10` (`versionCode 57`) **2026-12-27** tarihinde GitHub Release ve Wiki olarak yayınlandı (`edizdar/Dizdar-Launcher`, tag `v2.5.10`).
- `v2.5.9`–`v2.5.10` değişikliği: FTP kullanıcı adı/şifre ve Web Transfer PIN zorunluluğu kaldırıldı; Dizdar Browser film/video oynatma ve akış yakalama geri yüklendi (`MIXED_CONTENT_COMPATIBILITY_MODE`, 3. parti çerezler, `mediaPlaybackRequiresUserGesture = false`, `about:`/`blob:`/`data:` desteği, SSL "Devam Et" seçeneği, esnek `StreamSniffer` URL kontrolü, `setAllowCrossProtocolRedirects(true)` ve `referer` çerez yedeği).
- `v2.5.8` değişikliği: `UpdateChecker.kt` artık önce `raw.githubusercontent.com/edizdar/D-Store/main/catalog.json` tek CDN isteğini kullanır (BOM temizleme, 10 dk önbellek, saatlik 60 GitHub REST API sınırı ortadan kalktı); yedek REST API'de herhangi bir repo `HTTP 403`/`429` dönerse eksik liste yerine `Result.failure` döner.
- Son düzeltmeler (`v2.5.5`–`v2.5.7`): `TvFileManagerActivity` odak kaybı ve resim önizleme `Back` dönüşü (`Dialog` + `restoreFocusNonce` + `LazyColumn` sol menü), aktif kategoriye odak girişi (`focusGroup` + `onEnter`), Grid kartlarından `"Seçenekler ⋮"` kaldırılması, uzun basma menüsü ve onay diyaloglarında `hasSeenFreshConfirmDown` `onPreviewKeyEvent` koruması.
- Öne çıkanlar: güvenlik sıkılaştırma (PIN/CSRF/LAN-only HTTP & FTP, Zip-Bomb/Zip-Slip, Drive-by APK onayı), çoklu cihaz/ekran uyumu, tam TR/EN, ana ekrandan Google Arama → Dizdar Browser, özel klasörler/kategoriler, şeffaf gölgeli uygulama etiketleri, Ayarlar durum şeridi & Bluetooth kumanda pil %, R8 release küçültme (`isMinifyEnabled = true`, `isShrinkResources = true`), 21/21 birim testi.
- Gizlilik uyumlu ekran görüntüleri: `screenshots/browser_1080p.png`, `screenshots/files_home.png`, `screenshots/google_search.png` (`.gitignore` ile yalnızca bunlar izlenir; `home.png` silindi).
- Yedekler: `backup-v2.4.1` Git dalı ve `D:\Projeler\Projeler\TvLauncher_backup_v2.4.1` klasörü.
- Yarım kalan: Yok.

## 6. Bilinen Sorunlar ve Yapılacaklar
- [ ] Bağımsız projeler (`DizdarDns`, `DizdarDosya`, `DizdarTvBrowser`) istenirse kendi çalışma alanlarından ayrı GitHub repoları olarak yayınlanabilir.

## 7. Dikkat Edilecek Kurallar
- `KM1` Android Box'ta ASLA `pm disable-user --user 0 com.google.android.tvlauncher` çalıştırma (`system_server` çöküp cihazı yeniden başlatır).
- Kullanıcının TV kutusundaki kişisel aile duvar kağıdını içeren ekran görüntüsünü ASLA GitHub'a commit etme.
- Tarayıcı yer imleri varsayılan olarak boş kalmalı; hazır site ekleme.
- Kullanıcı açıkça `"GitHub'da yayınla"` demeden sürüm artırma, tag oluşturma, push veya Release yapma.
