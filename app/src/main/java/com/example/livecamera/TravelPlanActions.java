package com.example.livecamera;

import android.content.Intent;
import android.widget.EditText;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.Gson;

import java.util.List;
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

    TravelPlanActions(AppCompatActivity activity, TourAuthSession auth, TourInfoApiClient client,
                      BooleanSupplier current, Consumer<String> reply, Runnable changed) {
        this.activity = activity;
        this.auth = auth;
        this.client = client;
        this.sessionCredential = auth.getToken();
        this.current = current;
        this.reply = reply;
        this.changed = changed;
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
                    reply.accept(error instanceof TourInfoApiClient.Unauthenticated
                            ? "登录已失效，请重新登录后查询。"
                            : "未能确认云端行程状态，请刷新后核对，再决定是否重试。");
                    changed.run();
                });
            }
        };
    }

    void handle(TravelPlanCommand command, String prompt) {
        if (!auth.isLoggedIn()) {
            reply.accept("请先登录巡礼账号，再管理本人的待出行计划。");
            return;
        }
        if (command == TravelPlanCommand.MANAGE) {
            TravelPlanCommand[] commands = {TravelPlanCommand.LIST, TravelPlanCommand.CREATE,
                    TravelPlanCommand.ADD_STOP, TravelPlanCommand.REMOVE_STOP, TravelPlanCommand.DELETE};
            new MaterialAlertDialogBuilder(activity).setTitle("我的待出行计划")
                    .setItems(new String[]{"查看行程详情", "新建计划", "新增站点", "移除站点", "删除整份计划"},
                            (dialog, index) -> {
                                if (active()) handle(commands[index], "");
                            })
                    .setNegativeButton("取消", null).show();
            return;
        }
        if (command == TravelPlanCommand.CREATE) {
            reply.accept("已打开新建计划表单。核对名称、目的地和天数后，点击创建才会保存。");
            activity.startActivity(new Intent(activity, TravelPlanActivity.class)
                    .putExtra(TravelPlanActivity.EXTRA_CREATE_PLAN, TravelPlanCommand.quotedName(prompt)));
            return;
        }
        client.listPendingPlans(auth, callback(plans -> {
            if (plans.isEmpty()) {
                reply.accept("当前账号没有待出行计划。可以告诉我「新建待出行计划」。");
                return;
            }
            String name = TravelPlanCommand.quotedName(prompt);
            if (!name.isEmpty() && (command == TravelPlanCommand.DELETE || command == TravelPlanCommand.LIST)) {
                plans.removeIf(plan -> !name.equals(plan.getPlanName()));
                if (plans.isEmpty()) {
                    reply.accept("没有找到同名待出行计划，请先查询我的待出行计划。");
                    return;
                }
            }
            String[] labels = new String[plans.size()];
            for (int i = 0; i < plans.size(); i++) labels[i] = label(plans.get(i));
            if (command == TravelPlanCommand.LIST) {
                if (plans.size() > 1) reply.accept("共 " + plans.size() + " 个待出行计划\n\n" + android.text.TextUtils.join("\n\n", labels));
                if (plans.size() == 1) {
                    inspect(plans.get(0).getId(), command);
                    return;
                }
            }
            new MaterialAlertDialogBuilder(activity)
                    .setTitle(command == TravelPlanCommand.LIST ? "选择计划查看详情" : "选择要操作的计划")
                    .setItems(labels, (dialog, index) -> inspect(plans.get(index).getId(), command))
                    .setNegativeButton("取消", null).show();
        }));
    }

    private static String label(TourTravelPlanResult plan) {
        return "「" + plan.getPlanName() + "」 · " + plan.getDestinationName() + " · #" + plan.getId();
    }

    void inspect(int planId, TravelPlanCommand command) {
        if (!active()) return;
        client.getTravelPlanOverview(planId, sessionCredential, callback(data -> {
            if (!valid(data, planId)) return;
            switch (command) {
                case LIST:
                    StringBuilder detail = new StringBuilder(label(data.getPlan()));
                    if (data.getPlan().getStartDate() != null) detail.append("\n出发日期 ").append(data.getPlan().getStartDate());
                    if (data.getPlan().getTravelDays() > 0) detail.append("\n共 ").append(data.getPlan().getTravelDays()).append(" 天");
                    detail.append("\n\n").append(summary(data));
                    for (TourTravelAttractionResult stop : data.getAttractions()) {
                        detail.append("\n\n· ").append(stop.getAttractionName());
                    }
                    reply.accept(detail.toString());
                    break;
                case DELETE: confirmDelete(data, null); break;
                case REMOVE_STOP: chooseStop(data); break;
                case ADD_STOP: addStop(data); break;
                default:
                    new MaterialAlertDialogBuilder(activity).setTitle(label(data.getPlan()))
                            .setItems(new String[]{"新增站点", "移除站点", "删除整份计划"}, (dialog, index) -> {
                                if (index == 0) addStop(data);
                                else if (index == 1) chooseStop(data);
                                else confirmDelete(data, null);
                            }).setNegativeButton("取消", null).show();
            }
        }));
    }

    private boolean valid(TourTravelPlanOverviewResult data, int id) {
        if (data == null || !auth.ownsTravelPlan(data.getPlan()) || data.getPlan().getId() != id
                || !TourAgentApiClient.isTravelPlanWritableStatus(data.getPlan().getTravelStatus())
                || data.getAttractions() == null || data.getRoutes() == null || data.getHotels() == null) {
            reply.accept("请重新选择本人账号下的待出行计划。");
            return false;
        }
        return true;
    }

    private static String summary(TourTravelPlanOverviewResult data) {
        return data.getAttractions().size() + " 个站点、" + data.getRoutes().size()
                + " 条路线、" + data.getHotels().size() + " 家酒店、"
                + (data.getWeatherRecords() == null ? 0 : data.getWeatherRecords().size()) + " 条天气记录";
    }

    private void chooseStop(TourTravelPlanOverviewResult data) {
        List<TourTravelAttractionResult> stops = data.getAttractions();
        if (stops.isEmpty()) {
            reply.accept("这份计划还没有站点。");
            return;
        }
        String[] labels = new String[stops.size()];
        for (int i = 0; i < stops.size(); i++) labels[i] = (i + 1) + ". " + stops.get(i).getAttractionName();
        new MaterialAlertDialogBuilder(activity).setTitle("从「" + data.getPlan().getPlanName() + "」移除站点")
                .setItems(labels, (dialog, index) -> confirmDelete(data, stops.get(index)))
                .setNegativeButton("取消", null).show();
    }

    private void confirmDelete(TourTravelPlanOverviewResult data, TourTravelAttractionResult stop) {
        int id = data.getPlan().getId();
        String target = label(data.getPlan());
        String message = stop == null
                ? target + "\n将同时删除" + summary(data) + "。删除后无法恢复。"
                : target + "\n将移除站点「" + stop.getAttractionName() + "」，保留计划和其余站点。";
        new MaterialAlertDialogBuilder(activity).setTitle(stop == null ? "删除整份计划？" : "移除这个站点？")
                .setMessage(message).setNegativeButton("取消", null)
                .setPositiveButton(stop == null ? "确认删除计划" : "确认移除站点", (dialog, which) -> {
                    if (!active()) return;
                    client.getTravelPlanOverview(id, sessionCredential, callback(latest -> {
                        if (!valid(latest, id)) return;
                        Gson gson = new Gson();
                        if (!gson.toJsonTree(data).equals(gson.toJsonTree(latest))) {
                            reply.accept("计划内容有变化，请查看最新详情后重新确认。");
                            changed.run();
                            return;
                        }
                        if (stop == null) {
                            client.deleteTravelPlan(id, sessionCredential, callback(done -> success("已删除计划" + target)));
                        } else if (stop.getPlanId() == id) {
                            client.deleteTravelStop(stop.getId(), sessionCredential, callback(done ->
                                    success("已从" + target + "移除「" + stop.getAttractionName() + "」")));
                        }
                    }));
                }).show();
    }

    private void addStop(TourTravelPlanOverviewResult data) {
        EditText name = new EditText(activity);
        name.setHint("输入站点名称");
        name.setSingleLine(true);
        name.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(120)});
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
                    client.getTravelPlanOverview(id, sessionCredential, callback(latest -> {
                        if (!valid(latest, id)) return;
                        if (!label(data.getPlan()).equals(label(latest.getPlan()))) {
                            reply.accept("计划名称或目的地已变化，请重新选择。");
                            changed.run();
                            return;
                        }
                        client.addPlaceToTravelPlan(id,
                                new TourInfoApiClient.TravelPlacePayload().put("title", title), sessionCredential,
                                callback(saved -> success("已将「" + title + "」加入" + label(data.getPlan()))));
                    }));
                }).show();
    }

    private void success(String message) {
        reply.accept(message);
        changed.run();
    }
}
