# Open Emu combined APK — distribution terms

The default Android distribution includes PPSSPP and the six existing
emulation cores. Original Open Emu code included in this combined distribution
is made available under the GNU General Public License, version 2 or (at your
option) any later version (GPL-2.0-or-later). This applies to the combined
distribution and does not replace third-party copyright or license notices.
The distribution is supplied WITHOUT ANY WARRANTY; see the applicable GPL
text in the packaged OPENEMU-GPL-COPYING.txt and PPSSPP LICENSE.TXT.

The corresponding source archive published alongside each APK contains
the exact Open Emu checkout, the prepared vendor sources, PPSSPP and its
checked-out submodules, build scripts and the RGBDS build-tool source.
See the workflow and experiments/psp/README.md for build instructions.

PPSSPP: https://github.com/hrydgard/ppsspp (v1.19.3)
Third-party components retain the licenses in their source trees and
bundled notices. No copyrighted game images or proprietary BIOS are included.

## Experimental PS2 combined APK
The 0.14.0-experimental debug APK is intended to include ARMSX2 (GPLv3).
Original Open Emu code remains GPL-2.0-or-later; the combined distribution
including ARMSX2 is provided under GPLv3-compatible terms, retaining all
third-party notices. The workflow packages ARMSX2's GPLv3 text, upstream
third-party notices and revision manifest and archives the checked-out
ARMSX2 and dependency source trees alongside the APK. No BIOS or game
images are distributed. A full third-party license audit and device
compatibility validation remain required before a stable public release.
ARMSX2 source: https://github.com/ARMSX2/ARMSX2
See experiments/ps2/upstream.env for the pinned revision.

## Play! HLE dual-core experimental build
The default main-branch experimental APK and the manual dual_ps2 build add Play! (upstream BSD-2-Clause-style notice) to the combined debug APK. Its pinned source including recursive gitlinks, upstream notice and tracked notice inventory are supplied alongside the build; the APK includes assets/ps2/play/ notices and revision manifest. This is not a full audit of linked third-party components; complete that audit before public stable release. No proprietary BIOS or commercial game ROMs are supplied. See experiments/ps2/play-upstream.env and https://github.com/jpd002/Play-.

Manual builds with dual_ps2 disabled remain available as an eight-core diagnostic fallback, not an in-place downgrade from versionCode 62. The default experimental distribution requires both PS2 core build gates to pass; no silent fallback to a BIOS-only APK.
