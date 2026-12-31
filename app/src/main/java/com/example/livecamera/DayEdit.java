package com.example.livecamera;

import com.google.gson.JsonObject;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;
import static com.example.livecamera.TravelFieldQuery.str;

/** Editing an individual clock never changes the boundaries between days. */
final class DayEdit {
    private static final Pattern COMMAND=Pattern.compile(
        "^(?:请|帮我|请帮我)?(?:只)?(?:把)?第([一二两三四五六七八九十0-9]+)天(?:的)?(出发时间|到店时间|返程时间)?"
        +"(?:改成|改为|改到|调整到|最晚)?([0-9]{1,2})[:：]([0-9]{2})(?:前)?(出发|到店|返回|返程)?(?:[，,]其他(?:日期|天)不变)?[。！]?$");
    private static final Pattern SPOKEN=Pattern.compile(
            "(凌晨|早上|上午|中午|下午|傍晚|晚上)?([一二两三四五六七八九十零0-9]+)点(半|一刻|三刻|[零一二三四五六七八九十0-9]+分)?");

    private static String normalize(String prompt) {
        String s=prompt.replace(" ","");
        Matcher spoken=SPOKEN.matcher(s);
        if (!spoken.find()) return s;
        String period=spoken.group(1), minutes=spoken.group(3);
        int h=TravelPlanConversation.number(spoken.group(2));
        if(h<0 || h>23 || (period==null && h<=12) || (period!=null && h>12)) return s;
        if(period!=null && period.matches("下午|傍晚|晚上|中午") && h<12) h+=12;
        if(h==12 && "凌晨".equals(period)) h=0;
        int m=minutes==null?0:minutes.equals("半")?30:minutes.equals("一刻")?15:minutes.equals("三刻")?45:
                TravelPlanConversation.number(minutes.replace("分","").replaceFirst("^零(?=.)",""));
        return spoken.replaceFirst(String.format(Locale.US,"%02d:%02d",h,m));
    }

    static boolean requested(String prompt) {
        String s=normalize(prompt);
        return COMMAND.matcher(s).matches() || s.matches("^(?:请|帮我|请帮我)?(?:只)?(?:把)?第[一二两三四五六七八九十0-9]+天.*(出发|到店|返回|返程|改到|改成|改为).*");
    }

    final JsonObject schedule, request;
    final int index;
    final String clock;
    final boolean start;
    DayEdit(String prompt, JsonObject base, List<JsonObject> requests) throws Exception {
        Matcher m=COMMAND.matcher(normalize(prompt));
        if (!m.matches() || (m.group(2)==null)==(m.group(5)==null) || (m.group(5)!=null && m.group(5).equals("出发") && m.group().contains("前出发")))
            throw new IllegalArgumentException("请一次明确一天和一个时间，例如「第二天改成10:30出发」或「第二天19:00前到店」。");
        index=TravelPlanConversation.number(m.group(1))-1;
        schedule=base.deepCopy();
        List<JsonObject> rows=TripSchedule.nights(schedule);
        if(index<0 || index>rows.size() || requests.size()!=rows.size()+1)
            throw new IllegalArgumentException("请核对天数，当前试算共"+(rows.size()+1)+"天。");
        String kind=m.group(2)==null?m.group(5):m.group(2);
        start=kind.startsWith("出发");
        if(!start && kind.startsWith("到店")==(index==rows.size()))
            throw new IllegalArgumentException("中间日请指定到店时间，最后一天请指定返程时间。");
        JsonObject a=index==0?schedule:rows.get(index-1), b=index==rows.size()?schedule:rows.get(index);
        String from=index==0?"from":"resume", by=index==rows.size()?"by":"checkIn";
        JsonObject target=start?a:b;
        String field=start?from:by;
        clock=String.format(Locale.US,"%02d:%s",Integer.parseInt(m.group(3)),m.group(4));
        String local=str(target,field).substring(0,11)+clock;
        target.addProperty(field,local);
        SimpleDateFormat parser=new SimpleDateFormat("yyyy-MM-dd HH:mm",Locale.US);
        parser.setTimeZone(TimeZone.getTimeZone(str(schedule,"zone")));
        parser.setLenient(false);
        if (!clock.matches("([01]\\d|2[0-3]):[0-5]\\d") || !parser.parse(str(a,from)).before(parser.parse(str(b,by))))
            throw new IllegalArgumentException("请核对时间，出发必须早于当天到店或返程时限。");
        SimpleDateFormat utc=new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'",Locale.US);
        utc.setTimeZone(TimeZone.getTimeZone("UTC"));
        request=requests.get(index).deepCopy();
        request.addProperty(start?"depart_at":"return_by",utc.format(parser.parse(local)));
    }

    static final class Draft {
        JsonObject schedule;
        final int skip;
        final List<TourTravelAttractionResult> path = new ArrayList<>();
        final Set<Integer> locked = new HashSet<>();
        final Set<TourTravelAttractionResult> pinned = new HashSet<>();
        int focus = -1;
        boolean departure = true;
        String change = "初始分日方案";
        Draft copy() {
            Draft next = new Draft(schedule, skip);
            next.path.addAll(path); // stops are immutable, edits replace whole rows
            for (JsonObject request : requests) next.requests.add(request.deepCopy());
            next.verified.addAll(verified);
            next.locked.addAll(locked);
            next.pinned.addAll(pinned);
            next.focus = focus;
            next.departure = departure;
            next.change = change;
            return next;
        }

        final List<JsonObject> requests=new ArrayList<>();
        final List<Boolean> verified=new ArrayList<>();
        Draft(JsonObject schedule,int skip) { this.schedule=schedule.deepCopy(); this.skip=skip; }
    }
}
