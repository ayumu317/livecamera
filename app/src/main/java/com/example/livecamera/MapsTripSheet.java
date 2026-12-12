package com.example.livecamera;

import android.app.Activity;
import android.text.InputType;
import android.widget.*;
import androidx.appcompat.app.AlertDialog;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.button.MaterialButton;
import com.google.gson.*;
import java.io.IOException;
import java.text.*;
import java.util.*;
import java.util.function.Consumer;
import okhttp3.*;

/** Per-dialog, account-bound working copy. Only the final proposal confirmation writes stops. */
final class MapsTripSheet {
    private final Activity host;
    private final TourTravelPlanOverviewResult existing;
    private final Runnable refresh;
    private final TourAuthSession auth;
    private final String owner;
    private final SitesApiSupport sites;
    private final OkHttpClient http;
    private final List<JsonObject> stops = new ArrayList<>();
    private final SimpleDateFormat local = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
    private final SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSSXXX", Locale.US);
    private final String[] roles = {"场馆或景点","入口","车站","取景机位"};
    private JsonObject start, result;
    private AlertDialog dialog;
    private LinearLayout body;
    private String depart, deadline;
    private int generation;
    private Call active;
    private boolean submitting;
    private List<JsonObject> undo;
    private boolean reverseOnly;
    private boolean returnTrip = true;
    private NativeLocationHelper gps;
    private androidx.activity.result.ActivityResultLauncher<String[]> permission;
    private android.graphics.Bitmap map;
    private int shownLeg = -1;
    private boolean gpsStart;
    private boolean mapFailed;

    MapsTripSheet(Activity host, TourTravelPlanOverviewResult existing, Runnable refresh) {
        this.host = host;
        this.existing = existing;
        this.refresh = refresh;
        auth = new TourAuthSession(host);
        owner = auth.getCurrentAppUserId();
        sites = new SitesApiSupport(host);
        http = SitesHttpClientFactory.create(host,false);
        local.setLenient(false);
        depart = local.format(new Date());
        deadline = local.format(new Date(System.currentTimeMillis()+3*3600000L));
    }

    private MaterialAlertDialogBuilder box(String title) {
        return new MaterialAlertDialogBuilder(host).setTitle(title).setNegativeButton("取消",null);
    }
    private void toast(String msg) { Toast.makeText(host,msg,Toast.LENGTH_LONG).show(); }
    private boolean valid() {
        return !host.isFinishing() && !host.isDestroyed() && owner.equals(auth.getCurrentAppUserId())
                && auth.isLoggedIn() && (dialog==null || dialog.isShowing());
    }
    private LinearLayout column() {
        LinearLayout l = new LinearLayout(host);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(18*host.getResources().getDisplayMetrics().density);
        l.setPadding(p,p/3,p,p/3);
        return l;
    }
    private EditText field(LinearLayout target,String text,String hint) {
        EditText e = new EditText(host);
        e.setSingleLine(); e.setHint(hint); e.setText(text); e.setContentDescription(hint);
        target.addView(e); return e;
    }
    private void label(String text) {
        TextView v = new TextView(host);
        v.setTextSize(15); v.setText(text); v.setLineSpacing(3,1.1f);
        v.setPadding(0,12,0,12);
        body.addView(v);
    }
    private void action(String text,Runnable run) {
        MaterialButton b = new MaterialButton(host);
        b.setText(text); b.setAllCaps(false); b.setEnabled(!submitting);
        b.setOnClickListener(v -> { if (valid() && !submitting) run.run(); });
        body.addView(b);
    }
    void show() {
        if (!valid()) { toast("请先登录巡礼账号"); return; }
        body=column();
        ScrollView scroll = new ScrollView(host);
        scroll.addView(body);
        dialog = new MaterialAlertDialogBuilder(host).setTitle("步行规划")
                .setView(scroll).setNegativeButton("关闭",null).show();
        dialog.setOnDismissListener(d -> {
            generation++;
            if(active!=null) active.cancel();
            if(permission!=null) permission.unregister();
            if(gps!=null) gps.stop();
            map=null;
        });
        render();
    }
    private void invalidate() {
        generation++;
        if (active!=null) active.cancel();
        result=null; undo=null; map=null; mapFailed=false;
        render();
    }
    private void render() {
        body.removeAllViews();
        action(start==null ? "选择出发地" : "从 "+str(start,"name")+" 出发 · 更换",()->search(true));
        action(gpsStart ? "重新获取当前位置" : "用当前位置出发",this::askLocation);
        action(depart+" 出发\n"+(returnTrip ? deadline+" 前返回起点" : "单程")+" · 调整",this::times);
        label("出发和返程按手机时区 "+local.getTimeZone().getID()+"，各站按当地时间显示。");
        if (existing!=null && stops.isEmpty()) action("读取所选行程的已确认地点",this::restore);
        for (int i=0;i<stops.size();i++) {
            int index=i;
            JsonObject s=stops.get(i);
            action((i+1)+"  "+str(s,"name")+" · "+str(s,"role")+" · "+s.get("stay_minutes")+" 分钟",()->edit(index));
        }
        if (!reverseOnly && stops.size()<6) action("添加巡礼站点",()->search(false));
        if (undo!=null) action("撤销推荐顺序",()->{stops.clear(); stops.addAll(undo); invalidate();});
        if (start!=null && !stops.isEmpty()) {
            label("查询会向 Google 提交所选地点 ID 或坐标。未知开放时间的站点按你选定的顺序试排，请出行前核实。");
            action("查看开放时间与步行路线",()->preview(false));
            if (stops.size()>1) action("比较推荐顺序",()->preview(true));
        }
        if (submitting) label("正在查询，请稍候…");
        if (result!=null) {
            routeMap();
            label("当前顺序\n"+summary(result.getAsJsonObject("current")));
            if (result.get("suggested") instanceof JsonObject) {
                JsonObject suggested=result.getAsJsonObject("suggested");
                label("建议顺序\n"+summary(suggested));
                action("采纳建议并重新核对",()->{
                    undo=new ArrayList<>(stops);
                    stops.clear();
                    for(JsonElement item:suggested.getAsJsonArray("items"))
                        stops.add(undo.get(item.getAsJsonObject().get("index").getAsInt()));
                    result=null; preview(false);
                });
            } else if (result.has("compared")) label("暂无更合适的顺序");
        }
        if (!stops.isEmpty()) {
            if (!reverseOnly) action("新建行程并保存站点",this::create);
            if (existing==null) action("追加到已有行程",this::choosePlan);
            if (existing!=null && (!reverseOnly || stops.size()>1)) action(reverseOnly ? "预览保存站点顺序" : "追加到「"+existing.getPlan().getPlanName()+"」",
                    ()->prepare(existing.getPlan().getId(),""));
        }
        label("Google Maps · 步行路线为测试版，可能遗漏人行道或步行路径，请遵守现场标志。开放时间仅供参考，活动入场请另核实。");
    }

    private void restore() {
        if (existing.getAttractions()==null || existing.getAttractions().isEmpty() || existing.getAttractions().size()>6) {
            toast("请选择含 1 至 6 个地点的行程"); return;
        }
        List<JsonObject> saved=new ArrayList<>();
        try {
            for (TourTravelAttractionResult a:existing.getAttractions()) {
                JsonObject item=JsonParser.parseString(a.getMapRef()).getAsJsonObject();
                if (!item.has("stay_minutes")) throw new IllegalArgumentException();
                if (!item.has("place_id")) {
                    if (!"WGS84".equals(str(item,"coordinate_type")) || a.getLatitude()==null || a.getLongitude()==null)
                        throw new IllegalArgumentException();
                    item.addProperty("latitude",a.getLatitude());item.addProperty("longitude",a.getLongitude());
                }
                item.addProperty("name",a.getAttractionName()); item.addProperty("id",a.getId());
                saved.add(item);
            }
        } catch (RuntimeException e) {toast("行程含未确认地图地点，请先重新选择站点");return;}
        reverseOnly=true; stops.addAll(saved);invalidate();
    }
    private void times() {
        LinearLayout l=column();
        EditText a=field(l,depart,"出发时间"), b=field(l,deadline,"最晚返回");
        CheckBox back=new CheckBox(host);back.setText("计算返回起点");back.setChecked(returnTrip);l.addView(back);
        box("手机当地时间 · 年-月-日 时:分").setView(l).setPositiveButton("更新",(d,w)->{
            String x=a.getText().toString().trim(),y=b.getText().toString().trim();
            Date from=read(x),to=read(y);
            if(from==null || (back.isChecked() && (to==null || !to.after(from) || to.getTime()-from.getTime()>172800000L))) {
                toast("请按原格式填写，返程需在出发后 48 小时内");return;
            }
            depart=x;if(to!=null) deadline=y;returnTrip=back.isChecked();invalidate();
        }).show();
    }
    private Date read(String text) {
        Date d=local.parse(text,new ParsePosition(0));
        return d!=null && local.format(d).equals(text) ? d : null;
    }
    private void edit(int i) {
        JsonObject s=stops.get(i);
        box(str(s,"name")).setItems(reverseOnly ? new String[]{"上移","下移"} :
                new String[]{"上移","下移","修改停留时长","移除"},(d,w)->{
            if(w==2) {
                LinearLayout l=column();
                EditText input=field(l,str(s,"stay_minutes"),"停留分钟");
                input.setInputType(InputType.TYPE_CLASS_NUMBER);
                box("停留 1 至 180 分钟").setView(l).setPositiveButton("更新",(d2,w2)->{
                    try {
                        int n=Integer.parseInt(input.getText().toString());
                        if(n<1 || n>180) throw new NumberFormatException();
                        s.addProperty("stay_minutes",n);invalidate();
                    } catch(NumberFormatException e){toast("请输入 1 至 180 的整数");}
                }).show();return;
            }
            if(w==3) stops.remove(i);
            else Collections.swap(stops,i,Math.min(stops.size()-1,Math.max(0,i+(w==0?-1:1))));
            invalidate();
        }).show();
    }
    private void search(boolean origin) {
        LinearLayout l=column();
        EditText input=field(l,"","输入境外地名或车站");
        box(origin ? "查找出发地" : "查找站点").setView(l)
                .setNeutralButton("按地址核对",(d,w)->resolveAddress(input.getText().toString(),origin))
                .setPositiveButton("搜索",(d,w)->{
            int ticket=++generation;
            submitting=true;render();
            new LocationSearchClient(host).search(input.getText().toString(),false,new LocationSearchClient.Callback(){
                private void finish(Runnable task){host.runOnUiThread(()->{
                    if(ticket!=generation || !valid())return;
                    submitting=false;render();task.run();
                });}
                public void onNotFound(){finish(()->toast("未找到地点，请加上城市或区名"));}
                public void onFailure(Exception e){finish(()->toast("地点查询失败，请重试"));}
                public void onSuccess(LocationSearchClient.LocationResult data){finish(()->{
                    choosePlace(data,origin,input.getText().toString());
                });}
            });
        }).show();
    }
    void confirm(LocationSearchClient.LocationResult choice,boolean origin) {
        if(!valid()){toast("请先登录巡礼账号");return;}
        JsonObject point=new JsonObject();
        if(!choice.getGooglePlaceId().isEmpty()) point.addProperty("place_id",choice.getGooglePlaceId());
        else if(choice.hasNavigableCoordinates()){
            point.addProperty("latitude",choice.getLatitude());point.addProperty("longitude",choice.getLongitude());
            point.addProperty("coordinate_type","WGS84");
        } else {toast("地点坐标待确认");return;}
        point.addProperty("name",choice.getName());
        if(origin){gpsStart=false;start=point;invalidate();return;}
        LinearLayout l=column();
        EditText name=field(l,choice.getName(),"自定义站名");
        Spinner role=new Spinner(host);
        role.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,roles));
        if ("车站".equals(choice.getPlaceKind())) role.setSelection(2);
        if ("入口".equals(choice.getPlaceKind())) role.setSelection(1);
        l.addView(role);
        box("确认站名和地点类型").setView(l).setPositiveButton("加入规划",(d,w)->{
            String label=name.getText().toString().trim();
            if(label.isEmpty() || label.length()>120){toast("请填写 120 字以内的站名");return;}
            for(JsonObject item:stops) if(str(item,"name").equalsIgnoreCase(label)){
                toast("已有同名站点，请为入口或机位取不同的名字");return;
            }
            point.addProperty("name",label);point.addProperty("role",roles[role.getSelectedItemPosition()]);
            point.addProperty("stay_minutes",15);
            stops.add(point);
            if(dialog==null)show();else invalidate();
        }).show();
    }

    private void choosePlace(LocationSearchClient.LocationResult data,boolean origin,String query) {
        List<LocationSearchClient.LocationResult> list=data.getCandidates();
        if(list.isEmpty() && data.hasNavigableCoordinates()) list.add(data);
        if(list.isEmpty() && query==null){toast("没有匹配的门牌，请补充城市或区名");return;}
        String[] names=new String[list.size()];
        for(int i=0;i<list.size();i++) {
            LocationSearchClient.LocationResult item=list.get(i);
            String kind=item.getPlaceKind();
            names[i]=item.getName()+(kind.isEmpty() ? "" : " · "+kind)+"\n"+item.getAddress();
        }
        MaterialAlertDialogBuilder chooser=box("确认地点 · "+data.getAttribution());
        if (names.length>0) chooser.setItems(names,(d,i)->confirm(list.get(i),origin));
        else chooser.setMessage("没有可确认的地点，尝试按地址核对。");
        if (query!=null) chooser.setNeutralButton("按地址核对",(d,w)->resolveAddress(query,origin));
        chooser.show();
    }

    private void resolveAddress(String query,boolean origin) {
        if(query.trim().isEmpty()){toast("请填写城市、街道或门牌");return;}
        JsonObject req=new JsonObject();
        req.addProperty("keyword",query.trim());
        post("routes/address",req,data->{
            try {
                LocationSearchClient.LocationResult parsed=LocationSearchClient
                        .parseGatewayResult(data.toString()).locationResult;
                choosePlace(parsed,origin,null);
            } catch(IOException e){toast("地址结果不可用，请尝试地名搜索");}
        });
    }

    private void askLocation() {
        box("使用一次当前位置？")
                .setMessage("仅本次规划使用。点击计算或查看地图时，巡礼服务会将起点坐标提交给 Google。起点不会保存到行程。")
                .setPositiveButton("允许本次使用",(d,w)->{
                    if (!valid()) return;
                    String fine=android.Manifest.permission.ACCESS_FINE_LOCATION;
                    String coarse=android.Manifest.permission.ACCESS_COARSE_LOCATION;
                    if(host.checkSelfPermission(fine)==0 || host.checkSelfPermission(coarse)==0){
                        locate();return;
                    }
                    androidx.activity.ComponentActivity owner=(androidx.activity.ComponentActivity)host;
                    if(permission==null) permission=owner.getActivityResultRegistry().register(
                            "maps-trip-"+UUID.randomUUID(),
                            new androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions(),
                            grants->{
                                if(!valid()) return;
                                if(grants.containsValue(true)) locate();
                                else toast("未获得定位权限，可以手动选择出发地");
                            });
                    permission.launch(new String[]{fine,coarse});
                }).show();
    }

    private void locate() {
        if(gps==null) gps=new NativeLocationHelper(host);
        int ticket=++generation;
        submitting=true;render();
        gps.startSingleLocation(new DeviceLocationProvider.LocationCallback() {
            public void onSuccess(double latitude,double longitude,String address) {
                if(ticket!=generation || !valid()) return;
                submitting=false;
                start=new JsonObject();
                start.addProperty("coordinate_type","WGS84");
                start.addProperty("name","当前位置");
                start.addProperty("latitude",latitude);
                start.addProperty("longitude",longitude);
                gpsStart=true;invalidate();
            }
            public void onFailure(String reason) {
                if(ticket!=generation || !valid()) return;
                submitting=false;render();toast(reason);
            }
        });
    }

    private void addWaypoints(JsonObject req) {
        req.addProperty("start_kind",gpsStart?"current_location":"confirmed_spot");
        if(gpsStart)req.addProperty("use_current_location",true);
        req.add("start",start);
        req.add("stops",new Gson().toJsonTree(stops));
    }

    private void routeMap() {
        if (map!=null) {
            label(shownLeg<0 ? "全程步行图 · S 为起点，蓝色为去程，红色为返程" : segment(shownLeg));
            ImageView image=new ImageView(host);
            image.setAdjustViewBounds(true);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setContentDescription("Google Maps 步行路线图");
            image.setImageBitmap(map);
            body.addView(image,LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        }
        if (mapFailed) label("暂时无法显示地图，可切换分段或查看下方时间线。");
        action(map==null ? "查看行程地图" : "切换全程或分段地图",()->{
            if(map==null && !mapFailed){loadMap(-1);return;}
            String[] options=new String[1+stops.size()+(returnTrip?1:0)];
            options[0]="全程步行图";
            for(int i=1;i<options.length;i++) options[i]=segment(i-1);
            box("选择路线").setItems(options,(d,i)->loadMap(i-1)).show();
        });
    }

    private String segment(int index) {
        String from=index==0 ? "S "+str(start,"name") : index+" "+str(stops.get(index-1),"name");
        String to=index==stops.size() ? "S "+str(start,"name") : (index+1)+" "+str(stops.get(index),"name");
        return from+" → "+to;
    }

    private void loadMap(int leg) {
        if(submitting || !valid())return;
        int ticket=++generation;
        JsonObject req=new JsonObject();
        addWaypoints(req);
        req.addProperty("leg",leg);
        req.addProperty("return_trip",returnTrip);
        submitting=true;map=null;mapFailed=false;render();
        Request request=sites.newRequestBuilder(sites.newUrlBuilder("api/app/agent/routes/map").build())
                .header("Accept","image/png")
                .post(RequestBody.create(req.toString(),MediaType.get("application/json; charset=utf-8"))).build();
        active=http.newCall(request);
        active.enqueue(new Callback() {
            private void finish(android.graphics.Bitmap bitmap) {
                host.runOnUiThread(()->{
                    if(ticket!=generation || !valid())return;
                    submitting=false;map=bitmap;mapFailed=map==null;shownLeg=leg;
                    render();
                });
            }
            public void onFailure(Call c,IOException e){finish(null);}
            public void onResponse(Call c,Response response) {
                try(Response r=response) {
                    if(!r.isSuccessful() || !r.header("Content-Type","").startsWith("image/png")){
                        finish(null);return;
                    }
                    finish(android.graphics.BitmapFactory.decodeStream(r.body().byteStream()));
                }catch(RuntimeException e){finish(null);}
            }
        });
    }

    private void preview(boolean optimize) {
        JsonObject req=new JsonObject();
        map=null;mapFailed=false;
        req.addProperty("maps_version",1);
        addWaypoints(req);
        req.addProperty("depart_at",iso.format(read(depart)));
        if(returnTrip)req.addProperty("return_by",iso.format(read(deadline)));
        req.addProperty("optimize",optimize);
        result=null;
        post("routes/preview",req,data->{
            if(!data.has("maps_version") || !(data.get("current") instanceof JsonObject)) {
                toast("当前服务暂未支持步行规划");return;
            }
            if(optimize)data.addProperty("compared",true);
            result=data;render();
        });
    }
    private static String str(JsonObject o,String key) {
        return o.get(key) instanceof JsonPrimitive ? o.get(key).getAsString() : "";
    }
    private String leg(JsonObject leg) {
        String meters=str(leg,"meters");
        return str(leg,"source")+" · "+(meters.isEmpty() ? "" : meters+" 米 · ")+
                (int)Math.ceil(leg.get("seconds").getAsDouble()/60)+" 分钟";
    }
    private String summary(JsonObject trip) {
        StringBuilder out=new StringBuilder();
        for(JsonElement e:trip.getAsJsonArray("items")) {
            JsonObject row=e.getAsJsonObject();
            out.append("\n").append(str(stops.get(row.get("index").getAsInt()),"name")).append("\n");
            if("unavailable".equals(str(row,"risk"))) {
                out.append("路线中断，时间待确认\n").append("按出发日参考 · ").append(str(row,"hours")).append("\n");continue;
            }
            out.append(leg(row.getAsJsonObject("leg"))).append("\n")
                    .append(str(row,"arrive")).append(" 到达 · ").append(str(row,"leave")).append(" 离开\n")
                    .append(str(row,"zone")).append(" ").append(str(row,"hours")).append("\n");
            if(row.get("wait_minutes").getAsInt()>0)out.append("等待开放 ").append(str(row,"wait_minutes")).append(" 分钟\n");
            if("closing_soon".equals(str(row,"risk")))out.append("临近闭馆，请留意时间\n");
        }
        if(trip.get("back") instanceof JsonObject)out.append("\n返回起点 · ").append(leg(trip.getAsJsonObject("back"))).append("\n");
        String end=str(trip,"end");
        if(end.isEmpty())out.append("路段缺失，无法估计总时长");
        else {
            out.append("合计步行 ").append(str(trip,"walk_minutes")).append(" 分钟");
            try { out.append("\n预计结束（手机时间）").append(local.format(iso.parse(end))); }
            catch(ParseException ignored){out.append(end);}
            if(trip.get("late_minutes").getAsInt()>0)
                out.append("\n赶不上返程，超出 ").append(str(trip,"late_minutes")).append(" 分钟，请调整停留或移除站点");
        }
        return out.toString();
    }
    private void choosePlan() {
        submitting=true;render();
        TourManagementBackendConfig.newClient(host).listTravelPlans(1,100,auth.getToken(),
                new TourInfoApiClient.ApiCallback<TourTravelPlanPageResult>() {
            public void onSuccess(TourTravelPlanPageResult page) {
                host.runOnUiThread(()->{
                    if (!valid()) return;
                    submitting=false;render();
                    List<TourTravelPlanResult> list=new ArrayList<>();
                    if (page!=null && page.getItems()!=null) for(TourTravelPlanResult plan:page.getItems())
                        if ("pending".equals(plan.getTravelStatus())) list.add(plan);
                    if(list.isEmpty()){toast("暂无待出行计划，请先新建行程");return;}
                    String[] names=new String[list.size()];
                    for(int i=0;i<names.length;i++)names[i]=list.get(i).getPlanName();
                    box("选择待出行计划").setItems(names,(d,i)->prepare(list.get(i).getId(),"")).show();
                });
            }
            public void onFailure(Exception error) {
                host.runOnUiThread(()->{if(valid()){submitting=false;render();toast("暂时无法读取已有行程");}});
            }
        });
    }
    private void create() {
        LinearLayout l=column();
        EditText name=field(l,"","行程名称");
        box("新建行程").setView(l).setPositiveButton("预览",(d,w)->{
            String title=name.getText().toString().trim();
            if(title.isEmpty()){toast("请填写行程名称");return;}
            prepare(0,title);
        }).show();
    }
    private void prepare(int planId,String title) {
        JsonObject req=new JsonObject();
        req.addProperty("target_plan_id",planId);
        if(reverseOnly) {
            req.addProperty("action_type","travel_plan_reorder_stops");
            JsonArray ids=new JsonArray();
            for(JsonObject s:stops)ids.add(s.get("id"));
            req.add("stop_ids",ids);
        } else {
            req.addProperty("plan_name",title);
            req.addProperty("destination_name",str(stops.get(0),"name"));
            req.add("items",new Gson().toJsonTree(stops));
        }
        post("actions/prepare",req,proposal->{
            StringBuilder preview=new StringBuilder("仅保存站点及顺序，开放情况与路线需重新查询。\n");
            for(JsonElement s:proposal.getAsJsonArray(reverseOnly?"proposed_order":"items"))
                preview.append("\n").append(str(s.getAsJsonObject(),"name"));
            preview.append("\n已跳过重复站点 ").append(str(proposal,"skipped_count"));
            if(!reverseOnly && proposal.getAsJsonArray("items").size()==0){toast("所选站点已在行程内");return;}
            JsonObject confirm=new JsonObject();
            confirm.addProperty("target_plan_id",planId);
            confirm.add("proposal_hash",proposal.get("proposal_hash"));
            String path="actions/"+str(proposal,"proposal_id")+"/confirm";
            box(str(proposal,"target_plan_title")).setMessage(preview.toString())
                    .setPositiveButton("确认写入行程",(d,w)->submit(path,confirm)).show();
        });
    }
    private void submit(String path, JsonObject confirm) {
        post(path,confirm,receipt->{
            toast("已保存至「"+str(receipt,"plan_name")+"」");
            dialog.dismiss();
            if(refresh!=null)refresh.run();
        });
    }
    private void post(String path,JsonObject req,Consumer<JsonObject> done) {
        if(!valid() || submitting)return;
        int ticket=++generation;
        submitting=true;render();
        Request request=sites.newRequestBuilder(sites.newUrlBuilder("api/app/agent/"+path).build())
                .post(RequestBody.create(req.toString(),MediaType.get("application/json; charset=utf-8"))).build();
        active=http.newCall(request);
        active.enqueue(new Callback(){
            private void finish(JsonObject data,String error){
                host.runOnUiThread(()->{
                    if(ticket!=generation || !valid())return;
                    submitting=false;render();
                    if(data==null) {
                        if(path.endsWith("/confirm") && error==null)
                            box("暂未收到回执").setMessage("可用同一确认编号重试，避免重复创建。")
                                    .setPositiveButton("重试确认",(d,w)->submit(path,req)).show();
                        else toast(error==null?"暂时无法连接行程服务":error);
                    } else done.accept(data);
                });
            }
            public void onFailure(Call c,IOException e){finish(null,null);}
            public void onResponse(Call c,Response response) {
                try(Response r=response) {
                    if(!r.isSuccessful()){
                        finish(null,r.code()>=500?null:r.code()==429?"查询过于频繁，请稍后再试":
                                r.code()==401?"请重新登录":r.code()==409?"行程已更新，请刷新后重试":"请检查站点、时间或服务版本");
                        return;
                    }
                    finish(SitesApiSupport.unwrapDataElement(r.body().string()).getAsJsonObject(),null);
                } catch(Exception e){finish(null,null);}
            }
        });
    }
}
