# Changelog

## 1.0.0

- Bağımsız Android (Kotlin + Jetpack Compose + Material 3) uygulaması yayımlandı.
- Doğrudan TLS 1.3 üzerinden `t3kys.com` oturum açma, sayfalı başvuru çekme, yarışma detaylarını ayrıştırma ve sertifika indirme desteği eklendi.
- `AndroidKeyStore` (`AES-256-GCM`) ile şifreli yerel kimlik saklama ve `allowBackup=false` yapılandırması eklendi.
- `WorkManager` tabanlı yapılandırılabilir arka plan değişiklik kontrolü ve Android 13+ bildirim izni yönetimi eklendi.
- 6 kategorili durum filtreleme, Türkçe karakter duyarlı arama, çok aşamalı değerlendirme puanları/hakem notları, değişiklik fark görünümü ve Sistem/Açık/Koyu tema desteği eklendi.
- Özgün vektör uygulama ikonu (Adaptive Icon + monochrome bildirim simgesi) eklendi.
