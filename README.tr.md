# 🛡️ ShieldAd

[English](README.md) | **Türkçe**

Android için **root gerektirmeyen**, sistem genelinde çalışan hafif bir reklam engelleyici.
Telefonunuzdaki **tüm uygulamalarda** reklam ve izleyici sunucularını DNS seviyesinde engeller.

## ✨ Özellikler

- 🔘 **Tek dokunuşla aç/kapat**
- 📊 **Engellenen istek sayacı**
- 🌐 **Engel listesini internetten güncelleme** ([StevenBlack/hosts](https://github.com/StevenBlack/hosts), ~80.000+ alan adı)
- ✍️ **Özel engel listesi** – istediğiniz alan adını engelleyin
- ✅ **Beyaz liste** – bozulan bir uygulama/site için istisna ekleyin
- 🪶 Bağımlılıksız, çok küçük APK (~25 KB), Android 5.0+ desteği

## ⚙️ Nasıl çalışır?

Uygulama Android'in `VpnService` API'si ile **yerel** bir VPN arayüzü oluşturur, ancak bu klasik bir VPN değildir:

```
Uygulama ──DNS sorgusu──▶ ShieldAd (telefon içinde)
                              │
              ┌───────────────┴───────────────┐
        Reklam alan adı?                 Normal alan adı
              │                               │
        NXDOMAIN döner                1.1.1.1 / 8.8.8.8'e iletilir
        (bağlantı kurulmaz)
```

- Tünele **yalnızca DNS trafiği** girer; video, web ve diğer tüm trafik doğrudan normal internet bağlantınızdan gider.
- Verileriniz **hiçbir harici sunucuya yönlendirilmez**, IP adresiniz ve konumunuz değişmez.
- Hız kaybı yoktur.

## 📲 Kurulum

1. [`dist/ShieldAd.apk`](https://github.com/ramzn0/shieldad/raw/main/dist/ShieldAd.apk) dosyasını indirin.
2. Android'de "bilinmeyen kaynaklardan yükleme" iznini verin ve kurun.
3. Uygulamayı açın → **Listeyi internetten güncelle** → **KORUMAYI AÇ**.
4. İlk açılışta Android'in VPN izin isteğini onaylayın.

> **Not:** Ayarlar → Ağ → **Özel DNS** açıksa "Kapalı" veya "Otomatik" yapın; aksi halde filtre atlanabilir.

## ⚠️ Bilinen sınırlamalar

- Reklamı içerikle **aynı alan adından** sunan uygulamalarda (ör. YouTube) DNS tabanlı engelleme çalışmaz.
- Kendi DNS-over-HTTPS çözümleyicisini kullanan uygulamalar filtreyi atlayabilir.
- Android aynı anda yalnızca **tek bir VPN** çalıştırabilir; başka bir VPN uygulamasıyla birlikte kullanılamaz.

## 🔨 Kaynaktan derleme

Gradle gerekmez; yalnızca Android SDK (build-tools 35, platform android-34) ve JDK yeterlidir.

```bash
export ANDROID_HOME=/path/to/android-sdk
./build.sh
# Çıktı: ShieldAd.apk
```

İlk derlemede imzalama için `release.keystore` otomatik oluşturulur (git'e eklenmez).

## 📁 Proje yapısı

```
├── AndroidManifest.xml
├── assets/default_blocklist.txt     # Yerleşik temel engel listesi
├── dist/ShieldAd.apk                # Derlenmiş ve imzalı APK (v1.0)
├── res/                             # Arayüz ve ikon
├── src/com/shieldad/app/
│   ├── MainActivity.java            # Ana ekran
│   ├── AdBlockVpnService.java       # Yerel VPN + DNS filtreleme
│   ├── Blocklist.java               # Engel / beyaz liste yönetimi
│   └── Dns.java                     # DNS paket yardımcıları
└── build.sh                         # Gradle'sız derleme betiği
```

## 📄 Lisans

[MIT](LICENSE)
