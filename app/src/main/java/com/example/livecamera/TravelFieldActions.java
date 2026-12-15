package com.example.livecamera;

import android.content.DialogInterface;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Base64;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.gson.JsonObject;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

import static com.example.livecamera.TravelFieldQuery.*;

/** The only network operations available here are route preview and field lookup. */
final class TravelFieldActions {
    private final AppCompatActivity host;
    private final TourInfoApiClient client;
    private final String token;
    private final BooleanSupplier active;
    private final Consumer<String> reply;
    private final List<TourTravelAttractionResult> stops;
    private final String title;
    private final RouteDialogue dialogue;
    private boolean continuing;
    private JsonObject finish, schedule;
    private String finishLabel;
    private boolean wantsNight;
    private String finishName = "起点";
    private final java.util.function.BiConsumer<Integer, JsonObject> selection;

    TravelFieldActions(AppCompatActivity host, TourInfoApiClient client, String token,
                       BooleanSupplier active, Consumer<String> reply, TourTravelPlanOverviewResult data, RouteDialogue dialogue, java.util.function.BiConsumer<Integer, JsonObject> selection) {
        this.dialogue = dialogue;
        this.selection = selection;
        this.host = host;
        this.client = client;
        this.token = token;
        this.active = active;
        this.reply = reply;
        this.stops = data.getAttractions();
        this.title = "「" + data.getPlan().getPlanName() + "」";
    }

    private MaterialAlertDialogBuilder box(String text) {
        return new MaterialAlertDialogBuilder(host).setTitle(title + text).setNegativeButton("取消", null);
    }

    void start(String prompt) {
        if (stops.isEmpty()) {
            reply.accept(title + "还没有站点，请先添加并确认地点。");
            return;
        }
        if (dialogue.accepts(prompt)) {
            continuing = true;
            wantsNight = prompt.matches(".*(住宿|住一晚|分两天|分日|过夜).*");
            AgentModelSettings settings = new AgentModelSettings(host);
            if (RouteDialogue.complex(prompt) && settings.isAppTakeoverEnabled()) {
                AgentModelSettings.ResolvedEndpoint ep = settings.resolveEffectiveDirectEndpoint();
                if (ep != null && ep.isReady()) {
                    interpret(prompt, ep);
                    return;
                }
            }
            applyConstraints(prompt);
            return;
        }
        TravelFieldQuery kind = match(prompt, true);
        if (kind == CHOOSE) {
            TravelFieldQuery[] options = {WALK, CLIMB, WEATHER, STREET, INDOOR, COMPARE};
            box("选择现场查询").setItems(new String[]{"步行与开放时间", "分段爬升", "天气", "入口街景", "雨天室内备选", "比较路线与返程"},
                    (d, i) -> run(options[i], prompt)).show();
        } else if (kind != null) run(kind, prompt);
    }

    private void interpret(String prompt, AgentModelSettings.ResolvedEndpoint ep) {
        String input = "旧出发时间 " + dialogue.departure() + "，旧返程时间 " + dialogue.deadline() + "。本轮：" + prompt;
        new OpenCodeDirectClient(host).completeSinglePrompt(ep, java.util.UUID.randomUUID().toString(),
                RouteInterpretation.SYSTEM, input, new OpenCodeDirectClient.SingleCompletionCallback() {
            public void onSuccess(String text) {
                host.runOnUiThread(() -> {
                    if (!active.getAsBoolean()) return;
                    String parsed = RouteInterpretation.parse(text, prompt);
                    if (parsed.isEmpty()) { clarify(); return; }
                    box("核对本轮调整").setMessage(parsed + "。其余条件沿用，暂不写入。")
                            .setPositiveButton("继续试算", (d,w) -> applyConstraints(parsed)).show();
                });
            }
            public void onFailure(Exception error) {
                host.runOnUiThread(() -> { if (active.getAsBoolean()) clarify(); });
            }
            private void clarify() { reply.accept("未能可靠理解本轮调整，原条件保留。请分开说明出发、返程时间和具体终点。"); }
        });
    }

    private void applyConstraints(String prompt) {
        if (!active.getAsBoolean()) return;
        String question = dialogue.update(prompt, stops.get(0).getAttractionName(), stops.size(),
                java.util.Calendar.getInstance());
        if (!question.isEmpty()) { reply.accept(title + question); return; }
        wantsNight |= dialogue.wantsNight;
        if (dialogue.destination.isEmpty()) { calculate(); return; }
        chooseLocation(dialogue.destination, "返程点", (point, label) -> {
            finishName = label;
            finishLabel = label;
            finish = point;
            calculate();
        });
    }

    private void chooseLocation(String query, String purpose, java.util.function.BiConsumer<JsonObject,String> selected) {
        new LocationSearchClient(host).search(query, false, new LocationSearchClient.Callback() {
            public void onFailure(Exception e) { onNotFound(); }
            public void onNotFound() { host.runOnUiThread(() -> {
                if (active.getAsBoolean()) reply.accept("未核实" + purpose + "，请用城市和具体地名重新试算。");
            }); }
            public void onSuccess(LocationSearchClient.LocationResult data) {
                host.runOnUiThread(() -> {
                    if (!active.getAsBoolean()) return;
                    List<LocationSearchClient.LocationResult> choices = data.getCandidates();
                    if (choices.isEmpty()) choices.add(data);
                    choices.removeIf(x -> x.getGooglePlaceId().isEmpty() && !x.hasNavigableCoordinates());
                    if (choices.isEmpty()) { onNotFound(); return; }
                    String[] labels = new String[choices.size()];
                    for (int i=0; i<choices.size(); i++)
                        labels[i] = choices.get(i).getName() + "\n" + choices.get(i).getAddress();
                    box("选择" + purpose).setItems(labels, (d,i) -> {
                        if (!active.getAsBoolean()) return;
                        LocationSearchClient.LocationResult choice = choices.get(i);
                        JsonObject finish = new JsonObject();
                        if (!choice.getGooglePlaceId().isEmpty()) finish.addProperty("place_id", choice.getGooglePlaceId());
                        else {
                            finish.addProperty("coordinate_type","WGS84");
                            finish.addProperty("latitude",choice.getLatitude());
                            finish.addProperty("longitude",choice.getLongitude());
                        }
                        selected.accept(finish, labels[i].replace("\n"," · ").trim());
                    }).show();
                });
            }
        });
    }

    private void calculate() {
        if (dialogue.skip == 0 && !dialogue.deadline().isEmpty() && stops.size() >= 3 && stops.size() <= 5) {
            run(COMPARE, dialogue.preference());
        } else {
            List<TourTravelAttractionResult> path = new ArrayList<>(stops);
            if (dialogue.skip > 0) path.remove(dialogue.skip - 1);
            try { preview(path, false); }
            catch (IllegalArgumentException invalid) { reply.accept(invalid.getMessage()); }
        }
    }

    private void run(TravelFieldQuery kind, String prompt) {
        if (!active.getAsBoolean()) return;
        try {
            List<Integer> selected = indices(prompt, stops.size());
            if (kind == WEATHER || kind == STREET) {
                if (selected.size() == 1) single(kind, selected.get(0));
                else if (stops.size() == 1) single(kind, 0);
                else box("选择查询站点").setItems(labels(), (d, index) -> single(kind, index)).show();
                return;
            }
            if (stops.size() < 2) {
                reply.accept(title + "只有一站。请在步行规划中选定出发地，再核对路线和开放时间。");
                return;
            }
            if (kind == COMPARE) {
                if (!selected.isEmpty() || stops.size() < 3 || stops.size() > 5) {
                    reply.accept("请用一个起点和 2–4 个目的站比较整条路线，不指定单站。");
                    return;
                }
                route(stops, "", "");
                times("按原顺序逐一试算少去一站，核对原路线和备选的天气与爬升。仅预览。"
                        + "\n起点「" + stops.get(0).getAttractionName() + "」，终点「" + finishName + "」，请核对出发日期和返程时限。",
                        true, true, (at, deadline, local) -> new TravelRouteComparison(stops, at, deadline, prompt,
                                (req, receive) -> post(req, receive, req.has("tool")), (text, skip) -> {
                                    selection.accept(skip, schedule);
                                    reply.accept(title + local + "\n" + text + (skip == 0 ? ""
                                            : "\n可回复「应用备选」预览新计划，确认后另存，原计划保留。"));
                                }).returnTo(finish, finishName).start());
                return;
            }
            if (kind == INDOOR) {
                indoor();
                return;
            }
            List<TourTravelAttractionResult> route = stops;
            if (selected.size() == 2) {
                route = Arrays.asList(stops.get(selected.get(0)), stops.get(selected.get(1)));
            } else if (!selected.isEmpty()) {
                int end = selected.get(0);
                if (end == 0) {
                    reply.accept("第一站是默认起点。要查询它的开放时间或到达路线，请指定其他起点，例如「第二站到第一站走多久」。");
                    return;
                }
                route = stops.subList(kind == CLIMB ? end - 1 : 0, end + 1);
            }
            if (kind == CLIMB) {
                route(route, "", ""); // Validate every reference before starting the sequence.
                climb(route, 0, new StringBuilder());
            } else preview(route, false);
        } catch (IllegalArgumentException invalid) {
            reply.accept(invalid.getMessage());
        }
    }

    private String[] labels() {
        String[] values = new String[stops.size()];
        for (int i = 0; i < stops.size(); i++) values[i] = "第" + (i + 1) + "站 · " + stops.get(i).getAttractionName();
        return values;
    }

    private void single(TravelFieldQuery kind, int i) {
        if (!active.getAsBoolean()) return;
        JsonObject stop;
        try {
            stop = point(stops.get(i));
        } catch (IllegalArgumentException invalid) {
            reply.accept(invalid.getMessage());
            return;
        }
        String name = labels()[i];
        JsonObject req = new JsonObject();
        req.add("stop", stop);
        if (kind == WEATHER) {
            req.addProperty("tool", "weather");
            times(name, false, (at, deadline, local) -> {
                req.addProperty("arrival_utc", at);
                post(req, data -> reply.accept(title + name + "\n" + local + "\n" + forecast(data)));
            });
        } else if (!"入口".equals(str(stop, "role"))) {
            reply.accept(name + "未标记为入口。请选已核实的入口站点，避免用附近街景误导导航。");
        } else {
            req.addProperty("tool", "street");
            post(req, data -> {
                if (data.has("unknown") || !data.has("date")) {
                    reply.accept(name + "暂无入口街景。");
                    return;
                }
                String date = str(data, "date");
                String note = name + "附近街景，朝向未核实。"
                        + (date.isEmpty() ? "拍摄日期未知。" : "拍摄于 " + date) + "\nGoogle Maps";
                reply.accept(title + note);
                box("入口街景").setMessage(note).setPositiveButton("查看街景", (dialog, which) -> {
                    req.addProperty("tool", "photo");
                    post(req, photo -> showPhoto(name, photo));
                }).show();
            });
        }
    }

    private void showPhoto(String name, JsonObject data) {
        String image = str(data, "photo");
        if (image.isEmpty() || image.length() > 2000000) {
            reply.accept("暂无可用街景图片。");
            return;
        }
        byte[] bytes = Base64.decode(image, Base64.DEFAULT);
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
        if (bitmap == null) {
            reply.accept("街景图片暂时无法显示。");
            return;
        }
        ImageView view = new ImageView(host);
        view.setImageBitmap(bitmap);
        view.setAdjustViewBounds(true);
        view.setContentDescription(name + "附近街景，朝向未核实");
        box(name).setMessage("Google Maps  " + str(data, "copyright")).setView(view)
                .setNegativeButton("关闭", null).show();
    }

    private void climb(List<TourTravelAttractionResult> route, int i, StringBuilder out) {
        TourTravelAttractionResult from = route.get(i), to = route.get(i + 1);
        JsonObject req = route(Arrays.asList(from, to), "", "");
        req.remove("depart_at");
        req.addProperty("tool", "climb");
        req.addProperty("leg", 0);
        post(req, data -> {
            out.append("\n\n").append(from.getAttractionName()).append(" → ").append(to.getAttractionName());
            String up = str(data, "ascent"), slope = str(data, "slope");
            if (data.has("unknown") || up.isEmpty() || slope.isEmpty()) out.append(" · 暂无可靠高程");
            else out.append(" · 估算爬升 ").append(up).append(" 米，较陡上坡约 ").append(slope).append("%");
            if (i + 2 < route.size()) climb(route, i + 1, out);
            else reply.accept(title + "步行起伏" + out + "\n\nGoogle Maps · 桥隧和台阶以现场为准。");
        });
    }

    private void indoor() {
        String[] labels = labels();
        boolean[] keep = new boolean[labels.length - 1];
        box("从首站出发，勾选已确认的室内站点")
                .setMultiChoiceItems(Arrays.copyOfRange(labels, 1, labels.length), keep, (d, i, checked) -> keep[i] = checked)
                .setPositiveButton("试排备选", (d, which) -> {
                    if (!active.getAsBoolean()) return;
                    List<TourTravelAttractionResult> candidate = new ArrayList<>();
                    candidate.add(stops.get(0));
                    for (int i = 0; i < keep.length; i++) if (keep[i]) candidate.add(stops.get(i + 1));
                    try {
                        preview(candidate, true);
                    } catch (IllegalArgumentException invalid) {
                        reply.accept(invalid.getMessage());
                    }
                }).show();
    }

    private void preview(List<TourTravelAttractionResult> route, boolean indoor) {
        JsonObject req = route(route, "", "");
        StringBuilder names = new StringBuilder();
        for (TourTravelAttractionResult stop : route) {
            if (names.length() > 0) names.append(" → ");
            names.append(stop.getAttractionName());
        }
        int skipped = continuing ? dialogue.skip : 0;
        if (skipped > 0) names.insert(0, "仅试算跳过原第" + skipped + "站，原计划保留。\n");
        times(names.toString(), true, (at, deadline, local) -> {
            req.addProperty("depart_at", at);
            if (finish != null) req.add("return_to", finish);
            if (!deadline.isEmpty()) req.addProperty("return_by", deadline);
            post(req, data -> {
                String result = describe(data, route).replace("返回起点", "返回" + finishName);
                boolean eligible = continuing && (skipped > 0 || schedule != null) && RouteDialogue.verified(data, !deadline.isEmpty());
                if (eligible) selection.accept(skipped - 1, schedule);
                reply.accept(title + (indoor ? "室内备选，路段仍可能露天" : "步行试算")
                        + " · 未修改计划\n" + local + "\n\n" + result
                        + (eligible ? "\n回复「应用备选」可预览并确认另存。" : ""));
            });
        });
    }

    private interface TimedQuery {
        void run(String at, String deadline, String local);
    }

    private void times(String description, boolean route, TimedQuery query) {
        times(description, route, false, query);
    }

    private void times(String description, boolean route, boolean compare, TimedQuery query) {
        SimpleDateFormat local = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        local.setLenient(false);
        SimpleDateFormat utc = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        utc.setTimeZone(TimeZone.getTimeZone("UTC"));
        LinearLayout form = new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * host.getResources().getDisplayMetrics().density);
        form.setPadding(pad, pad / 2, pad, 0);
        String zone = local.getTimeZone().getID();
        TextView hint = new TextView(host);
        hint.setText(description + (finish == null ? "" : "\n返程点「" + finishName + "」，确认另存后保留地点名称与地址") + "\n" + (route ? "从首个所列站点出发" : "预报时刻")
                + " · 手机时区 " + zone + "\n格式 YYYY-MM-DD HH:mm");
        form.addView(hint);
        EditText start = new EditText(host);
        start.setSingleLine(true);
        start.setText(continuing ? dialogue.departure() : local.format(new Date()));
        form.addView(start);
        EditText end = new EditText(host);
        if (route) {
            end.setSingleLine(true);
            if (continuing) end.setText(dialogue.deadline());
            end.setHint(compare ? "请填写最晚到达终点时间" : "最晚到达终点时间（留空为单程）");
            form.addView(end);
        }
        AlertDialog dialog = box(route ? "确认步行时间" : "确认预报时刻").setView(form)
                .setPositiveButton("查询", null).show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
            if (!active.getAsBoolean()) return;
            String from = start.getText().toString().trim(), to = end.getText().toString().trim();
            try {
                Date a = local.parse(from);
                if (a == null || !from.equals(local.format(a))) throw new ParseException("", 0);
                long delta = a.getTime() - System.currentTimeMillis();
                if (!route && (delta < -3600000L || delta > 240L * 3600000L)) {
                    start.setError("请选当前时段至未来 10 天内的预报时刻。");
                    return;
                }
                if (continuing && delta < -60000) {
                    start.setError("出发时间已过，请调整。");
                    return;
                }
                if ((compare || continuing && !dialogue.deadline().isEmpty()) && to.isEmpty()) {
                    end.setError("比较路线需要最晚到达终点时间。");
                    return;
                }
                Date b = to.isEmpty() ? null : local.parse(to);
                if (b != null && (!to.equals(local.format(b)) || !b.after(a) || b.getTime() - a.getTime() > 172800000L)) {
                    end.setError("请填写出发后 48 小时内的返程时限。");
                    return;
                }
                dialog.dismiss();
                if (continuing) dialogue.confirm(from, to);
                if (continuing && b != null) {
                    schedule = TripSchedule.timing(from,to,zone,finishLabel == null ? stops.get(0).getAttractionName() : finishLabel);
                    if (wantsNight && from.substring(0,10).equals(to.substring(0,10))) {
                        reply.accept("住宿分日请指定次日返程时间。");
                        return;
                    }
                    if (!from.substring(0,10).equals(to.substring(0,10))) {
                        java.util.Calendar tomorrow = java.util.Calendar.getInstance();
                        tomorrow.setTime(a);
                        tomorrow.add(java.util.Calendar.DATE,1);
                        boolean adjacent = local.format(tomorrow.getTime()).substring(0,10).equals(to.substring(0,10));
                        if (adjacent && stops.size() - (dialogue.skip > 0 ? 1 : 0) >= 3) {
                            box("跨天步行安排").setMessage("住宿分日按原顺序核对两天路线，不比较删站，不预订。连续步行不安排休息。")
                                .setPositiveButton("住宿分日", (d,w) -> divide(utc.format(a),utc.format(b),local,utc))
                                .setNeutralButton("连续步行", (d,w) -> query.run(utc.format(a),utc.format(b),TripSchedule.summary(schedule))).show();
                            return;
                        }
                        if (wantsNight) {
                            reply.accept("住宿分日需要相邻两天，除起点外每天至少一站。请调整后重试。");
                            return;
                        }
                    }
                }
                query.run(utc.format(a), b == null ? "" : utc.format(b),
                        from + (to.isEmpty() ? "" : "，最晚 " + to + " 返回" + finishName) + " · " + zone);
            } catch (ParseException bad) {
                Toast.makeText(host, "请按示例核对日期与时间。", Toast.LENGTH_LONG).show();
            }
        });
    }

    private void divide(String start, String by, SimpleDateFormat local, SimpleDateFormat utc) {
        if (!active.getAsBoolean()) return;
        int skip = dialogue.skip - 1;
        List<TourTravelAttractionResult> path = new ArrayList<>(stops);
        if (skip > 0) path.remove(skip);
        String[] options = new String[path.size()-2];
        for (int i=0;i<options.length;i++) options[i] = "首日到「"+path.get(i+1).getAttractionName()
                +"」 · 次日从住宿点去「"+path.get(i+2).getAttractionName()+"」";
        box("选择分日位置").setItems(options,(d,index) -> {
            int after = index+2;
            LinearLayout form = new LinearLayout(host);
            form.setOrientation(LinearLayout.VERTICAL);
            EditText hotel = new EditText(host), in = new EditText(host), out = new EditText(host);
            hotel.setHint("住宿点名称和城市");
            for (EditText field : new EditText[]{hotel,in,out}) {
                field.setSingleLine(true);
                form.addView(field);
            }
            in.setHint("首日最晚到店，如 21:00");
            out.setHint("次日出发，如 08:30");
            AlertDialog dialog = box("住宿安排").setMessage(options[index]+"\n手机时区 "+str(schedule,"zone"))
                    .setView(form).setPositiveButton("查找住宿点",null).show();
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
                if (!active.getAsBoolean()) return;
                String name = hotel.getText().toString().trim();
                if (name.isEmpty()) { hotel.setError("请填写具体地点"); return; }
                try {
                    JsonObject n = TripSchedule.night(schedule,name,after,path.size(),
                            in.getText().toString().trim(),out.getText().toString().trim());
                    Date check = local.parse(str(n,"checkIn")), resume = local.parse(str(n,"resume"));
                    if (check == null || resume == null || !resume.after(check)) throw new IllegalArgumentException();
                    dialog.dismiss();
                    chooseLocation(name,"住宿点",(point,label) -> {
                        n.addProperty("hotel",label);
                        schedule.add("night",n);
                        JsonObject[] days;
                        try { days = TripSchedule.days(path,after,point,finish,start,utc.format(check),utc.format(resume),by); }
                        catch (IllegalArgumentException e) { reply.accept(e.getMessage()); return; }
                        post(days[0], first -> {
                            String one = describe(first,path.subList(0,after)).replace("返回起点","到住宿点");
                            post(days[1], second -> {
                                String two = describe(second,path.subList(after-1,path.size()),label).replace("返回起点","返回"+finishName);
                                boolean ok = RouteDialogue.verified(first,true) && RouteDialogue.verified(second,true);
                                if (ok) selection.accept(skip,schedule);
                                reply.accept(title+TripSchedule.summary(schedule)+"\n住宿仅作路线衔接，入住条件请自行核实。"
                                        +"\n第1天\n"+one+"\n第2天\n"+two+(ok ? "\n回复「应用备选」预览并确认另存。"
                                        : "\n未核实两天全部路段、开放时间或到达时限，暂不另存。"));
                            });
                        });
                    });
                } catch (IllegalArgumentException | ParseException error) {
                    in.setError("请按 HH:mm 填写，首日到店晚于出发，次日出发早于返程时限。");
                }
            });
        }).show();
    }

    private void post(JsonObject req, Consumer<JsonObject> result) {
        post(req, result, false);
    }

    private void post(JsonObject req, Consumer<JsonObject> result, boolean optional) {
        if (!active.getAsBoolean()) return;
        client.queryTripField(req, token, new TourInfoApiClient.ApiCallback<JsonObject>() {
            @Override public void onSuccess(JsonObject data) {
                host.runOnUiThread(() -> {
                    if (!active.getAsBoolean()) return;
                    try {
                        result.accept(data);
                    } catch (RuntimeException malformed) {
                        reply.accept("现场数据不完整，暂时无法核实。未修改计划。");
                    }
                });
            }
            @Override public void onFailure(Exception error) {
                host.runOnUiThread(() -> {
                    if (!active.getAsBoolean()) return;
                    if (optional && !(error instanceof TourInfoApiClient.Unauthenticated)) {
                        JsonObject unavailable = new JsonObject();
                        unavailable.addProperty("field_error", error instanceof TourInfoApiClient.FieldRateLimit
                                ? "现场查询已限流" : "现场查询暂时不可用");
                        onSuccess(unavailable);
                        return;
                    }
                    reply.accept(error instanceof TourInfoApiClient.FieldRateLimit ? "现场查询过于频繁，请稍后再试。"
                            : error instanceof TourInfoApiClient.Unauthenticated ? "登录已失效，请重新登录。"
                            : "未能取得现场数据，请核对地点与时间后重试。原计划已保留。");
                });
            }
        });
    }
}
