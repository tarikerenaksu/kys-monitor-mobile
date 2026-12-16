<p align="center">
  <img src="docs/screenshots/app-icon.svg" alt="KYS Monitor" width="96" height="96" />
</p>

<h1 align="center">KYS Monitor — Unofficial Android App</h1>

<p align="center">
  T3 KYS başvurularını, yarışma değerlendirme puanlarını, hakem geri bildirimlerini, değişiklik geçmişini ve sertifikaları tek ekrandan takip etmek için geliştirilmiş bağımsız ve hafif Android uygulaması.
</p>

> **Unofficial community project. Not affiliated with or endorsed by T3 Foundation or TEKNOFEST.**
>
> Bu uygulama T3 Vakfı veya TEKNOFEST tarafından yayımlanmış resmî bir yazılım değildir. T3 KYS web arayüzü veya API davranışlarında yapılacak değişiklikler uygulamanın çalışmasını etkileyebilir.

## Özellikler

- **Doğrudan TLS 1.3 Bağlantısı:** Ara sunucu veya harici donanım gerektirmeden doğrudan `t3kys.com` ile güvenli iletişim kurar.
- **Şifreli Yerel Saklama:** Giriş bilgileri `AndroidKeyStore` (`AES-256-GCM`) ile şifrelenerek yalnızca cihazınızda tutulur (`allowBackup=false`).
- **Arka Plan Değişiklik Bildirimleri (`WorkManager`):** Seçtiğiniz aralıkta (`15 dk` – `6 saat`) başvurularınızı arka planda kontrol eder; durum, eliminasyon, hareket, form veya sertifika değişikliğinde telefona sistem bildirimi gönderir.
- **Akıllı Durum Sınıflandırma & Filtreleme:** `Başarılı`, `Başarısız`, `İtiraz`, `Değerlendirme`, `Kazanan` ve `Başvuru Alındı` filtreleri ile Türkçe karakter duyarlı anlık arama.
- **Çok Aşamalı Yarışma Detayları:** ÖDR, ÖTR, KTR, DTR, Video, Proje Sunum vb. tüm değerlendirme aşamalarının puanları, zaman çizelgesi, değerlendirme kriterleri ve hakem geri bildirim notları.
- **Sertifika Yönetimi:** Aktif oturum üzerinden PDF/görsel sertifikaları doğrudan indirip cihazın varsayılan görüntüleyicisinde açma ve gizleme/geri getirme.
- **Material 3 Arayüz:** Sistem, Açık ve Koyu tema desteği.

## Ekran Görüntüleri

### Koyu Tema

<table>
  <thead>
    <tr>
      <th align="center">Giriş</th>
      <th align="center">Yarışmalar</th>
      <th align="center">Yarışma Detayı</th>
      <th align="center">Sertifikalar</th>
      <th align="center">Ayarlar</th>
    </tr>
  </thead>
  <tbody>
    <tr>
      <td align="center"><img src="docs/screenshots/login-dark.jpg" width="150" alt="Giriş — Koyu Tema" /></td>
      <td align="center"><img src="docs/screenshots/competitions-dark.jpg" width="150" alt="Yarışmalar — Koyu Tema" /></td>
      <td align="center"><img src="docs/screenshots/detail-dark.jpg" width="150" alt="Yarışma Detayı — Koyu Tema" /></td>
      <td align="center"><img src="docs/screenshots/certificates-dark.jpg" width="150" alt="Sertifikalar — Koyu Tema" /></td>
      <td align="center"><img src="docs/screenshots/settings-dark.jpg" width="150" alt="Ayarlar — Koyu Tema" /></td>
    </tr>
  </tbody>
</table>

### Açık Tema

<table>
  <thead>
    <tr>
      <th align="center">Giriş</th>
      <th align="center">Yarışmalar</th>
      <th align="center">Yarışma Detayı</th>
      <th align="center">Sertifikalar</th>
      <th align="center">Ayarlar</th>
    </tr>
  </thead>
  <tbody>
    <tr>
      <td align="center"><img src="docs/screenshots/login-light.jpg" width="150" alt="Giriş — Açık Tema" /></td>
      <td align="center"><img src="docs/screenshots/competitions-light.jpg" width="150" alt="Yarışmalar — Açık Tema" /></td>
      <td align="center"><img src="docs/screenshots/detail-light.jpg" width="150" alt="Yarışma Detayı — Açık Tema" /></td>
      <td align="center"><img src="docs/screenshots/certificates-light.jpg" width="150" alt="Sertifikalar — Açık Tema" /></td>
      <td align="center"><img src="docs/screenshots/settings-light.jpg" width="150" alt="Ayarlar — Açık Tema" /></td>
    </tr>
  </tbody>
</table>

## Gereksinimler

- Android 8.0 (API 26) veya üzeri cihaz
- Derleme için: Android Studio (Ladybug / 2024.2+) veya JDK 17/21 + Android SDK (API 35)

## Kurulum ve Derleme

### Android Studio ile

1. Depoyu klonlayın veya ZIP olarak indirin.
2. Android Studio'da **File → Open** menüsünden proje kök klasörünü açın.
3. Gradle senkronizasyonu tamamlandıktan sonra **Run** ile telefonunuza veya emülatöre yükleyin.

### Komut Satırından (Gradle)

```bash
# Birim testlerini çalıştır ve Debug APK üret
./gradlew testDebugUnitTest assembleDebug
```

Windows PowerShell'de:

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

Üretilen APK dosyası `app/build/outputs/apk/debug/app-debug.apk` konumunda oluşur.

## Proje Yapısı

```text
.
├── app/
│   ├── build.gradle.kts
│   └── src/
│       ├── main/
│       │   ├── AndroidManifest.xml
│       │   ├── java/com/kysmonitor/app/
│       │   │   ├── MainActivity.kt
│       │   │   ├── data/
│       │   │   │   ├── local/KysRepository.kt
│       │   │   │   ├── model/KysModels.kt
│       │   │   │   ├── network/T3DirectClient.kt
│       │   │   │   ├── parser/T3Classifier.kt
│       │   │   │   ├── parser/T3HtmlParser.kt
│       │   │   │   └── prefs/AppPreferences.kt
│       │   │   ├── ui/
│       │   │   │   ├── screens/
│       │   │   │   ├── theme/Theme.kt
│       │   │   │   └── viewmodel/KysViewModel.kt
│       │   │   ├── util/Formatters.kt
│       │   │   └── worker/ChangeCheckWorker.kt
│       │   └── res/
│       └── test/java/com/kysmonitor/app/
│           └── KysModelsAndFormattersTest.kt
├── docs/screenshots/
├── .github/
│   ├── ISSUE_TEMPLATE/
│   ├── pull_request_template.md
│   └── workflows/android-ci.yml
├── README.md
├── CHANGELOG.md
├── SECURITY.md
├── DISCLAIMER.md
├── CONTRIBUTING.md
└── LICENSE
```

## Gizlilik ve Güvenlik

- Uygulama **hiçbir üçüncü taraf sunucuya, analitik servisine veya harici veritabanına** veri göndermez.
- Kullanıcı adı ve parola yalnızca kendi cihazınızda **AndroidKeyStore (AES-256-GCM)** ile şifrelenerek saklanır ve yalnızca `https://t3kys.com` ile iletişimde kullanılır.
- `android:allowBackup="false"` ayarı sayesinde uygulama verileri bulut yedeğine aktarılmaz.
- Ayrıntılar için [`SECURITY.md`](SECURITY.md) dosyasına bakın.

## Katkıda Bulunma

Hata bildirimleri ve geliştirme önerileri için GitHub Issues açabilirsiniz. Pull request kuralları için [`CONTRIBUTING.md`](CONTRIBUTING.md) dosyasına göz atın.

## Kaldırma Talebi ve Sorumluluk Reddi

Bu proje bağımsız bir topluluk çalışmasıdır. T3 Vakfı tarafından uygulamanın veya deponun kaldırılması talep edilirse ilgili içerik derhâl kaldırılacaktır. Yazılım **MIT License** ile **"AS IS"** olarak sunulur; ayrıntılar için [`DISCLAIMER.md`](DISCLAIMER.md) ve [`LICENSE`](LICENSE) dosyalarına bakın.
