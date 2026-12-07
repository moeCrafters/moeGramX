<div align="center">
<a href="https://moegramx.t.me/">
        <picture>
          <source media="(prefers-color-scheme: dark)" srcset="https://files.kirao.cat/moeGramX_dark.svg">
          <img src="https://files.kirao.cat/moeGramX.svg" alt="moeGramX">
        </picture>
    </a>

the **moest** client based on [Telegram-X](https://github.com/TGX-Android/Telegram-X) and [TDLib](https://core.telegram.org/tdlib) ~

[![Issues](https://img.shields.io/github/issues/moeCrafters/moeGramX?style=flat-square&color=red)](https://github.com/moeCrafters/moeGramX/issues)
[![Forks](https://img.shields.io/github/forks/moeCrafters/moeGramX?style=flat-square&color=blue)](https://github.com/moeCrafters/moeGramX/network/members)
[![Stars](https://img.shields.io/github/stars/moeCrafters/moeGramX?style=flat-square&color=yellow)](https://github.com/moeCrafters/moeGramX/stargazers)

[![Channel](https://img.shields.io/badge/Channel-%40moeGramX-blue?style=flat-square&logo=telegram&label=Channel)](https://t.me/moegramx)
[![Chat](https://img.shields.io/badge/Chat-%40moex__log-blue?style=flat-square&logo=telegram&label=Updates)](https://t.me/moe_chat)
[![Updates](https://img.shields.io/badge/Release-%40moe__chat-blue?style=flat-square&logo=telegram&label=Discussion)](https://t.me/moe_log)
</div>

## moeGramX features

- Profile channels, linked music, and private contact notes
- QuickJS-based plugin engine (see [docs/plugins/README.md](docs/plugins/README.md))
- Message details with media metadata
- Passkey sign-in and management (Android 14+ with a compatible password manager)
- Customizable drag-to-reorder side menu (drawer)
- Download manager with header indicator
- Optional background connection for when push notifications are unreliable
- Sticker size, shape, and timestamp settings
- Proxy previews with latency and automatic bypass while a system VPN is active
- Bot token sign-in
- Media thumbnails in the chat list
- Configurable channel bottom bar and composer buttons
- Photo resolution settings and editing pasted photos before sending
- Extended swipe shortcuts for editing and quick forwarding
- Remembered send options and silent sending by default
- And a bunch of various fixes, QOL improvements 

---
## Build instructions

### Prerequisites

- Git with Git LFS. Clone with Git so Gradle can read the repository metadata.
- JDK 25, either standalone or configured as the Gradle JDK in [Android Studio](https://developer.android.com/studio/).
- At least 8 GB of RAM. Allow roughly 8 GB for a shallow checkout and several times that for build outputs.
- [rustup](https://rustup.rs) to install the pinned Rust toolchain for tlottie.

#### macOS

- Install [Homebrew](https://brew.sh), then run `brew install git git-lfs openjdk@25` and `git lfs install`.

#### Ubuntu

- Run `sudo apt install git git-lfs openjdk-25-jdk rustup gcc`, then `git lfs install`. If your Ubuntu release does not provide JDK 25 or rustup, install them separately.
- Select JDK 25 for Gradle if you have multiple JDKs installed. GCC is used by Rust build scripts and the Opus weights generator.

#### Windows

- Use the [MSYS2](https://www.msys2.org/#installation) UCRT64 shell. Update it with `pacman -Syu`, then run `pacman -S --needed git mingw-w64-ucrt-x86_64-git-lfs mingw-w64-ucrt-x86_64-gcc perl make diffutils`.
- Run `git lfs install` and `git config --global core.longpaths true` before cloning.
- Install JDK 25 and rustup. Set `msys2.dir` to the MSYS2 installation path in `local.properties`. Use forward slashes in Windows paths in that file.

### Building

1. Clone the fork and enter its working directory.

   ```sh
   git clone --recursive --depth=1 --shallow-submodules https://github.com/moeCrafters/moeGramX.git mgx
   cd mgx
   ```

   If you already cloned without submodules, run `git submodule init && git submodule update --init --recursive --depth=1` from the repository root.

2. Run `scripts/setup-rust.sh` from the repository root. It installs the Rust version in [`version.properties`](version.properties) and its Android targets, then prints the `rust.dir` entry for `local.properties`. Run it again when `version.rust` changes.
3. Install the Android toolchain with Android Studio or use `scripts/setup.sh` (in MSYS2 on Windows). The setup script installs the Android SDK and NDK components and prompts for app configuration if `local.properties` is missing. For manual setup, set `sdk.dir` and the `rust.dir` from step 2 in `local.properties`.
4. Run `scripts/build-lsplant.sh` to build LSPlant from source and publish it into Maven Local. See [docs/plugins/README.md](docs/plugins/README.md) for details.
5. Open the project in Android Studio or build a debug APK with `./gradlew :app:assembleLatestDebug`.

### Release configuration

1. [Obtain Telegram API credentials](https://core.telegram.org/api/obtaining_api_id) and set `telegram.api_id` and `telegram.api_hash` in `local.properties`. Set `app.id` to your package name.
2. Create a signing properties file outside the repository. Set its absolute path as `keystore.file` in `local.properties`.

   ```properties
   keystore.file=/absolute/path/to/your.keystore
   keystore.password=YOUR_KEYSTORE_PASSWORD
   key.alias=YOUR_KEY_ALIAS
   key.password=YOUR_KEY_PASSWORD
   ```

3. For Firebase push notifications, [register your Android app with Firebase](https://firebase.google.com/docs/android/setup) and point `google_services.file` in `local.properties` to the downloaded `google-services.json` for your `app.id`.
4. Build a release APK with `./gradlew :app:assembleLatestRelease`. Use the SDK flavor that matches your target Android version.

### SDK flavors and ABIs

The Gradle flavor selects the Android version range. `latest` is the default.

| Flavor | Android API levels |
| --- | --- |
| `legacy` | 16–20 |
| `lollipop` | 21–22 |
| `marshmallow` | 23 |
| `nop` | 24–28 |
| `qrs` | 29–32 |
| `latest` | 33 and newer |

Use `-Pabi` to limit the build to one or more architectures. Pass comma-separated values from `arm64`, `arm32`, `x64` and `x86`. By default, Gradle selects all ABIs supported by the configured NDK.

### Build and maintenance commands

<details>
<summary>Gradle command reference</summary>

Check the submodule and Git LFS setup.

```sh
./gradlew :app:validateGitSetup
```

Build and install an ARM64 debug APK on a connected Android 13 or newer device.

```sh
./gradlew :app:installLatestDebug -Pabi=arm64
```

Build for Android 4.x with the legacy NDK.

```sh
./gradlew :app:assembleLegacyDebug -PuseLegacyNdk=true -Pabi=arm32
```

Build libvpx, FFmpeg and tlottie for the selected NDK and ABIs. Pass `-PuseLegacyNdk=true` to build these dependencies for `legacy`.

```sh
./gradlew :app:buildLibvpx
./gradlew :app:buildFfmpeg
./gradlew :app:buildTlottie
```

ARM64 tlottie builds use [drawing profiles](app/jni/tlottie), with a separate profile for flavors with branch protection. A tlottie or Rust update can make the current profile incompatible and cause a build warning.

</details>

---

## Contributing

This is a thing you can do without any special skills!

Here are a few things you can do:

- [Test and report issues](https://github.com/moeCrafters/moeGramX/issues/new/choose)
- Before opening a pull request, read the [contributor guide](docs/GUIDE.md), [code style](docs/CODE_STYLE.md) and [pull request template](docs/PULL_REQUEST_TEMPLATE.md).
- [Translate the moegram strings into your language](https://crowdin.com/project/moex) -
  **moeGramX** is a fork of **Telegram-X** and most of the localizations follow the translations of **Telegram-X**, check it out [here](https://translations.telegram.org/en/android_x/). As for specialized strings for **moeGramX**, we use **Crowdin** to translate client.
---

## Third-party dependencies

See the [third-party dependency list](docs/THIRDPARTY.md) and the component revisions in [`thirdparty/`](thirdparty).

---

## License

`moeGramX` is licensed under the [GNU General Public License v3.0](LICENSE).

License of components and third-party dependencies it relies on might differ, check `LICENSE` file in the corresponding folder.

[![License: GPLv3](https://img.shields.io/badge/License-GPL%20v3-red.svg?style=for-the-badge&color=E87777)](LICENSE)
