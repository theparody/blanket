# Blanket

Uzaktakilerle aynı battaniyenin altında film izle. Görüntülü konuşurken biri ekranını paylaşır, herkes hem filmi hem birbirini görür. Üyelik yok; oda açılır, davet koduyla girilir.

Kotlin ve Jetpack Compose ile yazılmış yerel Android uygulaması.

## Kurulum

[Releases](../../releases/latest) bölümünden son `Blanket-*.apk` dosyasını indirip aç. Android 8.0 ve üstü; film sesi paylaşımı için Android 10 ve üstü gerekir.

## Kullanım

1. **Oda aç**'a dokun, kodu gönder. Arkadaşların **Kodla katıl** ile girer (en çok 6 kişi).
2. Filmi gösterecek kişi ekran düğmesine dokunur. Android 14 ve üstünde **tek uygulama** seçeneği en temizi: bildirimler ve yüzen kameralar filme karışmaz.
3. Film uygulamasına geç. Kameralar ve sohbet filmin üstünde küçük bir pencerede yüzer; sürüklenir, küçülür.

Film telefonundaysa ekran paylaşmana gerek yok: film düğmesinden **Telefondaki videoyu aç** ile seç, herkes birlikte izlesin.

### Bilinen sınırlar

- Netflix, Disney+ gibi korumalı uygulamalar ekran paylaşımında **siyah** görünür. Bunu uygulamalar kendisi engeller.
- Bazı uygulamalar ses paylaşımını da kapatır; o zaman görüntü gider, ses gitmez.
- Bütün ekran paylaşılırsa yüzen kameralar da görüntüye girer. İzleyen yatay tam ekrandayken kendi kameraları bunların üstüne yerleşir; dikey ekranda küçük hâlleri görünebilir. Android 14 ve üstünde "tek uygulama" seçilirse hiç gitmezler.
- Paylaşan telefon görüntüyü her izleyiciye ayrı gönderir. İki üç kişide rahat, altı kişide güçlü Wi-Fi ister.

- Telefondaki videolarda altyazı henüz gösterilmez. Biçim desteği telefona bağlıdır (MP4, MKV, WebM çoğunlukla çalışır).

### Davet linki

`docs/index.html` davet sayfasıdır; GitHub Pages'ta (`main`, `/docs`) yayınlanır. Aynı dosya başka bir siteye de konabilir, kodu hem `?oda=` hem `#` ile okur.

Uygulama linkin başını `docs/davet.txt` dosyasından okur. Sayfa taşınınca yalnız o satırı değiştirmek yeter, uygulamayı güncellemek gerekmez. `#` ile biten adreste kod sunucuya gitmez; `?oda=` ile biten adreste sitenin kayıtlarına düşebilir.

Uygulama yüklüyse link sayfaya uğramadan Blanket'i açar (Android App Links). Bunun için `theparody.github.io` deposunda `.well-known/assetlinks.json` bulunur ve imza parmak izini taşır; imza anahtarı değişirse o dosya da güncellenmelidir. Android bu dosyayı uygulama kurulurken okur.

## Nasıl çalışır

Görüntü, ses ve sohbet telefonlar arasında doğrudan ve şifreli gider (WebRTC); hiçbir sunucuda durmaz. Telefonların birbirini bulması için ortak MQTT sunucuları kullanılır (EMQX, HiveMQ, Mosquitto; üçü birden, biri çökerse öbürleri yeter). Buluşma mesajları davet kodundan türetilen anahtarla şifrelenir, sunucular kodu ve içeriği göremez. Bu sunucular ücretsiz deneme hizmetidir, kesintisizlik sözü vermezler.

### Bağlanamayan ağlar: TURN

Bazı mobil hatlar iki telefonun doğrudan bağlanmasına izin vermez; karoda "Ağ bağlantıya izin vermiyor" yazar. Çözümü bir aktarma (TURN) sunucusudur:

1. [ExpressTURN](https://www.expressturn.com) gibi ücretsiz planı olan bir hizmetten adres, kullanıcı adı ve parola al.
2. GitHub'da **Settings > Secrets and variables > Actions** altına ekle: `TURN_URL` (örnek: `turn:sunucu.adresi:3478`; virgülle birden çok olabilir), `TURN_USER`, `TURN_PASS`.
3. `app/build.gradle.kts` içinde `versionCode` ve `versionName`'i artırıp gönder; yeni APK bunları içerir.

Bu bilgiler APK'nın içinden çıkarılabilir; ücretli bir hesabınkileri koyma. Yerelde aynı üç satır `turn.properties` dosyasına yazılabilir (Git'e girmez).

## Kaynak haritası

`app/src/main/java/com/febihub/blanket/`

| Dosya | İçerik |
| --- | --- |
| `Kod.kt` | Davet kodu, buluşma mesajlarının şifresi |
| `Posta.kt` | Ortak MQTT sunucularından buluşma |
| `Oda.kt` | Odanın durumu ve kuralları |
| `Bag.kt` | Bir kişiyle doğrudan bağlantı |
| `Ekran.kt` | Ekran yakalama, film sesi |
| `Video.kt` | Telefondaki videoyu oynatma, sesini görüntüyle eşleme |
| `Konusma.kt` | Konuşmayı sezme (film sesini kısmak için) |
| `Tepki.kt` | Tepkiler |
| `KameraHizi.kt` | Loşta kameranın yavaşlamasını önleme |
| `SesYolu.kt` | Hoparlör ve kulaklık seçimi |
| `OdaHizmeti.kt`, `Yuzen.kt` | Arka planda yaşama, filmin üstündeki pencere |
| `Giris.kt`, `OdaEkrani.kt`, `Sohbet.kt`, `Parcalar.kt` | Arayüz |
| `AnaEkran.kt` | İzinler ve sistem pencereleri |

## Derleme ve test

`./gradlew :app:testDebugUnitTest` birim testlerini çalıştırır, ekranları `app/build/goruntu` klasörüne çizer. `./gradlew :app:connectedDebugAndroidTest` bağlı cihazda iki ve üç kişilik oda kurup kamerayı, sohbeti ve ekran paylaşımını dener. `main` dalına her gönderimde GitHub Actions bunları çalıştırır; `versionName` yeniyse APK'yı Releases'a koyar.

`imza/` içindeki anahtar herkese açıktır ve yalnız elden kurulum içindir; Play Store için ayrı ve gizli bir anahtar gerekir.

Yazı tipi: Inter (SIL OFL 1.1). Simgeler: Lucide (ISC).
