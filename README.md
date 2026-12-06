<div align="center">
  <p><strong>Simple music app for osu! built with Kotlin.</strong></p>

  <p>
    <a href="https://github.com/kanzick/Kozu/actions/workflows/build.yml"><img src="https://img.shields.io/github/actions/workflow/status/kanzick/Kozu/build.yml?branch=main&logo=githubactions&" alt="Build" /></a>
    <a href="https://github.com/kanzick/Kozu/releases"><img src="https://img.shields.io/github/v/release/kanzick/Kozu?include_prereleases&logo=github" alt="Release" /></a>
    <a href="https://github.com/kanzick/Kozu/releases"><img src="https://img.shields.io/github/downloads/kanzick/Kozu/total?&logo=android" alt="Downloads" /></a>
    <a href="LICENSE"><img src="https://img.shields.io/github/license/kanzick/Kozu?" alt="License" /></a>
    <a href="https://github.com/kanzick/Kozu/stargazers"><img src="https://img.shields.io/github/stars/kanzick/Kozu?&logo=github" alt="Stars" /></a>
  </p>

  <p>
    <a href="https://www.android.com"><img src="https://img.shields.io/badge/Android-9%2B-3ddc84?" alt="Android" />
    <a href="https://kotlinlang.org"><img src="https://img.shields.io/badge/Kotlin-2.5.0-7f52ff?" alt="Kotlin" />
    <a href="https://developer.android.com/compose"><img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4?" alt="Jetpack Compose" />
  </p>
</div>

## Download
[Get it from Github Release ⬇️](https://github.com/kanzick/Kozu/releases)
| APK | Devices (Android 9+)|
|---|---|
|`kozu-arm64-v8a.apk`|**Recommended:** Modern ARM64 phones today|
|`kozu-armeabi-v7a.apk`|Older/budget 32-bit ARM phones|
|`kozu-universal.apk`|Includes all supported architectures|
|`kozu-x86.apk`|32-bit x86 emulators|
|`kozu-x86_64.apk`|64-bit x86 emulators/chromebooks|

## Build from source
Requirements: Android Studio & JDK 17+
```bash
git clone https://github.com/kanzick/Kozu.git
cd Kozu
# Build a debug APK
./gradlew assembleDebug
# Install on connected device or emulator
./gradlew installDebug
```

## Contributing
Found a bug or have an idea? 👉️ [Issue](https://github.com/kanzick/Kozu/issues) - Contributions and pull requests are welcome 🎉
Please read [Code of Conduct](CODE_OF_CONDUCT.md) before participating.

## Credits & Legal
**THIS IS A FAN PROJECT ONLY** - It's not affiliated with, endorsed by or sponsored by osu! (ppy).

## License
Kozu is open source under the **GNU General Public License v3.0 ([See here !](LICENSE))**
