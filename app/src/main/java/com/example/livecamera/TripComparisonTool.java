package com.example.livecamera;

import com.google.gson.JsonObject;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.List;
import java.util.TimeZone;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Read-only, single-use tool. Timing comes from the user, never model arguments. */
final class TripComparisonTool {
    static final String NAME = "compare_walking_options";
    private static final Pattern LIMIT = Pattern.compile("(?<![0-9.])([1-9][0-9]{0,2})分钟内(?:返回|回到)(?:起点|首站|第一站)");
    private final int minutes;
    private final String prompt;
    private boolean used;
    private int namedId;
    private String namedTitle;

    void matchPlan(List<AppAgentBridge.TravelPlanSummary> plans) {
        namedId = 0;
        namedTitle = null;
        for (AppAgentBridge.TravelPlanSummary plan : plans) {
            if (plan.name.isEmpty() || !prompt.contains(plan.name) || !"pending".equals(plan.status)) continue;
            if (namedId != 0) {
                namedId = -1;
                namedTitle = null;
                return;
            }
            namedId = plan.id;
            namedTitle = plan.name;
        }
    }

    boolean accepts(int id, int current) {
        if (id <= 0 || namedId < 0) return false;
        return current > 0 ? current == id && (namedId == 0 || namedId == id) : namedId == id;
    }


    static int duration(String prompt) {
        String s = TravelPlanCommand.masked(prompt).replace(" ", "");
        if (!s.matches(".*(?:现在|立即)(?:从(?:首站|第一站|起点))?出发.*")
                || !s.matches(".*(?:比较路线|对比路线|路线比较|路线对比|少去哪一站).*")
                || s.matches(".*(不要|取消|不用|不想|不需要|别查|不查|不从|并非|假如|如果|改为|改成|新建|替换|加入|删掉|从家|从公司|删除|移除|修改|保存|添加|换成|明天|后天|公交|驾车|骑行|当前位置|我的位置|酒店|车站|地铁|几点|小时|:|：).*")) return 0;
        Matcher m = LIMIT.matcher(s);
        if (!m.find()) return 0;
        int value = Integer.parseInt(m.group(1));
        return m.find() || value > 720 ? 0 : value;
    }

    TripComparisonTool(String prompt) {
        this.prompt = prompt;
        minutes = duration(prompt);
    }

    static <T> T await(Consumer<TourInfoApiClient.ApiCallback<T>> request) {
        CountDownLatch done = new CountDownLatch(1);
        AtomicReference<T> result = new AtomicReference<>();
        request.accept(new TourInfoApiClient.ApiCallback<T>() {
            public void onSuccess(T data) { result.set(data); done.countDown(); }
            public void onFailure(Exception error) { done.countDown(); }
        });
        try {
            return done.await(12, TimeUnit.SECONDS) ? result.get() : null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return null;
        }
    }

    String run(int id, TourInfoApiClient client, String token, BooleanSupplier active,
               Predicate<TourTravelPlanResult> owns, Consumer<TravelRouteCopy> selection) {
        String failed = "未取得可靠路线，请核对计划、位置和时间。未修改行程。";
        if (used || minutes == 0 || id <= 0 || !active.getAsBoolean()) return failed;
        used = true;
        long now = System.currentTimeMillis();
        TourTravelPlanOverviewResult data = await(cb -> client.getTravelPlanOverview(id, token, true, cb));
        if (data == null || data.getPlan() == null || !active.getAsBoolean() || !owns.test(data.getPlan())
                || (namedTitle != null && !namedTitle.equals(data.getPlan().getPlanName()))
                || id != data.getPlan().getId() || !"pending".equals(data.getPlan().getTravelStatus())
                || data.getAttractions() == null) return failed;
        for (TourTravelAttractionResult stop : data.getAttractions())
            if (stop == null || stop.getPlanId() != id) return failed;
        SimpleDateFormat utc = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        utc.setTimeZone(TimeZone.getTimeZone("UTC"));
        AtomicReference<String> result = new AtomicReference<>();
        try {
            new TravelRouteComparison(data.getAttractions(), utc.format(new Date(now)),
                    utc.format(new Date(now + minutes * 60000L)), prompt, (req, receive) -> {
                if (!active.getAsBoolean() || System.currentTimeMillis() - now > 55000) return;
                JsonObject response = await(cb -> client.queryTripField(req, token, cb));
                if (!active.getAsBoolean() || (response == null && !req.has("tool"))) return;
                receive.accept(response);
            }, (answer, skip) -> {
                if (!active.getAsBoolean()) return;
                if (skip > 0) selection.accept(new TravelRouteCopy(data, skip));
                result.set("从首站出发，" + minutes + " 分钟内返回起点。仅试算，未保存。\n" + answer);
            }).start();
        } catch (RuntimeException malformed) {
            return failed;
        }
        return result.get() == null ? failed : result.get();
    }
}
