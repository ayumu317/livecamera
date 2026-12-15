package com.example.livecamera;

import com.google.gson.JsonObject;
import java.util.List;
import static com.example.livecamera.TravelFieldQuery.*;

final class TripSchedule {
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
        JsonObject n = s.getAsJsonObject("night");
        String text = "步行计划（"+str(s,"zone")+"） "+str(s,"from")+" 出发";
        if (n != null) {
            int after = n.get("after").getAsInt();
            text += "\n第1天至第"+after+"站，"+str(n,"checkIn")+" 前到住宿点 "+str(n,"hotel")
                    +"\n第2天 "+str(n,"resume")+" 从住宿点出发，继续第"+(after+1)+"站起的行程";
        }
        return text+"\n"+str(s,"by")+" 前返回 "+str(s,"finish");
    }

    static JsonObject[] days(List<TourTravelAttractionResult> stops, int after, JsonObject hotel,
                             JsonObject finish, String start, String check, String resume, String by) {
        JsonObject first = route(stops.subList(0,after), start, check);
        first.add("return_to",hotel);
        JsonObject second = route(stops.subList(after-1,stops.size()), resume, by);
        second.add("start",hotel);
        second.add("return_to", finish == null ? point(stops.get(0)) : finish);
        return new JsonObject[]{first,second};
    }
}
