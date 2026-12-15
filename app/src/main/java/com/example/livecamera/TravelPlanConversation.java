package com.example.livecamera;

import com.google.gson.Gson;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Only references from the currently visible conversation, never reconstructed from model text. */
final class TravelPlanConversation {
    private static final String NUMBER = "([一二两三四五六七八九十百零〇0-9]+)";
    private static final Pattern PLAN_INDEX = Pattern.compile("第" + NUMBER + "(?:个|份|条)(?!站点|景点|机位|地点)");
    private static final Pattern STOP_INDEX = Pattern.compile("第" + NUMBER + "(?:站|个(?:站点|景点|机位|地点))");
    private static final Pattern MOVE_TO = Pattern.compile("移动到|挪到|搬到|转移到|移到|移至");
    private static final Pattern THIS_PLAN = Pattern.compile("这[个份条]|那[个份条]|[这那](?:计划|行程)|当前(?:的)?(?:计划|行程)|刚才(?:的)?(?:计划|行程)|它");
    private static final Pattern ADD_NAME = Pattern.compile(
            "(?:加一站|加上|加个|追加|添加|新增|增加|加入)(?:一个|一处|一站)?(?:站点|机位|地点|景点)?[：: ]*([^，。！？,!?]+)$");
    private final List<TourTravelPlanResult> displayed = new ArrayList<>();
    private TourTravelPlanOverviewResult detail;
    RouteDialogue route = new RouteDialogue();
    TravelRouteCopy alternative;
    TourTravelPlanOverviewResult savedCopy;
    private String chat;
    private String login;

    void bind(String chat, String login) {
        if (!Objects.equals(this.chat, chat) || !Objects.equals(this.login, login)) clear();
        this.chat = chat;
        this.login = login;
    }

    void clear() {
        route = new RouteDialogue();
        alternative = null;
        savedCopy = null;
        displayed.clear();
        detail = null;
    }

    void showList(List<TourTravelPlanResult> plans) {
        route = new RouteDialogue();
        alternative = null;
        savedCopy = null;
        displayed.clear();
        displayed.addAll(plans);
        detail = null;
    }

    void showDetail(TourTravelPlanOverviewResult data) {
        route = new RouteDialogue();
        alternative = null;
        savedCopy = null;
        detail = data;
    }

    boolean hasContext() {
        return !displayed.isEmpty() || detail != null;
    }

    TourTravelPlanResult currentDetail() {
        return detail == null ? null : detail.getPlan();
    }

    static boolean referencesPlan(String text) {
        return PLAN_INDEX.matcher(text).find() || THIS_PLAN.matcher(text).find();
    }

    static boolean multipleTargets(String text) {
        Matcher plans = PLAN_INDEX.matcher(text);
        Matcher stops = STOP_INDEX.matcher(text);
        return (plans.find() && plans.find()) || (stops.find() && stops.find())
                || text.matches(".*第[一二两三四五六七八九十0-9]+[、和与及到至,，][一二两三四五六七八九十0-9]+.*");
    }

    static int number(String value) {
        if (value.matches("[0-9]{1,6}")) return Integer.parseInt(value);
        String digits = "零一二三四五六七八九";
        value = value.replace('两', '二');
        if (value.matches("[一二三四五六七八九]?十[一二三四五六七八九]?")) {
            int tens = value.indexOf('十');
            return (tens == 0 ? 10 : digits.indexOf(value.charAt(0)) * 10)
                    + (tens == value.length() - 1 ? 0 : digits.indexOf(value.charAt(tens + 1)));
        }
        return value.length() == 1 ? digits.indexOf(value) : -1;
    }

    static int stopNumber(String prompt) {
        Matcher match = STOP_INDEX.matcher(TravelPlanCommand.masked(prompt));
        return match.find() ? Math.max(0, number(match.group(1))) : -1;
    }

    /** Null means show the picker. An invalid explicit reference must never fall back to a different plan. */
    TourTravelPlanResult resolve(String prompt, TravelPlanCommand command) {
        String text = TravelPlanCommand.masked(prompt);
        if (command == TravelPlanCommand.MOVE_STOPS) {
            text = MOVE_TO.split(text, 2)[0];
            if (!referencesPlan(text) && (detail == null || text.matches(".*(标题|的.+(站点|机位|景点)).*"))) {
                return null;
            }
        }
        Matcher index = PLAN_INDEX.matcher(text);
        if (index.find()) {
            if (command == TravelPlanCommand.DELETE && detail != null && !text.matches(".*(行程|计划|待出行).*")) {
                throw new IllegalArgumentException("请明确是移除某一站，还是删除整份计划。未修改行程。");
            }
            int position = number(index.group(1));
            if (position < 1 || position > displayed.size()) {
                throw new IllegalArgumentException("刚才的列表中没有这个序号。请先查询待出行计划，再按列表中的编号选择。");
            }
            TourTravelPlanResult selected = displayed.get(position - 1);
            String name = TravelPlanCommand.quotedName(prompt);
            if (!name.isEmpty() && (command == TravelPlanCommand.DELETE || command == TravelPlanCommand.LIST)
                    && !name.equals(selected.getPlanName())) {
                throw new IllegalArgumentException("序号和行程名称不一致，请重新查看计划列表。");
            }
            return selected;
        }
        boolean implicit = !text.matches(".*(行程|计划|待出行).*");
        boolean specificStop = stopNumber(text) != -1;
        boolean thisPlan = THIS_PLAN.matcher(text).find();
        if (thisPlan || (implicit && (command != TravelPlanCommand.LIST || specificStop))
                || (specificStop && text.matches(".*(从行程中|计划里的|行程里的|行程的|计划的)第.+") && detail != null)) {
            if (detail == null) throw new IllegalArgumentException("请先查看一份计划的详情，比如「查看第二个计划」，再指定要操作的站点或行程。");
            return detail.getPlan();
        }
        return null;
    }

    static String replacementName(String prompt) {
        String[] parts = prompt.split("换成|替换为|改成|改为", 2);
        if (parts.length < 2) return "";
        String quoted = TravelPlanCommand.quotedName(parts[1]);
        return quoted.isEmpty() ? parts[1].trim().replaceAll("[。！!]+$", "") : quoted;
    }

    boolean matchesDisplayedStops(TourTravelPlanOverviewResult latest) {
        return detail != null && detail.getPlan().getId() == latest.getPlan().getId()
                && sameSnapshot(detail, latest);
    }

    static boolean sameSnapshot(TourTravelPlanOverviewResult a, TourTravelPlanOverviewResult b) {
        Gson gson = new Gson();
        return gson.toJsonTree(a).equals(gson.toJsonTree(b));
    }

    static String addedStopName(String prompt) {
        String quoted = TravelPlanCommand.quotedName(prompt);
        Matcher addition = ADD_NAME.matcher(prompt.trim().replaceAll("[。！!]+$", ""));
        if (!addition.find()) return "";
        String title = addition.group(1).trim();
        if (!quoted.isEmpty() && title.contains(quoted)) return quoted;
        if (title.matches(".*(计划|行程|机位|站点|地点|一站|第.+个).*") || title.startsWith("到")) return "";
        return title;
    }
}
