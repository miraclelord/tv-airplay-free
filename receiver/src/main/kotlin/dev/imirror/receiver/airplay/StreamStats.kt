package dev.imirror.receiver.airplay

/**
 * StreamStats — live counters for the optional on-screen debug overlay (Settings → "Debug overlay").
 *
 * The mirror video server ([dev.imirror.receiver.airplay.handshake.MirrorStreamServer]) and audio server
 * ([dev.imirror.receiver.airplay.handshake.AudioStreamServer]) write these volatile fields as they run;
 * [dev.imirror.receiver.ui.StreamingScreen] polls [summary] a few times a second to render the HUD. Plain
 * volatile ints keep the hot path allocation-free — no flows or locks on the per-frame path.
 *
 * [overlayEnabled] is set from [dev.imirror.receiver.settings.AppSettings.showDebugOverlay] when the AirPlay
 * receiver starts, so the HUD appears for the next mirroring session after the toggle is flipped.
 */
object StreamStats {
    @Volatile var lastSession = ""
    /** Master switch, mirrored from the user setting; the overlay only draws when true. */
    @Volatile var overlayEnabled = false

    // ─── Video (MirrorStreamServer) ──────────────────────────────────────────
    @Volatile var videoRes = ""        // e.g. "1920x1080"
    @Volatile var videoFps = 0         // frames/sec over the last sample window
    @Volatile var videoQueue = 0       // current decode-queue depth
    @Volatile var videoDropPct = 0     // cumulative % of frames dropped under load

    // Actual decoded video dimensions (from the SPS, so portrait phone streams are portrait here).
    // StreamingScreen reads these to aspect-fit the Surface instead of stretching to 16:9.
    @Volatile var videoWidth = 0
    @Volatile var videoHeight = 0
    @Volatile var videoReceived = 0L
    @Volatile var videoMalformed = 0L
    @Volatile var videoKeyframes = 0L
    @Volatile var videoSkippedKeyframe = 0L
    @Volatile var videoInputBuffers = 0L
    @Volatile var videoInputDrops = 0L
    @Volatile var videoOutputBuffers = 0L
    @Volatile var videoRenderSubmitted = 0L
    @Volatile var videoFrameRendered = 0L
    @Volatile var videoDecoderName = "waiting"
    @Volatile var videoDecoderState = "waiting-config"
    @Volatile var videoSurfaceState = "waiting"
    @Volatile var videoLastError = ""

    // ─── Audio (AudioStreamServer) ───────────────────────────────────────────
    @Volatile var audioActive = false  // true while an audio stream is running
    @Volatile var audioQueue = 0       // current playback-queue depth
    @Volatile var audioDupPct = 0      // % of RTP packets that were redundant duplicates
    @Volatile var audioPcmBytes = 0L
    @Volatile var audioFormat = ""
    @Volatile var audioQueuedMs = 0
    @Volatile var audioQueueDrops = 0

    /** Clears per-stream counters (call when a mirror session ends). Keeps [overlayEnabled]. */
    fun resetStreams() {
        if (videoReceived > 0 || audioPcmBytes > 0) lastSession = summary()
        videoRes = ""; videoFps = 0; videoQueue = 0; videoDropPct = 0
        videoWidth = 0; videoHeight = 0
        videoReceived = 0; videoMalformed = 0; videoKeyframes = 0; videoSkippedKeyframe = 0
        videoInputBuffers = 0; videoInputDrops = 0; videoOutputBuffers = 0
        videoRenderSubmitted = 0; videoFrameRendered = 0
        videoDecoderName = "waiting"; videoDecoderState = "waiting-config"; videoLastError = ""
        audioActive = false; audioQueue = 0; audioDupPct = 0
        audioPcmBytes = 0; audioFormat = ""
        audioQueuedMs = 0; audioQueueDrops = 0
    }

    /** Human-readable multi-line HUD text. */
    fun summary(): String =
        "TV AirPlay Free ${dev.imirror.receiver.BuildConfig.VERSION_NAME}\n" +
        "VIDEO  ${videoRes.ifEmpty { "—" }}   RX ${videoFps} fps   q ${videoQueue}   drop ${videoDropPct}%\n" +
        "RX $videoReceived  bad $videoMalformed  IDR $videoKeyframes  waitIDR $videoSkippedKeyframe\n" +
        "IN $videoInputBuffers  OUT $videoOutputBuffers  RENDER $videoRenderSubmitted  SurfaceCB $videoFrameRendered  busy $videoInputDrops\n" +
        "$videoDecoderName · $videoDecoderState · Surface $videoSurfaceState\n" +
        (if (videoLastError.isEmpty()) "" else "ERROR ${videoLastError.take(160)}\n") +
        "AUDIO  " + (if (audioActive) "on $audioFormat   q ${audioQueuedMs}ms   skipped $audioQueueDrops   PCM $audioPcmBytes bytes" else "off")
}
