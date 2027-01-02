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

/** Read-only planning. Model suggestions never authorize a plan write or select a hotel. */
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
    private final JsonObject saved;
    private List<JsonObject> defaults = new ArrayList<>();
    private String budget = "";
    private boolean replan;
    private int adviceVersion;
    private final List<JsonObject> hotels = new ArrayList<>();
    private String finishName = "起点";
    private final java.util.function.BiConsumer<Integer, JsonObject> selection;

    TravelFieldActions(AppCompatActivity host, TourInfoApiClient client, String token,
                       BooleanSupplier active, Consumer<String> reply, TourTravelPlanOverviewResult data, RouteDialogue dialogue, java.util.function.BiConsumer<Integer, JsonObject> selection) {
        this.dialogue = dialogue;
        this.saved = data.savedSchedule();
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
        return PilgrimThemedDialogHelper.createBuilder(host, title + text).setNegativeButton("取消", null);
    }

    private AlertDialog showBox(MaterialAlertDialogBuilder builder) {
        return PilgrimThemedDialogHelper.showStyled(host, builder);
    }

    void start(String prompt) {
        if (stops.isEmpty()) {
            reply.accept(title + "还没有站点，请先添加并确认地点。");
            return;
        }
        if (TransportOptions.requested(prompt)) {
            transport(prompt);
            return;
        }
        if (dialogue.editing(prompt)) {
            editDay(prompt);
            return;
        }
        if (TripSchedule.request(prompt)) {
            setup(prompt);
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
            TravelFieldQuery[] options = {WALK, CLIMB, WEATHER, STREET, INDOOR, COMPARE, TRANSPORT};
            showBox(box("选择现场查询").setItems(new String[]{"步行与开放时间", "分段爬升", "天气", "入口街景", "雨天室内备选", "比较路线与返程", "公交与步行比较"},
                    (d, i) -> run(options[i], prompt)));
        } else if (kind != null) run(kind, prompt);
    }

    private JsonObject transportDefaults;

    private void transportDay(String prompt,int day) {
        try {
            List<String> names=new ArrayList<>();
            JsonObject req=TransportOptions.dayPath(dialogue.draft,day,names);
            transportDefaults=dialogue.draft.requests.get(day);
            transportZones(prompt,req,names);
        } catch(IllegalArgumentException invalid) { reply.accept(invalid.getMessage()); }
    }

    private void transport(String prompt) {
        try {
            List<TourTravelAttractionResult> source=dialogue.draft==null?stops:dialogue.draft.path;
            int day=TransportOptions.requestedDay(prompt);
            if(day>=0) {
                if(dialogue.draft==null) { reply.accept("请先完成分日试算，再按日期比较交通。"); return; }
                if (!indices(prompt,source.size()).isEmpty()) {
                    reply.accept("请说「第"+(day+1)+"天比较公交和步行」查询整天，或按草稿全程站序单独指定一段。");
                    return;
                }
                transportDay(prompt,day);
                return;
            }
            List<Integer> ids=indices(prompt,source.size());
            if (source.size()<2) { reply.accept("请先确认至少两个地点。"); return; }
            if (ids.size()==2) {
                transportPath(prompt,Arrays.asList(source.get(ids.get(0)),source.get(ids.get(1))));
                return;
            }
            List<String> options=new ArrayList<>();
            List<List<TourTravelAttractionResult>> paths=new ArrayList<>();
            if (ids.isEmpty() && source.size()<=5 && dialogue.draft==null) {
                options.add("按原顺序比较全程（"+source.size()+"站）");
                paths.add(source);
            }
            for(int i=0;i+1<source.size();i++) {
                if(!ids.isEmpty() && i!=ids.get(0) && i+1!=ids.get(0))continue;
                options.add("第"+(i+1)+"段 · "+source.get(i).getAttractionName()+" → "+source.get(i+1).getAttractionName());
                paths.add(source.subList(i,i+2));
            }
            if (dialogue.draft!=null && ids.isEmpty())
                for(int dayIndex=0;dayIndex<dialogue.draft.requests.size();dayIndex++)
                    options.add("第"+(dayIndex+1)+"天（含住宿衔接或返程）");
            showBox(box(dialogue.draft==null?"按计划站序选择交通范围":"选择直达段或整天行程")
                    .setItems(options.toArray(new String[0]),(d,i)->{
                        if (i<paths.size()) transportPath(prompt,paths.get(i));
                        else transportDay(prompt,i-paths.size());
                    }));
        } catch (IllegalArgumentException problem) { reply.accept(problem.getMessage()); }
    }

    private void transportPath(String prompt,List<TourTravelAttractionResult> path) {
        if (!active.getAsBoolean()) return;
        try {
            JsonObject req=TransportOptions.path(path);
            List<String> names=new ArrayList<>();
            for (TourTravelAttractionResult stop:path) names.add(stop.getAttractionName());
            StringBuilder scope=new StringBuilder();
            for (String name:names) {
                if (scope.length()>0) scope.append(" → ");
                scope.append(name);
            }
            String[] choices={"到最后一站为止","最后一站游览后回到起点","选择其他返程地点"};
            showBox(box("确认交通比较范围").setItems(new String[]{scope+"\n"+choices[0],choices[1],choices[2]},(d,i)->{
                if (!active.getAsBoolean()) return;
                if (i==0) { transportZones(prompt,req,names); return; }
                if (names.size()>=5) { reply.accept("含返程最多4段，请缩短路线后重试。"); return; }
                if (i==1) {
                    req.getAsJsonArray("stops").add(req.get("start").deepCopy());
                    names.add(names.get(0));
                    transportZones(prompt,req,names);
                } else {
                    AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(host);
                    LinearLayout wrapper = PilgrimThemedDialogHelper.createFormContainer(host);
                    EditText query = PilgrimThemedDialogHelper.createRoundedInput(host, palette, "", "城市和具体返程地点");
                    wrapper.addView(query);
                    showBox(box("返程地点").setView(wrapper).setPositiveButton("查找地点",(dialog,which)->{
                        String name=query.getText().toString().trim();
                        if(!active.getAsBoolean() || name.isEmpty())return;
                        chooseLocation(name,"返程点",(point,label)->{
                            req.getAsJsonArray("stops").add(point);
                            names.add(label);
                            transportZones(prompt,req,names);
                        });
                    }));
                }
            }));
        } catch(IllegalArgumentException problem) { reply.accept(problem.getMessage()); }
    }

    private void transportZones(String prompt,JsonObject req,List<String> names) {
        post(req,data->{
            com.google.gson.JsonArray zones=data.getAsJsonArray("zones");
            String first=zones!=null && zones.size()==2 && zones.get(0).isJsonPrimitive()?zones.get(0).getAsString():"";
            String last=zones!=null && zones.size()==2 && zones.get(1).isJsonPrimitive()?zones.get(1).getAsString():"";
            transportTimes(prompt,req,names,first,last);
        },true);
    }

    private EditText transportInput(LinearLayout form, AppThemeStyler.Palette palette, String label, String value) {
        form.addView(PilgrimThemedDialogHelper.createFieldLabel(host, palette, label));
        EditText field = PilgrimThemedDialogHelper.createRoundedInput(
                host,
                palette,
                value,
                label.contains("时区") ? "例如 Asia/Tokyo" : "yyyy-MM-dd HH:mm"
        );
        form.addView(field);
        return field;
    }

    private void transportTimes(String prompt,JsonObject path,List<String> names,String first,String last) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(host);
        LinearLayout form = PilgrimThemedDialogHelper.createFormContainer(host);
        StringBuilder route=new StringBuilder("按以下顺序比较，计入中途停留，终点只计抵达。");
        for(int i=0;i<names.size();i++) {
            route.append("\n").append(i+1).append(". ").append(names.get(i));
            if(i>0 && i<names.size()-1)route.append(" · 停留 ")
                    .append(str(path.getAsJsonArray("stops").get(i-1).getAsJsonObject(),"stay_minutes")).append("分钟");
        }
        form.addView(PilgrimThemedDialogHelper.createInfoCard(
                host,
                palette,
                route + (transportDefaults == null ? "" : "\n初始时间取自当前草稿，可在下面调整。")
                        + "\n请核对两地当地时间与时区。仅试算，不会写入行程。"
        ));
        long now=System.currentTimeMillis();
        EditText a=transportInput(form,palette,"出发地时区",first);
        EditText from=transportInput(form,palette,"当地出发时间",transportDefaults==null?TransportOptions.suggested(prompt,first,now,false)
                :TransportOptions.draftTime(transportDefaults,"depart_at",first));
        EditText b=transportInput(form,palette,"终点时区",last);
        boolean required=transportDefaults!=null || TransportOptions.requiresDeadline(prompt);
        EditText to=transportInput(form,palette,required?"最晚到达时间（必填）":"最晚到达时间（可选）",
                transportDefaults==null?TransportOptions.suggested(prompt,last,now,true)
                :TransportOptions.draftTime(transportDefaults,"return_by",last));
        List<EditText> stays=new ArrayList<>();
        for(int i=1;i<names.size()-1;i++) {
            EditText stay=transportInput(form,palette,names.get(i)+" · 停留分钟（含用餐、拍照）",
                    str(path.getAsJsonArray("stops").get(i-1).getAsJsonObject(),"stay_minutes"));
            stay.setHint("1–180");
            stay.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            stays.add(stay);
        }
        android.widget.ScrollView scroll=new android.widget.ScrollView(PilgrimThemedDialogHelper.themedContext(host));
        scroll.addView(form);
        AlertDialog dialog=showBox(box("公交与步行比较").setView(scroll).setPositiveButton("查询交通方案",null));
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!active.getAsBoolean())return;
            String origin=a.getText().toString().trim(),dest=b.getText().toString().trim();
            String start=from.getText().toString().trim(),end=to.getText().toString().trim();
            if(required && end.isEmpty()) { to.setError("请确认终点当地的到达时限。"); return; }
            try {
                JsonObject req=TransportOptions.request(path,start,end,origin,dest,System.currentTimeMillis());
                for(int i=0;i<stays.size();i++) {
                    String value=stays.get(i).getText().toString().trim();
                    if(!value.matches("[1-9][0-9]{0,2}") || Integer.parseInt(value)>180) {
                        stays.get(i).setError("请填写 1–180 分钟"); return;
                    }
                    req.getAsJsonArray("stops").get(i).getAsJsonObject().addProperty("stay_minutes",Integer.parseInt(value));
                }
                dialog.dismiss();
                post(req,result->{
                    reply.accept(TransportOptions.describe(result,names,origin,dest,start,end));
                    int skip=TransportOptions.skipCandidate(req,result);
                    if(skip<0 || !active.getAsBoolean())return;
                    String name=names.get(skip+1);
                    showBox(box("现有方案均超时").setMessage("「"+name+"」是中途停留最长的站点。要另查一次跳过它的路线吗？实际节省时间取决于班次和绕行，原行程保留。")
                            .setPositiveButton("试算备选",(d,w)->{
                                if(!active.getAsBoolean())return;
                                JsonObject alternative=req.deepCopy();
                                alternative.getAsJsonArray("stops").remove(skip);
                                List<String> shorter=new ArrayList<>(names);
                                shorter.remove(skip+1);
                                post(alternative,adjusted->reply.accept("试算跳过「"+name+"」。"
                                        +TransportOptions.savings(result,adjusted)+"\n"
                                        +TransportOptions.describe(adjusted,shorter,origin,dest,start,end)));
                            }));
                });
            } catch(IllegalArgumentException error) { Toast.makeText(host,error.getMessage(),Toast.LENGTH_LONG).show(); }
        });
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
                    showBox(box("核对本轮调整").setMessage(parsed + "。其余条件沿用，暂不写入。")
                            .setPositiveButton("继续试算", (d,w) -> applyConstraints(parsed)));
                });
            }
            public void onFailure(Exception error) {
                host.runOnUiThread(() -> { if (active.getAsBoolean()) clarify(); });
            }
            private void clarify() { reply.accept("未能可靠理解本轮调整，原条件保留。请分开说明出发、返程时间和具体终点。"); }
        });
    }

    private DayEdit.Draft building;

    private void editDay(String prompt) {
        DayEdit.Draft draft=dialogue.draft;
        if (draft==null) {
            reply.accept(saved==null ? "请先完成一次分日试算，再指定要调整的日期。" : "请先说「按原安排重排」核实住宿和返程地点，再修改单日。");
            return;
        }
        String command=TripRevision.clean(prompt);
        try {
            if (TripRevision.historyCommand(command)) {
                DayEdit.Draft chosen=dialogue.versions.select(command);
                publish(chosen);
                reply.accept(("对比上一版".equals(command)?dialogue.versions.comparison():dialogue.versions.overview())+"\n"+TripRevision.itinerary(chosen)
                        +"\n沿用当时试算，未重查地图，未写入。"+saveHint(chosen));
                return;
            }
            TripRevision edit=new TripRevision(draft,prompt);
            if (edit.lockOnly) {
                dialogue.versions.add(edit.next);
                publish(edit.next);
                reply.accept("草稿第"+dialogue.versions.version()+"版 · "+edit.next.change+"。未重算地图，未写入。锁定仅在本次试算内生效。");
            } else if (edit.rain) {
                showBox(box("请选择一个室外站点").setItems(edit.rainChoices(),(d,i)->{
                    if (!active.getAsBoolean() || dialogue.draft!=edit.base) return;
                    edit.rainChoice(i);
                    enterLocation(edit);
                }));
            } else if (edit.query==null) {
                verifyEdit(edit,0,new StringBuilder());
            } else if (edit.query.isEmpty()) {
                enterLocation(edit);
            } else resolveEdit(edit,edit.query);
        } catch (IllegalArgumentException invalid) {
            reply.accept(invalid.getMessage()+"原安排保留。");
        }
    }

    private void enterLocation(TripRevision edit) {
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(host);
        LinearLayout wrapper = PilgrimThemedDialogHelper.createFormContainer(host);
        EditText field = PilgrimThemedDialogHelper.createRoundedInput(host, palette, "", "城市和具体地点名称");
        wrapper.addView(field);
        showBox(box(edit.hotel?"更换住宿点":edit.rain?"选择室内备选":"选择替换或新增地点").setView(wrapper)
                .setMessage("请输入具体地点，室内条件和营业状态需自行核实。")
                .setPositiveButton("查找地点",(d,w)->resolveEdit(edit,field.getText().toString().trim())));
    }

    private void resolveEdit(TripRevision edit,String query) {
        if (!active.getAsBoolean() || dialogue.draft!=edit.base) return;
        if (query.isEmpty()) { reply.accept("未指定地点，原安排保留。"); return; }
        chooseLocation(query,edit.hotel?"住宿点":"游览点",(point,label)->{
            if (dialogue.draft!=edit.base) return;
            try {
                edit.choose(point,label);
                verifyEdit(edit,0,new StringBuilder());
            } catch (IllegalArgumentException invalid) {
                reply.accept(invalid.getMessage()+"原安排保留。");
            }
        });
    }

    private void publish(DayEdit.Draft chosen) {
        dialogue.draft=chosen;
        if (chosen.verified.contains(false)) selection.accept(0,null);
        else selection.accept(chosen.skip,chosen.schedule);
    }

    private static String saveHint(DayEdit.Draft chosen) {
        return chosen.verified.contains(false) ? "仍有日期待核实，不能另存。" : "可回复「应用备选」预览并确认另存。";
    }

    private void verifyEdit(TripRevision edit,int cursor,StringBuilder details) {
        if (!active.getAsBoolean() || dialogue.draft!=edit.base) return;
        if (edit.affected.isEmpty()) {
            reply.accept("与当前安排一致，未重复查询。");
            return;
        }
        int i=edit.affected.get(cursor);
        post(edit.next.requests.get(i),data->{
            if (dialogue.draft!=edit.base) return;
            String result=edit.describeDay(i,data);
            if (!edit.verifyDay(i,data)) {
                reply.accept("第"+(i+1)+"天调整未通过，请核对抵达时段和开放时间。整次调整未生效，保留原方案。\n"+result);
                return;
            }
            details.append("\n第").append(i+1).append("天\n").append(result);
            if (cursor+1<edit.affected.size()) {
                verifyEdit(edit,cursor+1,details);
                return;
            }
            if (!edit.ready()) return;
            dialogue.versions.add(edit.next);
            publish(edit.next);
            StringBuilder scope=new StringBuilder();
            for (int index:edit.affected) {
                if (scope.length()>0) scope.append("、");
                scope.append("第").append(index+1).append("天");
            }
            reply.accept("草稿第"+dialogue.versions.version()+"版 · "+edit.next.change+"\n仅重算"+scope
                    +"，其他日期不变。未写入。\n"+TripRevision.itinerary(edit.next)+details
                    +"\n可回复「撤销上一步」「查看版本」。"+saveHint(edit.next));
        });
    }

    private void setup(String prompt) {
        java.util.regex.Matcher money=java.util.regex.Pattern.compile("[0-9]{1,7}(元|日元|人民币|美元|港元)").matcher(prompt.replace(" ",""));
        prompt=TripSchedule.command(prompt);
        replan = prompt.contains("重排");
        if (replan && saved == null) {
            reply.accept("没有与当前日期和站序一致的云端安排。请重新分日规划，原行程保留。");
            return;
        }
        defaults = TripSchedule.nights(replan ? saved : null);
        int nights = replan ? defaults.size() : prompt.contains("天")
                ? TravelPlanConversation.number(prompt.substring(0,1))-1 : Math.min(2,stops.size()-2);
        if (prompt.contains("天") && nights != TravelPlanConversation.number(prompt.substring(2,3))) {
            reply.accept("请核对天数和晚数，每两天之间安排一晚。");
            return;
        }
        if (nights<0 || stops.size()<nights+2 || stops.size()>7 || (!replan && nights==0)) {
            reply.accept("请选首站和最多六个目的站，每天至少安排一个目的站。");
            return;
        }
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(host);
        LinearLayout form = PilgrimThemedDialogHelper.createFormContainer(host);
        EditText target = PilgrimThemedDialogHelper.createRoundedInput(host, palette, "", "返程地点，留空返回首站");
        EditText limit = PilgrimThemedDialogHelper.createRoundedInput(host, palette, "", "每晚预算和币种，如 8000 日元（可选）");
        if (money.find()) limit.setText(money.group());
        form.addView(PilgrimThemedDialogHelper.createFieldLabel(host, palette, "返程地点"));
        form.addView(target);
        form.addView(PilgrimThemedDialogHelper.createFieldLabel(host, palette, "每晚预算（可选）"));
        form.addView(limit);
        if (replan && !str(saved,"finish").equals(stops.get(0).getAttractionName()))
            target.setText(str(saved,"finish").split(" · ",2)[0]);
        String today=new SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new Date());
        String from=replan ? str(saved,"from") : TripSchedule.date(today,1)+" 09:00";
        String by=replan ? str(saved,"by") : TripSchedule.date(today,nights+1)+" 18:00";
        android.widget.ScrollView scroll = new android.widget.ScrollView(PilgrimThemedDialogHelper.themedContext(host));
        scroll.addView(form);
        showBox(box(replan ? "重排已保存行程" : "分日住宿规划")
                .setMessage((replan ? TripSchedule.summary(saved)+"\n沿用原钟点，请按手机时区核对日期和地点。\n" : "")
                        +"下一步可修改日期。填预算后，启用的模型会根据预算、相邻站名和时间推荐区域，不查询房价。")
                .setView(scroll).setPositiveButton("核对时间",(d,w)->{
                    if (!active.getAsBoolean()) return;
                    continuing=true;
                    wantsNight=nights>0;
                    budget=limit.getText().toString().trim();
                    if (budget.length()>40) { reply.accept("请简短填写每晚金额和币种。"); return; }
                    dialogue.skip=0;
                    dialogue.wantsNight=wantsNight;
                    dialogue.confirm(from,by);
                    dialogue.destination=target.getText().toString().trim();
                    resolveFinish();
                }));
    }

    private void applyConstraints(String prompt) {
        if (!active.getAsBoolean()) return;
        String question = dialogue.update(prompt, stops.get(0).getAttractionName(), stops.size(),
                java.util.Calendar.getInstance());
        if (!question.isEmpty()) { reply.accept(title + question); return; }
        wantsNight |= dialogue.wantsNight;
        resolveFinish();
    }

    private void resolveFinish() {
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
                    showBox(box("选择" + purpose).setItems(labels, (d,i) -> {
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
                    }));
                });
            }
        });
    }

    private void calculate() {
        if (!replan && !wantsNight && dialogue.skip == 0 && !dialogue.deadline().isEmpty() && stops.size() >= 3 && stops.size() <= 5) {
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
        if (kind==TRANSPORT) { transport(prompt); return; }
        try {
            List<Integer> selected = indices(prompt, stops.size());
            if (kind == WEATHER || kind == STREET) {
                if (selected.size() == 1) single(kind, selected.get(0));
                else if (stops.size() == 1) single(kind, 0);
                else showBox(box("选择查询站点").setItems(labels(), (d, index) -> single(kind, index)));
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
                showBox(box("入口街景").setMessage(note).setPositiveButton("查看街景", (dialog, which) -> {
                    req.addProperty("tool", "photo");
                    post(req, photo -> showPhoto(name, photo));
                }));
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
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(host);
        LinearLayout preview = PilgrimThemedDialogHelper.wrapImagePreview(
                host, palette, bitmap, name + "附近街景，朝向未核实");
        showBox(box(name).setMessage("Google Maps  " + str(data, "copyright")).setView(preview)
                .setNegativeButton("关闭", null));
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
        showBox(box("从首站出发，勾选已确认的室内站点")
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
                }));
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
        AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(host);
        LinearLayout form = PilgrimThemedDialogHelper.createFormContainer(host);
        String zone = local.getTimeZone().getID();
        form.addView(PilgrimThemedDialogHelper.createInfoCard(
                host,
                palette,
                description + (finish == null ? "" : "\n返程点「" + finishName + "」，确认另存后保留地点名称与地址")
                        + "\n" + (route ? "从首个所列站点出发" : "预报时刻")
                        + " · 手机时区 " + zone + "\n格式 YYYY-MM-DD HH:mm"
        ));
        form.addView(PilgrimThemedDialogHelper.createFieldLabel(host, palette, route ? "出发时间" : "预报时刻"));
        EditText start = PilgrimThemedDialogHelper.createRoundedInput(
                host,
                palette,
                continuing ? dialogue.departure() : local.format(new Date()),
                "YYYY-MM-DD HH:mm"
        );
        form.addView(start);
        EditText end = PilgrimThemedDialogHelper.createRoundedInput(
                host,
                palette,
                continuing ? dialogue.deadline() : "",
                compare ? "请填写最晚到达终点时间" : "最晚到达终点时间（留空为单程）"
        );
        if (route) {
            form.addView(PilgrimThemedDialogHelper.createFieldLabel(host, palette, "最晚到达终点时间"));
            form.addView(end);
        }
        AlertDialog dialog = showBox(box(route ? "确认步行时间" : "确认预报时刻").setView(form)
                .setPositiveButton("查询", null));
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
                if (b != null && (!to.equals(local.format(b)) || !b.after(a) || (continuing ? TripSchedule.span(from,to)<0 : b.getTime() - a.getTime() > 172800000L))) {
                    end.setError(continuing ? "返程须晚于出发，最多六天五晚。" : "请填写出发后 48 小时内的返程时限。");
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
                        int nights = TripSchedule.span(from,to);
                        boolean enough = stops.size() - (dialogue.skip > 0 ? 1 : 0) >= nights+2;
                        if (nights>=2) {
                            if (!enough) { reply.accept("每天至少需要一个目的站，请缩短日期或增加站点。"); return; }
                            divide(utc.format(a),utc.format(b),local,utc);
                            return;
                        }
                        if (enough) {
                            showBox(box("跨天步行安排").setMessage("住宿分日按原顺序核对两天路线，不比较删站，不预订。连续步行不安排休息。")
                                .setPositiveButton("住宿分日", (d,w) -> divide(utc.format(a),utc.format(b),local,utc))
                                .setNeutralButton("连续步行", (d,w) -> query.run(utc.format(a),utc.format(b),TripSchedule.summary(schedule))));
                            return;
                        }
                        if (wantsNight) { reply.accept("除起点外每天至少一站，请调整后重试。"); return; }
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
        List<JsonObject> rows = TripSchedule.nights(schedule);
        int i=rows.size(), total=TripSchedule.span(str(schedule,"from"),str(schedule,"by"));
        if (i==total) {
            building=new DayEdit.Draft(schedule,skip);
            building.path.addAll(path);
            runDay(path,rows,0,start,by,local,utc,true,new StringBuilder(title+TripSchedule.summary(schedule)
                    +"\n住宿仅作路线衔接，入住条件请自行核实。"),skip);
            return;
        }
        int previous=i==0 ? 1 : rows.get(i-1).get("after").getAsInt();
        String day=TripSchedule.date(str(schedule,"from"),i);
        String tomorrow=TripSchedule.date(day,1);
        JsonObject old=i<defaults.size()?defaults.get(i):null;
        String[] options = new String[path.size()-previous-(total-i)];
        for (int k=0;k<options.length;k++) {
            int end=previous+k+1;
            options[k]=(i==0?"首日":"第"+(i+1)+"天")+"到「"+path.get(end-1).getAttractionName()
                    +"」 · 次日从住宿点去「"+path.get(end).getAttractionName()+"」"
                    +(old!=null && old.get("after").getAsInt()==end ? "（原安排）":"");
        }
        showBox(box("选择分日位置 · "+day).setItems(options,(d,index) -> {
            if (!active.getAsBoolean()) return;
            int after = previous+index+1;
            AppThemeStyler.Palette palette = AppThemeStyler.resolvePalette(host);
            LinearLayout form = PilgrimThemedDialogHelper.createFormContainer(host);
            TextView advice = PilgrimThemedDialogHelper.createAccentHintCard(host, palette, "");
            advice.setVisibility(budget.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
            form.addView(advice);

            form.addView(PilgrimThemedDialogHelper.createFieldLabel(host, palette, "住宿地点"));
            EditText hotel = PilgrimThemedDialogHelper.createRoundedInput(host, palette, "", "住宿点名称和城市");
            form.addView(hotel);

            form.addView(PilgrimThemedDialogHelper.createFieldLabel(host, palette, i > 0 ? "当晚最晚到店时间" : "首日最晚到店时间"));
            EditText in = PilgrimThemedDialogHelper.createRoundedInput(
                    host,
                    palette,
                    "",
                    i > 0 ? "当晚最晚到店，如 21:00" : "首日最晚到店，如 21:00"
            );
            form.addView(in);

            form.addView(PilgrimThemedDialogHelper.createFieldLabel(host, palette, "次日出发时间"));
            EditText out = PilgrimThemedDialogHelper.createRoundedInput(host, palette, "", "次日出发，如 08:30");
            form.addView(out);

            if (old!=null) {
                hotel.setText(str(old,"hotel").split(" · ",2)[0]);
                in.setText(str(old,"checkIn").substring(11));
                out.setText(str(old,"resume").substring(11));
            }
            if (old==null && !budget.isEmpty()) {
                in.setText("21:00");
                out.setText("08:30");
            }
            android.widget.ScrollView scroll = new android.widget.ScrollView(PilgrimThemedDialogHelper.themedContext(host));
            scroll.addView(form);
            AlertDialog dialog = showBox(box("住宿安排 · 第"+(i+1)+"晚").setMessage(options[index]+"\n"+day+" → "+tomorrow+" · "+str(schedule,"zone"))
                    .setView(scroll).setPositiveButton("查找住宿点",null));
            if (!budget.isEmpty()) {
                com.google.android.material.button.MaterialButton again =
                        PilgrimThemedDialogHelper.createSoftPillButton(host, palette, "按当前时间重新推荐");
                form.addView(again);
                Runnable refresh = () -> recommend(dialog,advice,path.get(after-1).getAttractionName(),
                        path.get(after).getAttractionName(),in.getText().toString(),out.getText().toString());
                android.text.TextWatcher changed = new android.text.TextWatcher() {
                    public void beforeTextChanged(CharSequence s,int start,int count,int after) {}
                    public void onTextChanged(CharSequence s,int start,int before,int count) {}
                    public void afterTextChanged(android.text.Editable s) {
                        adviceVersion++;
                        advice.setText("时间已调整，可重新推荐住宿区域。");
                    }
                };
                in.addTextChangedListener(changed);
                out.addTextChangedListener(changed);
                again.setOnClickListener(v -> refresh.run());
                refresh.run();
            }
            dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v -> {
                if (!active.getAsBoolean()) return;
                String name = hotel.getText().toString().trim();
                if (name.isEmpty()) { hotel.setError("请填写具体地点"); return; }
                try {
                    String from=i==0 ? str(schedule,"from") : str(rows.get(i-1),"resume");
                    String limit=i==total-1 ? str(schedule,"by") : tomorrow+" 24:00";
                    JsonObject n = TripSchedule.night(TripSchedule.timing(from,limit,str(schedule,"zone"),finishName),
                            name,after,path.size(),in.getText().toString().trim(),out.getText().toString().trim());
                    Date check = local.parse(str(n,"checkIn")), resume = local.parse(str(n,"resume"));
                    if (check == null || resume == null || !resume.after(check)) throw new IllegalArgumentException();
                    dialog.dismiss();
                    chooseLocation(name,"住宿点",(point,label) -> {
                        n.addProperty("hotel",label);
                        if (total==1) schedule.add("night",n);
                        else {
                            if (!schedule.has("nights")) schedule.add("nights",new com.google.gson.JsonArray());
                            schedule.getAsJsonArray("nights").add(n);
                        }
                        hotels.add(point);
                        divide(start,by,local,utc);
                    });
                } catch (IllegalArgumentException | ParseException error) {
                    in.setError("请按 HH:mm 填写，当晚到店晚于当天出发，最后一天出发早于返程时限。");
                }
            });
        }));
    }

    private void recommend(AlertDialog dialog,TextView view,String first,String next,String in,String out) {
        int version=++adviceVersion;
        if (!in.matches("([01]\\d|2[0-3]):[0-5]\\d") || !out.matches("([01]\\d|2[0-3]):[0-5]\\d")) {
            view.setText("请先按 HH:mm 填写到店和出发时间。");
            return;
        }
        AgentModelSettings settings = new AgentModelSettings(host);
        AgentModelSettings.ResolvedEndpoint ep = settings.resolveEffectiveDirectEndpoint();
        String fallback="按每晚 "+budget+" 比较两站附近住宿，房价与空房待核实。";
        if (!settings.isAppTakeoverEnabled() || ep==null || !ep.isReady()) {
            view.setText("模型未启用。"+fallback);
            return;
        }
        view.setText("正在按每晚 "+budget+" 比较住宿区域…");
        new OpenCodeDirectClient(host).completeSinglePrompt(ep,java.util.UUID.randomUUID().toString(),
                LodgingAdvice.SYSTEM,LodgingAdvice.input(first,next,budget,in,out),new OpenCodeDirectClient.SingleCompletionCallback(){
            public void onSuccess(String text) {
                host.runOnUiThread(()->{
                    if (!active.getAsBoolean() || !dialog.isShowing() || version!=adviceVersion) return;
                    String area=LodgingAdvice.area(text,first,next);
                    view.setText(area.isEmpty()?fallback:"每晚 "+budget+" · "+area);
                });
            }
            public void onFailure(Exception error) { onSuccess(""); }
        });
    }

    private void runDay(List<TourTravelAttractionResult> path,List<JsonObject> rows,int i,String start,String by,
                        SimpleDateFormat local,SimpleDateFormat utc,boolean valid,StringBuilder text,int skip) {
        if (!active.getAsBoolean()) return;
        JsonObject previous=i==0?null:rows.get(i-1), next=i==rows.size()?null:rows.get(i);
        int begin=i==0?1:previous.get("after").getAsInt(), end=next==null?path.size():next.get("after").getAsInt();
        String origin=i==0?path.get(0).getAttractionName():str(previous,"hotel");
        try {
            String at=i==0?start:utc.format(local.parse(str(previous,"resume")));
            String deadline=next==null?by:utc.format(local.parse(str(next,"checkIn")));
            JsonObject req=TripSchedule.segment(path,begin,end,i==0?null:hotels.get(i-1),
                    next==null?finish:hotels.get(i),at,deadline);
            post(req,data->{
                String result=describe(data,path.subList(begin-1,end),origin)
                        .replace("返回起点",next==null?"返回"+finishName:"到住宿点");
                boolean dayOk=RouteDialogue.verified(data,true);
                building.requests.add(req.deepCopy());
                building.verified.add(dayOk);
                boolean ok=valid && dayOk;
                text.append("\n第").append(i+1).append("天\n").append(result);
                if (next!=null) runDay(path,rows,i+1,start,by,local,utc,ok,text,skip);
                else {
                    dialogue.versions.clear();
                    dialogue.versions.add(building);
                    publish(building);
                    text.append("\n草稿第1版。回复「查看草稿」核对每天的站序，或说「第二天晚一小时出发」。");
                    reply.accept(text+(ok?"\n回复「应用备选」预览并确认另存。":"\n未核实所有路段、开放时间或到达时限，暂不另存。"));
                }
            });
        } catch (IllegalArgumentException | ParseException error) {
            reply.accept("请重新核对第"+(i+1)+"天的时间和站点。原计划保留。");
        }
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
