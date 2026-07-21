# Snotes

A privacy-focused Android notes app. Notes are **encrypted at rest**, the app can be
**locked behind biometrics**, and deleted notes go to a **trash bin** before permanent
removal. There is no network permission, so notes never leave the device.

## Features

- **Add / edit / save notes**: title plus rich-text body. Save explicitly with the
  toolbar **Save** button (shows a "Saved" confirmation), or just hit back to save.
- **Rich text formatting**: **bold**, *italic*, headers, bullet lists, and numbered
  lists via a formatting toolbar, rendered live as you type. Stored as Markdown.
- **Undo**: a toolbar Undo button steps back through your recent edits.
- **Dark mode**: a persistent Dark mode toggle in Settings (defaults to following the
  system theme until you set it explicitly).
- **Encryption at rest**: all note data lives in a SQLCipher (AES-256) database.
- **Secure delete**: permanently deleting a note (or emptying the trash) overwrites its
  plaintext with random data, removes the row, then rebuilds the database file so no
  recoverable trace remains.
- **Biometric app lock**: optional toggle in Settings; requires biometrics (or the
  device PIN/pattern/password as fallback) to open the app.
- **Configurable auto-lock**: choose when to re-lock after leaving the app:
  Immediately, or after 1 / 2 / 5 / 10 minutes of inactivity.
- **Biometric confirmation on delete**: moving a note to trash, permanently deleting,
  and emptying the trash each require a biometric/PIN confirmation.
- **Multi-select delete**: long-press a note to start selecting, tap others to add,
  or use **Select all**. Deleting the selection also requires a biometric confirmation.
- **Trash bin**: deleting a note soft-deletes it. From Trash you can **restore** a note
  or **permanently delete** it (and "Empty trash" to purge everything).
- **Screenshot / recents protection**: `FLAG_SECURE` blocks screenshots and hides note
  content in the app switcher. A Settings option lets you **allow screenshots for one
  minute** after a biometric check.
- **Backups disabled**: data is excluded from cloud backup and device transfer.

## Security model

| Layer | Mechanism |
|-------|-----------|
| Note storage | Room database backed by **SQLCipher** (`net.zetetic:sqlcipher-android`), AES-256. |
| Database key | A random 256-bit passphrase generated on first launch. |
| Key protection | The passphrase is wrapped with **AES-256-GCM** using a key held in the **Android Keystore** (hardware-backed / TEE / StrongBox where available). Only the ciphertext is persisted; the wrapping key never leaves secure hardware. |
| App access | Optional `BiometricPrompt` gate (`BIOMETRIC_STRONG` + `DEVICE_CREDENTIAL`), with a configurable inactivity timeout before re-locking. |
| Destructive actions | Delete / permanent-delete / empty-trash are each gated behind a biometric prompt. |
| Secure delete | Random-data overwrite of the row, then `VACUUM` + `PRAGMA wal_checkpoint(TRUNCATE)` to rebuild the file with no free pages, plus `PRAGMA secure_delete=ON`. |

Relevant code:
- `security/DatabaseKeyManager.kt`: Keystore-wrapped DB passphrase.
- `security/BiometricAuthenticator.kt`: biometric prompt.
- `data/NoteDatabase.kt`: SQLCipher + Room wiring, `purgeFreePages()`.
- `data/NoteRepository.kt`: secure delete (random overwrite + purge).
- `MainActivity.kt`: lock/unlock lifecycle, auto-lock timeout, temporary-screenshot window, `FLAG_SECURE`.
- `ui/BiometricActions.kt`: biometric capabilities exposed to Compose screens.

The secure-delete guarantee is covered by an on-device test
(`NoteDataFlowTest.secureDeleteLeavesNoFreePages`) asserting the database has zero free
pages after a permanent delete.

## Permissions

Snotes declares exactly one permission, `USE_BIOMETRIC`, for the optional app lock.
It does not request `INTERNET`, so no note data can be transmitted off the device.

## Tech stack

Kotlin, Jetpack Compose (Material 3), Room, SQLCipher, AndroidX Biometric,
DataStore, Navigation-Compose. `minSdk 26`, `compileSdk/targetSdk 36`.

## Build & run

The Gradle wrapper is included. You need a JDK 17 (Android Studio's bundled JBR works).

```bash
# Point at a JDK 17 (Android Studio's JBR on macOS shown here)
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"

# Build the debug APK
./gradlew :app:assembleDebug

# Install on a running device/emulator
adb install -r app/build/outputs/apk/debug/app-debug.apk

# Run the on-device tests (lifecycle + encryption-at-rest)
./gradlew :app:connectedDebugAndroidTest
```

Or just open the project in Android Studio and press Run.

Release builds are signed from an untracked `keystore.properties` at the project root.
Without that file the project still builds and release APKs are simply left unsigned.

## Notes on the biometric lock

The lock uses `BIOMETRIC_STRONG` biometrics with device credential (PIN/pattern/password)
as a fallback, so it works on devices without a fingerprint/face sensor as long as a
screen lock is set. If a device has no secure lock at all, the toggle is disabled and the
app will not lock you out.

## License

Snotes is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3
of the License, or (at your option) any later version.

This program is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY;
without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
See the [GNU General Public License](LICENSE) for more details.
