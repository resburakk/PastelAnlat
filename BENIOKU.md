# Pastel Anlat

Pastel serisinin tek telefonda oynanan takım kelime anlatma oyunu.

- İki takım; anlatıcı karttaki kelimeyi, altındaki 5 yasak kelimeyi kullanmadan anlatır.
- Doğru +1, Yasak −1, Pas (ayarlanabilir hak). Tur süresi ve hedef puan seçilebilir.
- 500 kart: `app/src/main/assets/kartlar.txt` (her satır: `kelime|yasak1|yasak2|yasak3|yasak4|yasak5`).
- Kartlar oyunlar arasında da tekrar etmeden karışık gelir.

GitHub Actions her gönderimde APK ve (secret'lar varsa) Google Play için imzalı AAB üretir.
