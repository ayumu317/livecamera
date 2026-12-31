package com.example.livecamera;

import com.google.gson.*;
import java.text.*;
import java.util.*;
import java.util.regex.*;
import static com.example.livecamera.TravelFieldQuery.*;

/** Read-only comparison. Input clocks belong to the two endpoints, never to the phone. */
final class TransportOptions {
    private static final long DAY=86400000L;
    private static final Set<String> ZONES=new HashSet<>(Arrays.asList(TimeZone.getAvailableIDs()));

    static boolean requested(String text) {
        String s=TravelPlanCommand.masked(text).replaceAll("\\s+","");
        return s.matches(".*(公交|地铁|公共交通|公交车|巴士|电车|乘车|混合路线|少换乘|换乘最少|末班车|交通方案|跨时区|交通比较|比较交通).*")
                && !s.matches(".*(删除|移除|添加|加入|创建|新增|修改|改名|替换|保存|取消|别查|不查|不用查|不坐|不要坐|不想坐|不要查|不要用|不用公交|不乘|不要公交|不要地铁|仅步行|只走路|当前位置|我的位置|导航到).*");
    }

    static String zone(String id) {
        if (id==null || !ZONES.contains(id) || (!id.contains("/") && !"UTC".equals(id)))
            throw new IllegalArgumentException("请核对时区，例如 Asia/Tokyo、Asia/Shanghai 或 UTC。");
        return id;
    }

    private static SimpleDateFormat format(String pattern,String id) {
        SimpleDateFormat f=new SimpleDateFormat(pattern,Locale.US);
        f.setTimeZone(TimeZone.getTimeZone(zone(id)));
        f.setLenient(false);
        return f;
    }

    static String local(long ms,String id) {
        return format("yyyy-MM-dd HH:mm",id).format(new Date(ms));
    }

    static long instant(String input,String id) {
        SimpleDateFormat f=format("yyyy-MM-dd HH:mm",id);
        ParsePosition pos=new ParsePosition(0);
        Date d=f.parse(input,pos);
        if (d==null || !input.equals(f.format(d)))
            throw new IllegalArgumentException("请填写有效的当地日期和时间，格式为 yyyy-MM-dd HH:mm。");
        long ms=d.getTime();
        TimeZone z=f.getTimeZone();
        for (long offset:new long[]{-DAY,DAY}) {
            long other=ms+z.getOffset(ms)-z.getOffset(ms+offset);
            if (ms!=other && input.equals(f.format(new Date(other))))
                throw new IllegalArgumentException("该当地时间出现两次，请换一个时刻或选 UTC 并填写对应时间。");
        }
        return ms;
    }

    static boolean requiresDeadline(String prompt) {
        String text=TravelPlanCommand.masked(prompt);
        return text.matches(".*(最晚|截止|必须.*(到|返|回)|赶上|赶回|赶得上|[点分半0-9]之?前(要|必须|得)?(到|返|回|赶)).*");
    }

    private static String spoken(String s) {
        Matcher words=Pattern.compile("(早上|上午|下午|中午|晚上|傍晚|凌晨)([零一二两三四五六七八九十0-9]{1,3})点(半|一刻|三刻|[零一二两三四五六七八九十0-9]{1,3}分)?").matcher(s);
        StringBuffer result=new StringBuffer();
        while(words.find()) {
            int h=TravelPlanConversation.number(words.group(2));
            if(h<0 || h>12 || (h==12 && words.group(1).equals("晚上")))continue;
            if(words.group(1).matches("下午|傍晚|晚上|中午") && h<12)h+=12;
            if(words.group(1).equals("凌晨") && h==12)h=0;
            String m=words.group(3);
            int minute=m==null?0:m.equals("半")?30:m.equals("一刻")?15:m.equals("三刻")?45:
                    TravelPlanConversation.number(m.replace("分","").replaceFirst("^零(?=.)",""));
            if(minute>=0 && minute<60) words.appendReplacement(result,String.format(Locale.US,"%02d:%02d",h,minute));
        }
        return words.appendTail(result).toString();
    }

    static String suggested(String prompt,String zone,long now,boolean deadline) {
        if (!ZONES.contains(zone)) return "";
        String s=spoken(TravelPlanCommand.masked(prompt).replace(" ",""));
        Matcher m=Pattern.compile("(?<![\\d:：])([01]?\\d|2[0-3])[:：]([0-5]\\d)(?!\\d)").matcher(s);
        String value="";
        int count=0;
        while(m.find()) {
            count++;
            String before=s.substring(Math.max(0,m.start()-7),m.start());
            String after=s.substring(m.end(),Math.min(s.length(),m.end()+5));
            if(before.matches(".*(下午|晚上|凌晨|中午|傍晚)$"))continue;
            boolean end=after.matches("^(前|之前|返|回|到达|抵达|赶到).*") || before.matches(".*(最晚|截止|到达|返程|必须|赶回|次日|隔天)$");
            if(deadline!=end)continue;
            Calendar date=Calendar.getInstance(TimeZone.getTimeZone(zone),Locale.US);
            date.setTimeInMillis(now);
            int days=s.contains("后天")?2:s.contains("明天")?1:0;
            if(deadline && before.matches(".*(次日|隔天).*")) days++;
            date.add(Calendar.DATE,days);
            value=local(date.getTimeInMillis(),zone).substring(0,11)
                    +String.format(Locale.US,"%02d:%s",Integer.parseInt(m.group(1)),m.group(2));
        }
        if(count>2 || s.matches(".*(周|星期|月|\\d{4}-|下个月|点半|明早|明晚).*"))return "";
        if(!deadline && count==0 && s.matches(".*(现在|马上|立即)出发.*"))return local(now+120000,zone);
        return value;
    }

    static int requestedDay(String prompt) {
        Matcher m=Pattern.compile("第([一二两三四五六七八九十0-9]+)天").matcher(TravelPlanCommand.masked(prompt));
        if(!m.find()) return -1;
        int day=TravelPlanConversation.number(m.group(1));
        if(day<1 || m.find()) throw new IllegalArgumentException("请一次比较一天的交通安排。");
        return day-1;
    }

    static JsonObject dayPath(DayEdit.Draft draft,int i,List<String> names) {
        if(i<0 || i>=draft.requests.size()) throw new IllegalArgumentException("请核对当前草稿的日期。");
        JsonObject req=draft.requests.get(i).deepCopy();
        JsonArray stops=req.getAsJsonArray("stops");
        if(stops.size()>3) throw new IllegalArgumentException("含住宿或返程每次最多4段，请分段查询。");
        List<JsonObject> nights=TripSchedule.nights(draft.schedule);
        int begin=i==0?1:nights.get(i-1).get("after").getAsInt();
        names.add(i==0?draft.path.get(0).getAttractionName():str(nights.get(i-1),"hotel"));
        for(int k=0;k<stops.size();k++) names.add(draft.path.get(begin+k).getAttractionName());
        names.add(i==nights.size()?str(draft.schedule,"finish"):str(nights.get(i),"hotel"));
        stops.add(req.remove("return_to"));
        req.remove("maps_version");
        req.remove("depart_at");
        req.remove("return_by");
        req.addProperty("tool","transport_zones");
        return req;
    }

    static String draftTime(JsonObject req,String field,String id) {
        if(!ZONES.contains(id)) return "";
        try {
            return local(format("yyyy-MM-dd'T'HH:mm:ss'Z'","UTC").parse(str(req,field)).getTime(),id);
        } catch (ParseException invalid) { return ""; }
    }

    static JsonObject path(List<TourTravelAttractionResult> stops) {
        if(stops.size()<2 || stops.size()>5) throw new IllegalArgumentException("每次比较 2–5 个地点，请指定一段或一对站点。");
        JsonObject req=route(stops,"","");
        req.remove("maps_version");
        req.remove("depart_at");
        req.addProperty("tool","transport_zones");
        return req;
    }

    static JsonObject request(JsonObject path,String from,String to,String startZone,String endZone,long now) {
        zone(endZone);
        long start=instant(from,startZone);
        if (start<now-60000 || start>now+100*DAY) throw new IllegalArgumentException("出发时间应在当前至未来100天内。");
        SimpleDateFormat utc=format("yyyy-MM-dd'T'HH:mm:ss'Z'","UTC");
        JsonObject req=path.deepCopy();
        req.addProperty("tool","transport");
        req.addProperty("depart_at",utc.format(new Date(start)));
        if(!to.isEmpty()) {
            long end=instant(to,endZone);
            if(end<=start || end>start+2*DAY) throw new IllegalArgumentException("按两地时区换算后，最晚到达需在出发后48小时内。");
            req.addProperty("arrive_by",utc.format(new Date(end)));
        }
        return req;
    }

    private static String duration(long seconds) {
        long minutes=(seconds+59)/60;
        return minutes<60?minutes+"分钟":(minutes/60)+"小时"+(minutes%60==0?"":minutes%60+"分钟");
    }

    private static String androidJoin(List<String> labels) {
        StringBuilder result=new StringBuilder();
        for(String label:labels) {
            if(result.length()>0)result.append(" · ");
            result.append(label);
        }
        return result.toString();
    }

    private static String badges(JsonObject option) {
        List<String> labels=new ArrayList<>();
        boolean transit=option.get("boardings").getAsInt()>0;
        for(JsonElement item:option.getAsJsonArray("objectives")) {
            switch(item.getAsString()) {
                case "walk_reference": labels.add("步行对照"); break;
                case "fastest": labels.add("最快"); break;
                case "least_walk": labels.add("少步行"); break;
                case "fewest_transfers": if(transit) labels.add("少换乘"); break;
            }
        }
        return androidJoin(labels)+(transit?"":"（全程步行）");
    }

    static int skipCandidate(JsonObject req,JsonObject result) {
        if (!req.has("arrive_by") || result.getAsJsonArray("options").size()==0) return -1;
        for(JsonElement row:result.getAsJsonArray("options"))
            if(row.getAsJsonObject().get("margin").getAsLong()>=0)return -1;
        JsonArray stops=req.getAsJsonArray("stops");
        int best=-1,minutes=0;
        for(int i=0;i<stops.size()-1;i++) {
            int stay=stops.get(i).getAsJsonObject().get("stay_minutes").getAsInt();
            if(stay>minutes){ minutes=stay; best=i; }
        }
        return best;
    }

    static String savings(JsonObject before, JsonObject after) {
        long old=Long.MAX_VALUE, updated=Long.MAX_VALUE;
        for(JsonElement row:before.getAsJsonArray("options")) old=Math.min(old,row.getAsJsonObject().get("at").getAsLong());
        for(JsonElement row:after.getAsJsonArray("options")) updated=Math.min(updated,row.getAsJsonObject().get("at").getAsLong());
        if(old==Long.MAX_VALUE || updated==Long.MAX_VALUE)return "无法核实节省时间。";
        long seconds=(old-updated)/1000;
        if(seconds==0)return "最早抵达时间不变。";
        return "与原候选最早抵达时间相比，"+(seconds>0?"提前":"推迟")
                +(Math.abs(seconds)<60?"不足1分钟":Math.abs(seconds)/60+"分钟")+"。";
    }

    static String describe(JsonObject data,List<String> names,String startZone,String endZone,String from,String to) {
        JsonArray options=data.getAsJsonArray("options");
        if(options==null || options.size()==0)
            return "第"+str(data,"failed_leg")+"段未取得可衔接的路线，无法核算全程。可调整时刻或分段查询。未修改计划。";
        StringBuilder text=new StringBuilder("交通方案 · 按原站序试算，未写入\n出发 ").append(from).append(" ").append(startZone);
        if(!to.isEmpty()) text.append("\n最晚到达 ").append(to).append(" ").append(endZone);
        text.append("\n按可用候选比较，优先满足时限并避开开放风险。终点只计抵达。");
        for(JsonElement row:options) {
            JsonObject opt=row.getAsJsonObject();
            JsonArray legs=opt.getAsJsonArray("legs");
            if(legs.size()!=names.size()-1)throw new IllegalArgumentException();
            text.append("\n\n**").append(badges(opt)).append("** · ").append(duration(opt.get("elapsed").getAsLong()))
                    .append("\n到达 ").append(local(opt.get("at").getAsLong(),endZone)).append(" ").append(endZone);
            if(!to.isEmpty()) {
                long margin=opt.get("margin").getAsLong();
                text.append(margin<0?" · 超时":" · 余量").append(margin>0 && margin<60?"不足1分钟":duration(margin<0?-margin:margin/60*60));
            }
            text.append("\n步行 ").append(str(opt,"meters")).append(" 米 · ").append(duration(opt.get("walking").getAsLong()))
                    .append(" · 候车 ").append(duration(opt.get("wait").getAsLong())).append(" · 乘车 ")
                    .append(str(opt,"boardings")).append(" 次 · 途中换乘 ").append(str(opt,"transfers")).append(" 次");
            if(opt.get("risks").getAsInt()>0)text.append("\n⚠ 仅作备选，有开放风险或未核实站点。");
            String prior=startZone;
            for(int i=0;i<legs.size();i++) {
                JsonObject leg=legs.get(i).getAsJsonObject();
                String dest=i==legs.size()-1?endZone:str(leg,"zone");
                if(!ZONES.contains(dest))dest="UTC";
                text.append("\n").append(names.get(i)).append(" → ").append(names.get(i+1))
                        .append(" · 步行 ").append(str(leg,"meters")).append(" 米");
                for(JsonElement item:leg.getAsJsonArray("rides")) {
                    JsonObject ride=item.getAsJsonObject();
                    String boardZone=str(ride,"boardZone"), alightZone=str(ride,"alightZone");
                    if (!ZONES.contains(boardZone)) boardZone=prior;
                    if (!ZONES.contains(alightZone)) alightZone=dest;
                    text.append("\n  ").append(str(ride,"line")).append(" ").append(str(ride,"from"))
                            .append(" ").append(local(ride.get("board").getAsLong(),boardZone)).append(" ").append(boardZone)
                            .append(" → ").append(str(ride,"to")).append(" ")
                            .append(local(ride.get("alight").getAsLong(),alightZone)).append(" ").append(alightZone);
                    if(!str(ride,"towards").isEmpty()) text.append(" · 往").append(str(ride,"towards"));
                    for(JsonElement operator:ride.getAsJsonArray("operators"))text.append("\n  ").append(operator.getAsString());
                }
                if(leg.has("fare"))text.append("\n  本段票价 ").append(str(leg,"fare"));
                if(leg.has("stay"))text.append("\n  ").append(local(leg.get("arrival").getAsLong(),dest)).append(" ").append(dest)
                        .append(" 到达 · ").append(str(leg,"hours")).append(" · 等开门 ")
                        .append(duration(leg.get("openingWait").getAsLong())).append(" · 停留 ").append(str(leg,"stay")).append("分钟");
                prior=dest;
            }
        }
        if(data.getAsJsonArray("missingTransit").size()>0)
            text.append("\n部分时段没有可核验的公交班次，涉及第 ").append(data.get("missingTransit")).append(" 段。");
        if(data.getAsJsonArray("missingWalk").size()>0)
            text.append("\n部分路段缺少步行对照，涉及第 ").append(data.get("missingWalk")).append(" 段。");
        return text.append("\n\nGoogle Maps · 上下车时刻按所标时区显示，班次和票价以现场为准。未核实末班车。步行路线可能缺少人行道或通道信息。").toString();
    }
}
