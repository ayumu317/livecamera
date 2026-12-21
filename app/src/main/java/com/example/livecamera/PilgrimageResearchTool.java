package com.example.livecamera;

import androidx.annotation.NonNull;
import com.google.gson.JsonObject;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Per-turn read-only tool. The model can only choose a place already present on this turn. */
final class PilgrimageResearchTool {
    static final String NAME = "search_pilgrimage_web";
    private static final Pattern LINK = Pattern.compile("\\[来源 · ([^\\]]+)]\\((https://[^\\s()]+)\\)");
    private final TourAgentApiClient client;
    private final String message, current, auth;
    private final TourAgentApiClient.StreamCallback callback;
    private int attempts;
    private final java.util.Set<String> links = new java.util.LinkedHashSet<>();

    PilgrimageResearchTool(TourAgentApiClient client, String message, String current, String auth,
                           TourAgentApiClient.StreamCallback callback) {
        this.client=client;
        this.message=message;
        this.current=current;
        this.auth=auth;
        this.callback=callback;
    }

    boolean allowed() {
        return !message.matches("(?s).*(不要联网|不用联网|别联网|离线|不要搜索|不用查).*");
    }

    static boolean accepts(String place, String message, String current) {
        if (!place.matches("[\\p{L}\\p{M}\\p{N} ()（）·・\\-]{2,64}")
                || place.matches(".*(地址|电话|丁目|私宅|住址|我家|手机号|[0-9０-９]{4}).*")) return false;
        return place.equalsIgnoreCase(current) || message.toLowerCase(Locale.ROOT).contains(place.toLowerCase(Locale.ROOT));
    }

    String execute(JsonObject args) {
        String place=TourAgentModels.optString(args,"place");
        String focus=TourAgentModels.optString(args,"focus");
        if (++attempts > 2 || !accepts(place,message,current) || !callback.researchActive()
                || !focus.matches("scenes|events|collaboration")) return "没有可核对的公共地标，或已达到本轮查询上限。";
        callback.onStage("正在检索并核对「"+place+"」的公开资料");
        CountDownLatch done=new CountDownLatch(1);
        AtomicReference<String> answer=new AtomicReference<>("");
        client.research(place,focus,auth,new TourAgentApiClient.ApiCallback<JsonObject>() {
            @Override public void onSuccess(@NonNull JsonObject result) {
                answer.set(TourAgentModels.optString(result,"reply"));
                done.countDown();
            }
            @Override public void onFailure(@NonNull Exception error) { done.countDown(); }
        });
        try {
            if (done.await(14,TimeUnit.SECONDS) && !answer.get().isEmpty() && callback.researchActive()) {
                Matcher m=LINK.matcher(answer.get());
                while(m.find() && links.size()<8)
                    if (m.group(1).equals(ResearchLinks.publisher(m.group(2)))) links.add(m.group());
                return answer.get();
            }
        } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
        return "本次联网查询未完成，请说明无法核实。";
    }

    String references() {
        return links.isEmpty() ? "" : "\n\n**查询来源**\n" + String.join("\n",links);
    }
}
