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
    private final android.content.Context controls;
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
    private ScrollView scroll;
    private AppThemeStyler.Palette colors;
    private final List<TourTravelAttractionResult> pending=new ArrayList<>();
    private boolean indoorDraft;
    private boolean reverseOnly;
    private boolean returnTrip = true;
    private NativeLocationHelper gps;
    private androidx.activity.result.ActivityResultLauncher<String[]> permission;
    private android.graphics.Bitmap map;
    private int shownLeg = -1;
    private boolean gpsStart;
    private boolean mapFailed;
    private JsonObject geometry;

    MapsTripSheet(Activity host, TourTravelPlanOverviewResult existing, Runnable refresh) {
        this.host = host;
        // Night mode on the device can differ from the saved app palette.
        colors=AppThemeStyler.resolvePalette(host);
        android.view.ContextThemeWrapper themed=new android.view.ContextThemeWrapper(host,
                colors.isDark ? com.google.android.material.R.style.Theme_Material3_Dark_NoActionBar
                              : com.google.android.material.R.style.Theme_Material3_Light_NoActionBar);
        android.content.res.Configuration mode=new android.content.res.Configuration();
        mode.uiMode=colors.isDark ? android.content.res.Configuration.UI_MODE_NIGHT_YES
                                 : android.content.res.Configuration.UI_MODE_NIGHT_NO;
        themed.applyOverrideConfiguration(mode);
        controls=themed;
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
        return new MaterialAlertDialogBuilder(controls).setTitle(title).setNegativeButton("取消",null);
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
        EditText e = new EditText(controls);
        e.setSingleLine(); e.setHint(hint); e.setText(text); e.setContentDescription(hint);
        target.addView(e); return e;
    }
    private void label(String text) {
        TextView v = new TextView(host);
        v.setTextColor(colors.textBody); v.setTextSize(14); v.setText(text); v.setLineSpacing(3,1.1f);
        v.setPadding(0,12,0,12);
        body.addView(v);
    }
    private void action(String text,Runnable run) {
        MaterialButton b = new MaterialButton(host);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(colors.softPrimaryBg));
        b.setTextColor(colors.primary);
        b.setCornerRadius(dp(14));
        b.setElevation(0);
        b.setText(text); b.setAllCaps(false); b.setEnabled(!submitting);
        b.setOnClickListener(v -> { if (valid() && !submitting) run.run(); });
        body.addView(b);
    }
    private int dp(int n){return Math.round(n*host.getResources().getDisplayMetrics().density);}
    private void primary(String text,Runnable run){
        action(text,run);
        MaterialButton button=(MaterialButton)body.getChildAt(body.getChildCount()-1);
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(colors.primaryButtonBg));
        button.setTextColor(colors.primaryButtonFg);
    }
    private void heading(String text){
        label(text);
        TextView t=(TextView)body.getChildAt(body.getChildCount()-1);
        t.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        t.setTextColor(colors.textPrimary);t.setTextSize(17);
        t.setPadding(0,dp(14),0,dp(5));
    }
    private void row(String title,String value,Runnable run){
        LinearLayout line=new LinearLayout(host);
        line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(52));
        TextView name=new TextView(host), detail=new TextView(host);
        name.setText(title);name.setTextSize(15);name.setTextColor(colors.textPrimary);
        detail.setText(value+"  ›");detail.setTextSize(13);detail.setTextColor(colors.primary);
        line.addView(name,new LinearLayout.LayoutParams(0,-2,1));
        line.addView(detail);
        line.setBackgroundResource(android.R.drawable.list_selector_background);
        line.setOnClickListener(v->{if(valid()&&!submitting)run.run();});
        line.setEnabled(!submitting);line.setFocusable(true);
        body.addView(line);
        android.view.View divider=new android.view.View(host);
        divider.setBackgroundColor(colors.stroke);body.addView(divider,-1,1);
    }
    void show() {
        if (!valid()) { toast("请先登录巡礼账号"); return; }
        colors=AppThemeStyler.resolvePalette(host);
        if(existing!=null && existing.getAttractions()!=null) {
            for(TourTravelAttractionResult a:existing.getAttractions()) {
                if(a==null || a.getAttractionName()==null)continue;
                JsonObject item=savedPoint(a);
                if(item!=null && stops.size()<6)stops.add(item);else pending.add(a);
            }
            reverseOnly=allOriginal();
        }
        body=column();
        scroll = new ScrollView(host);
        scroll.addView(body);
        dialog = new MaterialAlertDialogBuilder(controls).setTitle("步行规划")
                .setView(scroll).setNegativeButton("关闭",null).show();
        scroll.setBackgroundColor(colors.surface);
        if(dialog.getWindow()!=null){
            android.graphics.drawable.GradientDrawable panel=new android.graphics.drawable.GradientDrawable();
            panel.setCornerRadius(dp(24));panel.setColor(colors.surface);
            dialog.getWindow().setBackgroundDrawable(panel);
            dialog.getWindow().setLayout(Math.min(dp(520),host.getResources().getDisplayMetrics().widthPixels-dp(24)),-2);
            int titleId=androidx.appcompat.R.id.alertTitle;
            TextView title=dialog.findViewById(titleId);
            if(title!=null)title.setTextColor(colors.textPrimary);
            dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(colors.primary);
        }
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
        reverseOnly=allOriginal(); result=null; inserted=false;undo=null; map=null; geometry=null; mapFailed=false;
        render();
    }
    private void render() {
        body.removeAllViews();
        dialog.setTitle(result==null?"步行规划":"步行路线 · "+stops.size()+" 站");
        if(submitting)label("正在查询…");
        if(result==null){
            heading("起点与时间");
            row(start==null?"选择出发地":"从 "+str(start,"name")+" 出发",start==null?"搜索":"更换",()->search(true));
            row(gpsStart?"重新获取当前位置":"用当前位置出发","定位",this::askLocation);
            row(depart.substring(5)+(returnTrip?"  →  "+(deadline.startsWith(depart.substring(0,10))?deadline.substring(11):deadline.substring(5)):"  单程"),"调整时间",this::times);
            heading("途经站点   "+stops.size()+" / 6");
            for (int i=0;i<stops.size();i++) {
                int index=i;
                JsonObject s=stops.get(i);
                row((i+1)+"  "+str(s,"name"),s.get("stay_minutes")+" 分钟",()->edit(index));
            }
            if (stops.size()<6) action("按作品找站点",this::browseWorks);
            if (stops.size()<6) action("添加巡礼站点",()->search(false));
            if(undo!=null)action(inserted?"撤销插入":indoorDraft?"恢复全部站点":"撤销推荐顺序",()->{stops.clear();stops.addAll(undo);invalidate();});
            if(start!=null&&!stops.isEmpty()){
                primary("查看开放时间与步行路线",()->preview(false));
                if(stops.size()>1)row("比较推荐顺序","智能排序",()->preview(true));
            }
            if(!pending.isEmpty()){
                heading("从计划选站");
                label(existing.getPlan().getPlanName());
                for(TourTravelAttractionResult a:pending){
                    row(a.getAttractionName(),savedPoint(a)==null?"确认地点":"加入",()->pickOld(a));
                }
            }
        }else{
            row("编辑路线","从 "+shortName(str(start,"name"))+" 出发",()->{result=null;render();scroll.scrollTo(0,0);});
            routeMap();
            if(result.has("field_tools"))row("现场工具","步行圈 · 天气 · 更多",this::tools);
            label("当前顺序\n"+summary(result.getAsJsonObject("current")));
            if(undo!=null)action(inserted?"撤销插入":indoorDraft?"恢复全部站点":"撤销推荐顺序",()->{stops.clear();stops.addAll(undo);invalidate();scroll.scrollTo(0,0);});
            if(stops.size()>1&&!result.has("compared"))action("比较推荐顺序",()->preview(true));
            if (result.get("suggested") instanceof JsonObject) {
                JsonObject suggested=result.getAsJsonObject("suggested");
                label("建议顺序\n"+summary(suggested));
                action("采纳建议并重新核对",()->{
                    inserted=false;indoorDraft=false;undo=new ArrayList<>(stops);
                    stops.clear();
                    for(JsonElement item:suggested.getAsJsonArray("items"))
                        stops.add(undo.get(item.getAsJsonObject().get("index").getAsInt()));
                    result=null; preview(false);
                });
            } else if (result.has("compared")) label("暂无更合适的顺序");
        }
        if(!stops.isEmpty())row("保存站点","选择行程",this::saveMenu);
        if(start!=null && !stops.isEmpty()) {
            label(result==null?"所选地点将提交给 Google Maps":"Google Maps · 步行路线为测试版，可能遗漏人行道或步行路径，请遵守现场标志。");
        }
    }
    private String shortName(String s){return s.length()>12?s.substring(0,11)+"…":s;}
    private void saveMenu(){
        List<String> choices=new ArrayList<>();
        List<Runnable> actions=new ArrayList<>();
        choices.add("新建行程并保存站点"); actions.add(this::create);
        if(existing==null){choices.add("追加至已有行程末尾");actions.add(this::choosePlan);}
        else if(reverseOnly && stops.size()>1){
            choices.add("只更新原计划顺序");actions.add(()->prepare(existing.getPlan().getId(),""));
        }else if(stops.stream().anyMatch(s->!s.has("id"))){
            if(existing.getAttractions()!=null && !String.valueOf(existing.getPlan().getRouteOverview()).startsWith("步行计划（")
                    && stops.stream().filter(s->s.has("id")).count()==existing.getAttractions().size()
                    && stops.stream().anyMatch(s->s.has("id"))){
                choices.add("按当前顺序插入原计划");actions.add(()->prepare(existing.getPlan().getId(),"",true));
            }
            choices.add("追加至原计划末尾");actions.add(()->prepare(existing.getPlan().getId(),""));
        }
        box("保存站点").setItems(choices.toArray(new String[0]),(d,i)->actions.get(i).run()).show();
    }
    private boolean allOriginal(){
        return existing!=null && existing.getAttractions()!=null && !stops.isEmpty()
            && stops.size()==existing.getAttractions().size() && stops.stream().allMatch(o->o.has("id"));
    }
    static JsonObject savedPoint(TourTravelAttractionResult a){
        try {
            JsonObject item=JsonParser.parseString(a.getMapRef()).getAsJsonObject();
            int minutes=item.get("stay_minutes").getAsInt();
            if(minutes<1||minutes>180)return null;
            if(!str(item,"place_id").matches("[A-Za-z0-9_-]{10,255}")){
                if(!"WGS84".equals(str(item,"coordinate_type"))||a.getLatitude()==null||a.getLongitude()==null
                        ||Math.abs(a.getLatitude())>90||Math.abs(a.getLongitude())>180)return null;
                item.remove("place_id");
                item.addProperty("latitude",a.getLatitude());item.addProperty("longitude",a.getLongitude());
            }
            item.addProperty("name",a.getAttractionName());item.addProperty("id",a.getId());
            return item;
        }catch(RuntimeException e){return null;}
    }
    private void pickOld(TourTravelAttractionResult a){
        box(a.getAttractionName()).setItems(new String[]{"设为出发地","加入途经站点"},(d,i)->{
            if(i==1&&stops.size()>=6){toast("一次最多 6 站，请先移除一站");return;}
            JsonObject point=savedPoint(a);
            if(point==null){
                String query=a.getAttractionName().replaceAll("（[^）]+）","").trim();
                search(i==0,query.isEmpty()?a.getAttractionName():query,a);
            }else if(i==0){start=point;gpsStart=false;invalidate();}
            else{pending.remove(a);stops.add(point);invalidate();}
        }).show();
    }
    private void times() {
        LinearLayout l=column();
        Button from=new Button(controls),to=new Button(controls);
        Calendar a=Calendar.getInstance(),b=Calendar.getInstance();
        a.setTime(read(depart));b.setTime(read(deadline));
        Runnable display=()->{
            from.setText("出发   "+local.format(a.getTime()));
            to.setText("最晚返回   "+local.format(b.getTime()));
        };
        display.run();
        from.setOnClickListener(v->{
            long gap=b.getTimeInMillis()-a.getTimeInMillis();
            pickTime(a,()->{b.setTimeInMillis(a.getTimeInMillis()+(gap>0?gap:10800000L));display.run();});
        });
        to.setOnClickListener(v->pickTime(b,display));
        CheckBox back=new CheckBox(controls);back.setText("返回起点");back.setChecked(returnTrip);
        to.setVisibility(returnTrip?0:8);
        back.setOnCheckedChangeListener((button,checked)->to.setVisibility(checked?0:8));
        l.addView(from);l.addView(back);l.addView(to);
        AlertDialog time=box("手机时间 · "+local.getTimeZone().getID()).setView(l).setPositiveButton("更新",null).show();
        time.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
            long duration=b.getTimeInMillis()-a.getTimeInMillis();
            if(back.isChecked()&&(duration<=0||duration>172800000L)){
                toast("返程需在出发后 48 小时内");return;
            }
            depart=local.format(a.getTime());deadline=local.format(b.getTime());
            returnTrip=back.isChecked();time.dismiss();invalidate();
        });
    }
    private void pickTime(Calendar when,Runnable done){
        new android.app.DatePickerDialog(controls,(view,y,m,d)->
            new android.app.TimePickerDialog(controls,(clock,h,min)->{
                when.set(y,m,d,h,min);done.run();
            },when.get(Calendar.HOUR_OF_DAY),when.get(Calendar.MINUTE),true).show(),
            when.get(Calendar.YEAR),when.get(Calendar.MONTH),when.get(Calendar.DAY_OF_MONTH)).show();
    }
    private Date read(String text) {
        Date d=local.parse(text,new ParsePosition(0));
        return d!=null && local.format(d).equals(text) ? d : null;
    }
    private void edit(int i) {
        JsonObject s=stops.get(i);
        box(str(s,"name")).setItems(new String[]{"上移","下移","修改停留时长","从本次规划移除","改为出发地","更改地点类型"},(d,w)->{
            if(w==5){
                box("确认地点类型").setItems(roles,(x,n)->{s.addProperty("role",roles[n]);invalidate();}).show();return;
            }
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
            if(w>=3) {
                if(w==4){start=s;gpsStart=false;}
                stops.remove(i);
                if(existing!=null&&s.has("id"))for(TourTravelAttractionResult a:existing.getAttractions())
                    if(a!=null&&a.getId()==s.get("id").getAsInt())pending.add(a);
            }
            else Collections.swap(stops,i,Math.min(stops.size()-1,Math.max(0,i+(w==0?-1:1))));
            invalidate();
        }).show();
    }
    private void browseWorks() {
        WorkPlace[] entries;
        try (java.io.Reader reader = new java.io.InputStreamReader(
                host.getAssets().open("work_places.json"), java.nio.charset.StandardCharsets.UTF_8)) {
            entries = new Gson().fromJson(reader, WorkPlace[].class);
        } catch (IOException | JsonParseException e) {
            toast("作品目录暂不可用，请直接搜索站点");
            return;
        }
        LinearLayout panel = column();
        EditText input = field(panel, "", "作品、别名、地标或 Bangumi ID");
        Spinner region = new Spinner(controls);
        List<String> areas = new ArrayList<>();
        areas.add("全部地区");
        for (WorkPlace entry : entries) if (!areas.contains(entry.area)) areas.add(entry.area);
        region.setAdapter(new ArrayAdapter<>(controls, android.R.layout.simple_spinner_dropdown_item, areas));
        panel.addView(region);
        TextView count = new TextView(controls);
        panel.addView(count);
        ListView list = new ListView(controls);
        ArrayAdapter<WorkPlace> adapter = new ArrayAdapter<>(controls, android.R.layout.simple_list_item_1);
        list.setAdapter(adapter);
        panel.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        Runnable filter = () -> {
            int pos = region.getSelectedItemPosition();
            adapter.clear();
            for (WorkPlace entry : entries)
                if (entry.matches(pos <= 0 ? "" : areas.get(pos), input.getText().toString())) adapter.add(entry);
            count.setText(adapter.isEmpty() ? "暂无匹配，试试其他地区或简称" : adapter.getCount() + " 条关联");
        };
        input.addTextChangedListener(new android.text.TextWatcher() {
            public void beforeTextChanged(CharSequence s,int i,int n,int m) {}
            public void onTextChanged(CharSequence s,int i,int n,int m) { filter.run(); }
            public void afterTextChanged(android.text.Editable s) {}
        });
        region.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> p) {}
            public void onItemSelected(AdapterView<?> p,android.view.View v,int i,long id) { filter.run(); }
        });
        filter.run();
        AlertDialog picker = box("按作品找站点").setView(panel).show();
        list.setOnItemClickListener((parent, view, position, id) -> {
            WorkPlace item = adapter.getItem(position);
            if (item == null || !valid()) return;
            android.net.Uri source = android.net.Uri.parse(item.url);
            box(item.title).setMessage(item.place + " · " + item.evidence()
                    + (item.scene == null ? "" : "\n" + item.scene)
                    + "\n\n来源 · " + source.getHost() + "\nBangumi #" + item.id)
                .setNeutralButton("查看出处", (d,w) -> {
                    try {
                        host.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW, source));
                    } catch (android.content.ActivityNotFoundException e) { toast("未找到浏览器"); }
                })
                .setPositiveButton("核对地点", (d,w) -> {
                    picker.dismiss();
                    if (valid() && stops.size() < 6) search(false, item.query, null);
                }).show();
        });
    }

    private void search(boolean origin) { search(origin,"",null); }
    private void search(boolean origin,String initial,TourTravelAttractionResult old) {
        LinearLayout l=column();
        EditText input=field(l,initial,"输入境外地名或车站");
        box(origin ? "查找出发地" : "查找站点").setView(l)
                .setNeutralButton("按地址核对",(d,w)->resolveAddress(input.getText().toString(),origin,old))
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
                    choosePlace(data,origin,input.getText().toString(),old);
                });}
            });
        }).show();
    }
    void confirm(LocationSearchClient.LocationResult choice,boolean origin) {confirm(choice,origin,null);}
    private void confirm(LocationSearchClient.LocationResult choice,boolean origin,TourTravelAttractionResult old) {
        if(!valid()){toast("请先登录巡礼账号");return;}
        JsonObject point=new JsonObject();
        if(!choice.getGooglePlaceId().isEmpty()) point.addProperty("place_id",choice.getGooglePlaceId());
        else if(choice.hasNavigableCoordinates()){
            point.addProperty("latitude",choice.getLatitude());point.addProperty("longitude",choice.getLongitude());
            point.addProperty("coordinate_type","WGS84");
        } else {toast("地点坐标待确认");return;}
        point.addProperty("name",choice.getName());
        if(origin){gpsStart=false;start=point;invalidate();scroll.scrollTo(0,0);return;}
        LinearLayout l=column();
        EditText name=field(l,choice.getName(),"自定义站名");
        Spinner role=new Spinner(controls);
        role.setAdapter(new ArrayAdapter<>(controls,android.R.layout.simple_spinner_dropdown_item,roles));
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
            if(old!=null){pending.remove(old);point.addProperty("id",old.getId());}
            stops.add(point);
            if(dialog==null)show();else {invalidate();scroll.scrollTo(0,0);}
        }).show();
    }

    private void choosePlace(LocationSearchClient.LocationResult data,boolean origin,String query,TourTravelAttractionResult old) {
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
        if (names.length>0) chooser.setItems(names,(d,i)->confirm(list.get(i),origin,old));
        else chooser.setMessage("没有可确认的地点，尝试按地址核对。");
        if (query!=null) chooser.setNeutralButton("按地址核对",(d,w)->resolveAddress(query,origin,old));
        chooser.show();
    }

    private void resolveAddress(String query,boolean origin,TourTravelAttractionResult old) {
        if(query.trim().isEmpty()){toast("请填写城市、街道或门牌");return;}
        JsonObject req=new JsonObject();
        req.addProperty("keyword",query.trim());
        post("routes/address",req,data->{
            try {
                LocationSearchClient.LocationResult parsed=LocationSearchClient
                        .parseGatewayResult(data.toString()).locationResult;
                choosePlace(parsed,origin,null,old);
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

    private final List<RouteDiscovery.Pin> workPins=new ArrayList<>();
    private JsonObject layerGeometry;
    private boolean inserted;

    private void pickLayer(){
        LinearLayout panel=column();
        EditText term=field(panel,"","作品或别名（选填）");
        Set<String> available=new LinkedHashSet<>();
        try(java.io.Reader in=new java.io.InputStreamReader(host.getAssets().open("work_places.json"),
                java.nio.charset.StandardCharsets.UTF_8)){
            for(WorkPlace w:new Gson().fromJson(in,WorkPlace[].class))available.add(w.area);
        }catch(IOException | JsonParseException e){toast("作品目录暂不可用");return;}
        String[] regions=available.toArray(new String[0]);
        String[] labels=regions.clone();
        for(int i=0;i<labels.length;i++)if("东京".equals(labels[i]))labels[i]="东京 · 神田明神、Big Sight、彩虹大桥";
        box("沿途作品 · 选择地区").setView(panel).setItems(labels,(d,i)->{
            JsonObject request=new JsonObject();
            request.addProperty("area",regions[i]);
            post("routes/works",request,data->displayLayer(data,regions[i],term.getText().toString()),
                    ()->toast("作品图层暂不可用，原路线已保留"));
        }).show();
    }

    private void displayLayer(JsonObject data,String area,String term){
        List<List<double[]>> lines=new ArrayList<>();
        for(JsonElement leg:geometry.getAsJsonArray("legs"))
            lines.add(WalkingMap.decode(str(leg.getAsJsonObject().getAsJsonObject("polyline"),"encodedPolyline")));
        try(java.io.Reader reader=new java.io.InputStreamReader(host.getAssets().open("work_places.json"),
                java.nio.charset.StandardCharsets.UTF_8)){
            WorkPlace[] entries=new Gson().fromJson(reader,WorkPlace[].class);
            workPins.clear();
            layerGeometry=geometry;
            for(JsonElement e:data.getAsJsonArray("pins")){
                JsonObject point=e.getAsJsonObject();
                List<WorkPlace> works=new ArrayList<>();
                for(WorkPlace entry:entries)
                    if(entry.place.equals(str(point,"place")) && entry.matches(area,term))works.add(entry);
                if(works.isEmpty())continue;
                RouteDiscovery.Pin pin=new RouteDiscovery.Pin(point,works,lines);
                if(pin.meters<=2000)workPins.add(pin);
            }
            workPins.sort(Comparator.comparingDouble(p->p.meters));
            render();
            if(workPins.isEmpty())toast("距路线 2 公里内暂无匹配的作品点");
            if(data.get("missing").getAsInt()>0)toast(str(data,"missing")+" 处地点未能定位，已跳过");
        }catch(IOException | JsonParseException e){toast("作品目录暂不可用");}
    }

    private boolean known(JsonObject pin){
        String id=str(pin,"place_id");
        if(id.equals(str(start,"place_id")))return true;
        for(JsonObject stop:stops)if(id.equals(str(stop,"place_id")) ||
                str(pin,"name").equalsIgnoreCase(str(stop,"name")))return true;
        return false;
    }

    private void pinDetail(int index){
        if(submitting || !valid() || index>=workPins.size())return;
        RouteDiscovery.Pin pin=workPins.get(index);
        String[] titles=new String[pin.works.size()];
        for(int i=0;i<titles.length;i++){
            WorkPlace work=pin.works.get(i);
            titles[i]=work.title+" · "+work.evidence();
        }
        box(str(pin.location,"place")).setItems(titles,(d,i)->{
            WorkPlace work=pin.works.get(i);
            LinearLayout panel=column();
            TextView info=new TextView(controls);
            info.setText(work.evidence()+(work.scene==null?"":"\n"+work.scene)+"\n\nGoogle Maps · "+
                    str(pin.location,"name")+"\n"+str(pin.location,"address"));
            panel.addView(info);
            MaterialAlertDialogBuilder detail=box(work.title).setView(panel)
                .setNeutralButton("查看出处",(dialog,w)->{
                    try{host.startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,
                            android.net.Uri.parse(work.url)));}
                    catch(android.content.ActivityNotFoundException ex){toast("未找到浏览器");}
                });
            if(known(pin.location))info.append("\n已在路线中");
            else if(stops.size()>=6)info.append("\n路线已满 6 站");
            else{
                info.append("\n\n停留时间（分钟）");
                EditText stay=field(panel,"15","1 至 180 分钟");
                stay.setInputType(InputType.TYPE_CLASS_NUMBER);
                detail.setPositiveButton("确认地点并试算",(dialog,w)->{
                    int minutes;
                    try{minutes=Integer.parseInt(stay.getText().toString());}
                    catch(NumberFormatException ex){minutes=0;}
                    if(minutes<1 || minutes>180){toast("请填写 1 至 180 分钟");return;}
                    tryInsert(pin.location,minutes);
                });
            }
            detail.show();
        }).show();
    }

    private void tryInsert(JsonObject location,int minutes){
        if(!valid() || submitting || known(location) || stops.size()>=6)return;
        JsonObject point=new JsonObject();
        point.addProperty("place_id",str(location,"place_id"));
        point.addProperty("name",str(location,"name"));
        point.addProperty("role",roles[0]);
        point.addProperty("stay_minutes",minutes);
        JsonObject req=new JsonObject();
        addWaypoints(req);
        req.getAsJsonArray("stops").add(point);
        req.addProperty("maps_version",1);
        req.addProperty("insert_last",true);
        req.addProperty("depart_at",iso.format(read(depart)));
        if(returnTrip)req.addProperty("return_by",iso.format(read(deadline)));
        post("routes/preview",req,data->{
            if(!data.has("options") || str(data.getAsJsonObject("baseline"),"end").isEmpty()){
                toast("无法核对原路线，未插入");return;
            }
            JsonObject base=new JsonObject();
            base.add("current",data.get("baseline"));
            RouteDiscovery.Option original=new RouteDiscovery.Option(-1,base),best=null;
            for(JsonElement e:data.getAsJsonArray("options")){
                JsonObject option=e.getAsJsonObject();
                if(!"scheduled".equals(str(option.getAsJsonObject("current"),"status")))continue;
                RouteDiscovery.Option candidate=new RouteDiscovery.Option(option.get("slot").getAsInt(),option);
                if(candidate.betterThan(best))best=candidate;
            }
            if(best==null){toast("没有合适的插入位置，请检查开放时间、返程限制或步行路线");return;}
            RouteDiscovery.Option selected=best;
            List<JsonObject> draft=new ArrayList<>(stops);
            draft.add(selected.slot,point);
            box("建议第 "+(selected.slot+1)+" 站 · "+str(point,"name"))
                .setMessage(selected.delta(original,minutes)+"\n"+summary(selected.trip,draft))
                .setPositiveButton("插入草稿",(dialog,w)->{
                    if(!valid() || known(location))return;
                    undo=new ArrayList<>(stops);
                    stops.clear();stops.addAll(draft);
                    reverseOnly=false;indoorDraft=false;inserted=true;
                    result=new JsonObject();
                    result.add("current",selected.trip);
                    result.addProperty("maps_version",1);
                    result.addProperty("field_tools",1);
                    geometry=null;map=null;mapFailed=false;
                    render();scroll.scrollTo(0,0);
                }).show();
        });
    }


    private void routeMap() {
        if(layerGeometry!=geometry){workPins.clear();layerGeometry=null;}
        if(geometry!=null){
            label(shownLeg<0?"全程步行图 · S 起点":segment(shownLeg));
            TextView credit=new TextView(host);
            credit.setTextSize(12);credit.setTextColor(colors.textPrimary);
            WalkingMap view=new WalkingMap(host,http,sites,credit,geometry,this::valid);
            view.layer(workPins,this::pinDetail);
            body.addView(view,-1,dp(255));
            body.addView(credit);
            LinearLayout controls=new LinearLayout(host);
            String[] names={"－","复位","＋"};
            Runnable[] commands={()->view.zoomBy(.5),view::fit,()->view.zoomBy(2)};
            for(int i=0;i<3;i++){
                int n=i;
                MaterialButton b=new MaterialButton(host);b.setText(names[i]);
                b.setContentDescription(new String[]{"缩小地图","复位地图","放大地图"}[i]);
                b.setMinWidth(0);b.setMinimumWidth(0);b.setPadding(0,0,0,0);
                b.setOnClickListener(v->commands[n].run());
                controls.addView(b,new LinearLayout.LayoutParams(0,dp(48),1));
            }
            body.addView(controls);
            action("沿途作品 · 加载图层",this::pickLayer);
            if(!workPins.isEmpty()){
                heading("沿途巡礼点 · Google Maps");
                for(int i=0;i<workPins.size();i++){
                    int index=i;
                    RouteDiscovery.Pin p=workPins.get(i);
                    row((char)('A'+i)+" · "+str(p.location,"place")+" · "+p.works.size()+" 部",
                        known(p.location)?"已在路线":"距路线约 "+Math.round(p.meters)+" 米",()->pinDetail(index));
                }
                action("关闭作品图层",()->{workPins.clear();render();});
            }
        }
        if (map!=null) {
            label(shownLeg<0 ? "全程步行图 · S 为起点，蓝色为去程，红色为返程" : segment(shownLeg));
            ImageView image=new ImageView(host);
            image.setAdjustViewBounds(true);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setContentDescription("Google Maps 步行路线图");
            image.setImageBitmap(map);
            body.addView(image,LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        }
        if (mapFailed) label("地图暂不可用，请切换分段。");
        action(map==null && geometry==null && !mapFailed ? "查看行程地图" : "切换全程或分段地图",()->{
            if(map==null && geometry==null && !mapFailed){loadMap(-1);return;}
            String[] options=new String[1+stops.size()+(returnTrip?1:0)];
            options[0]="全程步行图";
            for(int i=1;i<options.length;i++) options[i]=segment(i-1);
            MaterialAlertDialogBuilder select=box("选择路线").setItems(options,(d,i)->loadMap(i-1));
            if(geometry!=null)select.setNeutralButton("查看静态图",(d,w)->staticMap(shownLeg));
            select.show();
        });
    }

    private String segment(int index) {
        String from=index==0 ? "S "+str(start,"name") : index+" "+str(stops.get(index-1),"name");
        String to=index==stops.size() ? "S "+str(start,"name") : (index+1)+" "+str(stops.get(index),"name");
        return from+" → "+to;
    }

    private void loadMap(int leg){
        if(!result.has("field_tools")){staticMap(leg);return;}
        JsonObject req=new JsonObject();addWaypoints(req);
        req.addProperty("leg",leg);req.addProperty("return_trip",returnTrip);
        post("routes/geometry",req,data->{
            geometry=data;shownLeg=leg;map=null;mapFailed=false;render();scroll.scrollTo(0,0);
        },()->staticMap(leg));
    }
    private void staticMap(int leg) {
        if(submitting || !valid())return;
        int ticket=++generation;
        JsonObject req=new JsonObject();
        addWaypoints(req);
        req.addProperty("leg",leg);
        req.addProperty("return_trip",returnTrip);
        submitting=true;map=null;geometry=null;mapFailed=false;render();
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
        map=null;geometry=null;mapFailed=false;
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
            result=data;render();scroll.scrollTo(0,0);
        });
    }
    private static String str(JsonObject o,String key) {
        return o.get(key) instanceof JsonPrimitive ? o.get(key).getAsString() : "";
    }
    private String leg(JsonObject leg) {
        String meters=str(leg,"meters");
        return "步行 "+(meters.isEmpty() ? "" : meters+" 米 · ")+
                (leg.get("seconds").getAsInt()/60)+" 分 "+(leg.get("seconds").getAsInt()%60)+" 秒";
    }
    private String summary(JsonObject trip) {return summary(trip,stops);}
    private String summary(JsonObject trip,List<JsonObject> itinerary) {
        StringBuilder out=new StringBuilder();
        for(JsonElement e:trip.getAsJsonArray("items")) {
            JsonObject row=e.getAsJsonObject();
            out.append("\n").append(str(itinerary.get(row.get("index").getAsInt()),"name")).append("\n");
            if("unavailable".equals(str(row,"risk"))) {
                out.append("路线中断，时间待确认\n").append("按出发日参考 · ").append(str(row,"hours")).append("\n");continue;
            }
            out.append(leg(row.getAsJsonObject("leg"))).append("\n").append(str(row,"zone")).append(" 当地时间\n")
                    .append(str(row,"arrive")).append(" 到达 · ").append(str(row,"leave")).append(" 离开\n")
                    .append(str(row,"hours")).append("\n");
            if(row.get("wait_minutes").getAsInt()>0)out.append("等待开放 ").append(str(row,"wait_minutes")).append(" 分钟\n");
            if("unknown".equals(str(row,"risk")))out.append("开放时间待确认\n");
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
    private void tools(){
        box("现场工具").setItems(new String[]{"步行圈","到达时天气","入口街景","分段爬升"},(d,i)->{
            if(i==0)box("从起点单程步行").setItems(new String[]{"15 分钟","30 分钟"},(x,n)->range(n==0?15:30)).show();
            if(i==1)pickStop(false);
            if(i==2)pickStop(true);
            if(i==3){
                String[] names=new String[stops.size()+(returnTrip?1:0)];
                for(int n=0;n<names.length;n++)names[n]=segment(n);
                box("查看路段起伏").setItems(names,(x,n)->climb(n)).show();
            }
        }).show();
    }
    private void info(String title,String text){
        new MaterialAlertDialogBuilder(controls).setTitle(title).setMessage(text+"\n\nGoogle Maps")
            .setPositiveButton("完成",null).show();
    }
    private void field(JsonObject req,Consumer<JsonObject> done){
        post("routes/field",req,done,()->toast("现场数据暂不可用，路线已保留"));
    }
    private void range(int minutes){
        JsonObject req=new JsonObject();addWaypoints(req);
        req.addProperty("tool","range");req.addProperty("minutes",minutes);
        field(req,data->{
            StringBuilder out=new StringBuilder();
            for(JsonElement e:data.getAsJsonArray("items")){
                JsonObject item=e.getAsJsonObject();
                JsonObject point=stops.get(item.get("index").getAsInt());
                out.append(str(point,"name")).append("\n");
                String inside=str(item,"inside");
                if(str(item,"out").isEmpty()){
                    if(!inside.isEmpty())out.append("true".equals(inside)?"预估在圈内 · ":"预估在圈外 · ");
                    out.append("去程待确认");
                }else{
                    boolean within=item.get("within").getAsBoolean();
                    out.append(within?"单程可达":"单程超时");
                    if(!inside.isEmpty()&&Boolean.parseBoolean(inside)!=within)out.append("（按步行路线）");
                    out.append("\n去 ").append(str(item,"out")).append(" 分钟");
                }
                if(str(item,"back").isEmpty())out.append(" · 返程待确认");
                else out.append(" · 回 ").append(str(item,"back")).append(" 分钟");
                if(!str(item,"total").isEmpty())out.append("\n含停留 ").append(str(point,"stay_minutes"))
                    .append(" 分钟，往返约 ").append(str(item,"total")).append(" 分钟");
                out.append("\n\n");
            }
            info("单程 "+minutes+" 分钟 · 逐站往返",out.toString().trim());
        });
    }
    private void climb(int leg){
        JsonObject req=new JsonObject();addWaypoints(req);
        req.addProperty("leg",leg);req.addProperty("return_trip",returnTrip);req.addProperty("tool","climb");
        field(req,data->info("步行起伏",segment(leg)+"\n\n"+(data.has("unknown")?"暂无可靠高程":
            "估算爬升 "+str(data,"ascent")+" 米 · 较陡上坡约 "+str(data,"slope")+"%\n每约 "+str(data,"spacing")+" 米采样。桥隧、台阶以现场为准。")));
    }
    private void pickStop(boolean street){
        List<Integer> indices=new ArrayList<>();
        List<String> names=new ArrayList<>();
        for(int i=0;i<stops.size();i++){
            if(street&&!"入口".equals(str(stops.get(i),"role")))continue;
            indices.add(i);names.add(str(stops.get(i),"name"));
        }
        if(names.isEmpty()){toast("请在编辑路线中点站名，确认地点类型为入口");return;}
        box(street?"选择入口":"选择天气站点").setItems(names.toArray(new String[0]),(d,i)->{
            int index=indices.get(i);
            if(street)street(stops.get(index),false);else weather(index);
        }).show();
    }
    private void street(JsonObject point,boolean photo){
        JsonObject req=new JsonObject();req.add("stop",point);req.addProperty("tool",photo?"photo":"street");
        field(req,data->{
            if(!data.has("date")){info("入口街景","暂时没有可用街景");return;}
            String date=str(data,"date");
            String title=date.isEmpty()?"拍摄日期未知":"拍摄于 "+date;
            if(!photo){
                box(title).setMessage(str(point,"name")+" · 附近街景，朝向未核实\nGoogle Maps")
                    .setPositiveButton("打开街景",(d,w)->street(point,true)).show();
                return;
            }
            byte[] bytes=android.util.Base64.decode(str(data,"photo"),android.util.Base64.DEFAULT);
            android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length);
            if(bitmap==null){toast("暂无可用街景");return;}
            LinearLayout content=column();
            ImageView view=new ImageView(host);view.setAdjustViewBounds(true);
            view.setContentDescription("附近街景，方向未核实");view.setImageBitmap(bitmap);
            content.addView(view,-1,-2);
            TextView attribution=new TextView(controls);attribution.setText("Google Maps  "+str(data,"copyright"));
            content.addView(attribution);
            new MaterialAlertDialogBuilder(controls).setTitle(title).setView(content).setPositiveButton("返回路线",null).show();
        });
    }
    private void weather(int i){
        JsonObject row=result.getAsJsonObject("current").getAsJsonArray("items").get(i).getAsJsonObject();
        if(str(row,"arrival_utc").isEmpty()){toast("暂时无法确定到达时间");return;}
        JsonObject req=new JsonObject();req.add("stop",stops.get(i));req.addProperty("tool","weather");
        req.add("arrival_utc",row.get("arrival_utc"));
        field(req,data->{
            if(data.has("unknown")){info("到达时天气","该时段暂无预报");return;}
            String zone=str(data,"zone");
            String attribution="Source: Includes weather data from Google.";
            if("Asia/Tokyo".equals(zone))attribution+="\n気象データ提供：株式会社ウェザーニューズ";
            if("Asia/Seoul".equals(zone))attribution+="\n날씨 정보 제공: 웨더뉴스";
            String rain=str(data,"rain");
            String text=str(row,"arrive")+" · "+str(row,"zone")+"\n"+str(data,"description")+
                (str(data,"degrees").isEmpty()?"":"  "+str(data,"degrees")+"°C")+
                (rain.isEmpty()?"":"\n降水概率 "+rain+"%"+(data.get("rain").getAsDouble()>=50?" · 建议带伞":""));
            MaterialAlertDialogBuilder dialog=box(str(stops.get(i),"name")).setMessage(text+"\n\nGoogle Maps\n"+attribution);
            if(stops.size()>1)dialog.setPositiveButton("试排室内路线",(d,w)->indoor());
            dialog.show();
        });
    }
    private void indoor(){
        String[] names=new String[stops.size()];boolean[] keep=new boolean[names.length];
        for(int i=0;i<names.length;i++)names[i]=str(stops.get(i),"name");
        box("勾选你确认的室内站点").setMultiChoiceItems(names,keep,(d,i,b)->keep[i]=b)
            .setPositiveButton("试算",(d,w)->{
                List<JsonObject> draft=new ArrayList<>();
                for(int i=0;i<keep.length;i++)if(keep[i])draft.add(stops.get(i));
                if(draft.isEmpty()||draft.size()==stops.size()){toast("请选部分站点试排");return;}
                JsonObject req=new JsonObject();addWaypoints(req);req.addProperty("maps_version",1);
                req.add("stops",new Gson().toJsonTree(draft));req.addProperty("depart_at",iso.format(read(depart)));
                if(returnTrip)req.addProperty("return_by",iso.format(read(deadline)));
                post("routes/preview",req,data->{
                    JsonObject candidate=data.getAsJsonObject("current");
                    box("室内备选 · 未保存").setMessage(summary(candidate,draft))
                        .setPositiveButton("采用本次预览",(x,n)->{
                            inserted=false;indoorDraft=true;undo=new ArrayList<>(stops);stops.clear();stops.addAll(draft);reverseOnly=false;
                            geometry=null;map=null;mapFailed=false;result=data;render();scroll.scrollTo(0,0);
                        }).show();
                });
            }).show();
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
    private void prepare(int planId,String title) {prepare(planId,title,false);}
    private void prepare(int planId,String title,boolean insert) {
        JsonObject req=new JsonObject();
        req.addProperty("target_plan_id",planId);
        boolean reorder=reverseOnly&&planId>0;
        if(reorder) {
            req.addProperty("action_type","travel_plan_reorder_stops");
            JsonArray ids=new JsonArray();
            for(JsonObject s:stops)ids.add(s.get("id"));
            req.add("stop_ids",ids);
        } else {
            req.addProperty("plan_name",title);
            req.addProperty("destination_name",str(stops.get(0),"name"));
            JsonArray items=new JsonArray();
            for(JsonObject s:stops)if(planId==0||!s.has("id")){
                JsonObject item=s.deepCopy();item.remove("id");items.add(item);
            }
            req.add("items",items);
            if(insert){
                JsonArray order=new JsonArray();
                for(JsonObject stop:stops)order.add(stop.has("id")?stop.get("id").getAsInt():0);
                req.add("insert_order",order);
            }
        }
        post("actions/prepare",req,proposal->{
            StringBuilder preview=new StringBuilder("仅保存站点及顺序，开放情况与路线需重新查询。\n");
            if(insert && !proposal.has("proposed_order")){toast("服务暂不支持插入，请另存行程");return;}
            for(JsonElement s:proposal.getAsJsonArray(reorder||insert?"proposed_order":"items"))
                preview.append("\n").append(str(s.getAsJsonObject(),"name"));
            preview.append("\n已跳过重复站点 ").append(str(proposal,"skipped_count"));
            if(!reorder && proposal.getAsJsonArray("items").size()==0){toast("所选站点已在行程内");return;}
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
        post(path,req,done,null);
    }
    private void post(String path,JsonObject req,Consumer<JsonObject> done,Runnable fallback){
        if(!valid() || submitting)return;
        int ticket=++generation;
        submitting=true;
        if(!path.equals("routes/field"))render();else toast("正在查询…");
        Request request=sites.newRequestBuilder(sites.newUrlBuilder("api/app/agent/"+path).build())
                .post(RequestBody.create(req.toString(),MediaType.get("application/json; charset=utf-8"))).build();
        active=http.newCall(request);
        active.enqueue(new Callback(){
            private void finish(JsonObject data,String error){
                host.runOnUiThread(()->{
                    if(ticket!=generation || !valid())return;
                    submitting=false;if(!path.equals("routes/field"))render();
                    if(data==null) {
                        if(fallback!=null){fallback.run();return;}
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
