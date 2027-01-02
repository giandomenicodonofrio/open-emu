#!/usr/bin/env bash
set -euo pipefail
root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
pkg="$root/app/src/main/java/io/openemu/mobile"
javac -d "$work" "$pkg/StorePlatform.java" "$pkg/ConsoleSystem.java" "$pkg/RomHeader.java" "$pkg/PspFormat.java" "$pkg/IsoDiscIdentity.java" "$pkg/StagedRom.java" "$pkg/UniversalRomDownload.java" "$pkg/CoolRomDiscovery.java" "$pkg/RomProvider.java" "$pkg/RomsGamesProvider.java" "$pkg/StoreArtworkPolicy.java" "$pkg/StoreGameMetadata.java" "$pkg/RomsGamesAccess.java" "$pkg/ProviderRegistry.java" "$pkg/CoolRomProvider.java" "$pkg/CoolRomAccess.java" "$pkg/AuthorizedRomDownload.java" "$pkg/AuthorizedRomFeed.java" "$pkg/StoreDownloadQueue.java" "$root/tests/RomProviderSmoke.java" "$root/tests/StoreDownloadQueueSmoke.java"
java -cp "$work" io.openemu.mobile.RomProviderSmoke

java -cp "$work" io.openemu.mobile.StoreDownloadQueueSmoke

javac -d "$work" "$pkg/CatalogIndexPolicy.java" "$root/tests/CatalogIndexPolicySmoke.java"
java -cp "$work" io.openemu.mobile.CatalogIndexPolicySmoke
