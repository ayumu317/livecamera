package com.example.livecamera;

import org.junit.Test;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Set;
import static org.junit.Assert.*;

public class AnimeCandidateAliasesTest {
    @Test public void screenshotAliasesResolveToOneWorkWithTwoLanguages() {
        Set<String> works = new LinkedHashSet<>();
        for (String name : Arrays.asList("LoveLive! 莲之空女学院学园偶像俱乐部",
                "ラブライブ！蓮ノ空女学院スクールアイドルクラブ", "莲之空",
                "莲之空女学院学园偶像俱乐部")) {
            works.add(AnimeCandidateAliases.preferredName(name));
            assertEquals(2, AnimeCandidateAliases.displayNames(name).size());
        }
        assertEquals(1, works.size());
    }

    @Test public void punctuationAndTraditionalChineseDoNotCreateAnotherWork() {
        assertEquals(AnimeCandidateAliases.preferredName("莲之空"),
                AnimeCandidateAliases.preferredName("Love Live！ 蓮之空女學院學園偶像俱樂部"));
    }

    @Test public void differentSeasonsAndFranchiseWorksStaySeparate() {
        for (String name : Arrays.asList("莲之空 第二季", "LoveLive! Sunshine!!",
                "LoveLive! 虹咲学园学园偶像同好会", "未知作品")) {
            assertEquals(name, AnimeCandidateAliases.preferredName(name));
            assertNotEquals(AnimeCandidateAliases.preferredName("莲之空"),
                    AnimeCandidateAliases.preferredName(name));
        }
        assertTrue(AnimeCandidateAliases.displayNames(null).isEmpty());
    }
}
