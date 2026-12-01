package com.example.livecamera;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import static org.junit.Assert.*;

public class AnimeCandidateGroupsTest {
    private JsonObject work(String cn, String ja, String... aliases) {
        JsonObject work = new JsonObject();
        work.addProperty("name_cn", cn); work.addProperty("name_ja", ja);
        JsonArray array = new JsonArray(); for (String alias : aliases) array.add(alias);
        work.add("aliases", array); return work;
    }
    private JsonObject result(JsonObject... works) {
        JsonObject result = new JsonObject(); JsonArray groups = new JsonArray();
        for (JsonObject work : works) groups.add(work);
        result.add("anime_candidates", groups); return result;
    }
    @Test public void unknownWorksNeedNoCatalogAndKeepOnlyTwoDisplayNames() {
        JsonObject data = result(work("新作品甲", "新作テスト甲", "Work A", "甲"), work("新作品乙", "新作テスト乙", "Work B"));
        JsonArray legacy = new JsonArray();
        for (String s : Arrays.asList("新作品甲", "新作テスト甲", "Work A", "甲", "新作品乙", "Work B")) legacy.add(s);
        data.add("anime_names", legacy);
        List<AnimeCandidateGroups.Work> groups = AnimeCandidateGroups.parse(data);
        assertEquals(2, groups.size());
        assertEquals(Arrays.asList("新作品甲", "新作テスト甲"), groups.get(0).displayNames());
        assertTrue(groups.get(0).searchNames().contains("Work A"));
    }
    @Test public void seasonsMoviesAndSharedShortAliasStaySeparate() {
        List<AnimeCandidateGroups.Work> groups = AnimeCandidateGroups.parse(result(
                work("轻音少女", "けいおん!", "K-ON"), work("轻音少女", "けいおん!!", "K-ON"),
                work("轻音少女 剧场版", "映画けいおん!", "K-ON"),
                work("Fate/stay night", "", "Fate"), work("Fate/Zero", "", "Fate")));
        assertEquals(5, groups.size());
        assertEquals("けいおん!!", AnimeCandidateGroups.selectionName(groups.get(1), "轻音少女", groups));
        assertEquals("Fate", AnimeCandidateGroups.find(groups, "Fate").preferredName());
    }
    @Test public void punctuationIsNotRemovedWhenDeduplicatingLegacyNames() {
        List<AnimeCandidateGroups.Work> groups = AnimeCandidateGroups.withLegacyNames(null,
                Arrays.asList("けいおん!", "けいおん!!", "けいおん！", "作品 第二季", "作品"));
        assertEquals(4, groups.size());
    }
    @Test public void exactDuplicateRecordsMergeAndMissingTranslationStaysMissing() {
        List<AnimeCandidateGroups.Work> groups = AnimeCandidateGroups.parse(result(
                work("作品甲", "テストA", "A"), work("作品甲", "テストＡ", "甲"), work("作品乙", "")));
        assertEquals(2, groups.size());
        assertTrue(groups.get(0).aliases.contains("甲"));
        assertEquals(Collections.singletonList("作品乙"), groups.get(1).displayNames());
    }
    @Test public void landmarkSubjectIdSurvivesMergingAndInvalidIdsAreIgnored() {
        JsonObject matched = work("摇曳百合", "ゆるゆり");
        matched.addProperty("bangumi_subject_id", 14588);
        JsonObject otherEdition = work("摇曳百合", "ゆるゆり♪♪");
        otherEdition.addProperty("bangumi_subject_id", 28900);
        JsonObject invalid = work("模型线索", "");
        invalid.addProperty("bangumi_subject_id", 321.5);
        List<AnimeCandidateGroups.Work> groups = AnimeCandidateGroups.parse(result(
                work("摇曳百合", "ゆるゆり", "YuruYuri"), matched, otherEdition, invalid));
        assertEquals(3, groups.size());
        assertEquals(14588, groups.get(0).bangumiSubjectId);
        assertEquals(28900, AnimeCandidateGroups.find(groups, "ゆるゆり♪♪").bangumiSubjectId);
        assertEquals(0, groups.get(2).bangumiSubjectId);
    }
    @Test public void oldResponseTitlesAndKnownTranslationsRemainCompatible() {
        List<AnimeCandidateGroups.Work> groups = AnimeCandidateGroups.withLegacyNames(null,
                Arrays.asList("你的名字", "君の名は。", "Your Name.", "天气之子", "天気の子", "Weathering With You"));
        assertEquals(2, groups.size());
        assertEquals(2, groups.get(0).displayNames().size());
    }
    @Test public void subtitlesDoNotFallBackToBaseSeriesAliases() {
        assertEquals(Collections.singletonList("路人女主的养成方法 第二季"), AnimeCandidateAliases.displayNames("路人女主的养成方法 第二季"));
        assertEquals(Collections.singletonList("孤独摇滚 剧场版"), AnimeCandidateAliases.displayNames("孤独摇滚 剧场版"));
    }
    @Test public void malformedGroupsDoNotHideLegacyNames() {
        JsonObject result = new JsonObject();
        result.addProperty("anime_candidates", "bad");
        JsonArray names = new JsonArray(); names.add("有效作品"); names.add(123); names.add((String)null);
        result.add("anime_names", names);
        assertEquals(Collections.singletonList("有效作品"), AnimeCandidateGroups.preferredNames(AnimeCandidateGroups.parse(result)));
    }

    @Test public void promptExamplesAreNotWorkTitlesOrAliases() {
        JsonObject data = result(
                work("候选作品一的完整名称", "候选作品二的完整名称"),
                work("该作品完整中文名，未知则空字符串", "ラブライブ！", "Love Live!", "候选作品三的完整名称"));
        JsonArray names = new JsonArray();
        names.add("lovelive");
        names.add("《候选作品 ２ 的完整名称》");
        names.add("候選作品一的完整名稱");
        data.add("anime_names", names);
        List<AnimeCandidateGroups.Work> groups = AnimeCandidateGroups.parse(data);
        assertEquals(Arrays.asList("ラブライブ！", "lovelive"), AnimeCandidateGroups.preferredNames(groups));
        assertEquals(Collections.singletonList("Love Live!"), groups.get(0).aliases);
    }
}
