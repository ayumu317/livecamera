package com.example.livecamera;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Builds the same narrow set of changes for the preview and the subsequent write. */
final class TravelPlanEdit {
    private static final Pattern RENAME = Pattern.compile("(?:改名|重命名)(?:为|成|叫)?\\s*[「“\"]?([^」”\"，,。！？]+)");
    private static final Pattern DURATION = Pattern.compile("([0-9一二两三四五六七八九十百]+)天");
    private static final Pattern DATE = Pattern.compile("(\\d{4})[-年/](\\d{1,2})[-月/](\\d{1,2})日?");
    private static final Pattern WEEKDAY = Pattern.compile("(下|本|这)?(?:周|星期)([一二三四五六日天])");
    final Map<String, Object> changes = new LinkedHashMap<>();
    private final StringBuilder summary = new StringBuilder();

    static String[] suggest(TourTravelPlanResult plan, String prompt, Calendar today) {
        String name = plan.getPlanName();
        String start = text(plan.getStartDate());
        String days = plan.getTravelDays() > 0 ? String.valueOf(plan.getTravelDays()) : "";
        String masked = TravelPlanCommand.masked(prompt);
        Matcher rename = RENAME.matcher(prompt);
        if ((masked.contains("改名") || masked.contains("重命名")) && rename.find()) name = rename.group(1).trim();
        Matcher duration = DURATION.matcher(masked);
        if (duration.find()) days = String.valueOf(TravelPlanConversation.number(duration.group(1)));
        Matcher date = DATE.matcher(masked);
        Matcher weekday = WEEKDAY.matcher(masked);
        if (date.find()) {
            start = String.format(Locale.ROOT, "%s-%02d-%02d", date.group(1),
                    Integer.parseInt(date.group(2)), Integer.parseInt(date.group(3)));
        } else if (weekday.find()) {
            int day = "一二三四五六日".indexOf(weekday.group(2).replace('天', '日'));
            int offset = day - (today.get(Calendar.DAY_OF_WEEK) + 5) % 7;
            if ("下".equals(weekday.group(1)) || (weekday.group(1) == null && offset < 0)) offset += 7;
            start = shifted(today, offset);
        } else if (masked.contains("明天") || masked.contains("后天") || masked.contains("今天")) {
            start = shifted(today, masked.contains("后天") ? 2 : masked.contains("明天") ? 1 : 0);
        }
        return new String[]{name, plan.getDestinationName(), start, days};
    }

    private static SimpleDateFormat format() {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd", Locale.ROOT);
        f.setLenient(false);
        return f;
    }

    private static String shifted(Calendar day, int offset) {
        Calendar copy = (Calendar) day.clone();
        copy.add(Calendar.DATE, offset);
        return format().format(copy.getTime());
    }

    TravelPlanEdit(TourTravelPlanResult plan, String name, String destination, String start, String days) {
        if (name.isEmpty() || name.length() > 60 || destination.isEmpty() || destination.length() > 60) {
            throw new IllegalArgumentException("名称和目的地各需 1–60 个字。");
        }
        change("plan_name", "计划名称", plan.getPlanName(), name);
        change("destination_name", "目的地", plan.getDestinationName(), destination);
        String oldStart = text(plan.getStartDate());
        int count = days.matches("[0-9]{1,2}") ? Integer.parseInt(days) : 0;
        if ((count < 1 || count > 90) && !(days.isEmpty() && plan.getTravelDays() == 0)) {
            throw new IllegalArgumentException("行程天数请填写 1–90 的整数。");
        }
        if (!start.equals(oldStart) || count != plan.getTravelDays()) {
            if (!start.isEmpty() || !oldStart.isEmpty() || !text(plan.getEndDate()).isEmpty()) {
                if (!start.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                    throw new IllegalArgumentException("出发日期请填写为 YYYY-MM-DD。");
                }
                if (count == 0) throw new IllegalArgumentException("请同时填写行程天数，以便计算结束日期。");
                Calendar date = Calendar.getInstance();
                try {
                    date.setTime(format().parse(start));
                } catch (ParseException invalid) {
                    throw new IllegalArgumentException("出发日期无效，请核对年月日。");
                }
                change("start_date", "出发日期", oldStart, start);
                change("end_date", "结束日期", text(plan.getEndDate()), shifted(date, count - 1));
            }
            change("travel_days", "行程天数", plan.getTravelDays(), count);
        }
        if (changes.isEmpty()) throw new IllegalArgumentException("尚未修改任何信息。");
    }

    private static String text(String value) { return value == null ? "" : value; }

    private void change(String key, String label, Object before, Object after) {
        if (after.equals(before)) return;
        changes.put(key, after);
        String old = before == null || "".equals(before) || Integer.valueOf(0).equals(before) ? "未设置" : before.toString();
        summary.append("\n").append(label).append("  ").append(old).append(" → ").append(after);
    }

    String preview() { return summary.toString(); }
}
