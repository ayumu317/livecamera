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

/** One read-only comparison. At most five previews and thirteen distinct field lookups. */
final class TravelRouteComparison {
    private final List<TourTravelAttractionResult> stops;
    private final String departure, deadline;
    private final BiConsumer<JsonObject, Consumer<JsonObject>> post;
    private final Consumer<String> reply;
    private String fieldError = "";
    private final Map<String, JsonObject> cache = new HashMap<>();
    private final List<Option> options = new ArrayList<>();

    TravelRouteComparison(List<TourTravelAttractionResult> stops, String departure, String deadline,
                          BiConsumer<JsonObject, Consumer<JsonObject>> post, Consumer<String> reply) {
        if (stops.size() < 3 || stops.size() > 5 || deadline.isEmpty()) throw new IllegalArgumentException();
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
        boolean missingElevation;

        Option(int skip, JsonObject response) {
            this.skip = skip;
            if (skip > 0) path.remove(skip);
            summary = describe(response, path);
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

    void start() {
        int skip = options.size();
        List<TourTravelAttractionResult> path = new ArrayList<>(stops);
        if (skip > 0) path.remove(skip);
        post.accept(route(path, departure, deadline), data -> {
            options.add(new Option(skip, data));
            if (options.size() < stops.size()) start();
            else compare();
        });
    }

    private void compare() {
        Option original = options.get(0);
        Option best = null;
        for (Option option : options) {
            if (option.skip != 0 && option.verified && (best == null || option.end < best.end)) best = option;
        }
        Option alternative = best;
        inspect(original, 0, () -> {
            String header = "步行往返试算 · 原计划未改动\n原路线\n" + original.details();
            if (alternative == null) {
                reply.accept(header + "\n\n逐站试算后，没有能同时核实开放时间和按时返回的单站取舍方案。");
                return;
            }
            inspect(alternative, 0, () -> {
                String delta = original.end == 0 ? "原路线耗时未知，无法计算节省时间。"
                        : "比原路线" + (alternative.end <= original.end ? "提前" : "晚")
                        + Math.abs(original.end - alternative.end) / 60000 + " 分钟返回（含停留和等待，取整）。";
                reply.accept(header + "\n\n备选 · 略过第" + (alternative.skip + 1) + "站「"
                        + stops.get(alternative.skip).getAttractionName() + "」\n"
                        + "保持站序，按能按时返回且开放信息已核实的方案中最早返回的一条展示。"
                        + delta + "\n" + alternative.details() + "\n天气与爬升供比较，未用于排序。");
            });
        });
    }

    // Inspect each arrival and each directed leg, including the walk back to the start.
    private void inspect(Option option, int step, Runnable done) {
        int n = option.path.size();
        if (option.end == 0 || step == 2 * n - 1) {
            done.run();
            return;
        }
        if (!fieldError.isEmpty()) {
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
                option.weather.append("\n").append(option.path.get(i + 1).getAttractionName())
                        .append(" 到达时 · ").append(forecast(data));
            } else if (data.has("unknown") || str(data, "ascent").isEmpty() || data.get("ascent").getAsInt() < 0) {
                option.missingElevation = true;
            } else option.ascent += data.get("ascent").getAsInt();
            inspect(option, step + 1, done);
        };
        if (cache.containsKey(key)) receive.accept(cache.get(key));
        else post.accept(req, receive);
    }
}
