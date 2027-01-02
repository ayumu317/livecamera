package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PilgrimPassportPdfExporterTest {

    @Test
    public void buildExportPlan_paginatesTwoRecordsPerSpreadPlusCover() {
        List<PilgrimRecord> records = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            PilgrimRecord rec = new PilgrimRecord();
            rec.id = i + 1;
            rec.animeName = i % 2 == 0 ? "孤独摇滚！" : "虹咲学园学园偶像同好会";
            rec.locationName = "圣地第 " + (i + 1) + " 站";
            rec.description = "巡礼记录内容 " + i;
            rec.timestamp = 1_760_000_000_000L + i * 86_400_000L;
            records.add(rec);
        }

        PilgrimPassportPdfExporter.ExportPlan plan =
                PilgrimPassportPdfExporter.buildExportPlan(records, 1_760_500_000_000L);

        assertEquals(5, plan.totalCheckIns);
        assertEquals(2, plan.uniqueWorksCount);
        assertEquals(5, plan.includedRecordCount);
        assertEquals(0, plan.omittedRecordCount);
        assertEquals(3, plan.spreads.size());
        assertEquals(4, plan.totalPages);
        assertEquals(2, plan.spreads.get(0).pageNumber);
        assertEquals(2, plan.spreads.get(0).records.size());
        assertEquals(1, plan.spreads.get(2).records.size());
        assertTrue(plan.passportCode.startsWith("XUNLI-"));
        assertTrue(plan.suggestedFileName.startsWith("pilgrim_passport_"));
        assertTrue(plan.suggestedFileName.endsWith(".pdf"));
    }

    @Test
    public void buildExportPlan_capsRecordsAtSafetyLimit() {
        List<PilgrimRecord> many = new ArrayList<>();
        for (int i = 0; i < 52; i++) {
            PilgrimRecord rec = new PilgrimRecord();
            rec.animeName = "作品 " + (i % 6);
            rec.locationName = "地点 " + i;
            rec.timestamp = 1_760_000_000_000L + i * 10_000L;
            many.add(rec);
        }

        PilgrimPassportPdfExporter.ExportPlan plan =
                PilgrimPassportPdfExporter.buildExportPlan(many, 1_760_500_000_000L);

        assertEquals(PilgrimPassportPdfExporter.MAX_RECORDS_PER_EXPORT, plan.includedRecordCount);
        assertEquals(12, plan.omittedRecordCount);
        assertEquals(20, plan.spreads.size());
        assertEquals(21, plan.totalPages);
    }

    @Test
    public void buildExportPlan_emptyListStillProducesValidCoverPage() {
        PilgrimPassportPdfExporter.ExportPlan plan =
                PilgrimPassportPdfExporter.buildExportPlan(Collections.emptyList(), 1_760_500_000_000L);

        assertEquals(0, plan.totalCheckIns);
        assertEquals(0, plan.includedRecordCount);
        assertEquals(1, plan.totalPages);
        assertTrue(plan.spreads.isEmpty());
        assertTrue(plan.passportCode.startsWith("XUNLI-"));
    }
}
