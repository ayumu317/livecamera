package com.example.livecamera;

import android.content.Intent;
import com.google.gson.JsonObject;
import android.text.InputType;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** One user request, bound to the login and screen that initiated it. */
final class TravelPlanActions {
    private final AppCompatActivity activity;
    private final TourAuthSession auth;
    private final TourInfoApiClient client;
    private final String sessionCredential;
    private final BooleanSupplier current;
    private final Consumer<String> reply;
    private final Runnable changed;
    private final TravelPlanConversation conversation;
    private final boolean inChat;
    private String prompt = "";

    TravelPlanActions(AppCompatActivity activity, TourAuthSession auth, TourInfoApiClient client,
                      BooleanSupplier current, Consumer<String> reply, Runnable changed) {
        this(activity, auth, client, current, reply, changed, null);
    }

    TravelPlanActions(AppCompatActivity activity, TourAuthSession auth, TourInfoApiClient client,
                      BooleanSupplier current, Consumer<String> reply, Runnable changed,
                      TravelPlanConversation conversation) {
        this.activity = activity;
        this.auth = auth;
        this.client = client;
        this.sessionCredential = auth.getToken();
        this.current = current;
        this.reply = reply;
        this.changed = changed;
        this.inChat = conversation != null;
        this.conversation = inChat ? conversation : new TravelPlanConversation();
    }

    private boolean active() {
        return !activity.isFinishing() && !activity.isDestroyed() && current.getAsBoolean()
                && auth.isLoggedIn() && sessionCredential != null && sessionCredential.equals(auth.getToken());
    }

    private <T> TourInfoApiClient.ApiCallback<T> callback(Consumer<T> success) {
        return new TourInfoApiClient.ApiCallback<T>() {
            @Override public void onSuccess(T result) {
                activity.runOnUiThread(() -> {
                    if (active()) success.accept(result);
                });
            }

            @Override public void onFailure(Exception error) {
                activity.runOnUiThread(() -> {
                    if (!active()) return;
                    if (error instanceof TourInfoApiClient.PlanConflict) {
                        stale();
                        return;
                    }
                    if (error instanceof TourInfoApiClient.Unauthenticated || !conversation.route.editing(prompt))
                        conversation.clear();
                    reply.accept(error instanceof TourInfoApiClient.Unauthenticated
                            ? "登录已失效，请重新登录后查询。"
                            : "未能确认云端行程状态，请刷新后核对，再决定是否重试。");
                    changed.run();
                });
            }
        };
    }

    void handle(TravelPlanCommand command, String prompt, int originPlan) {
        this.prompt = prompt;
        if (!auth.isLoggedIn()) {
            conversation.clear();
            reply.accept("请先登录巡礼账号，再管理本人的待出行计划。");
            return;
        }
        if (command == TravelPlanCommand.FIELD && conversation.route.editing(prompt)
                && conversation.route.draft==null && TripRevision.explicitEdit(prompt)) {
            reply.accept("请先完成分日试算。已有云端安排可说「按原安排重排」。未修改行程。");
            return;
        }
        if (command == TravelPlanCommand.APPLY_ROUTE || command == TravelPlanCommand.UNDO_ROUTE) {
            routeAction(command, originPlan);
            return;
        }
        if (command == TravelPlanCommand.CLARIFY) {
            reply.accept("请一次指定一个操作。可以先说「查询我的行程」，再选一份计划查看详情。未修改任何行程。");
            return;
        }
        if (command == TravelPlanCommand.MANAGE) {
            TravelPlanCommand[] commands = {TravelPlanCommand.LIST, TravelPlanCommand.CREATE,
                    TravelPlanCommand.EDIT, TravelPlanCommand.ADD_STOP, TravelPlanCommand.REMOVE_STOP,
                    TravelPlanCommand.REPLACE_STOP, TravelPlanCommand.MOVE_STOPS, TravelPlanCommand.DELETE};
            new MaterialAlertDialogBuilder(activity).setTitle("我的待出行计划")
                    .setItems(new String[]{"查看行程详情", "新建计划", "修改行程信息", "新增站点", "移除站点",
                                    "替换站点", "移动到其他计划", "删除整份计划"},
                            (dialog, index) -> {
                                if (active()) handle(commands[index], "", 0);
                            })
                    .setNegativeButton("取消", null).show();
            return;
        }
        if (command == TravelPlanCommand.CREATE) {
            conversation.clear();
            reply.accept("已打开新建计划表单。核对名称、目的地和天数后，点击创建才会保存。");
            activity.startActivity(new Intent(activity, TravelPlanActivity.class)
                    .putExtra(TravelPlanActivity.EXTRA_CREATE_PLAN, TravelPlanCommand.quotedName(prompt)));
            return;
        }
        if (!prompt.isEmpty()) {
            try {
                TourTravelPlanResult target;
                if (command == TravelPlanCommand.FIELD && !TravelFieldQuery.hasPlanIndex(prompt)) {
                    target = conversation.currentDetail();
                    if (TravelFieldQuery.hasNamedPlan(prompt)) target = null;
                    else if (target == null && !conversation.hasContext() && originPlan > 0) {
                        inspect(originPlan, command);
                        return;
                    }
                } else {
                    target = conversation.resolve(prompt, command);
                }
                if (target != null) {
                    inspect(target.getId(), command, target);
                    return;
                }
            } catch (IllegalArgumentException unclear) {
                reply.accept(unclear.getMessage());
                return;
            }
        }
        client.listPendingPlans(auth, callback(plans -> {
            if (plans.isEmpty()) {
                conversation.clear();
                reply.accept("当前账号没有待出行计划。可以告诉我「新建待出行计划」。");
                return;
            }
            String name = TravelPlanCommand.quotedName(prompt);
            boolean namedEdit = command == TravelPlanCommand.EDIT && !name.isEmpty()
                    && TravelPlanCommand.masked(prompt).matches(".*(标题.*(修改|改名|重命名|改成|改为|改到)|(编辑|修改).*(行程|计划)标题).*");
            if (!name.isEmpty() && (command == TravelPlanCommand.DELETE || command == TravelPlanCommand.LIST || namedEdit
                    || (command == TravelPlanCommand.FIELD && TravelFieldQuery.hasNamedPlan(prompt)))) {
                plans.removeIf(plan -> !name.equals(plan.getPlanName()));
                if (plans.isEmpty()) {
                    conversation.clear();
                    reply.accept("没有找到同名待出行计划，请先查询我的待出行计划。");
                    return;
                }
            }
            String[] labels = new String[plans.size()];
            if (command == TravelPlanCommand.FIELD && plans.size() == 1) {
                inspect(plans.get(0).getId(), command, plans.get(0));
                return;
            }
            for (int i = 0; i < plans.size(); i++) labels[i] = (i + 1) + ". " + label(plans.get(i));
            if (command == TravelPlanCommand.LIST) {
                conversation.showList(plans);
                if (plans.size() == 1) {
                    inspect(plans.get(0).getId(), command, plans.get(0));
                    return;
                }
                reply.accept("共 " + plans.size() + " 个待出行计划\n\n" + android.text.TextUtils.join("\n\n", labels)
                        + "\n\n回复「查看第二个」可看站点，或说「编辑第一个计划」。");
                if (!prompt.isEmpty()) return;
            }
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(command == TravelPlanCommand.LIST ? "选择计划查看详情" : "选择要操作的计划")
                    .setItems(labels, (dialog, index) -> inspect(plans.get(index).getId(), command, plans.get(index)))
                    .setNegativeButton("取消", null).show();
        }));
    }

    private static String label(TourTravelPlanResult plan) {
        return "「" + plan.getPlanName() + "」 · " + plan.getDestinationName() + " · #" + plan.getId();
    }

    void inspect(int planId, TravelPlanCommand command) {
        inspect(planId, command, null);
    }

    private void inspect(int planId, TravelPlanCommand command, TourTravelPlanResult expected) {
        if (!active()) return;
        client.getTravelPlanOverview(planId, sessionCredential, true, callback(data -> {
            if (!valid(data, planId)) return;
            if (expected != null && !label(expected).equals(label(data.getPlan()))) {
                stale();
                return;
            }
            switch (command) {
                case FIELD:
                    TourTravelPlanResult previous = conversation.currentDetail();
                    if (previous != null && previous.getId() == planId && !conversation.matchesDisplayedStops(data)) {
                        stale();
                        return;
                    }
                    if (previous == null || previous.getId() != planId) {
                        StringBuilder scope = new StringBuilder(label(data.getPlan()));
                        int order = 0;
                        for (TourTravelAttractionResult stop : data.getAttractions()) {
                            scope.append("\n第").append(++order).append("站 · ").append(stop.getAttractionName());
                        }
                        reply.accept(scope.toString());
                        conversation.showDetail(data);
                    }
                    if (!TransportOptions.requested(prompt) && conversation.route.editing(prompt) && conversation.savedCopy != null) {
                        reply.accept("请先打开已另存的计划并按原安排重排，再调整分日草稿。");
                        return;
                    }
                    if (!TransportOptions.requested(prompt) && !conversation.route.editing(prompt)) {
                        conversation.alternative = null;
                        conversation.savedCopy = null;
                        conversation.route.resetDraft();
                    }
                    if (prompt.matches("(取消试算|从头开始)[。！]?")) {
                        conversation.route = new RouteDialogue();
                        reply.accept("已清空试算条件，原行程未变。");
                        return;
                    }
                    new TravelFieldActions(activity, client, sessionCredential, this::active, reply, data, conversation.route,
                            (skip, timing) -> conversation.alternative = skip == 0 ? null : new TravelRouteCopy(data, skip, timing,
                                    conversation.route.draft == null ? null : conversation.route.draft.path))
                            .start(prompt);
                    break;
                case LIST:
                    conversation.showDetail(data);
                    StringBuilder detail = new StringBuilder(label(data.getPlan()));
                    if (data.getPlan().getStartDate() != null) detail.append("\n出发日期 ").append(data.getPlan().getStartDate());
                    if (data.getPlan().getEndDate() != null) detail.append("\n结束日期 ").append(data.getPlan().getEndDate());
                    if (data.getPlan().getTravelDays() > 0) detail.append("\n共 ").append(data.getPlan().getTravelDays()).append(" 天");
                    String schedule = data.getPlan().getRouteOverview();
                    if (schedule != null && schedule.startsWith("步行计划（"))
                        detail.append("\n另存时的安排（如已改站或改期，请重新试算）\n").append(schedule);
                    if (data.savedSchedule() != null) detail.append("\n可说「按原安排重排」，重新核对时间和地点。");
                    if (data.getAttractions().size()>=4) detail.append("\n可说「多晚规划」，按预算推荐住宿区域。");
                    detail.append("\n\n").append(summary(data));
                    int n = 0;
                    for (TourTravelAttractionResult stop : data.getAttractions()) {
                        detail.append("\n\n第").append(++n).append("站 · ").append(stop.getAttractionName());
                    }
                    detail.append("\n\n可以接着说「改成三天，周五出发」或「加一站秋叶原」。");
                    if (n > 0) detail.append("\n查现场信息可说「第一站天气」或「哪些路段要爬坡」。");
                    reply.accept(detail.toString());
                    break;
                case DELETE: confirmDelete(data, null); break;
                case REMOVE_STOP: chooseStop(data, false); break;
                case REPLACE_STOP: chooseStop(data, true); break;
                case MOVE_STOPS: moveStops(data); break;
                case ADD_STOP: addStop(data); break;
                case EDIT: edit(data); break;
                default:
                    new MaterialAlertDialogBuilder(activity).setTitle(label(data.getPlan()))
                            .setItems(new String[]{"新增站点", "移除站点", "修改行程信息", "替换站点", "移动到其他计划", "删除整份计划"}, (dialog, index) -> {
                                if (!active()) return;
                                if (index == 0) addStop(data);
                                else if (index == 1) chooseStop(data, false);
                                else if (index == 2) edit(data);
                                else if (index == 3) chooseStop(data, true);
                                else if (index == 4) moveStops(data);
                                else confirmDelete(data, null);
                            }).setNegativeButton("取消", null).show();
            }
        }));
    }

    private boolean valid(TourTravelPlanOverviewResult data, int id) {
        if (data == null || !auth.ownsTravelPlan(data.getPlan()) || data.getPlan().getId() != id
                || !TourAgentApiClient.isTravelPlanWritableStatus(data.getPlan().getTravelStatus())
                || (data.getChangeVersion() != null && !data.supportsGuardedChanges())
                || data.getAttractions() == null || data.getRoutes() == null || data.getHotels() == null) {
            reply.accept("请重新选择本人账号下的待出行计划。");
            conversation.clear();
            return false;
        }
        return true;
    }

    private static String summary(TourTravelPlanOverviewResult data) {
        return data.getAttractions().size() + " 个站点、" + data.getRoutes().size()
                + " 条路线、" + data.getHotels().size() + " 家酒店、"
                + (data.getWeatherRecords() == null ? 0 : data.getWeatherRecords().size()) + " 条天气记录";
    }

    private void chooseStop(TourTravelPlanOverviewResult data, boolean replace) {
        if (replace && !available(data)) return;
        List<TourTravelAttractionResult> stops = data.getAttractions();
        if (stops.isEmpty()) {
            reply.accept("这份计划还没有站点。");
            return;
        }
        int position = TravelPlanConversation.stopNumber(prompt);
        if (position != -1) {
            if (position == 0 || position > stops.size()) {
                reply.accept("这份计划只有 " + stops.size() + " 个站点，请核对站点序号。");
                return;
            }
            if (!conversation.matchesDisplayedStops(data)) {
                stale();
                return;
            }
            if (replace) replaceStop(data, stops.get(position - 1));
            else confirmDelete(data, stops.get(position - 1));
            return;
        }
        String[] labels = new String[stops.size()];
        for (int i = 0; i < stops.size(); i++) labels[i] = (i + 1) + ". " + stops.get(i).getAttractionName();
        new MaterialAlertDialogBuilder(activity).setTitle("从「" + data.getPlan().getPlanName() + (replace ? "」替换站点" : "」移除站点"))
                .setItems(labels, (dialog, index) -> {
                    if (!active()) return;
                    if (replace) replaceStop(data, stops.get(index));
                    else confirmDelete(data, stops.get(index));
                })
                .setNegativeButton("取消", null).show();
    }

    private void routeAction(TravelPlanCommand command, int origin) {
        TravelRouteCopy route = conversation.alternative;
        if (route == null || (origin > 0 && origin != route.source.getPlan().getId())) {
            reply.accept("当前对话没有可操作的备选。请回到原计划比较路线，已保存的副本可在待出行计划中查看。");
            return;
        }
        TourTravelPlanOverviewResult copy = conversation.savedCopy;
        if (command == TravelPlanCommand.UNDO_ROUTE) {
            if (copy == null) {
                reply.accept("当前没有可撤销的副本。原行程未改动。");
                return;
            }
            recheck(copy, () -> new MaterialAlertDialogBuilder(activity).setTitle("撤销另存的备选？")
                    .setMessage("仅删除副本" + label(copy.getPlan()) + "及其" + summary(copy)
                            + "。此删除不可恢复。原计划" + label(route.source.getPlan()) + "不会被删除。")
                    .setNegativeButton("保留副本", null)
                    .setPositiveButton("确认删除副本", (d, w) -> {
                        if (active() && conversation.savedCopy == copy)
                            guarded(copy, "delete_plan", Collections.emptyMap(), "已删除备选副本，原行程保留。");
                    }).show());
            return;
        }
        if (copy != null) {
            reply.accept("已另存" + label(copy.getPlan()) + "，不会重复创建。可回复「撤销备选」。");
            return;
        }
        recheck(route.source, () -> client.routeCopyAction(null, route.prepare(), sessionCredential, callback(card -> {
            if (!route.matches(card)) {
                reply.accept("云端预览与备选不一致，可能存在同名站点。未创建计划。");
                return;
            }
            new MaterialAlertDialogBuilder(activity).setTitle("另存为待出行计划？")
                    .setMessage(route.preview() + (route.source.supportsGuardedChanges() ? ""
                            : "\n当前服务不支持对话内安全撤销，保存后需在待出行计划中自行管理。"))
                    .setNegativeButton("取消", null)
                    .setPositiveButton("确认另存", (d, w) -> recheck(route.source, () -> saveCopy(route, card))).show();
        })));
    }

    private void saveCopy(TravelRouteCopy route, JsonObject card) {
        if (!active() || conversation.alternative != route || conversation.savedCopy != null) return;
        String proposal = TravelFieldQuery.str(card, "proposal_id");
        JsonObject body = new JsonObject();
        body.addProperty("target_plan_id", 0);
        body.add("proposal_hash", card.get("proposal_hash"));
        conversation.alternative = null;
        client.routeCopyAction(proposal, body, sessionCredential, callback(receipt -> {
            changed.run();
            int id;
            try {
                id = Integer.parseInt(TravelFieldQuery.str(receipt, "plan_id"));
            } catch (NumberFormatException invalid) {
                id = 0;
            }
            if (id <= 0 || id == route.source.getPlan().getId()
                    || !proposal.equals(TravelFieldQuery.str(receipt, "proposal_id"))
                    || !"confirmed".equals(TravelFieldQuery.str(receipt, "status"))) {
                reply.accept("未能核实另存回执，请刷新待出行计划，勿重复提交。");
                return;
            }
            int savedId = id;
            client.getTravelPlanOverview(savedId, sessionCredential, true, callback(saved -> {
                if (!valid(saved, savedId)) return;
                String message = "已另存" + label(saved.getPlan()) + "，原行程保留。";
                if (route.schedule != null) {
                    if (!TripSchedule.summary(route.schedule).equals(saved.getPlan().getRouteOverview())) {
                        reply.accept(message + "返程安排回读不一致，请查看详情，勿重复提交。");
                        return;
                    }
                    message += "返程安排已回读核对。";
                }
                if (route.canUndo(receipt, saved)) {
                    conversation.alternative = route;
                    conversation.savedCopy = saved;
                    reply.accept(message + "可立即回复「撤销备选」，确认后仅删除副本。");
                } else reply.accept(message + "无法校验副本版本，请在待出行计划中核对。");
            }));
        }));
    }

    private void confirmDelete(TourTravelPlanOverviewResult data, TourTravelAttractionResult stop) {
        int id = data.getPlan().getId();
        String target = label(data.getPlan());
        String message = stop == null
                ? target + "\n将同时删除" + summary(data) + "。删除后无法恢复。"
                : target + "\n将移除第" + (data.getAttractions().indexOf(stop) + 1) + "站「" + stop.getAttractionName()
                + "」及该站天气记录，保留计划和其余站点。";
        new MaterialAlertDialogBuilder(activity).setTitle(stop == null ? "删除整份计划？" : "移除这个站点？")
                .setMessage(message).setNegativeButton("取消", null)
                .setPositiveButton(stop == null ? "确认删除计划" : "确认移除站点", (dialog, which) -> {
                    if (!active()) return;
                    if (data.supportsGuardedChanges()) {
                        if (stop == null) {
                            guarded(data, "delete_plan", Collections.emptyMap(), "已删除计划" + target);
                        } else {
                            guarded(data, "remove_stop", Collections.singletonMap("stop_id", stop.getId()),
                                    "已从" + target + "移除「" + stop.getAttractionName() + "」");
                        }
                        return;
                    }
                    recheck(data, () -> {
                        if (stop == null) {
                            client.deleteTravelPlan(id, sessionCredential, callback(done -> success("已删除计划" + target)));
                        } else if (stop.getPlanId() == id) {
                            client.deleteTravelStop(stop.getId(), sessionCredential, callback(done ->
                                    updated(id, "已从" + target + "移除「" + stop.getAttractionName() + "」")));
                        }
                    });
                }).show();
    }

    private void addStop(TourTravelPlanOverviewResult data) {
        EditText name = new EditText(activity);
        name.setHint("输入站点名称");
        name.setSingleLine(true);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
        String suggested = TravelPlanConversation.addedStopName(prompt);
        if (suggested.length() <= 120) name.setText(suggested);
        new MaterialAlertDialogBuilder(activity).setTitle("添加至" + label(data.getPlan()))
                .setView(name).setNegativeButton("取消", null)
                .setPositiveButton("确认添加", (dialog, which) -> {
                    if (!active()) return;
                    String title = name.getText().toString().trim();
                    if (title.isEmpty()) {
                        reply.accept("未填写站点名称，未添加。");
                        return;
                    }
                    int id = data.getPlan().getId();
                    if (data.supportsGuardedChanges()) {
                        guarded(data, "add_stop", Collections.singletonMap("title", title),
                                "已将「" + title + "」加入" + label(data.getPlan()));
                        return;
                    }
                    recheck(data, () -> {
                        client.addPlaceToTravelPlan(id,
                                new TourInfoApiClient.TravelPlacePayload().put("title", title), sessionCredential,
                                callback(saved -> updated(id, "已将「" + title + "」加入" + label(data.getPlan()))));
                    });
                }).show();
    }

    private void replaceStop(TourTravelPlanOverviewResult data, TourTravelAttractionResult stop) {
        if (!active()) return;
        EditText field = new EditText(activity);
        field.setHint("输入新站点名称");
        field.setSingleLine(true);
        field.setText(TravelPlanConversation.replacementName(prompt));
        String before = "第" + (data.getAttractions().indexOf(stop) + 1) + "站「" + stop.getAttractionName() + "」";
        new MaterialAlertDialogBuilder(activity).setTitle("替换" + before).setView(field)
                .setNegativeButton("取消", null)
                .setPositiveButton("预览替换", (d, which) -> {
                    if (!active()) return;
                    String name = field.getText().toString().trim();
                    if (name.isEmpty() || name.length() > 120 || name.equals(stop.getAttractionName())) {
                        reply.accept("请填写不同的新站点名称，限 120 字以内。未修改。");
                        return;
                    }
                    Map<String, Object> fields = new LinkedHashMap<>();
                    fields.put("stop_id", stop.getId());
                    fields.put("title", name);
                    new MaterialAlertDialogBuilder(activity).setTitle("确认替换站点？")
                            .setMessage(label(data.getPlan()) + "\n" + before + " → 「" + name + "」\n\n保留站序，清除旧地点的地址、坐标、地图关联、说明、票务、停留建议和天气记录。新地点需重新核对，路线不会自动重排。")
                            .setNegativeButton("取消", null)
                            .setPositiveButton("确认替换", (dialog, index) -> guarded(data, "replace_stop", fields,
                                    "已将" + before + "替换为「" + name + "」。请在地图核对新地点。")).show();
                }).show();
    }

    private void moveStops(TourTravelPlanOverviewResult source) {
        if (!available(source)) return;
        List<TourTravelAttractionResult> stops = source.getAttractions();
        if (stops.isEmpty()) {
            reply.accept("这份计划还没有可移动的站点。");
            return;
        }
        String[] labels = new String[stops.size()];
        boolean[] selected = new boolean[stops.size()];
        for (int i = 0; i < stops.size(); i++) labels[i] = (i + 1) + ". " + stops.get(i).getAttractionName();
        int position = TravelPlanConversation.stopNumber(prompt);
        if (position > 0 && position <= stops.size() && conversation.matchesDisplayedStops(source)
                && !TravelPlanConversation.multipleTargets(TravelPlanCommand.masked(prompt))) {
            selected[position - 1] = true;
        }
        new MaterialAlertDialogBuilder(activity).setTitle("从「" + source.getPlan().getPlanName() + "」移动站点")
                .setMultiChoiceItems(labels, selected, (dialog, index, checked) -> selected[index] = checked)
                .setNegativeButton("取消", null)
                .setPositiveButton("选择目标计划", (dialog, which) -> {
                    if (!active()) return;
                    List<Integer> ids = new ArrayList<>();
                    List<String> names = new ArrayList<>();
                    for (int i = 0; i < selected.length; i++) {
                        if (!selected[i]) continue;
                        ids.add(stops.get(i).getId());
                        names.add(labels[i]);
                    }
                    if (ids.isEmpty()) {
                        reply.accept("未选择站点，未移动。");
                        return;
                    }
                    client.listPendingPlans(auth, callback(plans -> {
                        plans.removeIf(plan -> plan.getId() == source.getPlan().getId());
                        if (plans.isEmpty()) {
                            reply.accept("还没有另一份待出行计划，请先新建目标计划。");
                            return;
                        }
                        String[] targets = new String[plans.size()];
                        for (int i = 0; i < plans.size(); i++) targets[i] = label(plans.get(i));
                        new MaterialAlertDialogBuilder(activity).setTitle("选择目标计划")
                                .setItems(targets, (d, index) -> confirmMove(source, plans.get(index), ids, names))
                                .setNegativeButton("取消", null).show();
                    }));
                }).show();
    }

    private void confirmMove(TourTravelPlanOverviewResult source, TourTravelPlanResult choice,
                             List<Integer> ids, List<String> names) {
        if (!active()) return;
        client.getTravelPlanOverview(choice.getId(), sessionCredential, true, callback(target -> {
            if (!valid(target, choice.getId()) || !available(target)) return;
            if (!label(choice).equals(label(target.getPlan()))) {
                stale();
                return;
            }
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("target_id", choice.getId());
            fields.put("target_version", target.getChangeVersion());
            fields.put("stop_ids", ids);
            new MaterialAlertDialogBuilder(activity).setTitle("确认移动 " + ids.size() + " 个站点？")
                    .setMessage("从 " + label(source.getPlan()) + " 移出\n" + android.text.TextUtils.join("\n", names)
                            + "\n\n按上面顺序追加至 " + label(choice) + " 末尾。保留地点资料和天气记录，原计划保留，两边路线均不会自动重排。")
                    .setNegativeButton("取消", null)
                    .setPositiveButton("确认移动", (d, which) -> guarded(source, "move_stops", fields,
                            "已移动 " + ids.size() + " 个站点到" + label(choice) + "。以下是原计划的最新详情。")).show();
        }));
    }

    private void edit(TourTravelPlanOverviewResult data) {
        String[] values = TravelPlanEdit.suggest(data.getPlan(), prompt, Calendar.getInstance());
        String[] labels = {"计划名称", "目的地", "出发日期（YYYY-MM-DD）", "行程天数（1–90）"};
        ScrollView scroll = new ScrollView(activity);
        LinearLayout form = new LinearLayout(activity);
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = Math.round(22 * activity.getResources().getDisplayMetrics().density);
        form.setPadding(padding, padding / 2, padding, padding / 2);
        scroll.addView(form);
        EditText[] fields = new EditText[labels.length];
        for (int i = 0; i < labels.length; i++) {
            TextView label = new TextView(activity);
            label.setText(labels[i]);
            form.addView(label);
            EditText field = fields[i] = new EditText(activity);
            field.setSingleLine(true);
            if (i == 3) field.setInputType(InputType.TYPE_CLASS_NUMBER);
            field.setHint(labels[i]);
            field.setText(values[i]);
            form.addView(field);
        }
        TextView error = new TextView(activity);
        error.setAccessibilityLiveRegion(android.view.View.ACCESSIBILITY_LIVE_REGION_POLITE);
        form.addView(error);
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("修改行程信息").setView(scroll)
                .setPositiveButton("预览修改", null).setNegativeButton("取消", null).show();
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!active()) return;
            try {
                TravelPlanEdit change = new TravelPlanEdit(data.getPlan(),
                        fields[0].getText().toString().trim(), fields[1].getText().toString().trim(),
                        fields[2].getText().toString().trim(), fields[3].getText().toString().trim());
                error.setText("");
                new MaterialAlertDialogBuilder(activity).setTitle("确认修改行程？")
                        .setMessage(label(data.getPlan()) + "\n" + change.preview()
                                + "\n\n仅修改上述信息。已有站点、路线和预订不会自动调整。")
                        .setNegativeButton("返回编辑", null)
                        .setPositiveButton("确认修改", (d, which) -> {
                            dialog.dismiss();
                            int id = data.getPlan().getId();
                            if (data.supportsGuardedChanges()) {
                                guarded(data, "edit_plan", Collections.singletonMap("changes", change.changes),
                                        "已修改计划 #" + id + change.preview());
                                return;
                            }
                            recheck(data, () -> client.editTravelPlan(id, change, sessionCredential, callback(saved -> {
                                if (!auth.ownsTravelPlan(saved) || saved.getId() != id) {
                                    stale();
                                    return;
                                }
                                updated(id, "已修改" + label(saved) + change.preview());
                            })));
                        }).show();
            } catch (IllegalArgumentException invalid) {
                error.setText(invalid.getMessage());
                scroll.post(() -> scroll.fullScroll(android.view.View.FOCUS_DOWN));
            }
        });
    }

    private void guarded(TourTravelPlanOverviewResult data, String action, Map<String, Object> fields, String message) {
        if (!active() || !available(data)) return;
        client.applyPlanChange(data, action, fields, sessionCredential, callback(done -> {
            if (action.equals("delete_plan")) success(message);
            else updated(data.getPlan().getId(), message);
        }));
    }

    private boolean available(TourTravelPlanOverviewResult data) {
        if (data.supportsGuardedChanges()) return true;
        reply.accept("当前服务尚未支持安全替换或跨计划移动，未修改行程。");
        return false;
    }

    private void updated(int id, String message) {
        success(message);
        if (inChat) inspect(id, TravelPlanCommand.LIST);
    }

    private void stale() {
        conversation.clear();
        reply.accept("计划内容有变化或尚未查看当前站点顺序，请查询最新详情后重新确认。未执行本次操作。");
        changed.run();
    }

    private void recheck(TourTravelPlanOverviewResult before, Runnable write) {
        if (!active()) return;
        int id = before.getPlan().getId();
        client.getTravelPlanOverview(id, sessionCredential, true, callback(latest -> {
            if (!valid(latest, id)) return;
            if (!TravelPlanConversation.sameSnapshot(before, latest)) {
                stale();
                return;
            }
            write.run();
        }));
    }

    private void success(String message) {
        conversation.clear();
        reply.accept(message);
        changed.run();
    }
}
