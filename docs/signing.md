# APK signing and safe migration (v0.13.8)
The default CI artifact remains open-emu-android and contains all seven cores. All current builds are debuggable development APKs, not public stable releases.

## Signing modes
- **development:** no signing credentials or certificate pin configured; CI uses its temporary debug certificate. Filename ends in -DEV.apk. Updates between runners are not guaranteed.
- **persistent:** all four signing secrets and OPENEMU_CERT_SHA256 repository variable are configured. The final APK is verified using apksigner and its single signer must match the pinned public certificate. Partial configuration, a missing pin, or a mismatch blocks publishing. If a pin is retained but secrets disappear, CI fails closed.
- Manual Android APK workflow dispatch: select require_persistent_signing to reject temporary signing even before native compilation.

The Android artifact includes SIGNING.json (signer SHA-256, APK SHA-256, mode, version, revision). SHA256SUMS.txt includes this file. A matching certificate is necessary, not sufficient, for a successful update: package ID, version code and Android installation policies also matter.

## Configure once (owner action)
On your own computer with JDK installed, generate a dedicated key. Keep it and passwords securely offline; never commit them or paste them into chats.

    keytool -genkeypair -v -keystore openemu-signing.jks -alias openemu -keyalg RSA -keysize 2048 -validity 10000
    keytool -list -v -keystore openemu-signing.jks -alias openemu

Copy the certificate SHA256 fingerprint (public, colons allowed) from the second command. In GitHub Settings > Secrets and variables > Actions, add repository **secrets**:
- OPENEMU_KEYSTORE_B64: base64 of the keystore bytes (PowerShell: [Convert]::ToBase64String([IO.File]::ReadAllBytes((Resolve-Path openemu-signing.jks))))
- OPENEMU_STORE_PASSWORD
- OPENEMU_KEY_ALIAS
- OPENEMU_KEY_PASSWORD

In the Variables tab add repository **variable** OPENEMU_CERT_SHA256 with the certificate fingerprint. Keep a backup of the keystore and recovery credentials separately. Run Android APK manually with require_persistent_signing enabled. Confirm mode persistent and matching certificate in SIGNING.json. Verify a second build with the same key before relying on upgrades. Do not rotate the key casually.

## Existing installations: do not uninstall yet
A new key does not match older CI debug certificates. Existing v0.13.2, v0.13.6 and v0.13.7 builds were observed with different certificates. A new APK cannot update an existing incompatible signature merely because it has a higher version code.

1. Save inside each game and return to the library; close the PSP player normally. Export a full library backup via Settings > Backup & restore to external storage. Verify the archive and keep a second copy.
2. Current in-app backup excludes PSP memstick, links, artwork and settings. For older debuggable installs, an additional developer-assisted export via adb run-as may be possible. Use Windows cmd.exe or a POSIX shell for binary redirection, not legacy Windows PowerShell.
3. With the phone connected and USB debugging enabled, verify run-as access and inspect folders:

       adb devices
       adb shell run-as io.openemu.mobile ls files
       adb shell run-as io.openemu.mobile ls files/psp-native
       adb shell run-as io.openemu.mobile ls shared_prefs

   After closing the PSP game and stopping the app from Settings, if the directories exist, preserve an additional app-data archive:

       adb exec-out run-as io.openemu.mobile tar -cf - files shared_prefs > openemu-private-data.tar

   Verify the command succeeds and list the archive contents (tar -tf openemu-private-data.tar); confirm PSP memstick and retro saves are actually present. Keep the unencrypted archive private. This archive is a safety copy, not an importable LibraryBackup file. It does not preserve external SAF grants; PSP links may need reauthorization. If tar or run-as is unavailable, stop and arrange another backup method. Do not uninstall.
4. Only after a tested restore/migration path and verified backups should you consider replacing an incompatible installation. A full PSP restore tool is not included in v0.13.8. The next engineering milestone addresses it.

## Validate an installed APK without changing it
Use adb shell pm path io.openemu.mobile to locate the installed base.apk, pull it with adb pull, then use Android SDK build-tools apksigner verify --print-certs on the local copy. Compare its SHA-256 signer with SIGNING.json from the prospective update. If they differ, do not attempt a destructive reinstall. Do not upload the keystore or private-data archives.
