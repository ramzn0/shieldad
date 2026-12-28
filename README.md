# 🛡️ Reklam Kalkanı (Ad Shield)

**English** | [Türkçe](README.tr.md)

A lightweight, **root-free**, system-wide ad blocker for Android.
Blocks ad and tracker servers at the DNS level across **all apps** on your device.

## ✨ Features

- 🔘 **One-tap on/off toggle**
- 📊 **Blocked request counter**
- 🌐 **Online blocklist updates** ([StevenBlack/hosts](https://github.com/StevenBlack/hosts), ~80,000+ domains)
- ✍️ **Custom blocklist** – block any domain you want
- ✅ **Whitelist** – add exceptions if an app or site breaks
- 🪶 Zero external dependencies, tiny APK (~25 KB), Android 5.0+ support

## ⚙️ How it works

The app uses Android's `VpnService` API to create a **local** VPN interface, but it is not a traditional remote VPN:

```
App ──DNS query──▶ Reklam Kalkanı (on-device)
                         │
         ┌───────────────┴───────────────┐
    Ad domain?                      Normal domain
         │                               │
   Returns NXDOMAIN              Forwarded to 1.1.1.1 / 8.8.8.8
   (connection blocked)
```

- **Only DNS traffic** enters the tunnel; video, web, and all other traffic goes directly over your normal internet connection.
- Your data is **never routed through any external server** — your IP address and location do not change.
- No noticeable speed loss.

## 📲 Installation

1. Download [`dist/ReklamKalkani.apk`](https://github.com/ramzn0/reklam-kalkani/raw/main/dist/ReklamKalkani.apk).
2. Allow installing from unknown sources on Android and install the APK.
3. Open the app → **Listeyi internetten güncelle** (Update list) → **KORUMAYI AÇ** (Enable protection).
4. Approve the Android VPN permission prompt on first launch.

> **Note:** If **Private DNS** is enabled in Android Settings → Network, set it to "Off" or "Automatic"; otherwise it may bypass this filter.

## ⚠️ Known limitations

- DNS-based blocking cannot stop ads served from the **same domain** as the content itself (e.g. YouTube).
- Apps using their own built-in DNS-over-HTTPS resolver may bypass the filter.
- Android only allows **one active VPN** at a time, so it cannot run alongside another VPN app.

## 🔨 Build from source

No Gradle required — only the Android SDK (build-tools 35, platform android-34) and a JDK.

```bash
export ANDROID_HOME=/path/to/android-sdk
./build.sh
# Output: ReklamKalkani.apk
```

On the first build, `release.keystore` is generated automatically for signing (ignored by git).

## 📁 Project structure

```
├── AndroidManifest.xml
├── assets/default_blocklist.txt     # Built-in default blocklist
├── dist/ReklamKalkani.apk           # Pre-built signed APK (v1.0)
├── res/                             # UI layout and icon
├── src/com/reklamkalkani/app/
│   ├── MainActivity.java            # Main screen
│   ├── AdBlockVpnService.java       # Local VPN + DNS filtering
│   ├── Blocklist.java               # Blocklist / whitelist management
│   └── Dns.java                     # DNS packet helpers
└── build.sh                         # Gradle-free build script
```

## 📄 License

[MIT](LICENSE)
