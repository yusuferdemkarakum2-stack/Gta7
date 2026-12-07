# Vice City — Android alt projesi

Bu klasör, `Gta7` deposundan bağımsız Vice City prototipini barındırmak için ayrılmıştır.

## APK derleme

GitHub Actions içindeki **Vice City Android APK** iş akışını çalıştırın. Başarılı derlemeden sonra `vice-city-debug-apk` artifact'ini indirin.

## Kaynak paket durumu

Bu committe yalnızca Android/Capacitor yapılandırması yer alır. Orijinal ZIP içindeki `index.html`, `jason_duval.glb` ve `city_assets/` dosyaları henüz bu klasöre aktarılamadı. Bu varlıklar olmadan APK derlemesi bilerek durdurulur; eksik veya boş bir oyun APK'sı üretilmez. ZIP'in tüm içeriği `vice-city/` altına yüklendikten sonra iş akışı gerçek APK'yı oluşturur.

## Kontroller

- Mobil: sol joystick, KOŞ, ZIPLA
- Masaüstü: WASD/ok tuşları, Shift, Space

Proje hayran yapımı bir prototiptir; Rockstar Games ile bağlantılı değildir.