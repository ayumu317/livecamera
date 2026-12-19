package com.example.livecamera;

import java.util.Locale;

final class WorkPlace {
    String area, place, query, title, keywords, url, kind, scene;
    int episode, id;

    private static String normalize(String text) {
        return text.toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{P}]+", "");
    }

    boolean matches(String region, String term) {
        boolean nearby = "东京".equals(area) && ("神田明神".equals(place)
                ? "东京·秋叶原".equals(region) : "东京·台场".equals(region));
        if (!region.isEmpty() && !area.equals(region) && !nearby) return false;
        String key = normalize(term);
        return normalize(title + "|" + keywords + "|" + place + "|" + query).contains(key)
                || String.valueOf(id).equals(term.trim());
    }

    String evidence() {
        if ("live".equals(kind)) return "官方演出";
        if ("collaboration".equals(kind)) return "联名活动";
        if ("pilgrimage".equals(kind)) return "巡礼关联";
        if (!"scene".equals(kind)) return "地点关联 · 场景待核实";
        return "动画场景" + (episode > 0 ? " · 第" + episode + "集" : "");
    }

    @Override public String toString() {
        return title + "\n" + area + " · " + place + " · " + evidence();
    }
}
