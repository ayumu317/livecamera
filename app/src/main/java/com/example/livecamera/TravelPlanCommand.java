package com.example.livecamera;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Explicit requests typed by the user. Model output is never an action source. */
enum TravelPlanCommand {
    LIST, CREATE, DELETE, ADD_STOP, REMOVE_STOP, MANAGE;

    private static final Pattern PLAN = Pattern.compile("待出行|行程|计划");
    private static final Pattern STOP = Pattern.compile("站点|景点|机位|地点|一站|第[一二三四五六七八九十0-9]+站");
    private static final Pattern QUOTED = Pattern.compile("[「“\"]([^」”\"]{1,60})[」”\"]");

    private static final Pattern QUESTION = Pattern.compile(
            "别删|不要|不用|不想|取消|不能|怎么|如何|为什么|恢复|误删|已删除|删除后|别动|不删|没有权限|不允许|如果|假如|能否|是否");
    private static final Pattern ADVICE = Pattern.compile(
            "优化|排程|路线建议|顺路|攻略|天气|开放时间|营业时间|附近|推荐|规划|生成|安排|设计");
    private static final Pattern REMOVE = Pattern.compile("删除|删掉|移除|删去|清空|删一下|删了");
    private static final Pattern ADD = Pattern.compile("新建|新增|创建|建一[个份条]|加一[个条]|添加|增加|加到|追加到");
    private static final Pattern QUERY = Pattern.compile(
            "查询|查一下|查查|查找|列出|看看|查看|显示|有哪些|有什么|几个|多少|哪几|列一下|打开|看一下|帮我查|查下");

    static TravelPlanCommand parse(String prompt) {
        // A title is data, even if it contains an action such as “删除” or “新增”.
        String text = QUOTED.matcher(prompt).replaceAll("标题")
                .trim().replaceAll("[。！？!?，,\\s]+$", "");
        if (!PLAN.matcher(text).find() || QUESTION.matcher(text).find() || ADVICE.matcher(text).find()) {
            return null;
        }
        if (text.matches(".*(查询|查看|列出).*(删除|新增|添加)记录.*")) return null;
        if (text.endsWith("吗")) return QUERY.matcher(text).find() && !REMOVE.matcher(text).find()
                && !ADD.matcher(text).find() ? LIST : null;
        boolean stop = STOP.matcher(text).find() || text.matches(".*(计划|行程)(里|中|内).+");
        if (REMOVE.matcher(text).find()) {
            if (stop || text.matches(".*(行程|计划)的.+") || text.matches(".*从.+(行程|计划).*移除.*")) {
                return REMOVE_STOP;
            }
            return DELETE;
        }
        // Keep "帮我加入待出行行程" on the existing context-based proposal flow.
        if (text.matches(".*(当前识别|刚识别|这个机位|该机位|当前地点|这些机位).*(加入|添加到|加到).*")) return null;
        if (text.matches(".*(把|将).+加入.*(行程|计划).*")) return ADD_STOP;
        if (ADD.matcher(text).find()) {
            return stop || text.matches(".*(添加到|加到|加入|追加到).*") ? ADD_STOP : CREATE;
        }
        if (QUERY.matcher(text).find() || text.matches("(我的)?(待出行(计划)?|行程(列表)?|计划列表)")) {
            return LIST;
        }
        return text.contains("管理") ? MANAGE : null;
    }

    static String quotedName(String prompt) {
        Matcher matcher = QUOTED.matcher(prompt);
        return matcher.find() ? matcher.group(1) : "";
    }
}
