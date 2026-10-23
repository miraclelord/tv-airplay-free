// SPDX-License-Identifier: GPL-3.0-only
package org.tvairplayfree.deviceprobe;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.os.SystemClock;
import android.view.Surface;
import java.nio.ByteBuffer;
import java.util.Map;

/** Synchronous API 16+ media path. No mediandk, callbacks, or API 21 buffer accessors. */
public final class DecodeRunner {
    public static final String[] ASSETS = {"480p-baseline.mp4", "720p-main.mp4", "1080p-high.mp4"};
    private volatile boolean cancelled;
    public void cancel() { cancelled = true; }
    public boolean isCancelled() { return cancelled; }

    @SuppressWarnings("deprecation")
    public Map<String, Object> run(Context context, Surface surface, String asset, String requestedCodec) {
        Map<String, Object> result = Report.map();
        result.put("asset", asset);
        result.put("requestedDecoder", requestedCodec == null ? "SYSTEM_DEFAULT" : requestedCodec);
        result.put("automaticStatus", Report.UNKNOWN);
        result.put("visualObservation", Report.UNKNOWN);
        result.put("meaning", "Local H.264 sample only; no AirPlay or hardware-acceleration proof");
        long start = SystemClock.elapsedRealtime();
        MediaCodec codec = null;
        MediaExtractor extractor = null;
        AssetFileDescriptor file = null;
        boolean started = false;
        int inputSamples = 0;
        int outputFrames = 0;
        boolean outputEos = false;
        try {
            if (cancelled) { result.put("reason", "CANCELLED_BEFORE_START"); return result; }
            if (surface == null || !surface.isValid()) { throw new IllegalStateException("Surface unavailable"); }
            file = context.getAssets().openFd(asset);
            extractor = new MediaExtractor();
            extractor.setDataSource(file.getFileDescriptor(), file.getStartOffset(), file.getLength());
            MediaFormat format = null;
            for (int i = 0; i < extractor.getTrackCount(); i++) {
                MediaFormat candidate = extractor.getTrackFormat(i);
                if ("video/avc".equals(candidate.getString(MediaFormat.KEY_MIME))) {
                    format = candidate;
                    extractor.selectTrack(i);
                    break;
                }
            }
            if (format == null) { throw new IllegalArgumentException("No H.264 track"); }
            result.put("width", format.getInteger(MediaFormat.KEY_WIDTH));
            result.put("height", format.getInteger(MediaFormat.KEY_HEIGHT));
            result.put("inputFormat", format.toString());
            codec = requestedCodec == null ? MediaCodec.createDecoderByType("video/avc") : MediaCodec.createByCodecName(requestedCodec);
            result.put("decoder", codec.getName());
            result.put("hardwareAcceleration", Report.UNKNOWN);
            codec.configure(format, surface, null, 0);
            codec.start();
            started = true;
            ByteBuffer[] inputBuffers = codec.getInputBuffers();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            boolean inputEos = false;
            long firstPts = -1;
            long playbackStart = SystemClock.elapsedRealtime();
            while (!cancelled && !outputEos) {
                if (SystemClock.elapsedRealtime() - start > 15000) { throw new IllegalStateException("Decode timeout (15 s)"); }
                if (!surface.isValid()) { throw new IllegalStateException("Surface destroyed"); }
                if (!inputEos) {
                    int index = codec.dequeueInputBuffer(10000);
                    if (index >= 0) {
                        ByteBuffer input = inputBuffers[index];
                        input.clear();
                        int size = extractor.readSampleData(input, 0);
                        if (size < 0) {
                            codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputEos = true;
                        } else {
                            codec.queueInputBuffer(index, 0, size, extractor.getSampleTime(), 0);
                            inputSamples++;
                            extractor.advance();
                        }
                    }
                }
                int index = codec.dequeueOutputBuffer(info, 10000);
                if (index >= 0) {
                    outputEos = (info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0;
                    boolean frame = (info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 && (!outputEos || info.size > 0);
                    if (frame) {
                        if (firstPts < 0) { firstPts = info.presentationTimeUs; playbackStart = SystemClock.elapsedRealtime(); }
                        long due = playbackStart + Math.max(0, (info.presentationTimeUs - firstPts) / 1000);
                        while (!cancelled && SystemClock.elapsedRealtime() < due
                                && SystemClock.elapsedRealtime() - start < 15000) { Thread.sleep(5); }
                        codec.releaseOutputBuffer(index, !cancelled && surface.isValid());
                        outputFrames++;
                    } else { codec.releaseOutputBuffer(index, false); }
                } else if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    result.put("outputFormat", codec.getOutputFormat().toString());
                }
                // INFO_OUTPUT_BUFFERS_CHANGED needs no buffer refresh for Surface output.
            }
            if (cancelled) { result.put("automaticStatus", Report.UNKNOWN); result.put("reason", "CANCELLED"); }
            else {
                boolean complete = outputEos && inputSamples > 0 && outputFrames == inputSamples;
                result.put("automaticStatus", complete ? Report.PASS : Report.FAIL);
                result.put("reason", complete ? "EOS_AND_ALL_SAMPLE_FRAMES_SUBMITTED_TO_SURFACE" : "INCOMPLETE_FRAME_OUTPUT");
            }
        } catch (Exception error) {
            result.put("automaticStatus", cancelled ? Report.UNKNOWN : Report.FAIL);
            result.put("error", error.getClass().getName() + ": " + error.getMessage());
        } finally {
            if (codec != null) {
                if (started) {
                    try { codec.stop(); } catch (Exception error) { result.put("stopError", error.toString()); }
                }
                try { codec.release(); } catch (Exception error) { result.put("releaseError", error.toString()); }
            }
            if (extractor != null) { try { extractor.release(); } catch (Exception error) { result.put("extractorReleaseError", error.toString()); } }
            if (file != null) { try { file.close(); } catch (Exception error) { result.put("assetCloseError", error.toString()); } }
            result.put("inputSamples", inputSamples);
            result.put("outputFrames", outputFrames);
            result.put("outputEos", outputEos);
            result.put("elapsedMs", SystemClock.elapsedRealtime() - start);
        }
        return result;
    }
}
