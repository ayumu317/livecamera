package com.example.livecamera;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import static com.example.livecamera.TravelFieldQuery.*;

/** One read-only comparison. At most five previews and fifteen distinct field lookups. */
final class TravelRouteComparison {
    private final List<TourTravelAttractionResult> stops;
    private final String departure, deadline;
    private final BiConsumer<JsonObject, Consumer<JsonObject>> post;
    private final BiConsumer<String, Integer> reply;
    private final boolean hillsFirst, timeFirst;
    private String fieldError = "";
    private final Map<String, JsonObject> cache = new HashMap<>();
    private final List<Option> options = new ArrayList<>();

    TravelRouteComparison(List<TourTravelAttractionResult> stops, String departure, String deadline, String prompt,
                          BiConsumer<JsonObject, Consumer<JsonObject>> post, BiConsumer<String, Integer> reply) {
        if (stops.size() < 3 || stops.size() > 5 || deadline.isEmpty()) throw new IllegalArgumentException();
        String intent = TravelPlanCommand.masked(prompt);
        hillsFirst = intent.matches(".*(少爬|少上坡|避开上坡|平缓|爬升优先|坡度优先).*");
        timeFirst = intent.matches(".*(最早返回|尽早返回|最快返回|时间优先|赶时间).*");
        this.stops = stops;
        this.departure = departure;
        this.deadline = deadline;
        this.post = post;
        this.reply = reply;
    }

    private static long instant(String iso) {
        for (String pattern : new String[]{"yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", "yyyy-MM-dd'T'HH:mm:ss'Z'"}) {
            SimpleDateFormat parser = new SimpleDateFormat(pattern, Locale.US);
            parser.setTimeZone(TimeZone.getTimeZone("UTC"));
            parser.setLenient(false);
            ParsePosition position = new ParsePosition(0);
            Date value = parser.parse(iso, position);
            if (value != null && position.getIndex() == iso.length()) return value.getTime();
        }
        throw new IllegalArgumentException();
    }

    private final class Option {
        final int skip;
        final List<TourTravelAttractionResult> path = new ArrayList<>(stops);
        final JsonArray items;
        final String summary;
        final long end;
        final boolean verified;
        final StringBuilder weather = new StringBuilder();
        int ascent;
        double peakRain;
        boolean missingRain;
        boolean missingElevation;

        Option(int skip, JsonObject response) {
            this.skip = skip;
            if (skip > 0) path.remove(skip);
            summary = describe(response, path).replace("返回起点", "返回" + finishName);
            JsonObject trip = response.getAsJsonObject("current");
            items = trip.getAsJsonArray("items");
            boolean complete = !str(trip, "end").isEmpty() && trip.has("back")
                    && trip.get("back").isJsonObject() && !str(trip, "walk_minutes").isEmpty();
            boolean safe = "scheduled".equals(str(trip, "status"));
            for (int i = 0; i < items.size(); i++) {
                JsonObject item = items.get(i).getAsJsonObject();
                complete &= !str(item, "arrival_utc").isEmpty() && item.has("leg") && item.get("leg").isJsonObject();
                safe &= item.has("risk") && item.get("risk").isJsonPrimitive() && str(item, "risk").isEmpty()
                        && !str(item, "hours").isEmpty();
            }
            end = complete ? instant(str(trip, "end")) : 0;
            verified = safe && end > 0 && end <= instant(deadline);
        }

        String details() {
            String time = end == 0 ? "返程时间未知" : "预计返回 "
                    + new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date(end)) + "（手机时区）";
            return time + (verified ? " · 时间与开放信息可行" : " · 存在风险或信息待核实")
                    + "\n" + summary + (end == 0 ? "" : "\n往返累计爬升"
                    + (missingElevation ? "待核实" : "约 " + ascent + " 米") + weather);
        }
    }

    private JsonObject finish;
    private String finishName = "起点";

    TravelRouteComparison returnTo(JsonObject point, String label) {
        finish = point;
        finishName = label;
        return this;
    }

    void start() {
        int skip = options.size();
        List<TourTravelAttractionResult> path = new ArrayList<>(stops);
        if (skip > 0) path.remove(skip);
        JsonObject request = route(path, departure, deadline);
        if (finish != null) request.add("return_to", finish);
        post.accept(request, data -> {
            options.add(new Option(skip, data));
            if (options.size() < stops.size()) start();
            else compare();
        });
    }

    private void compare() {
        Option original = options.get(0);
        List<Option> eligible = new ArrayList<>();
        for (Option option : options) {
            if (option.skip != 0 && option.verified) eligible.add(option);
        }
        eligible.sort((a, b) -> Long.compare(a.end, b.end));
        int limit = timeFirst ? 1 : stops.size() == 5 ? 2 : 3;
        List<Option> shortlist = eligible.subList(0, Math.min(limit, eligible.size()));
        inspectCandidates(shortlist, 0, () -> inspect(original, 0, () ->
                present(original, shortlist, eligible.size())));
    }

    private void inspectCandidates(List<Option> list, int i, Runnable done) {
        if (i == list.size()) done.run();
        else inspect(list.get(i), 0, () -> inspectCandidates(list, i + 1, done));
    }

    private void present(Option original, List<Option> list, int total) {
        String header = "步行往返试算 · 原计划未改动\n";
        if (list.isEmpty()) {
            reply.accept(header + "没有能同时核实开放时间和按时返回的单站取舍方案。\n原路线\n" + original.details(), 0);
            return;
        }
        Option fastest = list.get(0);
        boolean rain = true, climb = true;
        for (Option item : list) {
            rain &= !item.missingRain;
            climb &= !item.missingElevation;
        }
        Option best = fastest;
        for (Option item : list) {
            int wet = rain ? Double.compare(item.peakRain, best.peakRain) : 0;
            int up = climb ? Integer.compare(item.ascent, best.ascent) : 0;
            int first = hillsFirst ? up : wet;
            int second = hillsFirst ? wet : up;
            if (first < 0 || (first == 0 && second < 0)) best = item;
        }
        String reason = "可按时返回且开放已核实的备选共 " + total + " 条。";
        if (timeFirst) reason += "按要求优先最早返回。";
        else if (list.size() > 1) {
            String wet = rain ? "到站最高降水概率、" : "";
            String up = climb ? "往返爬升、" : "";
            reason += "在最早返回的 " + list.size() + " 条中依次比较"
                    + (hillsFirst ? up + wet : wet + up) + "返回时间。";
            if (!rain) reason += "降水数据不全，未参与排序。";
            if (!climb) reason += "爬升数据不全，未参与排序。";
            if (rain) reason += "到站预报不代表沿途全程。";
            if (best != fastest) {
                reason += "\n比最快备选晚约 " + Math.round((best.end - fastest.end) / 60000d) + " 分钟返回";
                if (rain) reason += "，最高降水概率 " + fastest.peakRain + "% → " + best.peakRain + "%";
                if (climb) reason += "，爬升 " + fastest.ascent + " → " + best.ascent + " 米";
                reason += "。";
            }
        }
        String delta = original.end == 0 ? "原路线耗时未知，无法计算节省时间。"
                : "比原路线" + (best.end <= original.end ? "提前" : "晚")
                + Math.abs(original.end - best.end) / 60000 + " 分钟返回（含停留和等待，取整）。";
        reply.accept(header + "备选 · 略过第" + (best.skip + 1) + "站「"
                + stops.get(best.skip).getAttractionName() + "」\n" + delta + "\n" + reason
                + "\n" + best.details() + "\n\n原路线\n" + original.details(), best.skip);
    }

    // Inspect each arrival and each directed leg, including the walk back to the start.
    private void inspect(Option option, int step, Runnable done) {
        int n = option.path.size();
        if (option.end == 0 || step == 2 * n - 1) {
            done.run();
            return;
        }
        if (!fieldError.isEmpty()) {
            option.missingRain = true;
            option.missingElevation = true;
            option.weather.append("\n").append(fieldError).append("，未完成的天气与爬升数据待核实。");
            done.run();
            return;
        }
        int i = step / 2;
        boolean weather = step % 2 == 1;
        JsonObject req;
        if (weather) {
            req = new JsonObject();
            req.addProperty("tool", "weather");
            req.add("stop", point(option.path.get(i + 1)));
            req.addProperty("arrival_utc", str(option.items.get(i).getAsJsonObject(), "arrival_utc"));
        } else {
            req = route(Arrays.asList(option.path.get(i), option.path.get((i + 1) % n)), "", "");
            if (finish != null && i == n - 1) req.getAsJsonArray("stops").set(0, finish);
            req.remove("depart_at");
            req.addProperty("tool", "climb");
            req.addProperty("leg", 0);
        }
        String key = req.toString();
        Consumer<JsonObject> receive = data -> {
            if (data == null || data.has("field_error")) {
                fieldError = data == null ? "现场数据缺失" : str(data, "field_error");
                if (fieldError.isEmpty()) fieldError = "现场数据缺失";
                inspect(option, step, done);
                return;
            }
            cache.put(key, data);
            if (weather) {
                double probability;
                try {
                    probability = Double.parseDouble(str(data, "rain"));
                } catch (NumberFormatException invalid) {
                    probability = Double.NaN;
                }
                if (data.has("unknown") || !(probability >= 0 && probability <= 100)) {
                    option.missingRain = true;
                    data = data.deepCopy();
                    data.remove("rain");
                } else option.peakRain = Math.max(option.peakRain, probability);
                option.weather.append("\n").append(option.path.get(i + 1).getAttractionName())
                        .append(" 到达时 · ").append(forecast(data));
            } else if (data.has("unknown") || str(data, "ascent").isEmpty() || data.get("ascent").getAsInt() < 0) {
                option.missingElevation = true;
            } else option.ascent += data.get("ascent").getAsInt();
            inspect(option, step + 1, done);
        };
        if (cache.containsKey(key)) receive.accept(cache.get(key));
        else if (cache.size() >= 15) {
            fieldError = "本次查询已达预算";
            inspect(option, step, done);
        } else post.accept(req, receive);
    }
}
