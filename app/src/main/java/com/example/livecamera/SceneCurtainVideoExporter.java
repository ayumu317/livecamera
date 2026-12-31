package com.example.livecamera;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import android.net.Uri;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.Surface;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Pure Android native {@link MediaCodec} + {@link MediaMuxer} animated curtain-reveal MP4 exporter.
 * Renders a smooth 4-second 30fps pilgrimage before/after showcase video with preserved alignment,
 * sync score badge, 5-color cinema palette bar, and animated "巡礼済" seal — zero FFmpeg dependency.
 */
public final class SceneCurtainVideoExporter {

    public static final int DEFAULT_VIDEO_WIDTH = 1080;
    public static final int DEFAULT_VIDEO_HEIGHT = 1080;
    public static final int FALLBACK_VIDEO_WIDTH = 720;
    public static final int FALLBACK_VIDEO_HEIGHT = 720;
    public static final int VIDEO_FPS = 30;
    public static final int DEFAULT_TOTAL_FRAMES = 120; // 4.0s at 30fps
    public static final int DEFAULT_BIT_RATE = 6_000_000;
    public static final int FALLBACK_BIT_RATE = 3_000_000;

    private static final String VIDEO_MIME = "video/avc";
    private static final long DRAIN_TIMEOUT_US = 10_000L;

    public interface ProgressListener {
        void onProgress(int percent, @NonNull String stageLabel);
    }

    public static final class TimelineFrameState {
        public final int frameIndex;
        public final int totalFrames;
        public final float progress;
        public final float curtainFraction;
        public final float stampAlpha;
        public final float stampScale;
        @NonNull
        public final String phaseLabel;

        public TimelineFrameState(
                int frameIndex,
                int totalFrames,
                float progress,
                float curtainFraction,
                float stampAlpha,
                float stampScale,
                @NonNull String phaseLabel
        ) {
            this.frameIndex = frameIndex;
            this.totalFrames = totalFrames;
            this.progress = progress;
            this.curtainFraction = curtainFraction;
            this.stampAlpha = stampAlpha;
            this.stampScale = stampScale;
            this.phaseLabel = phaseLabel;
        }
    }

    public static final class VideoExportRequest {
        @NonNull
        public final Bitmap animeBitmap;
        @NonNull
        public final Bitmap realBitmap;
        public final float realScale;
        public final float realOffsetXFraction;
        public final float realOffsetYFraction;
        @Nullable
        public final String animeTitle;
        @Nullable
        public final String spotSubtitle;
        @Nullable
        public final String sourceAttribution;
        public final int syncScorePercent;
        @Nullable
        public final String syncGradeLabel;
        @Nullable
        public final int[] paletteColors;
        public final long timestampMs;

        public VideoExportRequest(
                @NonNull Bitmap animeBitmap,
                @NonNull Bitmap realBitmap,
                float realScale,
                float realOffsetXFraction,
                float realOffsetYFraction,
                @Nullable String animeTitle,
                @Nullable String spotSubtitle,
                @Nullable String sourceAttribution,
                int syncScorePercent,
                @Nullable String syncGradeLabel,
                @Nullable int[] paletteColors,
                long timestampMs
        ) {
            this.animeBitmap = animeBitmap;
            this.realBitmap = realBitmap;
            this.realScale = realScale;
            this.realOffsetXFraction = realOffsetXFraction;
            this.realOffsetYFraction = realOffsetYFraction;
            this.animeTitle = animeTitle;
            this.spotSubtitle = spotSubtitle;
            this.sourceAttribution = sourceAttribution;
            this.syncScorePercent = Math.max(0, Math.min(99, syncScorePercent));
            this.syncGradeLabel = syncGradeLabel;
            this.paletteColors = paletteColors;
            this.timestampMs = timestampMs > 0L ? timestampMs : System.currentTimeMillis();
        }
    }

    private SceneCurtainVideoExporter() {
    }

    /**
     * Pure-Java deterministic timeline curve for the 4-second curtain reveal animation:
     * 0.00-0.14: Hold anime frame
     * 0.14-0.52: Smooth curtain sweep from anime -> real photo
     * 0.52-0.70: Hold real photo + animated "巡礼済" seal pop-in
     * 0.70-0.88: Gentle pullback to 50/50 split showcase
     * 0.88-1.00: Final hold on split showcase
     */
    @NonNull
    public static TimelineFrameState evaluateTimeline(int frameIndex, int totalFrames) {
        int safeTotal = Math.max(2, totalFrames);
        int clampedFrame = Math.max(0, Math.min(safeTotal - 1, frameIndex));
        float t = (float) clampedFrame / (float) (safeTotal - 1);

        if (t < 0.14f) {
            return new TimelineFrameState(clampedFrame, safeTotal, t, 1.0f, 0f, 1.18f, "原片定格");
        }
        if (t < 0.52f) {
            float u = (t - 0.14f) / 0.38f;
            float curtain = 1.0f - smoothStep(u);
            return new TimelineFrameState(clampedFrame, safeTotal, t, curtain, 0f, 1.18f, "拉帘穿梭");
        }
        if (t < 0.70f) {
            float u = (t - 0.52f) / 0.18f;
            float alpha = clampUnit(u * 1.45f);
            float scale = 1.18f - 0.18f * easeOutBack(u);
            return new TimelineFrameState(clampedFrame, safeTotal, t, 0.0f, alpha, scale, "实拍定格");
        }
        if (t < 0.88f) {
            float u = (t - 0.70f) / 0.18f;
            float curtain = 0.50f * smoothStep(u);
            return new TimelineFrameState(clampedFrame, safeTotal, t, curtain, 1.0f, 1.0f, "双景同框");
        }
        return new TimelineFrameState(clampedFrame, safeTotal, t, 0.50f, 1.0f, 1.0f, "双景同框");
    }

    public static long computePresentationTimeUs(int frameIndex, int fps) {
        int safeFps = Math.max(1, fps);
        int safeFrame = Math.max(0, frameIndex);
        return (safeFrame * 1_000_000L) / safeFps;
    }

    @NonNull
    public static File exportCurtainMp4(
            @NonNull Context context,
            @NonNull VideoExportRequest request,
            @Nullable ProgressListener progressListener
    ) throws IOException {
        return exportCurtainMp4(context, request, DEFAULT_TOTAL_FRAMES, progressListener);
    }

    @NonNull
    public static File exportCurtainMp4(
            @NonNull Context context,
            @NonNull VideoExportRequest request,
            int totalFrames,
            @Nullable ProgressListener progressListener
    ) throws IOException {
        int safeTotalFrames = Math.max(12, Math.min(240, totalFrames));
        File exportDir = new File(context.getCacheDir(), "exports");
        if (!exportDir.exists() && !exportDir.mkdirs()) {
            throw new IOException("Unable to create video export directory");
        }
        File outFile = new File(exportDir, "pilgrim_curtain_" + System.currentTimeMillis() + ".mp4");
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(context);

        try {
            encodeWithSize(
                    outFile,
                    DEFAULT_VIDEO_WIDTH,
                    DEFAULT_VIDEO_HEIGHT,
                    DEFAULT_BIT_RATE,
                    safeTotalFrames,
                    palette,
                    request,
                    progressListener
            );
            return outFile;
        } catch (Exception primaryFailure) {
            if (outFile.exists()) {
                outFile.delete();
            }
            try {
                encodeWithSize(
                        outFile,
                        FALLBACK_VIDEO_WIDTH,
                        FALLBACK_VIDEO_HEIGHT,
                        FALLBACK_BIT_RATE,
                        safeTotalFrames,
                        palette,
                        request,
                        progressListener
                );
                return outFile;
            } catch (Exception fallbackFailure) {
                if (outFile.exists()) {
                    outFile.delete();
                }
                IOException wrapped = new IOException(
                        "Failed to encode curtain reveal MP4: " + fallbackFailure.getMessage(),
                        fallbackFailure
                );
                wrapped.addSuppressed(primaryFailure);
                throw wrapped;
            }
        }
    }

    private static void encodeWithSize(
            @NonNull File outFile,
            int width,
            int height,
            int bitRate,
            int totalFrames,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull VideoExportRequest request,
            @Nullable ProgressListener progressListener
    ) throws IOException {
        MediaCodec encoder = null;
        MediaMuxer muxer = null;
        Surface inputSurface = null;
        boolean muxerStarted = false;
        int videoTrackIndex = -1;

        Bitmap workingAnime = downscaleForVideo(request.animeBitmap, width);
        Bitmap workingReal = downscaleForVideo(request.realBitmap, width);
        VideoExportRequest scaledRequest = new VideoExportRequest(
                workingAnime,
                workingReal,
                request.realScale,
                request.realOffsetXFraction,
                request.realOffsetYFraction,
                request.animeTitle,
                request.spotSubtitle,
                request.sourceAttribution,
                request.syncScorePercent,
                request.syncGradeLabel,
                request.paletteColors,
                request.timestampMs
        );

        try {
            MediaFormat format = MediaFormat.createVideoFormat(VIDEO_MIME, width, height);
            format.setInteger(MediaFormat.KEY_COLOR_FORMAT,
                    MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface);
            format.setInteger(MediaFormat.KEY_BIT_RATE, bitRate);
            format.setInteger(MediaFormat.KEY_FRAME_RATE, VIDEO_FPS);
            format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1);

            encoder = MediaCodec.createEncoderByType(VIDEO_MIME);
            encoder.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            inputSurface = encoder.createInputSurface();
            encoder.start();

            muxer = new MediaMuxer(outFile.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            MediaCodec.BufferInfo bufferInfo = new MediaCodec.BufferInfo();
            int[] encodedFrameCounter = {0};

            for (int frameIndex = 0; frameIndex < totalFrames; frameIndex++) {
                TimelineFrameState state = evaluateTimeline(frameIndex, totalFrames);
                Canvas surfaceCanvas = inputSurface.lockCanvas(null);
                try {
                    renderFrameToCanvas(surfaceCanvas, width, height, palette, scaledRequest, state);
                } finally {
                    inputSurface.unlockCanvasAndPost(surfaceCanvas);
                }

                int[] drainState = drainEncoder(
                        encoder,
                        muxer,
                        bufferInfo,
                        false,
                        videoTrackIndex,
                        muxerStarted,
                        encodedFrameCounter
                );
                videoTrackIndex = drainState[0];
                muxerStarted = drainState[1] == 1;

                if (progressListener != null && (frameIndex % 4 == 0 || frameIndex == totalFrames - 1)) {
                    int pct = Math.min(95, Math.round(((frameIndex + 1f) / totalFrames) * 95f));
                    progressListener.onProgress(pct, state.phaseLabel);
                }
            }

            encoder.signalEndOfInputStream();
            int[] finalDrain = drainEncoder(
                    encoder,
                    muxer,
                    bufferInfo,
                    true,
                    videoTrackIndex,
                    muxerStarted,
                    encodedFrameCounter
            );
            muxerStarted = finalDrain[1] == 1;

            if (!muxerStarted || encodedFrameCounter[0] <= 0) {
                throw new IOException("No video frames written to MP4 muxer");
            }
            if (progressListener != null) {
                progressListener.onProgress(100, "封装完成");
            }
        } finally {
            if (encoder != null) {
                try {
                    encoder.stop();
                } catch (RuntimeException ignored) {
                }
                try {
                    encoder.release();
                } catch (RuntimeException ignored) {
                }
            }
            if (inputSurface != null) {
                try {
                    inputSurface.release();
                } catch (RuntimeException ignored) {
                }
            }
            if (muxer != null) {
                if (muxerStarted) {
                    try {
                        muxer.stop();
                    } catch (RuntimeException ignored) {
                    }
                }
                try {
                    muxer.release();
                } catch (RuntimeException ignored) {
                }
            }
            if (workingAnime != request.animeBitmap && !workingAnime.isRecycled()) {
                workingAnime.recycle();
            }
            if (workingReal != request.realBitmap && !workingReal.isRecycled()) {
                workingReal.recycle();
            }
        }

        if (!outFile.exists() || outFile.length() <= 1024L) {
            throw new IOException("Encoded MP4 file is empty or too small");
        }
    }

    private static int[] drainEncoder(
            @NonNull MediaCodec encoder,
            @NonNull MediaMuxer muxer,
            @NonNull MediaCodec.BufferInfo bufferInfo,
            boolean endOfStream,
            int videoTrackIndex,
            boolean muxerStarted,
            @NonNull int[] encodedFrameCounter
    ) throws IOException {
        int spinLimit = endOfStream ? 240 : 12;
        for (int spin = 0; spin < spinLimit; spin++) {
            int outputIndex = encoder.dequeueOutputBuffer(bufferInfo, DRAIN_TIMEOUT_US);
            if (outputIndex == MediaCodec.INFO_TRY_AGAIN_LATER) {
                if (!endOfStream) {
                    break;
                }
            } else if (outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                if (muxerStarted) {
                    throw new IOException("Unexpected MediaCodec output format change");
                }
                MediaFormat newFormat = encoder.getOutputFormat();
                videoTrackIndex = muxer.addTrack(newFormat);
                muxer.start();
                muxerStarted = true;
            } else if (outputIndex >= 0) {
                ByteBuffer encodedData = encoder.getOutputBuffer(outputIndex);
                if (encodedData != null) {
                    if ((bufferInfo.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        bufferInfo.size = 0;
                    }
                    if (bufferInfo.size > 0 && muxerStarted && videoTrackIndex >= 0) {
                        encodedData.position(bufferInfo.offset);
                        encodedData.limit(bufferInfo.offset + bufferInfo.size);
                        // Force clean monotonic PTS pacing at exact 30fps regardless of wall-clock jitter.
                        bufferInfo.presentationTimeUs = computePresentationTimeUs(
                                encodedFrameCounter[0], VIDEO_FPS);
                        encodedFrameCounter[0]++;
                        muxer.writeSampleData(videoTrackIndex, encodedData, bufferInfo);
                    }
                }
                encoder.releaseOutputBuffer(outputIndex, false);
                if ((bufferInfo.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                    break;
                }
            }
        }
        return new int[] {videoTrackIndex, muxerStarted ? 1 : 0};
    }

    /**
     * Renders one deterministic video frame onto the provided Canvas (used by MediaCodec and tests).
     */
    public static void renderFrameToCanvas(
            @NonNull Canvas canvas,
            int width,
            int height,
            @NonNull AppThemeStyler.Palette palette,
            @NonNull VideoExportRequest request,
            @NonNull TimelineFrameState state
    ) {
        float s = width / 1080f;

        // 1. Luminous sky or starry night backdrop
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int bgStart = palette.isDark ? Color.parseColor("#0B1022") : palette.softPrimaryBg;
        int bgMid = palette.isDark ? Color.parseColor("#111932") : palette.surfaceElevated;
        int bgEnd = palette.isDark
                ? Color.parseColor("#182242")
                : blendColors(palette.softPrimaryBg, palette.secondaryAccent, 0.16f);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, width, height,
                new int[] {bgStart, bgMid, bgEnd},
                new float[] {0f, 0.55f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, width, height, bgPaint);

        // 2. Main souvenir card frame
        float outerMargin = 34f * s;
        RectF cardRect = new RectF(outerMargin, outerMargin, width - outerMargin, height - outerMargin);
        Paint cardPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardPaint.setColor(palette.surface);
        canvas.drawRoundRect(cardRect, 34f * s, 34f * s, cardPaint);

        Paint cardStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardStroke.setStyle(Paint.Style.STROKE);
        cardStroke.setStrokeWidth(2f * s);
        cardStroke.setColor(palette.stroke);
        canvas.drawRoundRect(cardRect, 34f * s, 34f * s, cardStroke);

        float pad = 34f * s;
        float contentLeft = cardRect.left + pad;
        float contentRight = cardRect.right - pad;
        float headerTop = cardRect.top + 28f * s;

        // 3. Top-right sync score pill
        float rightEdgeForTitle = contentRight;
        if (request.syncScorePercent > 0) {
            String grade = (request.syncGradeLabel != null && !request.syncGradeLabel.trim().isEmpty())
                    ? request.syncGradeLabel.trim()
                    : SceneCompositionAnalyzer.classifyTier(request.syncScorePercent).label;
            String badgeLabel = "同步率 " + request.syncScorePercent + "% · " + grade;
            Paint pillText = new Paint(Paint.ANTI_ALIAS_FLAG);
            pillText.setTextSize(22f * s);
            pillText.setFakeBoldText(true);
            boolean highMatch = request.syncScorePercent >= 72;
            int pillBgColor = highMatch
                    ? (palette.isDark ? Color.parseColor("#183C33") : Color.parseColor("#E3F9F3"))
                    : palette.softPrimaryBg;
            int pillFgColor = highMatch
                    ? (palette.isDark ? Color.parseColor("#6EE7B7") : Color.parseColor("#0F7B58"))
                    : palette.primary;
            pillText.setColor(pillFgColor);

            float pillW = pillText.measureText(badgeLabel) + 34f * s;
            float pillH = 46f * s;
            RectF pillRect = new RectF(contentRight - pillW, headerTop + 6f * s, contentRight, headerTop + 6f * s + pillH);
            Paint pillBg = new Paint(Paint.ANTI_ALIAS_FLAG);
            pillBg.setColor(pillBgColor);
            canvas.drawRoundRect(pillRect, pillH * 0.5f, pillH * 0.5f, pillBg);

            Paint.FontMetrics fm = pillText.getFontMetrics();
            float baseline = pillRect.centerY() - (fm.ascent + fm.descent) * 0.5f;
            canvas.drawText(badgeLabel, pillRect.left + 17f * s, baseline, pillText);
            rightEdgeForTitle = pillRect.left - 18f * s;
        }

        // 4. Top-left work title & spot subtitle
        float maxTitleW = Math.max(180f * s, rightEdgeForTitle - contentLeft);
        TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(palette.textPrimary);
        titlePaint.setTextSize(34f * s);
        titlePaint.setFakeBoldText(true);
        String cleanTitle = SceneCompareExportHelper.sanitizeDisplayTitle(request.animeTitle);
        CharSequence ellipsizedTitle = TextUtils.ellipsize(
                cleanTitle, titlePaint, maxTitleW, TextUtils.TruncateAt.END);
        Paint.FontMetrics titleFm = titlePaint.getFontMetrics();
        canvas.drawText(
                ellipsizedTitle, 0, ellipsizedTitle.length(),
                contentLeft, headerTop - titleFm.ascent, titlePaint
        );

        String sub = request.spotSubtitle != null ? request.spotSubtitle.trim() : "";
        if (!sub.isEmpty()) {
            TextPaint subPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
            subPaint.setColor(palette.textSecondary);
            subPaint.setTextSize(22f * s);
            CharSequence ellipsizedSub = TextUtils.ellipsize(
                    sub, subPaint, maxTitleW, TextUtils.TruncateAt.END);
            Paint.FontMetrics subFm = subPaint.getFontMetrics();
            canvas.drawText(
                    ellipsizedSub, 0, ellipsizedSub.length(),
                    contentLeft, headerTop + 48f * s - subFm.ascent, subPaint
            );
        }

        // 5. Main animated curtain comparison stage
        float stageTop = headerTop + 98f * s;
        float footerReserve = 128f * s;
        float stageBottom = cardRect.bottom - footerReserve;
        RectF stageRect = new RectF(contentLeft, stageTop, contentRight, stageBottom);

        Path clipPath = new Path();
        clipPath.addRoundRect(stageRect, 24f * s, 24f * s, Path.Direction.CW);
        canvas.save();
        canvas.clipPath(clipPath);
        Paint stageBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        stageBg.setColor(Color.parseColor("#0F1426"));
        canvas.drawRect(stageRect, stageBg);

        SceneCompareView.renderCompositeToRect(
                canvas,
                stageRect,
                request.animeBitmap,
                request.realBitmap,
                SceneCompareView.MODE_CURTAIN,
                state.curtainFraction,
                0.5f,
                request.realScale,
                request.realOffsetXFraction,
                request.realOffsetYFraction,
                true,
                "动画原片",
                "实拍巡礼"
        );

        // Animated red/sakura Japanese pilgrimage seal in bottom-right of stage
        if (state.stampAlpha > 0.02f) {
            drawPilgrimageSeal(
                    canvas,
                    stageRect.right - 92f * s,
                    stageRect.bottom - 88f * s,
                    58f * s,
                    state.stampAlpha,
                    state.stampScale,
                    palette.secondaryAccent
            );
        }
        canvas.restore();

        Paint stageStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stageStroke.setStyle(Paint.Style.STROKE);
        stageStroke.setStrokeWidth(2f * s);
        stageStroke.setColor(palette.stroke);
        canvas.drawRoundRect(stageRect, 24f * s, 24f * s, stageStroke);

        // 6. Footer: 5-color cinema palette strip on left, date + brand pill on right
        float footerCenterY = (stageBottom + cardRect.bottom) * 0.5f;
        int[] swatches = (request.paletteColors != null && request.paletteColors.length > 0)
                ? request.paletteColors
                : SceneCompositionAnalyzer.extractCinemaPaletteFromPixels(null, 5);
        float swatchW = 54f * s;
        float swatchH = 34f * s;
        float swatchGap = 10f * s;
        Paint swatchPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        Paint swatchBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        swatchBorder.setStyle(Paint.Style.STROKE);
        swatchBorder.setStrokeWidth(1.5f * s);
        swatchBorder.setColor(palette.stroke);
        for (int i = 0; i < Math.min(5, swatches.length); i++) {
            float sx = contentLeft + i * (swatchW + swatchGap);
            RectF sr = new RectF(sx, footerCenterY - swatchH * 0.5f, sx + swatchW, footerCenterY + swatchH * 0.5f);
            swatchPaint.setColor(swatches[i] | 0xFF000000);
            canvas.drawRoundRect(sr, 10f * s, 10f * s, swatchPaint);
            canvas.drawRoundRect(sr, 10f * s, 10f * s, swatchBorder);
        }

        // Right brand pill
        Paint brandText = new Paint(Paint.ANTI_ALIAS_FLAG);
        brandText.setColor(palette.primaryButtonFg);
        brandText.setTextSize(22f * s);
        brandText.setFakeBoldText(true);
        String brandLabel = SceneCompareExportHelper.FOOTER_BRAND_BADGE;
        float brandW = brandText.measureText(brandLabel) + 36f * s;
        float brandH = 44f * s;
        RectF brandRect = new RectF(
                contentRight - brandW,
                footerCenterY - brandH * 0.5f,
                contentRight,
                footerCenterY + brandH * 0.5f
        );
        Paint brandBg = new Paint(Paint.ANTI_ALIAS_FLAG);
        brandBg.setShader(new LinearGradient(
                brandRect.left, brandRect.top, brandRect.right, brandRect.bottom,
                palette.primaryButtonBg, palette.primary, Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(brandRect, brandH * 0.5f, brandH * 0.5f, brandBg);
        Paint.FontMetrics bFm = brandText.getFontMetrics();
        canvas.drawText(
                brandLabel,
                brandRect.left + 18f * s,
                brandRect.centerY() - (bFm.ascent + bFm.descent) * 0.5f,
                brandText
        );

        // Date beside brand pill
        String dateText = new SimpleDateFormat("yyyy.MM.dd", Locale.CHINA)
                .format(new Date(request.timestampMs));
        Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        datePaint.setColor(palette.textSecondary);
        datePaint.setTextSize(21f * s);
        datePaint.setTextAlign(Paint.Align.RIGHT);
        Paint.FontMetrics dFm = datePaint.getFontMetrics();
        canvas.drawText(
                dateText,
                brandRect.left - 18f * s,
                footerCenterY - (dFm.ascent + dFm.descent) * 0.5f,
                datePaint
        );
    }

    private static void drawPilgrimageSeal(
            @NonNull Canvas canvas,
            float cx,
            float cy,
            float radius,
            float alpha,
            float scale,
            int accentColor
    ) {
        int a = Math.max(0, Math.min(255, Math.round(alpha * 235f)));
        int sealRed = Color.argb(a, 224, 58, 92);
        int fillBg = Color.argb(Math.round(a * 0.72f), 15, 20, 38);

        canvas.save();
        canvas.translate(cx, cy);
        canvas.rotate(-12f);
        canvas.scale(scale, scale);

        Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        bg.setColor(fillBg);
        canvas.drawCircle(0f, 0f, radius, bg);

        Paint outerRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        outerRing.setStyle(Paint.Style.STROKE);
        outerRing.setStrokeWidth(radius * 0.085f);
        outerRing.setColor(sealRed);
        canvas.drawCircle(0f, 0f, radius * 0.92f, outerRing);

        Paint innerRing = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerRing.setStyle(Paint.Style.STROKE);
        innerRing.setStrokeWidth(radius * 0.035f);
        innerRing.setColor(Color.argb(a, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)));
        canvas.drawCircle(0f, 0f, radius * 0.76f, innerRing);

        Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        textPaint.setColor(Color.argb(a, 255, 232, 238));
        textPaint.setTextSize(radius * 0.44f);
        textPaint.setFakeBoldText(true);
        textPaint.setTextAlign(Paint.Align.CENTER);
        Paint.FontMetrics fm = textPaint.getFontMetrics();
        canvas.drawText("巡礼済", 0f, -(fm.ascent + fm.descent) * 0.5f, textPaint);

        canvas.restore();
    }

    @NonNull
    public static Uri saveVideoToGallery(
            @NonNull Context context,
            @NonNull File mp4File,
            @Nullable String titlePrefix
    ) throws IOException {
        return MediaStoreSaveHelper.saveMp4FileToSystemMovies(
                context,
                mp4File,
                "pilgrim_curtain_" + MediaStoreSaveHelper.sanitizeFileNamePrefix(titlePrefix)
        );
    }

    @NonNull
    public static Intent createShareVideoIntent(
            @NonNull Context context,
            @NonNull File mp4File,
            @Nullable String title
    ) {
        Uri fileUri = FileProvider.getUriForFile(
                context,
                context.getPackageName() + ".fileprovider",
                mp4File
        );
        String subject = SceneCompareExportHelper.sanitizeDisplayTitle(title) + " · 圣地巡礼拉帘视频";
        Intent shareIntent = new Intent(Intent.ACTION_SEND);
        shareIntent.setType("video/mp4");
        shareIntent.putExtra(Intent.EXTRA_STREAM, fileUri);
        shareIntent.putExtra(Intent.EXTRA_SUBJECT, subject);
        shareIntent.setClipData(ClipData.newRawUri(subject, fileUri));
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return Intent.createChooser(shareIntent, "分享圣地巡礼拉帘视频");
    }

    @NonNull
    private static Bitmap downscaleForVideo(@NonNull Bitmap source, int maxSide) {
        int bw = source.getWidth();
        int bh = source.getHeight();
        int longest = Math.max(bw, bh);
        if (longest <= maxSide || bw <= 0 || bh <= 0) {
            return source;
        }
        float ratio = (float) maxSide / longest;
        int tw = Math.max(2, Math.round(bw * ratio));
        int th = Math.max(2, Math.round(bh * ratio));
        return Bitmap.createScaledBitmap(source, tw, th, true);
    }

    private static float smoothStep(float x) {
        float t = clampUnit(x);
        return t * t * (3f - 2f * t);
    }

    private static float easeOutBack(float x) {
        float t = clampUnit(x);
        float c1 = 1.70158f;
        float c3 = c1 + 1f;
        float d = t - 1f;
        return 1f + c3 * d * d * d + c1 * d * d;
    }

    private static float clampUnit(float v) {
        if (Float.isNaN(v) || Float.isInfinite(v)) {
            return 0f;
        }
        return Math.max(0f, Math.min(1f, v));
    }

    private static int blendColors(int baseColor, int tintColor, float ratio) {
        float clamped = clampUnit(ratio);
        float inv = 1f - clamped;
        int r = Math.round(Color.red(baseColor) * inv + Color.red(tintColor) * clamped);
        int g = Math.round(Color.green(baseColor) * inv + Color.green(tintColor) * clamped);
        int b = Math.round(Color.blue(baseColor) * inv + Color.blue(tintColor) * clamped);
        return Color.rgb(r, g, b);
    }
}
