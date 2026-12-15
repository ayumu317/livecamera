package com.example.livecamera;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Convert an untrusted model suggestion to a small set of editable trip constraints. */
final class RouteInterpretation {
    static final String SYSTEM = "你是行程条件提取器。只输出一个 JSON 对象，不执行动作。只包含用户本轮明确修改的字段，其他省略。"
            + "day=今天/明天/后天，depart=HH:mm，returnDay=同日/次日，by=HH:mm，place=原话中的具体返程地点或起点，"
            + "skip=跳过的一个站序号（从2开始，恢复全部用0），prefer=少爬坡/尽早返回。时间用24小时制。"
            + "明确时间可依旧值计算提前延后。需要猜测、超过次日、多站删除或写入操作时只输出{}。";

    static String parse(String raw, String original) {
        try {
            JsonObject obj = JsonParser.parseString(raw.trim().replaceFirst("^\\x60{3}(json)?", "")
                    .replaceFirst("\\x60{3}$", "")).getAsJsonObject();
            List<String> keys = Arrays.asList("day","depart","returnDay","by","place","skip","prefer");
            if (!keys.containsAll(obj.keySet())) return "";
            List<String> parts = new ArrayList<>();
            for (String key : keys) {
                if (!obj.has(key)) continue;
                String value = obj.get(key).getAsJsonPrimitive().getAsString();
                switch (key) {
                    case "day":
                        if (!value.matches("今天|明天|后天")) return "";
                        parts.add(value); break;
                    case "depart":
                    case "by":
                        if (!value.matches("([01][0-9]|2[0-3]):[0-5][0-9]")) return "";
                        parts.add(value + (key.equals("by") ? "前返回" : "出发")); break;
                    case "returnDay":
                        if (!value.matches("同日|次日")) return "";
                        parts.add(value); break;
                    case "place":
                        if (!value.matches("[\\p{L}0-9 ·ー-]{1,50}") || !original.contains(value)) return "";
                        parts.add("返回" + value); break;
                    case "skip":
                        if (!value.matches("0|[2-7]")) return "";
                        parts.add(value.equals("0") ? "保留全部站点" : "跳过第" + value + "站"); break;
                    case "prefer":
                        if (!value.matches("少爬坡|尽早返回")) return "";
                        parts.add(value); break;
                }
            }
            StringBuilder result = new StringBuilder();
            for (String part : parts) { if (result.length() > 0) result.append("，"); result.append(part); }
            return result.toString().replace("前返回，返回","前返回");
        } catch (RuntimeException invalid) {
            return "";
        }
    }
}
