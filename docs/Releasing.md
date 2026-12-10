---
tags: [chat-to-calendar, howto, release]
---
# Releasing

Back to [[Home]]. The reasons are in [[Decisions#ADR-010 Signed releases on GitHub Releases]].

## Make a release
```bash
cd ~/Documents/chat-to-calendar
git tag -a v0.2.0 -m "v0.2.0"
git push origin v0.2.0
```
The **Release** workflow (`.github/workflows/release.yml`) then does the rest:
1. Runs the unit tests.
2. Builds a signed, minified APK.
3. Checks the signature.
4. Publishes `chat-to-calendar-0.2.0.apk` and its `.sha256` file on the [Releases page](https://github.com/VicariousVision/chat-to-calendar/releases).

- Tags like `v0.2.0-beta1` are marked as pre-releases.
- Published APKs are ARM-only (`-PphoneAbisOnly=true`), which covers every phone. They are about 27 MB instead of 60 MB, because the bundled text recognition model is large. Emulators and Chromebooks need a full build: `./gradlew assembleRelease` without the flag.
- `versionName` comes from the tag (`0.2.0`).
- `versionCode` is 1000 plus the number of commits, so it always goes up.

## Check a release build before tagging
```bash
bash scripts/release-local.sh    # → app/build/outputs/apk/release/app-release.apk
```

## The signing key
| Item | Where |
|---|---|
| Keystore | `~/.android-signing/chat-to-calendar-release.jks` (PKCS12, RSA 4096, valid ~27 years) |
| Alias | `chattocalendar` |
| Password | macOS Keychain, service `chat-to-calendar-release-keystore` |
| CI copies | GitHub Secrets `SIGNING_KEYSTORE_BASE64`, `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` |
| Cert SHA-256 | `37:09:58:E4:1A:E1:A2:CF:B9:A7:4B:54:85:2E:D3:9D:FF:A1:52:9D:DA:B5:12:1E:67:81:F3:EC:BE:F0:5C:19` |

> [!warning] Back up the keystore and password
> GitHub Secrets can't be read back. If the `.jks` file or the password is lost, no app update will install over an old one. Users would have to uninstall and reinstall.
> Copy the `.jks` file to a password manager or an encrypted drive. To read the password:
> `security find-generic-password -a chattocalendar -s chat-to-calendar-release-keystore -w`

## Who can download
The repo is **private**, so only people with access to it can see the Releases page. To share with anyone, make the repo public, or give people the APK another way.

## Installing (for users)
Download the APK on the phone, open it, and allow "Install unknown apps". Play Protect may warn that the app is unknown. That is normal for apps from outside the Play Store.
