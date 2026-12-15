package com.example.livecamera;

import com.google.gson.JsonObject;
import java.util.List;
import static com.example.livecamera.TravelFieldQuery.*;

final class TripSchedule {
    static String command(String prompt) {
        java.util.regex.Matcher m=java.util.regex.Pattern.compile(
                "^(?:请|帮我|请帮我)?(?:安排|规划)?(按原安排重排|重排已保存行程|多晚规划|推荐住宿区域|[三四五六3-6]天[两二三四五2-5]晚)"
                +"(?:的行程|的住宿)?(?:[，,]?(?:每晚|预算|每晚预算)[约为]?([0-9]{1,7}(?:元|日元|人民币|美元|港元)))?[。！]?$")
                .matcher(prompt.replace(" ",""));
        return m.matches() ? m.group(1) : "";
    }

    static boolean request(String prompt) {
        return !command(prompt).isEmpty();
    }

    static String date(String from, int offset) {
        java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US);
        format.setLenient(false);
        java.util.Calendar day = java.util.Calendar.getInstance();
        try { day.setTime(format.parse(from.substring(0,10))); }
        catch (java.text.ParseException e) { throw new IllegalArgumentException(e); }
        day.add(java.util.Calendar.DATE,offset);
        return format.format(day.getTime());
    }

    static int span(String from, String by) {
        for (int i=0;i<=5;i++) if (by.startsWith(date(from,i))) return i;
        return -1;
    }

    static java.util.List<JsonObject> nights(JsonObject s) {
        java.util.List<JsonObject> rows = new java.util.ArrayList<>();
        if (s != null && s.has("night")) rows.add(s.getAsJsonObject("night"));
        if (s != null && s.has("nights"))
            for (com.google.gson.JsonElement row : s.getAsJsonArray("nights")) rows.add(row.getAsJsonObject());
        return rows;
    }

    static JsonObject timing(String from, String by, String zone, String finish) {
        if (by.isEmpty()) return null;
        JsonObject s = new JsonObject();
        s.addProperty("from", from);
        s.addProperty("by", by);
        s.addProperty("zone", zone);
        s.addProperty("finish", finish);
        return s;
    }

    static JsonObject night(JsonObject timing, String hotel, int after, int count, String in, String out) {
        String from = str(timing,"from"), by = str(timing,"by");
        if (after < 2 || after >= count || !in.matches("([01]\\d|2[0-3]):[0-5]\\d")
                || !out.matches("([01]\\d|2[0-3]):[0-5]\\d")) throw new IllegalArgumentException();
        String check = from.substring(0,11) + in, resume = by.substring(0,11) + out;
        if (check.compareTo(from)<=0 || check.compareTo(resume)>=0 || resume.compareTo(by)>=0)
            throw new IllegalArgumentException();
        JsonObject n = new JsonObject();
        n.addProperty("hotel",hotel);
        n.addProperty("after",after);
        n.addProperty("checkIn",check);
        n.addProperty("resume",resume);
        return n;
    }

    static String summary(JsonObject s) {
        int day = 1;
        String text = "步行计划（"+str(s,"zone")+"） "+str(s,"from")+" 出发";
        for (JsonObject n : nights(s)) {
            int after = n.get("after").getAsInt();
            text += "\n第"+day+"天至第"+after+"站，"+str(n,"checkIn")+" 前到住宿点 "+str(n,"hotel")
                    +"\n第"+(++day)+"天 "+str(n,"resume")+" 从住宿点出发，继续第"+(after+1)+"站起的行程";
        }
        return text+"\n"+str(s,"by")+" 前返回 "+str(s,"finish");
    }

    static JsonObject segment(List<TourTravelAttractionResult> path, int start, int end,
                              JsonObject origin, JsonObject target, String at, String by) {
        JsonObject req = route(path.subList(start-1,end),at,by);
        if (origin != null) req.add("start",origin);
        req.add("return_to",target == null ? point(path.get(0)) : target);
        return req;
    }
}
