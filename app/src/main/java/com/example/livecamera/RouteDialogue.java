package com.example.livecamera;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Ephemeral constraints for the displayed trip. All clocks are confirmed in the phone zone. */
final class RouteDialogue {
    private static final String NUM = "[0-9一二两三四五六七八九十零〇]+";
    private static final Pattern CLOCK = Pattern.compile("(凌晨|早上|上午|中午|下午|傍晚|晚上)?(" + NUM
            + ")(?:点(半|" + NUM + "分?)?|[:：]([0-9]{2}))");
    private static final Pattern SKIP = Pattern.compile("(?:跳过|略过|不去)第("+NUM+")站|第("+NUM+")站(?:不去了?|跳过|略过)");
    private static final Pattern BACK = Pattern.compile("返回|回到|赶回|回车站|回起点|回首站|返程");
    private String date, period = "", start = "", end = "", preference = "";
    private boolean returning, station, oneWay, awaitingReturn;
    int skip;

    boolean accepts(String prompt) {
        String s = TravelPlanCommand.masked(prompt);
        if (s.matches(".*(删除|移除|新增|添加|保存|撤销|应用|不要|不想|别去|取消行程|改名|换成|移动到|怎么|为什么|如果|假如|是否).*")
                || TripComparisonTool.duration(prompt) > 0) return false;
        return SKIP.matcher(s).find() || s.matches(".*(今天|明天|后天|上午|下午|晚上|点|[0-9]:[0-9]).*(出发|返回|回到|回车站|回起点|返程|赶回).*")
                || date != null && (CLOCK.matcher(s).find() || BACK.matcher(s).find()
                || s.matches("(今天|明天|后天|单程|不用返程|保留全部站点|取消试算|少爬坡|尽早返回|从头开始)[。！]?"));
    }

    String update(String prompt, String origin, int count, Calendar now) {
        String s = TravelPlanCommand.masked(prompt).replace(" ", "");
        if (s.matches(".*(回到|返回|赶回)(?!车站|起点|首站|第一站|时间|[，。！]|$)[一-龥]+.*")
                && !s.contains("尽早返回")) return "当前只支持返回首站。请明确返回起点，或在步行规划中另选终点。";
        if (s.matches(".*(周[一二三四五六日天]|下周|大后天|昨天|[0-9]月|明早|明晚|后日起|跨天|次日).*"))
            return "请用今天、明天或后天指定同一天的步行时间。";
        if (s.matches(".*(今天|明天|后天).*(今天|明天|后天).*")) return "请一次指定一个出行日期。";
        if (s.matches(".*第.+站.*第.+站.*") && SKIP.matcher(s).find())
            return "请一次选择一个要跳过的站点。";
        Matcher omission = SKIP.matcher(s);
        int next = skip;
        if (omission.find()) {
            next = TravelPlanConversation.number(omission.group(1) == null ? omission.group(2) : omission.group(1));
            if (next < 2 || next > count || count < 3 || omission.find())
                return "本次只能跳过一个非起点站，且至少保留一个目的站。原行程未变。";
        }
        if (s.contains("保留全部站点")) next = 0;
        Calendar day = (Calendar) now.clone();
        if (s.contains("明天")) day.add(Calendar.DATE, 1);
        if (s.contains("后天")) day.add(Calendar.DATE, 2);
        if (date == null || s.matches(".*(今天|明天|后天).*"))
            date = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(day.getTime());
        skip = next;
        if (s.contains("少爬坡")) preference = "少爬坡";
        if (s.contains("尽早返回")) preference = "尽早返回";
        if (s.contains("单程") || s.contains("不用返程")) {
            oneWay = true;
            returning = station = false;
            end = "";
        } else if (BACK.matcher(s).find()) {
            returning = true;
            if (s.contains("车站")) station = true;
            if (s.matches(".*回到?(起点|首站|第一站).*")) station = false;
        }
        Matcher clock = CLOCK.matcher(s);
        boolean found = false;
        while (clock.find()) {
            found = true;
            String tail = s.substring(clock.end()).split("[，,。；]", 2)[0];
            boolean back = !tail.startsWith("出发") && (BACK.matcher(tail).find()
                    || s.substring(0, clock.start()).matches(".*(返程|返回|回到起点)(时间)?(改到|改为)?$")
                    || !s.contains("出发") && (awaitingReturn || returning && end.isEmpty()) && !start.isEmpty());
            String part = clock.group(1) == null ? period : clock.group(1);
            int h = TravelPlanConversation.number(clock.group(2));
            String minutes = clock.group(4) != null ? clock.group(4) : clock.group(3);
            int m = minutes == null ? 0 : minutes.equals("半") ? 30 : TravelPlanConversation.number(minutes.replace("分",""));
            if (h < 0 || h > 23 || m < 0 || m > 59 || h < 12 && part.isEmpty() && clock.group(4) == null)
                return "请明确上午或下午，例如「下午两点出发」或「17:00 前返回起点」。";
            if (clock.group(4) != null && clock.group(1) == null) part = "";
            if (h < 12 && part.matches("下午|晚上|傍晚|中午")) h += 12;
            if (h == 12 && part.matches("凌晨|上午")) h = 0;
            String time = String.format(Locale.US,"%02d:%02d",h,m);
            if (back) { end = time; returning = true; }
            else { start = time; if (clock.group(1) != null) period = part; }
        }
        if (!found && s.contains("出发")) {
            start = "";
            period = s.contains("下午") ? "下午" : s.contains("上午") ? "上午" : "";
        }
        String note = date + " 从「" + origin + "」出发" + (skip > 0 ? "，仅试算跳过第" + skip + "站" : "");
        awaitingReturn = !start.isEmpty() && !oneWay && end.isEmpty();
        if (station && !(origin.endsWith("站") || origin.endsWith("駅"))) return note + "。首站未确认是车站。请明确「返回起点」，或在步行规划中另选车站。";
        if (start.isEmpty()) return note + "。请补充" + period + "具体几点出发。";
        if (!returning && !oneWay) return note + "，" + start + " 出发。最晚几点返回起点？也可以回复「单程」。";
        if (returning && end.isEmpty()) return "请补充最晚返回起点时间。";
        if (returning && end.compareTo(start) <= 0) {
            end = "";
            awaitingReturn = true;
            return "返程需要晚于出发时间，请重新指定当天的返程时间。";
        }
        return "";
    }

    void confirm(String from, String to) {
        date = from.substring(0, 10);
        start = from.substring(11);
        awaitingReturn = false;
        returning = !to.isEmpty();
        oneWay = !returning;
        end = returning ? to.substring(11) : "";
    }

    static boolean verified(com.google.gson.JsonObject data, boolean returning) {
        com.google.gson.JsonObject trip = data.getAsJsonObject("current");
        if (!"scheduled".equals(TravelFieldQuery.str(trip, "status"))
                || TravelFieldQuery.str(trip, "end").isEmpty()
                || returning && (!trip.has("back") || !trip.get("back").isJsonObject())) return false;
        for (com.google.gson.JsonElement row : trip.getAsJsonArray("items")) {
            com.google.gson.JsonObject item = row.getAsJsonObject();
            if (!item.has("risk") || !item.get("risk").isJsonPrimitive()
                    || !TravelFieldQuery.str(item,"risk").isEmpty()
                    || TravelFieldQuery.str(item,"hours").isEmpty()
                    || !item.has("leg") || !item.get("leg").isJsonObject()) return false;
        }
        return true;
    }

    String departure() { return date + " " + start; }
    String deadline() { return returning ? date + " " + end : ""; }
    String preference() { return preference; }
}
