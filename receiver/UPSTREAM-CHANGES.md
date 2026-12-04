# TV AirPlay Free: modifications to iMirror

Upstream: prat3ik/iMirror commit 9b52ce6d8bedb80ee557a5114d3cdbee4ab84f00. Modification date: 2026-10-23.
Original license and NOTICE are retained in receiver/LICENSE and receiver/UPSTREAM-NOTICE.md.

This receiver is a GPLv3 derivative. Original Apple ALAC/PhairPlay/other third-party terms remain attached to their source.

- Added a receiver module with its own application ID, API 29 target, ARMv7 APK, fixed NDK r23c and CMake; no Cast SDK/ads/billing/analytics.
- Connected the existing H.264 MediaCodec/SurfaceView and AAC-ELD/AAC-LC/ALAC AudioTrack paths; audio on by default, conservative 1080p30 hint.
- Modified RTSP startup so discovery follows a successful bind; added name propagation and actual registered name in the UI.
- Modified video configuration parsing and codec release; 0.2.1 normalizes Annex-B parameter sets, removes SPS emulation prevention for parsing and uses plain codec configuration.
- 0.2.1 preserves the only startup IDR and its reference frames with bounded TCP backpressure, retries codec input without dropping, and terminates prolonged stalls explicitly.
- Added separate RX/codec-input/output/render-submit/Surface callback diagnostics and previous-session counters; Surface availability is volatile and validated.
- Modified audio parameter validation, PCM partial writes, native bounds/input padding, RTP socket fallback and PCM counters.
- Rejects unimplemented type 103 instead of accepting and dropping audio. Protected-content/DRM bypass is not added.
- Added Chinese controls, local bounded diagnostic logs, manual document export, AAC and native ALAC self-tests with exact PCM hash.
- 0.3.0 adds native TV home/settings styling and in-window D-pad/touch controls for persisted resolution, five aspect modes, local gain/mute, debug visibility, collapse and disconnect.
- 0.3.0 makes next-session /info sizing live without restarting the current mirror; old high-resolution preferences migrate. Local gain is multiplied by sender gain and applied only by the playback thread.
- 0.3.0 converts validated AVCC in the reader-owned decrypted buffer, reuses video output info, limits normal logging and stops hidden UI polling.
- 0.3.0 replaces the fixed 96-packet audio queue with a packet-duration budget; adds queue-time/drop diagnostics. TV screen takes focus when shown; overlay subscriptions cancel on unbind.
- Added real API29 x86_64 UI instrumentation, screenshots and source-fingerprint evidence for 1080p, large text and 720p. This is not a target ARMv7/Mac playback test.
- Serialized service commands, reset stream counters after session teardown, kept the screen awake while displaying media.
- Modified RTSP header handling/blank-line parsing and provider-independent RSA test key extraction.
- Ends silent mirror sessions after 15 seconds without control traffic, closes the control socket after full mirror TEARDOWN, and keeps mDNS registered between sessions.
- Updated inherited stale tests for serialized mDNS callbacks and the new default name; added framing, parameter, PCM, avcC and real host TCP regression tests.

Full file-level classification and hashes: reports/receiver/source-provenance.json. Decoder core source under src/main/cpp/alac remains unchanged; the JNI bridge is modified.

## Added or modified files

- `receiver/src/androidTest/kotlin/dev/imirror/receiver/LivingRoomUiTest.kt` — added
- `receiver/src/main/AndroidManifest.xml` — modified
- `receiver/src/main/assets/audio-self-test/manifest.json` — added
- `receiver/src/main/assets/audio-self-test/tone-aac.m4a` — added
- `receiver/src/main/assets/audio-self-test/tone-alac.packets` — added
- `receiver/src/main/assets/NDK-NOTICE.txt` — added
- `receiver/src/main/assets/OPEN_SOURCE_NOTICES.txt` — added
- `receiver/src/main/cpp/alac_jni.cpp` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/AirPlayReceiver.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/AudioSelfTest.kt` — added
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/handshake/AlacDecoder.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/handshake/AudioLatencyBudget.kt` — added
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/handshake/AudioParameters.kt` — added
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/handshake/AudioStreamServer.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/handshake/AvcConfiguration.kt` — added
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/handshake/InfoResponder.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/handshake/MirrorCrypto.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/handshake/MirrorStreamServer.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/handshake/RaopRsa.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/PcmWriter.kt` — added
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/PlaybackGain.kt` — added
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/RtspHandler.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/RtspRequestReader.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/StreamStats.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/airplay/VideoDecoder.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/DiagnosticsActivity.kt` — added
- `receiver/src/main/kotlin/dev/imirror/receiver/MainActivity.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/MirrorApp.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/service/MirrorService.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/settings/AppSettings.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/settings/SettingsRepository.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/ui/HomeFragment.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/ui/NowPlayingScreen.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/ui/PinScreen.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/ui/PresentationDialogs.kt` — added
- `receiver/src/main/kotlin/dev/imirror/receiver/ui/SettingsFragment.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/ui/StreamControls.kt` — added
- `receiver/src/main/kotlin/dev/imirror/receiver/ui/StreamingScreen.kt` — modified
- `receiver/src/main/kotlin/dev/imirror/receiver/ui/VideoViewport.kt` — added
- `receiver/src/main/kotlin/dev/imirror/receiver/util/LocalDiagnostics.kt` — added
- `receiver/src/main/res/drawable/btn_control_selector.xml` — modified
- `receiver/src/main/res/drawable/btn_destructive_selector.xml` — added
- `receiver/src/main/res/drawable/category_item_selector.xml` — added
- `receiver/src/main/res/drawable/cinema_icon_badge.xml` — added
- `receiver/src/main/res/drawable/focus_ring_selector.xml` — modified
- `receiver/src/main/res/drawable/ic_airplay.xml` — modified
- `receiver/src/main/res/drawable/ic_chevron_right.xml` — modified
- `receiver/src/main/res/drawable/ic_launcher_background.xml` — added
- `receiver/src/main/res/drawable/ic_launcher_foreground.xml` — added
- `receiver/src/main/res/drawable/ic_notification.xml` — modified
- `receiver/src/main/res/drawable/nav_item_selector.xml` — modified
- `receiver/src/main/res/drawable/room_background.xml` — added
- `receiver/src/main/res/drawable/room_badge.xml` — added
- `receiver/src/main/res/drawable/room_card.xml` — added
- `receiver/src/main/res/drawable/room_hero.xml` — added
- `receiver/src/main/res/drawable/room_pill_container.xml` — added
- `receiver/src/main/res/drawable/room_sheet.xml` — added
- `receiver/src/main/res/drawable-nodpi/tv_airplay_banner.png` — added
- `receiver/src/main/res/layout/activity_main.xml` — modified
- `receiver/src/main/res/layout/fragment_home.xml` — modified
- `receiver/src/main/res/layout/fragment_settings.xml` — modified
- `receiver/src/main/res/layout/settings_section_header.xml` — modified
- `receiver/src/main/res/layout/settings_toggle_row.xml` — modified
- `receiver/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` — added
- `receiver/src/main/res/mipmap-anydpi-v26/ic_launcher_round.xml` — added
- `receiver/src/main/res/mipmap-*/ic_launcher.png` — modified
- `receiver/src/main/res/mipmap-*/ic_launcher_round.png` — added
- `receiver/src/main/res/values/colors.xml` — modified
- `receiver/src/main/res/values/diagnostics.xml` — added
- `receiver/src/main/res/values/room_strings.xml` — added
- `receiver/src/main/res/values/room_styles.xml` — added
- `receiver/src/main/res/values/strings.xml` — modified
- `receiver/src/main/res/values/themes.xml` — modified
- `receiver/src/main/res/values-de/strings.xml` — modified
- `receiver/src/main/res/values-fr/strings.xml` — modified
- `receiver/src/main/res/values-zh/strings.xml` — added
- `receiver/src/test/kotlin/dev/imirror/receiver/airplay/handshake/AudioParametersTest.kt` — added
- `receiver/src/test/kotlin/dev/imirror/receiver/airplay/handshake/AvcConfigurationTest.kt` — added
- `receiver/src/test/kotlin/dev/imirror/receiver/airplay/handshake/MirrorAvccRegressionTest.kt` — added
- `receiver/src/test/kotlin/dev/imirror/receiver/airplay/handshake/MirrorStartupRegressionTest.kt` — added
- `receiver/src/test/kotlin/dev/imirror/receiver/airplay/MdnsServiceTest.kt` — modified
- `receiver/src/test/kotlin/dev/imirror/receiver/airplay/PcmWriterTest.kt` — added
- `receiver/src/test/kotlin/dev/imirror/receiver/airplay/ReceiverSocketTest.kt` — added
- `receiver/src/test/kotlin/dev/imirror/receiver/airplay/RtspFramingRegressionTest.kt` — added
- `receiver/src/test/kotlin/dev/imirror/receiver/airplay/VideoDecoderSpsTest.kt` — modified
- `receiver/src/test/kotlin/dev/imirror/receiver/airplay/VideoOutputDiagnosticsTest.kt` — added
- `receiver/src/test/kotlin/dev/imirror/receiver/settings/AppSettingsTest.kt` — modified
- `receiver/src/test/kotlin/dev/imirror/receiver/settings/PresentationSettingsTest.kt` — added
- `receiver/src/test/resources/probe-sps.txt` — added
