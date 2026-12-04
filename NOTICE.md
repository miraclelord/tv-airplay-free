# Copyright and third-party notices

New application and verification source: Copyright (c) 2026 TV AirPlay Free contributors.
License: GPL-3.0-only; see LICENSE. Modified/new source identifies its license using SPDX headers.

The three generated H.264 videos and locally drawn launcher artwork are original test assets created for this project. To the extent copyright applies, the project contributors dedicate them under CC0-1.0: https://creativecommons.org/publicdomain/zero/1.0/ . They contain no downloaded footage or audio. The reproduction commands and asset hashes are in device-probe/src/main/assets/samples.json and scripts/generate-samples.py. The FFmpeg program used to generate/inspect them is a host development tool and is not shipped in the APK.

Gradle Wrapper scripts and JAR originate from https://github.com/gradle/gradle/tree/v8.9.0 (Apache-2.0); their original script notices are retained. See third-party-licenses/gradle-Apache-2.0.txt.
JUnit 4.13.2 (EPL-1.0), Hamcrest 1.3 (BSD) and Android Gradle Plugin/SDK build tools are host build/test dependencies, not APK runtime dependencies.

## Inspected projects — not incorporated in this detection APK

This heading describes the stage-one **device-probe** APK. The separate **receiver** APK now incorporates iMirror-derived source as described below.

| Project | Inspected commit | Declared license | Intended reference |
|---|---|---|---|
| jqssun/android-airplay-server | a46cca0a6a1274e9e33c0e750f0f1c1eb1d881ea | GPL-3.0 | Android JNI/build/rendering |
| prat3ik/iMirror | 9b52ce6d8bedb80ee557a5114d3cdbee4ab84f00 | GPL-3.0 | Pairing/discovery/decoder behavior |
| FDH2/UxPlay | 517cbb1240d9b9f69330c55b957cdd52b4175b2a | GPL-3.0 | C protocol core |

The upstream GPL texts, iMirror NOTICE and UxPlay playfair license are retained in third-party-licenses. No code or assets have been extracted from the commercial AirScreen reference APK. Its ZIP metadata/manifest were inspected only to record SDK/ABI evidence.

## Original stage-one candidate dependency audit

| Component | Source/version examined | License text retained |
|---|---|---|
| UxPlay submodule in android-airplay-server | df67c212a433cf6dda3676dd40c097900d24e645 | UxPlay GPLv3; verify that commit again when porting |
| libplist | f41b1ea67045e0c09339974d83e389972d84f166 | LGPLv2.1; per-file/version terms must accompany any later incorporation |
| openssl-cmake | 4edd36a8dab5f85a8f92650b5bdf6e0cab13aab8 | MIT |
| OpenSSL | 3.4.4 (declared by Android reference CMake) | Apache-2.0 |
| FFmpeg | 38b88335f99e76ed89ff3c93f877fdefce736c13 | LGPLv2.1 baseline; optional GPL/nonfree build switches alter distribution terms |
| llhttp | bundled in inspected UxPlay | MIT |
| playfair | bundled in inspected UxPlay | GPLv3 license file |
| Apple ALAC | iMirror bundled sources | Apache-2.0 headers; inspect again if included later |

The iMirror upstream NOTICE contains additional provenance details and uncertainty about the origin of its playfair files. This record preserves that statement; it does not establish permission beyond the inspected licenses or resolve the upstream's uncertainty. Stage one incorporates none of those protocol components.

## Receiver (since 0.2.0-mac-preview) — incorporated source

The receiver is a GPLv3 derivative of prat3ik/iMirror commit 9b52ce6d8bedb80ee557a5114d3cdbee4ab84f00. Its original NOTICE is retained verbatim in receiver/UPSTREAM-NOTICE.md and in the APK's assets/OPEN_SOURCE_NOTICES.txt. Original source headers are retained. receiver/UPSTREAM-CHANGES.md and reports/receiver/source-provenance.json identify added/modified files and the modification date (2026-10-23).

- Kotlin protocol, Android service/UI and tests derive from iMirror; its NOTICE attributes the PhairPlay foundation (Apache-2.0).
- Mirror disconnect recovery uses the existing Kotlin RTSP and socket APIs. UxPlay was consulted for the 15-second feedback timeout behavior, with no UxPlay code incorporated for this change.
- playfair C code derives from the iMirror/RPiPlay provenance recorded upstream. The GPLv3 license is retained; ordinary authorized mirroring handshake only, no protected-content playback or DRM bypass feature is added.
- Apple ALAC decoder core retains Copyright (c) 2011 Apple Inc. and Apache-2.0 headers. iMirror's endian portability changes remain. The JNI bridge adds parameter limits and input padding; the decoder core itself is unchanged from the pinned source.
- Runtime AndroidX (including native DataStore counter), Kotlin/coroutines and Timber are Apache-2.0. Bouncy Castle uses the Bouncy Castle license; dd-plist uses MIT. Exact resolved artifacts, SHA-256 and POM license declarations are recorded in reports/receiver/runtime-license-manifest.json and receiver/THIRD_PARTY_DEPENDENCIES.md. Retained texts are in third-party-licenses/receiver-runtime/.
- Android NDK r23c runtime/toolchain notices are retained in third-party-licenses/NDK-r23c-NOTICE.txt and APK assets/NDK-NOTICE.txt.
- Original AAC/ALAC self-test tones and packet fixtures are CC0-1.0. The host-only FFmpeg and Zig test tools are not packaged in the APK.

The receiver does not include UxPlay, OpenSSL, FFmpeg, Oboe or libplist binaries. No Google Cast SDK, ads, billing, analytics, crash-report uploader or cloud service is required. Diagnostic logs are stored locally and exported only by a user action.

AirPlay and Apple product names belong to their respective owners. This independent project is not an Apple or Tencent product.

## Public repository documentation and screenshots

The root AGENTS.md, CONTRIBUTING.md and docs guides describe the current source and verification boundaries. Detailed reports mentioned above are generated locally and are not required for a normal source build; the committed human-readable modification and dependency lists remain available without them. docs/images contains original API 29 emulator UI screenshots, not commercial app images or captured sender media. The visible 10.0.2.x addresses belong to the emulator's virtual network. These original screenshots are dedicated under CC0-1.0.
