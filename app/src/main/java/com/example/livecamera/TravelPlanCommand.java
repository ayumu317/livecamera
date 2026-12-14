package com.example.livecamera;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Explicit requests typed by the user. Model output is never an action source. */
enum TravelPlanCommand {
    LIST, CREATE, DELETE, ADD_STOP, REMOVE_STOP, REPLACE_STOP, MOVE_STOPS, EDIT, MANAGE, CLARIFY, FIELD, APPLY_ROUTE, UNDO_ROUTE;

    private static final Pattern PLAN = Pattern.compile("待出行|行程|计划");
    private static final Pattern STOP = Pattern.compile("站点|景点|机位|地点|一站|第[一二两三四五六七八九十百零〇0-9]+站");
    private static final Pattern QUOTED = Pattern.compile("[「“\"]([^」”\"]{1,60})[」”\"]");

    private static final Pattern QUESTION = Pattern.compile(
            "别删|别改|别加|别动|不要|不用|不想|取消|不能|怎么|如何|为什么|恢复|误删|已删除|删除后|不删|不改|不加|没有权限|不允许|如果|假如|能否|是否|可不可以|能不能|会不会");
    private static final Pattern ADVICE = Pattern.compile(
            "优化|排程|路线建议|顺路|攻略|天气|开放时间|营业时间|附近|推荐|规划|生成|安排|设计");
    private static final Pattern REMOVE = Pattern.compile("删除|删掉|移除|删去|清空|删一下|删了|删第");
    private static final Pattern EDIT_FIELDS = Pattern.compile("编辑|改名|重命名|改为|改成|改到|修改|调整天数|出发日期|出发时间");
    private static final Pattern ADD = Pattern.compile("新建|新增|创建|建一[个份条]|加一[个条]|添加|增加|加到|追加到");
    private static final Pattern QUERY = Pattern.compile(
            "查询|查一下|查查|查找|列出|看看|查看|显示|有哪些|有什么|几个|多少|哪几|列一下|打开|看一下|帮我查|查下");

    static TravelPlanCommand parse(String prompt) {
        return parse(prompt, false);
    }

    static TravelPlanCommand parse(String prompt, boolean inConversation) {
        // A title is data, even if it contains an action such as “删除” or “新增”.
        String text = masked(prompt)
                .trim().replaceAll("[。！？!?，,\\s]+$", "");
        if (text.matches("(应用|采用|采纳|保存|另存)(这个|当前)?备选(路线|方案)?")) return APPLY_ROUTE;
        if (text.matches("撤销(刚才的)?(应用|保存|另存)?备选(路线|方案)?|恢复原路线")) return UNDO_ROUTE;
        boolean hasPlan = PLAN.matcher(text).find();
        boolean reference = TravelPlanConversation.referencesPlan(text);
        boolean stop = STOP.matcher(text).find();
        if (!hasPlan && text.matches(".*(模型|主题|设置|相机|手帐|日记|照片|识图|识别|解说|作品|草稿|任务|对话).*")) return null;
        if (text.matches(".*(当前识别|刚识别|这个机位|该机位|当前地点|这些机位).*(加入|添加到|加到).*")) return null;
        if (QUESTION.matcher(text).find() || ADVICE.matcher(text).find()
                || (!hasPlan && !(inConversation && (reference || stop || EDIT_FIELDS.matcher(text).find()
                || text.matches(".*(加一站|加上|添加|加个|追加|加到|加入).+"))))) {
            return null;
        }
        if (text.matches(".*(查询|查看|列出).*(删除|新增|添加)记录.*")) return null;
        if (text.endsWith("吗")) return QUERY.matcher(text).find() && !REMOVE.matcher(text).find()
                && !ADD.matcher(text).find() && !EDIT_FIELDS.matcher(text).find() ? LIST : null;
        boolean remove = REMOVE.matcher(text).find();
        boolean renameStop = stop && text.matches(".*第.+站(改成|改为).+");
        boolean edit = !renameStop && EDIT_FIELDS.matcher(text).find()
                && !text.matches(".*(查看|查询|看看|查一下).*出发(日期|时间).*");
        boolean add = ADD.matcher(text).find() || text.matches(".*(加一站|加上|加个|追加一站).*");
        if ((remove || add || edit) && (prompt.trim().matches(".*[?？]$") || text.contains("可以吗"))) return null;
        boolean move = text.matches(".*(移到|挪到|搬到|转移|移动到|移至).*");
        boolean replace = renameStop || text.matches(".*(替换|换成|换掉).*");
        if (!remove && !add && !edit && !move && !replace && QUERY.matcher(text).find()) return LIST;
        if ((move || replace) && (remove || add || edit || prompt.trim().matches(".*[?？]$"))) return CLARIFY;
        if (move && !replace && stop) return MOVE_STOPS;
        if (text.matches(".*(批量|全都|全部|所有|清空|一起删|都删|并且|然后|顺便|再删|同时).*")
                || (remove && (add || edit)) || (edit && add)
                || TravelPlanConversation.multipleTargets(text)) return CLARIFY;
        if (replace && stop) return REPLACE_STOP;
        if (move || replace) return CLARIFY;
        stop = stop || text.matches(".*(计划|行程)(里|中|内).+");
        if (edit) return stop ? CLARIFY : EDIT;
        if (remove) {
            if (stop || text.matches(".*(行程|计划)的.+") || text.matches(".*从.+(行程|计划).*移除.*")) {
                return REMOVE_STOP;
            }
            if (text.matches(".*(最后|倒数|前几|第.+[至到]).*") && !stop) return CLARIFY;
            return hasPlan || reference ? DELETE : CLARIFY;
        }
        // Keep "帮我加入待出行行程" on the existing context-based proposal flow.
        if (text.matches(".*(把|将).+加入.*(行程|计划).*")) return ADD_STOP;
        if (add || (!hasPlan && text.contains("加入"))) {
            return !hasPlan || stop || text.matches(".*(添加到|加到|加入|追加到).*") ? ADD_STOP : CREATE;
        }
        if (text.matches("(我的)?(待出行(计划)?|行程(列表)?|计划列表)")) {
            return LIST;
        }
        if (text.contains("管理")) return MANAGE;
        return reference && text.matches("(选|就|要|看|看下|打开|查看|刚才的?)?第[一二两三四五六七八九十百0-9]+(个|份|条)(计划|行程)?") ? LIST : null;
    }

    static String masked(String prompt) {
        return QUOTED.matcher(prompt).replaceAll("标题");
    }

    static String quotedName(String prompt) {
        Matcher matcher = QUOTED.matcher(prompt);
        return matcher.find() ? matcher.group(1) : "";
    }
}
