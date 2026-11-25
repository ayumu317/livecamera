package com.example.livecamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.net.Uri;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Renders a 1080x1440 anime-pilgrimage Polaroid souvenir postcard PNG for sharing or saving.
 */
public final class PilgrimPostcardGenerator {

    private PilgrimPostcardGenerator() {
    }

    @NonNull
    public static File generatePostcardPng(@NonNull Context context, @NonNull PilgrimRecord record) throws Exception {
        int width = 1080;
        int height = 1440;
        Bitmap out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);

        // 1. Luminous anime sky backdrop
        Paint bgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        bgPaint.setShader(new LinearGradient(
                0f, 0f, width, height,
                new int[] {
                        Color.parseColor("#E8EDFF"),
                        Color.parseColor("#FBEBF5"),
                        Color.parseColor("#E3F7F4")
                },
                new float[] {0f, 0.52f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRect(0f, 0f, width, height, bgPaint);

        // Decorative starlight sparkles in backdrop
        Paint starPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        starPaint.setColor(Color.parseColor("#885B6CFF"));
        drawFourPointStar(canvas, 110f, 92f, 24f, starPaint);
        starPaint.setColor(Color.parseColor("#88FF6B9D"));
        drawFourPointStar(canvas, 978f, 1340f, 28f, starPaint);
        starPaint.setColor(Color.parseColor("#8822D3EE"));
        drawFourPointStar(canvas, 965f, 110f, 18f, starPaint);

        // 2. Main Polaroid ticket card
        RectF cardRect = new RectF(64f, 72f, width - 64f, height - 88f);
        Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        shadowPaint.setColor(Color.WHITE);
        shadowPaint.setShadowLayer(34f, 0f, 16f, Color.parseColor("#2631437A"));
        canvas.drawRoundRect(cardRect, 48f, 48f, shadowPaint);

        Paint cardBorder = new Paint(Paint.ANTI_ALIAS_FLAG);
        cardBorder.setStyle(Paint.Style.STROKE);
        cardBorder.setStrokeWidth(3f);
        cardBorder.setColor(Color.parseColor("#DCE3FA"));
        canvas.drawRoundRect(cardRect, 48f, 48f, cardBorder);

        // 3. Top pill badge + timestamp
        RectF badgeRect = new RectF(108f, 114f, 520f, 166f);
        Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgePaint.setShader(new LinearGradient(
                badgeRect.left, badgeRect.top, badgeRect.right, badgeRect.bottom,
                Color.parseColor("#5B6CFF"), Color.parseColor("#EC4899"),
                Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(badgeRect, 26f, 26f, badgePaint);

        Paint badgeText = new Paint(Paint.ANTI_ALIAS_FLAG);
        badgeText.setColor(Color.WHITE);
        badgeText.setTextSize(26f);
        badgeText.setFakeBoldText(true);
        canvas.drawText("✦ LIVECAMERA · 巡礼纪念卡", 136f, 149f, badgeText);

        String dateStr = record.timestamp > 0
                ? new SimpleDateFormat("yyyy.MM.dd HH:mm", Locale.CHINA).format(new Date(record.timestamp))
                : "PILGRIMAGE LOG";
        Paint datePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        datePaint.setColor(Color.parseColor("#64708D"));
        datePaint.setTextSize(26f);
        datePaint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText(dateStr, width - 110f, 149f, datePaint);

        // 4. Rounded Polaroid photo window
        RectF photoRect = new RectF(108f, 198f, width - 108f, 808f);
        Path photoClip = new Path();
        photoClip.addRoundRect(photoRect, 34f, 34f, Path.Direction.CW);
        Bitmap photo = loadRecordBitmap(context, record.localImageUri);
        canvas.save();
        canvas.clipPath(photoClip);
        if (photo != null) {
            drawBitmapCenterCrop(canvas, photo, photoRect);
            photo.recycle();
        } else {
            Paint placeholder = new Paint(Paint.ANTI_ALIAS_FLAG);
            placeholder.setShader(new LinearGradient(
                    photoRect.left, photoRect.top, photoRect.right, photoRect.bottom,
                    Color.parseColor("#182140"), Color.parseColor("#2E2457"),
                    Shader.TileMode.CLAMP
            ));
            canvas.drawRect(photoRect, placeholder);
            Paint phText = new Paint(Paint.ANTI_ALIAS_FLAG);
            phText.setColor(Color.parseColor("#CBD5F5"));
            phText.setTextSize(34f);
            phText.setTextAlign(Paint.Align.CENTER);
            canvas.drawText("✦ ANIME PILGRIMAGE MEMORY ✦", photoRect.centerX(), photoRect.centerY(), phText);
        }
        canvas.restore();

        // 5. Dashed ticket tear line
        Paint dashPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        dashPaint.setStyle(Paint.Style.STROKE);
        dashPaint.setStrokeWidth(3f);
        dashPaint.setColor(Color.parseColor("#D4DDF8"));
        dashPaint.setPathEffect(new DashPathEffect(new float[] {14f, 12f}, 0f));
        canvas.drawLine(108f, 852f, width - 108f, 852f, dashPaint);

        // 6. Title, Location & Commentary
        String title = safeText(record.animeName, safeText(record.locationName, "圣地巡礼记录"));
        String location = safeText(record.locationName, "现实取景坐标");
        String desc = safeText(record.description, "在现实世界的坐标里，邂逅与故事重合的瞬间。");

        TextPaint titlePaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        titlePaint.setColor(Color.parseColor("#181D31"));
        titlePaint.setTextSize(46f);
        titlePaint.setFakeBoldText(true);
        StaticLayout titleLayout = StaticLayout.Builder
                .obtain(title, 0, title.length(), titlePaint, width - 220)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setMaxLines(2)
                .build();
        canvas.save();
        canvas.translate(108f, 886f);
        titleLayout.draw(canvas);
        canvas.restore();

        float locY = 886f + titleLayout.getHeight() + 34f;
        Paint locPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        locPaint.setColor(Color.parseColor("#5B6CFF"));
        locPaint.setTextSize(32f);
        locPaint.setFakeBoldText(true);
        canvas.drawText("📍 " + location, 108f, locY, locPaint);

        float descTop = locY + 34f;
        TextPaint descPaint = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        descPaint.setColor(Color.parseColor("#475569"));
        descPaint.setTextSize(28f);
        StaticLayout descLayout = StaticLayout.Builder
                .obtain(desc, 0, desc.length(), descPaint, width - 220)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(10f, 1.0f)
                .setMaxLines(4)
                .build();
        canvas.save();
        canvas.translate(108f, descTop);
        descLayout.draw(canvas);
        canvas.restore();

        // 7. Tilted Pilgrimage Certified Stamp (bottom-right)
        canvas.save();
        canvas.rotate(-10f, width - 240f, height - 185f);
        RectF stampRect = new RectF(width - 420f, height - 230f, width - 108f, height - 142f);
        Paint stampFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        stampFill.setColor(Color.parseColor("#FFF0F6"));
        canvas.drawRoundRect(stampRect, 22f, 22f, stampFill);
        Paint stampStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        stampStroke.setStyle(Paint.Style.STROKE);
        stampStroke.setStrokeWidth(4f);
        stampStroke.setColor(Color.parseColor("#EC4899"));
        canvas.drawRoundRect(stampRect, 22f, 22f, stampStroke);
        Paint stampText = new Paint(Paint.ANTI_ALIAS_FLAG);
        stampText.setColor(Color.parseColor("#DB2777"));
        stampText.setTextSize(26f);
        stampText.setFakeBoldText(true);
        stampText.setTextAlign(Paint.Align.CENTER);
        canvas.drawText("✦ 巡礼打卡认证 ✦", stampRect.centerX(), stampRect.centerY() + 9f, stampText);
        canvas.restore();

        // Footer watermark
        Paint footerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        footerPaint.setColor(Color.parseColor("#94A3B8"));
        footerPaint.setTextSize(22f);
        canvas.drawText("LIVE CAMERA · LBS SCENE MATCHER", 108f, height - 155f, footerPaint);

        File exportDir = new File(context.getCacheDir(), "exports");
        if (!exportDir.exists() && !exportDir.mkdirs()) {
            throw new IllegalStateException("Unable to create export directory");
        }
        File file = new File(exportDir, "pilgrim_card_" + System.currentTimeMillis() + ".png");
        try (FileOutputStream fos = new FileOutputStream(file)) {
            out.compress(Bitmap.CompressFormat.PNG, 96, fos);
        } finally {
            out.recycle();
        }
        return file;
    }

    @Nullable
    private static Bitmap loadRecordBitmap(@NonNull Context context, @Nullable String uriString) {
        if (uriString == null || uriString.trim().isEmpty()) {
            return null;
        }
        try (InputStream is = context.getContentResolver().openInputStream(Uri.parse(uriString.trim()))) {
            if (is == null) return null;
            return BitmapFactory.decodeStream(is);
        } catch (Exception ignored) {
            return null;
        }
    }

    private static void drawBitmapCenterCrop(Canvas canvas, Bitmap bmp, RectF dest) {
        float scale = Math.max(dest.width() / bmp.getWidth(), dest.height() / bmp.getHeight());
        float dx = dest.left + (dest.width() - bmp.getWidth() * scale) * 0.5f;
        float dy = dest.top + (dest.height() - bmp.getHeight() * scale) * 0.5f;
        Matrix m = new Matrix();
        m.setScale(scale, scale);
        m.postTranslate(dx, dy);
        canvas.drawBitmap(bmp, m, new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG));
    }

    private static void drawFourPointStar(Canvas canvas, float cx, float cy, float r, Paint paint) {
        float inner = r * 0.25f;
        Path p = new Path();
        p.moveTo(cx, cy - r);
        p.lineTo(cx + inner, cy - inner);
        p.lineTo(cx + r, cy);
        p.lineTo(cx + inner, cy + inner);
        p.lineTo(cx, cy + r);
        p.lineTo(cx - inner, cy + inner);
        p.lineTo(cx - r, cy);
        p.lineTo(cx - inner, cy - inner);
        p.close();
        canvas.drawPath(p, paint);
    }

    private static String safeText(@Nullable String value, @NonNull String fallback) {
        return (value == null || value.trim().isEmpty()) ? fallback : value.trim();
    }
}
