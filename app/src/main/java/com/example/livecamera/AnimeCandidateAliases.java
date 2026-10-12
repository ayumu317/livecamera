package com.example.livecamera;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Legacy responses only. New responses carry result-scoped names for any work. */
final class AnimeCandidateAliases {
    // Existing verified search aliases, now shared by display and metadata lookup.
    // Exact full-title matching preserves seasons, punctuation and subtitles.
    private static final String[][] WORKS = {
        {"LoveLive! 莲之空女学院学园偶像俱乐部", "ラブライブ！蓮ノ空女学院スクールアイドルクラブ",
         "莲之空", "蓮之空", "蓮ノ空", "莲之空女学院学园偶像俱乐部", "蓮之空女學院學園偶像俱樂部",
         "Love Live! Hasunosora Jogakuin School Idol Club", "LoveLive! 蓮之空女学院スクールアイドルクラブ"},
        {"LoveLive! 虹咲学园学园偶像同好会", "ラブライブ！虹ヶ咲学園スクールアイドル同好会",
         "LoveLive! 虹咲学园校园偶像同好会", "Love Live! Nijigasaki High School Idol Club", "LoveLive! Nijigasaki"},
        {"路人女主的养成方法", "冴えない彼女の育てかた", "Saekano"},
        {"你的名字。", "君の名は。", "你的名字", "Your Name.", "Your Name"},
        {"天气之子", "天気の子", "天氣之子", "Weathering With You"},
        {"孤独摇滚！", "ぼっち・ざ・ろっく！", "孤独摇滚", "孤獨搖滾", "孤獨搖滾！", "Bocchi the Rock!"},
        {"莉可丽丝", "リコリス・リコイル", "莉可麗絲", "Lycoris Recoil"}
    };

    private AnimeCandidateAliases() { }

    static List<String> displayNames(String name) {
        String[] work = find(name);
        if (work != null) return Arrays.asList(work[0], work[1]);
        return name == null || name.trim().isEmpty()
                ? Collections.emptyList() : Collections.singletonList(name.trim());
    }

    static List<String> searchNames(String name) {
        String[] work = find(name);
        return work == null ? displayNames(name) : Arrays.asList(work);
    }

    static String preferredName(String name) {
        List<String> names = displayNames(name);
        return names.isEmpty() ? "" : names.get(0);
    }

    private static String[] find(String name) {
        String key = key(name);
        for (String[] work : WORKS) for (String alias : work) if (key.equals(key(alias))) return work;
        return null;
    }

    private static String key(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT)
                .replace("蓮", "莲").replace("學", "学").replace("園", "园")
                .replace("俱樂", "俱乐").replace("養成", "养成")
                .replaceAll("\\s+", "");
    }
}
