# MCI Deck

Android app for mass casualty incident (MCI) triage practice.

- **Trainee mode** (free, banner ad): get a scene, triage generated patients, see your score.
- **Instructor mode** (one-time unlock): build a deck of printable patient sheets.

Default triage system is START (JumpSTART for children), selectable in Settings.

## Get the test build

Every merge to `main` builds a new APK with GitHub Actions:
https://github.com/paul-alexander360/mci-deck/releases/latest/download/MCIDeck.apk

Pull requests build too, so a broken change shows a red X before it is merged. Only `main` publishes the APK.

## Stack

Kotlin + Jetpack Compose. Gradle 8.13, AGP 8.11.1, Kotlin 2.1.20, compileSdk 36, minSdk 26. App ID `com.paulalexander.mcideck`.
