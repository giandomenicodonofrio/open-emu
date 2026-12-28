# Stable APK signing and migration

The CI workflow supports a persistent signing key without storing private keys in the repository. Without secrets it still builds a normal debug APK, which may have a different signature on each runner. Configuring a new key does not match the already-installed v0.1 debug key.

## Preserve v0.1 progress before changing signatures
Save inside Pokémon first, then background the app. Enable USB debugging and connect your phone to a computer with adb. Check the package and enumerate its saves:

    adb devices
    adb shell run-as io.openemu.mobile ls files/saves

Use Windows cmd.exe or a POSIX shell for binary redirection (not legacy PowerShell redirection). Replace HASH with the actual name printed above:

    adb exec-out run-as io.openemu.mobile cat files/saves/HASH.sav > pokemon-red.sav

Verify the file length (typically 32768 bytes for Pokémon Red) and keep a second copy. If run-as is unavailable, do not uninstall before finding another backup method. After installing v0.2 and importing the same ROM, open Saves > Import .sav and choose the extracted file. Tap Resume and use Continue in the game.

## Configure once
Generate a signing keystore locally using JDK keytool (choose and retain strong passwords):

    keytool -genkeypair -v -keystore openemu-signing.jks -alias openemu -keyalg RSA -keysize 2048 -validity 10000

Keep the keystore and passwords offline. In repository Settings > Secrets and variables > Actions, create these repository secrets:
- OPENEMU_KEYSTORE_B64: Base64 of the keystore bytes (PowerShell: [Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path openemu-signing.jks))))
- OPENEMU_STORE_PASSWORD
- OPENEMU_KEY_ALIAS
- OPENEMU_KEY_PASSWORD

Run the Android APK workflow again. Future APKs signed with this same key can update each other without uninstalling; use the same application ID and do not decrease versionCode. Never commit the keystore. This is a personal-development APK, not a Play Store release.
