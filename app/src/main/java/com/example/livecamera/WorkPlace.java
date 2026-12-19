package com.example.livecamera;

import java.util.Locale;

final class WorkPlace {
    String area, place, query, title, keywords, url, kind, scene;
    int episode, id;

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{P}]+", "");
    }

    boolean matches(String region, String term) {
        if (!region.isEmpty() && !area.equals(region)) return false;
        String key = normalize(term);
        return normalize(title + "|" + keywords + "|" + place + "|" + query).contains(key)
                || String.valueOf(id).equals(term.trim());
    }

    String evidence() {
        if ("collaboration".equals(kind)) return "联名活动";
        if ("pilgrimage".equals(kind)) return "巡礼关联";
        if (!"scene".equals(kind)) return "地点关联 · 场景待核实";
        return "动画场景" + (episode > 0 ? " · 第" + episode + "集" : "");
    }

    @Override public String toString() {
        return title + "\n" + area + " · " + place + " · " + evidence();
    }
}
