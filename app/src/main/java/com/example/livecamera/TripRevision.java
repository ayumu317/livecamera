package com.example.livecamera;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import static com.example.livecamera.TravelFieldQuery.*;

/** Work on an isolated candidate. Published versions never receive pending edits. */
final class TripRevision {
    private static final String N = "([一二两三四五六七八九十0-9]{1,3})";
    private static final String DAY = "第" + N + "天的?";
    private static final String STOP = "第" + N + "(?:站|个机位|个景点)";
    private static final Pattern MOVE = Pattern.compile(DAY + STOP + "(?:挪到|移动到|移到|移至|放到|调到)第" + N
            + "天(?:的)?(?:第" + N + "站|(上午|早上|最前面|最后|末尾))?");
    private static final Pattern REMOVE = Pattern.compile(DAY + "(?:删除|去掉|取消|移除|跳过|不去)" + STOP);
    private static final Pattern REPLACE = Pattern.compile(DAY + STOP + "(?:改成|换成|替换为|换为|改为)(.+)");
    private static final Pattern ADD = Pattern.compile(DAY + "(?:新增|加上|添加|加|增加)(?:一站|一个机位|一个景点)?[：:]?(.+)");
    private static final Pattern HOTEL = Pattern.compile("第" + N + "晚(?:的)?(?:住宿点|酒店|住宿)?(?:更换为|换成|改成|换到|改到|改住|住在|换一家|换)(.*)");
    private static final Pattern RELATIVE = Pattern.compile("(?:" + DAY + ")?(出发时间|出发|返程时间|返程|到店时间|到店)?(?:再)?(提前|早|晚|推迟|延后)(半小时|一刻钟|"
            + N + "(?:个)?(?:小时|分钟))(出发|返程|到店)?");
    private static final Pattern REVERSED = Pattern.compile("(删除|去掉|取消|移除|跳过|不去)" + DAY + STOP);
    private static final Pattern PIN = Pattern.compile("(锁定|解锁)"+DAY+STOP);
    private static final Pattern LOCK = Pattern.compile("(锁定|解锁)第"+N+"天");
    private static final Pattern RAIN = Pattern.compile("第"+N+"天(?:下雨了?|有雨|雨天)?[，,]?(?:把)?(?:室外|户外)(?:机位|站点|景点)?(?:换成|改成|替换为)室内(?:的|机位|站点|景点)?");
    private static final Pattern RESTORE = Pattern.compile("恢复到?第" + N + "版");
    private static final String UNDO = "撤销|撤销上一步|撤销上次修改|撤销刚才的修改|撤销修改|回退|回退一步|回到上一版|恢复到?上一版|恢复到?上一个方案";
    private static final String REDO = "重做|恢复撤销|恢复刚才撤销的修改|恢复下一版|恢复到?下一个方案";
    private static final String LIST = "查看版本|版本历史|查看历史版本|查看草稿|查看当前草稿|对比上一版";

    static String clean(String text) {
        String s = text.trim().replace(" ","").replaceFirst("^(?:请帮我|帮我|请)?(?:只)?(?:把|将)?","")
                .replaceFirst("[。！!]$","").replaceFirst("[，,]?(?:其他|其它|其余)(?:日期|天|两天|的安排)(?:保持)?(?:不变|别动|不动)$","")
                .replaceFirst("^(?:刚才那个方案|还是|刚才的方案)?(?:还是)?太赶了?[，,]?", "");
        Matcher reversed = REVERSED.matcher(s);
        if (reversed.matches()) return "第"+reversed.group(2)+"天"+reversed.group(1)+"第"+reversed.group(3)+"站";
        return s;
    }

    static boolean explicitEdit(String text) {
        String s=clean(text);
        return PIN.matcher(s).matches() || MOVE.matcher(s).matches() || REMOVE.matcher(s).matches() || ADD.matcher(s).matches()
                || REPLACE.matcher(s).matches() || HOTEL.matcher(s).matches() || RAIN.matcher(s).matches()
                || LOCK.matcher(s).matches() || (s.startsWith("第") && RELATIVE.matcher(s).matches());
    }

    static boolean accepts(String text) {
        String s = clean(text);
        return explicitEdit(text) || historyCommand(s) || RELATIVE.matcher(s).matches() || s.matches("第"+N+"(?:天|晚).*(?:站|机位|酒店|住宿|换|删|挪|添加|新增|移到|提前|推迟|延后|室内).*");
    }

    static boolean historyCommand(String s) {
        return s.matches(UNDO) || s.matches(REDO) || s.matches(LIST) || RESTORE.matcher(s).matches();
    }

    static final class History {
        private final List<DayEdit.Draft> snapshots = new ArrayList<>();
        private int cursor = -1;
        private int first = 1;

        void clear() { snapshots.clear(); cursor = -1; first = 1; }

        void add(DayEdit.Draft next) {
            snapshots.subList(cursor+1, snapshots.size()).clear();
            snapshots.add(next);
            if (snapshots.size() > 20) { snapshots.remove(0); first++; }
            cursor = snapshots.size()-1;
        }

        int version() { return first+cursor; }

        DayEdit.Draft select(String s) {
            int target = cursor;
            Matcher m = RESTORE.matcher(s);
            if (s.matches(UNDO)) target--;
            else if (s.matches(REDO)) target++;
            else if (m.matches()) target = number(m.group(1))-first;
            if (target<0 || target>=snapshots.size()) throw invalid("没有可切换的版本，可说「查看版本」。");
            cursor = target;
            return snapshots.get(cursor);
        }

        String comparison() {
            if (cursor<1) return "当前是最早保留版本。";
            return "上一版\n"+itinerary(snapshots.get(cursor-1))+"\n本版变化 · "+snapshots.get(cursor).change+"\n当前安排";
        }

        String overview() {
            StringBuilder list = new StringBuilder("本次分日试算（最多保留20版）");
            for (int i=0; i<snapshots.size(); i++)
                list.append("\n").append(i==cursor ? "当前 · " : "").append("第").append(first+i)
                        .append("版  ").append(snapshots.get(i).change);
            return list.append("\n可说「撤销上一步」「重做」或「恢复到第2版」。修改旧版本会替换其后的版本。").toString();
        }
    }

    private static IllegalArgumentException invalid(String message) { return new IllegalArgumentException(message); }
    private static int number(String s) { return TravelPlanConversation.number(s); }

    final DayEdit.Draft base, next;
    final List<Integer> affected = new ArrayList<>();
    private final List<JsonObject> nights;
    private final List<List<TourTravelAttractionResult>> days = new ArrayList<>();
    String query;
    boolean hotel, lockOnly, rain;
    private int row = -1;
    private int day;
    private int morning = -1;

    TripRevision(DayEdit.Draft base, String prompt) {
        this.base = base;
        next = base.copy();
        nights = TripSchedule.nights(next.schedule);
        int begin=0;
        for (int i=0; i<=nights.size(); i++) {
            int end = i==nights.size() ? base.path.size() : nights.get(i).get("after").getAsInt();
            days.add(new ArrayList<>(base.path.subList(begin,end)));
            begin=end;
        }
        String s=clean(prompt);
        Matcher move=MOVE.matcher(s), remove=REMOVE.matcher(s), add=ADD.matcher(s), replace=REPLACE.matcher(s),
                lodging=HOTEL.matcher(s), relative=RELATIVE.matcher(s);
        Matcher lock=LOCK.matcher(s), indoor=RAIN.matcher(s);
        Matcher pin=PIN.matcher(s);
        if (pin.matches()) {
            day=index(pin.group(2));
            TourTravelAttractionResult stop=days.get(day).get(stop(pin.group(3)));
            boolean changed=pin.group(1).equals("锁定")?next.pinned.add(stop):next.pinned.remove(stop);
            if (!changed) throw invalid("该站已是指定状态。");
            next.change=pin.group(1)+"第"+(day+1)+"天第"+number(pin.group(3))+"站「"+stop.getAttractionName()+"」";
            lockOnly=true;
        } else if (lock.matches()) {
            int i=index(lock.group(2));
            boolean changed=lock.group(1).equals("锁定")?next.locked.add(i):next.locked.remove(i);
            if (!changed) throw invalid("该日期已是指定状态。");
            next.change=lock.group(1)+"第"+(i+1)+"天";
            lockOnly=true;
        } else if (indoor.matches()) {
            day=index(indoor.group(1));
            rain=true;
            query="";
        } else if (move.matches()) {
            day=index(move.group(1));
            int dest=index(move.group(3));
            int source=stop(move.group(2));
            TourTravelAttractionResult item=days.get(day).remove(source);
            List<TourTravelAttractionResult> target=days.get(dest);
            int pos=move.group(4)!=null ? number(move.group(4))-1 :
                    Arrays.asList("上午","早上","最前面").contains(move.group(5)) ? (dest==0?1:0) : target.size();
            if (pos<(dest==0?1:0) || pos>target.size()) throw invalid("请核对目标站序，首日起点固定。");
            target.add(pos,item);
            next.change="将「"+item.getAttractionName()+"」从第"+(day+1)+"天第"+(source+1)+"站移到第"+(dest+1)+"天第"+(pos+1)+"站";
            if ("上午".equals(move.group(5)) || "早上".equals(move.group(5))) {
                morning=dest;
                next.change+="（当天首个游览点，上午抵达）";
            }
            rebuild(dest);
        } else if (remove.matches()) {
            day=index(remove.group(1));
            int pos=stop(remove.group(2));
            next.change="第"+(day+1)+"天移除「"+days.get(day).remove(pos).getAttractionName()+"」";
            rebuild(day);
        } else if (lodging.matches() || add.matches() || replace.matches()) {
            hotel=lodging.matches();
            Matcher m=hotel?lodging:add.matches()?add:replace;
            day=index(m.group(1));
            if (hotel && day>=nights.size()) throw invalid("请核对住宿晚数。");
            if (m==replace) row=stop(m.group(2));
            query=m.group(m.groupCount()).trim();
            if (query.matches(".*[，,。；;！？?].*|.*(再把|然后|顺便|并且|并将|并删除|再加|再删|不要).*"))
                throw invalid("请一次只修改一处，并给出具体地点。");
            if (query.matches("酒店|一家酒店|住宿|室内|室内的|室内机位|一站|一个机位")) query="";
        } else {
            clock(relative.matches()?relativeTime(relative):s);
        }
    }

    String[] rainChoices() {
        List<TourTravelAttractionResult> list=days.get(day);
        String[] labels=new String[list.size()-(day==0?1:0)];
        for (int i=0;i<labels.length;i++) labels[i]=list.get(i+(day==0?1:0)).getAttractionName();
        return labels;
    }

    void rainChoice(int index) { row=stop(Integer.toString(index+(day==0?2:1))); }

    private int index(String value) {
        int i=number(value)-1;
        if (i<0 || i>=days.size()) throw invalid("请核对日期，当前共"+days.size()+"天。");
        return i;
    }

    private int stop(String value) {
        int pos=number(value)-1;
        if (day==0 && pos==0) throw invalid("第一天第一站是固定出发点。");
        if (pos<0 || pos>=days.get(day).size()) throw invalid("第"+(day+1)+"天共"+days.get(day).size()+"站，请核对当天站序。");
        return pos;
    }

    private String relativeTime(Matcher m) {
        int i=m.group(1)==null ? base.focus : index(m.group(1));
        if (i<0) throw invalid("请先说明哪一天，例如「第二天再晚一小时出发」。");
        if (m.group(2)!=null && m.group(6)!=null) throw invalid("请一次只调整一个时间。");
        String kind=m.group(2)==null?m.group(6):m.group(2);
        boolean start=kind==null ? (m.group(1)!=null || base.departure) : kind.startsWith("出发");
        if (!start && kind!=null && kind.startsWith("到店")==(i==nights.size()))
            throw invalid("中间日请指定到店时间，最后一天请指定返程时间。");
        int minutes=m.group(5)==null ? ("半小时".equals(m.group(4))?30:15)
                : number(m.group(5))*(m.group(4).endsWith("小时")?60:1);
        String old=time(i,start);
        int at=Integer.parseInt(old.substring(11,13))*60+Integer.parseInt(old.substring(14));
        at+=m.group(3).matches("早|提前")?-minutes:minutes;
        if (minutes<=0 || at<0 || at>=1440) throw invalid("调整会跨日或时长无效，请明确日期与时间。");
        return String.format(Locale.US,"第%d天%02d:%02d%s",i+1,at/60,at%60,start?"出发":i==nights.size()?"返程":"到店");
    }

    private String time(int i, boolean start) {
        if (start) return i==0?str(base.schedule,"from"):str(nights.get(i-1),"resume");
        return i==nights.size()?str(base.schedule,"by"):str(nights.get(i),"checkIn");
    }

    private void clock(String text) {
        DayEdit edit;
        try { edit=new DayEdit(text,base.schedule,base.requests); }
        catch (IllegalArgumentException bad) { throw bad; }
        catch (Exception bad) { throw invalid("时间无效，请核对日期和时区。"); }
        next.change="第"+(edit.index+1)+"天"+(edit.start?"出发":edit.index==nights.size()?"返程":"到店")
                +" "+time(edit.index,edit.start).substring(11)+" → "+edit.clock;
        next.schedule=edit.schedule;
        next.requests.set(edit.index,edit.request);
        next.departure=edit.start;
        mark(edit.index);
    }

    void choose(JsonObject point, String label) {
        if (rain && row<0) throw invalid("请先选定一个需要替换的室外站点。");
        if (label.isEmpty() || label.length()>200) throw invalid("请选用更短且明确的地点名称。");
        if (hotel) {
            JsonObject night=nights.get(day);
            next.departure=true;
            next.change="第"+(day+1)+"晚住宿由「"+str(night,"hotel")+"」改为「"+label+"」";
            night.addProperty("hotel",label);
            next.requests.get(day).add("return_to",point.deepCopy());
            next.requests.get(day+1).add("start",point.deepCopy());
            mark(day);
            mark(day+1);
        } else {
            List<TourTravelAttractionResult> list=days.get(day);
            JsonObject ref=point.deepCopy();
            ref.addProperty("role","场馆或景点");
            int stay=row<0 ? 15 : point(list.get(row)).get("stay_minutes").getAsInt();
            ref.addProperty("stay_minutes",stay);
            JsonObject data=new JsonObject();
            data.addProperty("attraction_name",label);
            data.addProperty("map_ref",ref.toString());
            if (ref.has("latitude")) {
                data.add("latitude",ref.get("latitude"));
                data.add("longitude",ref.get("longitude"));
            }
            TourTravelAttractionResult stop=new Gson().fromJson(data,TourTravelAttractionResult.class);
            String action;
            if (row<0) { list.add(stop); action="末尾新增"; }
            else action="将「"+list.set(row,stop).getAttractionName()+"」替换为";
            next.change="第"+(day+1)+"天"+action+"「"+label+"」，停留"+stay+"分钟";
            rebuild(day);
        }
    }

    private void rebuild(int dest) {
        next.departure=true;
        List<JsonObject> originalNights=TripSchedule.nights(base.schedule);
        int begin=0;
        for (int i=0;i<days.size();i++) {
            int end=i==originalNights.size()?base.path.size():originalNights.get(i).get("after").getAsInt();
            for (int k=begin;k<end;k++) {
                TourTravelAttractionResult old=base.path.get(k);
                if (base.pinned.contains(old) && (k-begin>=days.get(i).size() || days.get(i).get(k-begin)!=old))
                    throw invalid("将改变已锁定的第"+(i+1)+"天第"+(k-begin+1)+"站「"+old.getAttractionName()+"」，请先解锁。");
            }
            begin=end;
        }
        next.path.clear();
        Set<String> names=new HashSet<>();
        for (int i=0; i<days.size(); i++) {
            List<TourTravelAttractionResult> list=days.get(i);
            int first=i==0?1:0;
            if (list.size()<=first) throw invalid("每天至少保留一个游览点，请先补充该日安排。");
            if (list.size()-first>6) throw invalid("每天最多试算6个游览点。");
            next.path.addAll(list);
            if (i<nights.size()) nights.get(i).addProperty("after",next.path.size());
            if (i==day || i==dest) {
                JsonArray stops=new JsonArray();
                for (int n=first; n<list.size(); n++) stops.add(point(list.get(n)));
                next.requests.get(i).add("stops",stops);
            }
        }
        if (next.path.size()>12) throw invalid("另存最多支持12站。");
        for (TourTravelAttractionResult item:next.path)
            if (!names.add(item.getAttractionName().trim())) throw invalid("出现同名站点，请核对新地点。");
        mark(day);
        if (dest!=day) mark(dest);
    }

    private void mark(int i) {
        if (next.locked.contains(i)) throw invalid("第"+(i+1)+"天已锁定，请先解锁该日。");
        next.focus=i;
        if (base.requests.get(i).equals(next.requests.get(i)) && i!=morning) return;
        affected.add(i);
        next.verified.set(i,false);
    }

    List<TourTravelAttractionResult> segment(int i) {
        int start=i==0?0:nights.get(i-1).get("after").getAsInt()-1;
        int end=i==nights.size()?next.path.size():nights.get(i).get("after").getAsInt();
        return next.path.subList(start,end);
    }

    boolean verifyDay(int i, JsonObject response) {
        if (!affected.contains(i) || !RouteDialogue.verified(response,true)) return false;
        JsonObject trip=response.getAsJsonObject("current");
        JsonArray items=trip.getAsJsonArray("items");
        if (items.size()!=next.requests.get(i).getAsJsonArray("stops").size()) return false;
        if (i==morning) {
            JsonObject first=items.get(0).getAsJsonObject();
            String date=time(i,true).substring(5,10);
            String arrival=str(first,"arrive");
            if (!arrival.matches(date+" (0[0-9]|1[01]):[0-5][0-9]")) return false;
        }
        next.verified.set(i,true);
        return true;
    }

    boolean ready() {
        if (affected.isEmpty()) return false;
        for (int i:affected) if (!next.verified.get(i)) return false;
        return true;
    }

    String describeDay(int i, JsonObject response) {
        String origin=i==0?next.path.get(0).getAttractionName():str(nights.get(i-1),"hotel");
        return describe(response,segment(i),origin).replace("返回起点",i==nights.size()?"返回"+str(next.schedule,"finish"):"到住宿点");
    }

    static String itinerary(DayEdit.Draft draft) {
        StringBuilder out=new StringBuilder(TripSchedule.summary(draft.schedule));
        List<JsonObject> nights=TripSchedule.nights(draft.schedule);
        int start=0;
        for(int i=0;i<=nights.size();i++) {
            int end=i==nights.size()?draft.path.size():nights.get(i).get("after").getAsInt();
            out.append("\n第").append(i+1).append("天");
            if (draft.locked.contains(i)) out.append("（锁定）");
            for(int n=start;n<end;n++) {
                out.append(" · ").append(n-start+1).append(". ").append(draft.path.get(n).getAttractionName());
                if (draft.pinned.contains(draft.path.get(n))) out.append("（锁定）");
            }
            start=end;
        }
        return out.toString();
    }
}
