# Güvenli Adım — Evde Yaşlı Takip Uygulaması (TÜBİTAK 2204 Teknik Dokümantasyon ve Kullanım Kılavuzu)

> **Tıbbi Uyarı:** Bu uygulama tıbbi teşhis, tedavi veya acil tıbbi müdahale sistemi değildir; evde yaşayan yaşlı bireylerin günlük hareketlilik takibini ve ilaç hatırlatmalarını kolaylaştırmaya yönelik bilgilendirme ve destek aracıdır.

---

## 1. Teknik Mimari Değerlendirmesi: Neden MIT App Inventor Yerine Kotlin & Jetpack Compose?

Proje raporlarında başlangıç prototiplemesi için sıkça değerlendirilen **MIT App Inventor**, aşağıdaki kritik gereksinimler nedeniyle **gerçek cihazlarda kesintisiz çalışan** bir yaşlı takip sistemi için yetersiz kalmaktadır:

1. **Arka Plan Sensör Sürekliliği (Android 12–16):** Modern Android sürümlerinde uygulama ekranı kapatıldığında standart bileşenler işletim sistemi tarafından durdurulur. Kotlin ile geliştirilen `MobilityMonitorService`, `FOREGROUND_SERVICE_HEALTH` türünde kalıcı bir Ön Plan Servisi (Foreground Service) olarak çalışarak ekran kapalıyken bile `Sensor.TYPE_ACCELEROMETER` verilerini işlemeye devam eder.
2. **Cihaz Yeniden Başlatma ve Kesin İlaç Alarmları:** `AlarmManager` (`setExactAndAllowWhileIdle`) + `BootCompletedReceiver` (`BOOT_COMPLETED`) yapısı sayesinde cihaz yeniden başlatılsa dahi yerel `DataStore` önbelleğindeki tüm ilaç alarmları otomatik olarak yeniden kurulur.
3. **Etkileşimli Bildirim Butonları ("İyiyim" ve "İlacımı Aldım"):** Uygulamayı açmadan doğrudan bildirim üzerinden `BroadcastReceiver` (`MobilityCheckInReceiver`, `MedicationAlarmReceiver`) tetiklenerek olay kapatılır ve Firestore’a yazılır.
4. **Sıfır Güven (Zero-Trust) Veri İzolasyonu ve Çevrimdışı Önbellek:** Cloud Firestore yerel kalıcı önbelleği (`PersistentCacheSettings`) sayesinde internet kesintilerinde veriler cihazda korunur ve bağlantı geldiğinde otomatik senkronize edilir.

---

## 2. Firebase Bağlantı ve Kurulum Talimatları

Bu proje AI Studio üzerinden Firebase altyapısına (`gen-lang-client-0529343868`) bağlanmıştır:
- `app/google-services.json` ve `app/src/main/res/values/firebase_applet_config.xml` dosyaları yapılandırılmıştır.
- Firestore veritabanı kimliği `R.string.firestore_database_id` üzerinden okunmaktadır.
- Kimlik doğrulama **Jetpack Credential Manager + Google Sign-In** ile sağlanmaktadır.
- **Not (Arka Plan Push Bildirimleri / FCM):** Aile üyesi cihazında uygulama açıkken veya `FamilyAlertListenerService` aktifken Firestore gerçek zamanlı dinleyicisi üzerinden anında yüksek öncelikli bildirim üretilir. Uygulama tamamen kapatıldığında da (terminated state) bulut push bildirimi almak isterseniz Firebase Console → **Cloud Messaging** sekmesini etkinleştirip bir Cloud Function ile `/users/{elderId}/mobility_events` oluşturulduğunda FCM topic/token bildirimi gönderebilirsiniz.

---

## 3. Veritabanı Yapısı ve Güvenlik Kuralları (`firestore.rules` & `firebase-blueprint.json`)

- `/users/{userId}`: Kullanıcı profili, rol (`ELDERLY` / `FAMILY`), eşleşme kodu, eşik süreleri, hassasiyet ve tema/erişilebilirlik ayarları. Yalnızca sahibi veya yetkili aile bakıcısı okuyabilir; listeleme kapalıdır.
- `/pairing_codes/{code}`: 6 haneli tekil eşleşme kodları. Listeleme (`list`) kapalıdır; yalnızca kodu bilen kullanıcı tekil `get` yapabilir.
- `/users/{elderId}/caregivers/{familyUid}`: Geçerli `pairing_codes/{code}` doğrulamasıyla oluşturulan aile bakıcısı kayıtları.
- `/users/{elderId}/status/mobility`: Yaşlı bireyin anlık hareketlilik durumu (`ACTIVE`, `IDLE_WARNING`, `CHECK_IN_SENT`, `ALERT_TRIGGERED`, `PAUSED`).
- `/users/{elderId}/medications/{medicationId}`: İlaç adı, doz, saat, dakika, günlük tekrar ve `authorizedUids` listesi.
- `/users/{elderId}/medication_logs/{logId}`: İlaç alım (`TAKEN`) ve kaçırılma (`MISSED`) kayıtları.
- `/users/{elderId}/mobility_events/{eventId}`: Kontrol bildirimleri, "İyiyim" yanıtları, hareketsizlik uyarıları ve ilaç olayları.

Tüm kurallar `firestore.rules` dosyasında `isValid[Entity]()` şema doğrulaması ve `request.auth.uid` sahiplik kontrolü ile korunmaktadır.

---

## 4. Android İzinleri ve Yapılandırma (`AndroidManifest.xml`)

- `INTERNET`, `ACCESS_NETWORK_STATE`: Çevrimiçi/çevrimdışı senkronizasyon.
- `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_HEALTH`, `FOREGROUND_SERVICE_DATA_SYNC`: Arka plan hareketlilik ve aile bildirim servisleri.
- `ACTIVITY_RECOGNITION`, `POST_NOTIFICATIONS`: Hareket sensörü servisi ve yüksek öncelikli uyarı bildirimleri (çalışma zamanı izni).
- `SCHEDULE_EXACT_ALARM`, `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `VIBRATE`: Zamanında ilaç alarmları ve yeniden başlatma sonrası alarm kurtarma.

---

## 5. APK Oluşturma Talimatları

Android Studio veya komut satırı üzerinden imzalı/debug APK üretmek için:
1. Projeyi Android Studio'da açın ve Gradle senkronizasyonunun tamamlanmasını bekleyin.
2. Debug APK için terminalde:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Çıktı dosyası: `app/build/outputs/apk/debug/app-debug.apk`
3. Release APK / AAB için Android Studio'da **Build > Generate Signed Bundle / APK...** menüsünü kullanın veya `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` ortam değişkenlerini tanımlayarak `./gradlew :app:assembleRelease` çalıştırın.

---

## 6. Doğrulanmış Test Raporu

### A) Otomatik Test Sonuçları (Bu Ortamda Çalıştırıldı ve Doğrulandı)
1. **Firestore Güvenlik Kuralları Emulator Testleri (`firestore.test.js` — Firestore Emulator `127.0.0.1:8085`):**
   - `4/4` test senaryosu **BAŞARILI** (`Unauthenticated users are denied everywhere`, `User profile create/partial update/isolation`, `Secure pairing code flow`, `Medications/logs/status/events ownership & family authorization`).
2. **JVM Birim Testleri (`./gradlew :app:testDebugUnitTest --tests com.example.MotionAnalyzerTest --tests com.example.CareModelsAndFormattingTest --tests com.example.ExampleUnitTest`):**
   - `MotionAnalyzerTest` (5 test): Yerçekimi düşük geçiren filtresi, durgun gürültü bastırma, tek darbe yanlış alarm önleme, yürüyüş algılama ve düşük/yüksek hassasiyet ayrımı — **BAŞARILI**.
   - `CareModelsAndFormattingTest` (4 test): 6 haneli eşleşme kodu üretimi, Firestore `toCreateMap()` null temizliği ve `id` alanının yazılmaması, enum güvenli geri dönüşleri, saat formatlama — **BAŞARILI**.
3. **Android Derleme Doğrulaması (`compile_applet` / `:app:compileDebugKotlin`):**
   - Tam APK derlemesi ve kaynak doğrulaması **BAŞARILI**.
4. **Robolectric UI/CUJ Testleri (`GuvenliAdimRobolectricTest.kt`):**
   - Kotlin test derlemesi (`compileDebugUnitTestKotlin`) **BAŞARILI**.
   - Çalıştırma sırasında ortamın Maven Central'a yaptığı `android-all-instrumented-16` indirme isteği HTTP 429 (rate-limit) yanıtı aldığı için Robolectric çalışma zamanı bu konteynerde tamamlanamamıştır; yerel Android Studio / CI ortamında `./gradlew :app:testDebugUnitTest` komutuyla çalıştırılmalıdır.

### B) Gerçek Fiziksel Cihaz Doğrulama Kontrol Listesi
- Google Sign-In ile Yaşlı Kullanıcı ve Aile Üyesi hesaplarının iki ayrı telefonda açılması.
- 6 haneli kodla eşleşme sonrası ilaç ekleme/silme, alarm saatinde `"İlacımı Aldım"` butonunun ve 30 dk sonra kaçırılan ilaç kaydının doğrulanması.
- Hareketsizlik eşiğinin `1 dk (Test)` ve yanıt süresinin `15 sn` ayarlanarak telefonun sabit bırakılması; `"İyi Misiniz?"` bildirimi geldiğinde `"İyiyim"` yanıtıyla kapanışın ve yanıt verilmediğinde aile cihazında uyarının görülmesinin doğrulanması.
- Cihazın yeniden başlatılıp (`BOOT_COMPLETED`) ilaç alarmlarının korunduğunun doğrulanması.

---

## 7. Türkçe Kullanım Kılavuzu

1. **Giriş ve Rol Seçimi:** Uygulamayı açın ve **Google ile Giriş Yap** butonuna dokunun. İlk girişte adınızı yazıp **Yaşlı Kullanıcı** veya **Aile Üyesi** rolünü seçin.
2. **Aile Eşleşmesi:**
   - **Yaşlı Kullanıcı:** Alt menüden **Aile Bağı** sekmesine girip ekrandaki 6 haneli kodu yakınınızla paylaşın.
   - **Aile Üyesi:** **Aile Bağı** sekmesinde 6 haneli kodu ve yakınlık derecenizi yazıp **Güvenli Eşleş** butonuna basın.
3. **Hareketlilik Takibi (Yaşlı Kullanıcı):** **Ana Sayfa** üzerinden **Takibi Başlat** butonuna basın, istenen bildirim ve fiziksel aktivite izinlerini onaylayın. Uzun süre hareketsizlikte gelen **İyi Misiniz?** bildirimindeki **İyiyim** butonuna dokunun; yanıt vermezseniz ailenize uyarı gider.
4. **İlaç Hatırlatmaları:** **İlaçlar** sekmesinden **İlaç Ekle** ile ilaç adı, doz, saat ve günlük tekrar bilgisini kaydedin. İlaç zamanında bildirimden veya uygulama içinden **İlacımı Aldım** butonuna basın. **Geçmiş** ve **Kaçırılanlar** sekmelerinden tüm kayıtları izleyin.
5. **Erişilebilirlik ve Pil Ayarları:** **Ayarlar** sekmesinden Büyük Yazı, Yüksek Kontrast, Koyu Tema, hareketsizlik süresi ve hassasiyet ayarlarını yapın; kesintisiz arka plan çalışması için **Pil Optimizasyonu Ayarlarını Aç** üzerinden uygulamaya izin verin.
