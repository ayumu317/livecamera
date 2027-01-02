package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;

import androidx.test.core.app.ActivityScenario;
import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

@RunWith(AndroidJUnit4.class)
public class Stage6CPassportAndCompare2Test {

    @Test
    public void pdfExporterGeneratesValidMultiPagePdfDocument() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        PilgrimRecord r1 = new PilgrimRecord();
        r1.id = 1;
        r1.animeName = "孤独摇滚！";
        r1.locationName = "下北泽 SHELTER";
        r1.description = "完成圣地打卡与原片构图复刻。";
        r1.timestamp = 1_760_100_000_000L;

        PilgrimRecord r2 = new PilgrimRecord();
        r2.id = 2;
        r2.animeName = "虹咲学园学园偶像同好会";
        r2.locationName = "东京国际展示场";
        r2.description = "台场有明经典三角屋顶机位。";
        r2.timestamp = 1_760_200_000_000L;

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        PilgrimPassportPdfExporter.ExportPlan plan =
                PilgrimPassportPdfExporter.exportToOutputStream(context, Arrays.asList(r1, r2), out, null);

        byte[] pdfBytes = out.toByteArray();
        assertEquals(2, plan.totalPages);
        assertTrue("Expected non-trivial PDF output", pdfBytes.length > 500);
        String header = new String(pdfBytes, 0, Math.min(8, pdfBytes.length), StandardCharsets.US_ASCII);
        assertTrue("PDF must start with %PDF- header, got: " + header, header.startsWith("%PDF-"));
    }

    @Test
    public void passportBookSheetOpensAndFlipsPagesSmoothly() {
        PilgrimRecord r1 = new PilgrimRecord();
        r1.animeName = "你的名字。";
        r1.locationName = "须贺神社阶梯";
        r1.timestamp = 1_760_100_000_000L;
        List<PilgrimRecord> records = Arrays.asList(r1);

        try (ActivityScenario<PilgrimDiaryActivity> scenario = ActivityScenario.launch(PilgrimDiaryActivity.class)) {
            scenario.onActivity(activity -> {
                PilgrimPassportBookSheet.BookHandle handle =
                        PilgrimPassportBookSheet.show(activity, records, null);
                assertNotNull(handle);
                assertTrue(handle.dialog.isShowing());
                assertEquals(3, handle.totalPages);
                assertEquals(0, handle.getCurrentPageIndex());

                handle.turnNext();
                assertEquals(1, handle.getCurrentPageIndex());
                handle.turnNext();
                assertEquals(2, handle.getCurrentPageIndex());
                handle.turnPrev();
                assertEquals(1, handle.getCurrentPageIndex());
                handle.dialog.dismiss();
            });
        }
    }

    @Test
    public void compareStudio2RendersDiagonalAndFilmstripBitmaps() {
        Context context = ApplicationProvider.getApplicationContext();
        Bitmap anime = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888);
        anime.eraseColor(Color.parseColor("#5B6CFF"));
        Bitmap real = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888);
        real.eraseColor(Color.parseColor("#1EC497"));

        try {
            SceneCompareExportHelper.ExportRequest diagReq = new SceneCompareExportHelper.ExportRequest(
                    anime, real,
                    SceneCompareExportHelper.LAYOUT_DIAGONAL,
                    SceneCompareView.MODE_DIAGONAL,
                    0.5f, 0.5f, 1.0f, 0f, 0f,
                    "虹咲学园学园偶像同好会", "东京国际展示场", "Anitabi",
                    1_760_200_000_000L, 86, "S级复刻",
                    new int[] { 0xFF181D31, 0xFF3A49D6, 0xFF5B6CFF, 0xFFFF6B9D, 0xFFF4F7FF }
            );
            Bitmap diagBmp = SceneCompareExportHelper.renderSouvenirBitmap(context, diagReq);
            assertNotNull(diagBmp);
            assertEquals(SceneCompareExportHelper.EXPORT_WIDTH, diagBmp.getWidth());
            assertTrue(diagBmp.getHeight() > 800);
            diagBmp.recycle();

            SceneCompareExportHelper.ExportRequest filmReq = new SceneCompareExportHelper.ExportRequest(
                    anime, real,
                    SceneCompareExportHelper.LAYOUT_FILMSTRIP,
                    SceneCompareView.MODE_DIAGONAL,
                    0.5f, 0.5f, 1.0f, 0f, 0f,
                    "孤独摇滚！", "下北泽 SHELTER", "Anitabi",
                    1_760_200_000_000L, 82, "A级同款",
                    new int[] { 0xFF111522, 0xFF5B6CFF, 0xFF1EC497, 0xFFF5C469, 0xFFF4F7FF }
            );
            Bitmap filmBmp = SceneCompareExportHelper.renderSouvenirBitmap(context, filmReq);
            assertNotNull(filmBmp);
            assertEquals(SceneCompareExportHelper.EXPORT_WIDTH, filmBmp.getWidth());
            assertTrue(filmBmp.getHeight() > 2000);
            filmBmp.recycle();
        } finally {
            anime.recycle();
            real.recycle();
        }
    }
}
