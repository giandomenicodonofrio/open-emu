#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
pkg="$root/app/src/main/java/io/openemu/mobile"
javac -d "$work" "$pkg/Ps2Bios.java" "$pkg/Ps2BiosStore.java" "$pkg/AuthorizedRomDownload.java" "$pkg/Ps2DiscStore.java" "$pkg/IsoDiscIdentity.java" "$root/tests/IsoDiscIdentitySmoke.java" "$pkg/Ps2PadInput.java" "$pkg/Ps2MemoryCards.java" "$pkg/Ps2CoreManager.java" "$pkg/Ps2CorePreferences.java" "$pkg/PlayMemoryCards.java" "$root/tests/PlayMemoryCardsSmoke.java" "$root/tests/Ps2CoreManagerSmoke.java" "$root/tests/Ps2DiscSmoke.java" "$root/tests/Ps2PadSmoke.java" "$root/tests/Ps2MemoryCardSmoke.java"
java -Djava.io.tmpdir="$work" -cp "$work" io.openemu.mobile.Ps2DiscSmoke

java -cp "$work" io.openemu.mobile.Ps2PadSmoke

java -Djava.io.tmpdir="$work" -cp "$work" io.openemu.mobile.Ps2MemoryCardSmoke

java -Djava.io.tmpdir="$work" -cp "$work" io.openemu.mobile.Ps2CoreManagerSmoke

java -Djava.io.tmpdir="$work" -cp "$work" io.openemu.mobile.PlayMemoryCardsSmoke

java -cp "$work" io.openemu.mobile.IsoDiscIdentitySmoke
