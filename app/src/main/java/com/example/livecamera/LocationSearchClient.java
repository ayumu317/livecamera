package com.example.livecamera;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

import okhttp3.Call;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

public class LocationSearchClient {

    private static final String SEARCH_PATH = "api/app/location/search";

    private final OkHttpClient okHttpClient;
    @Nullable
    private final SitesApiSupport sitesApiSupport;
    @Nullable
    private volatile String lastUsageEventId;

    public interface Callback {
        void onSuccess(@NonNull LocationResult locationResult);

        void onNotFound();

        void onFailure(@NonNull Exception exception);
    }

    public static final class LocationResult {
        private final String name;
        private final String address;
        private final Double longitude;
        private final Double latitude;
        private String coordinateType = "UNKNOWN";
        private String attribution = "";
        private String googlePlaceId = "";
        private String placeKind = "";
        public String getPlaceKind() { return placeKind; }
        private final List<LocationResult> candidates = new ArrayList<>();

        public LocationResult(
                @Nullable String name,
                @Nullable String address,
                @Nullable Double longitude,
                @Nullable Double latitude
        ) {
            this.name = name != null ? name.trim() : "";
            this.address = address != null ? address.trim() : "";
            this.longitude = longitude;
            this.latitude = latitude;
        }

        @NonNull
        public String getName() {
            return name;
        }

        @NonNull
        public String getAddress() {
            return address;
        }

        @Nullable
        public Double getLongitude() {
            return longitude;
        }

        @Nullable
        public Double getLatitude() {
            return latitude;
        }

        public boolean hasCoordinates() {
            return latitude != null && longitude != null && Double.isFinite(latitude)
                    && Double.isFinite(longitude) && Math.abs(latitude) <= 90
                    && Math.abs(longitude) <= 180;
        }

        public boolean hasNavigableCoordinates() { return hasCoordinates() && "WGS84".equals(coordinateType); }
        public String getCoordinateType() { return coordinateType; }
        public String getAttribution() { return attribution; }
        public String getGooglePlaceId() { return googlePlaceId; }
        public List<LocationResult> getCandidates() { return new ArrayList<>(candidates); }
    }

    /**
     * Kept for unit-test/source compatibility. Network calls require the Context constructor.
     */
    public LocationSearchClient() {
        this((SitesApiSupport) null);
    }

    public LocationSearchClient(@NonNull Context context) {
        this(new SitesApiSupport(context), SitesHttpClientFactory.create(context, false));
    }

    LocationSearchClient(@Nullable SitesApiSupport sitesApiSupport) {
        this(sitesApiSupport, SitesHttpClientFactory.create(null, false));
    }

    private LocationSearchClient(@Nullable SitesApiSupport sitesApiSupport, @NonNull OkHttpClient client) {
        this.sitesApiSupport = sitesApiSupport;
        okHttpClient = client;
    }

    @Nullable
    public String getLastUsageEventId() {
        return lastUsageEventId;
    }

    public void search(
            @Nullable String keyword,
            boolean isDomestic,
            @Nullable Callback callback
    ) {
        lastUsageEventId = null;
        if (callback == null) {
            return;
        }
        if (isBlank(keyword)) {
            callback.onFailure(new IllegalArgumentException("地点关键词为空，无法调用定位网关"));
            return;
        }
        if (sitesApiSupport == null) {
            callback.onFailure(new IllegalStateException(
                    "LocationSearchClient 需要 Context 才能访问 Sites 地点网关"
            ));
            return;
        }

        final HttpUrl requestUrl;
        try {
            requestUrl = sitesApiSupport.addIdentity(
                            sitesApiSupport.newUrlBuilder(SEARCH_PATH)
                    )
                    .addQueryParameter("keyword", keyword.trim())
                    .addQueryParameter("isDomestic", String.valueOf(isDomestic))
                    .addQueryParameter("locationVersion", "2")
                    .addQueryParameter("googlePlaceId", "1")
                    .build();
        } catch (Exception exception) {
            callback.onFailure(exception);
            return;
        }

        Request request = sitesApiSupport.newRequestBuilder(requestUrl)
                .get()
                .build();
        okHttpClient.newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull Call call, @NonNull IOException exception) {
                callback.onFailure(new IOException("定位网关请求失败，请检查网络后重试", exception));
            }

            @Override
            public void onResponse(@NonNull Call call, @NonNull Response response) throws IOException {
                try (ResponseBody responseBody = response.body()) {
                    String responseText = responseBody != null ? responseBody.string() : "";
                    if (response.code() == 404) {
                        callback.onNotFound();
                        return;
                    }
                    if (!response.isSuccessful()) {
                        callback.onFailure(
                                SitesApiSupport.httpError(response.code(), responseText)
                        );
                        return;
                    }
                    try {
                        GatewayLocationResult result = parseGatewayResult(responseText);
                        lastUsageEventId = result.usageEventId;
                        callback.onSuccess(result.locationResult);
                    } catch (Exception exception) {
                        callback.onFailure(exception);
                    }
                }
            }
        });
    }

    @NonNull
    static GatewayLocationResult parseGatewayResult(@Nullable String responseText)
            throws IOException {
        JsonElement data = SitesApiSupport.unwrapDataElement(responseText);
        if (data == null || !data.isJsonObject()) {
            throw new IOException("定位网关响应格式错误");
        }
        JsonObject object = data.getAsJsonObject();
        LocationResult locationResult = new LocationResult(
                getString(object, "name"),
                getString(object, "address"),
                getDouble(object, "longitude"),
                getDouble(object, "latitude")
        );
        locationResult.coordinateType = getString(object, "coordinate_type");
        locationResult.attribution = getString(object, "attribution");
        if (object.has("candidates") && object.get("candidates").isJsonArray()) {
            for (JsonElement item : object.getAsJsonArray("candidates")) {
                if (!item.isJsonObject()) continue;
                JsonObject candidate = item.getAsJsonObject();
                boolean google = "google_places".equals(getString(object, "source"))
                        && "google_places".equals(getString(candidate, "source"));
                LocationResult option = new LocationResult(getString(candidate, "name"),
                        getString(candidate, "address"), google ? null : getDouble(candidate, "longitude"),
                        google ? null : getDouble(candidate, "latitude"));
                if (google) {
                    String id = getString(candidate, "place_id");
                    if (!id.matches("[A-Za-z0-9_-]{1,255}")) continue;
                    option.googlePlaceId = id;
                    option.placeKind = getString(candidate,"place_kind");
                } else {
                    option.coordinateType = getString(candidate, "coordinate_type");
                }
                option.attribution = getString(candidate, "attribution");
                if ((google || option.hasNavigableCoordinates()) && !isBlank(option.name)) {
                    locationResult.candidates.add(option);
                }
                if (locationResult.candidates.size() >= 5) break;
            }
        }
        if (isBlank(locationResult.getName()) && !locationResult.hasCoordinates()) {
            throw new IOException("定位网关未返回有效地点");
        }
        return new GatewayLocationResult(
                locationResult,
                extractUsageEventId(object)
        );
    }

    @Nullable
    private static String extractUsageEventId(@NonNull JsonObject object) {
        String direct = getString(object, "usage_event_id");
        if (!isBlank(direct)) {
            return direct;
        }
        if (!object.has("usage") || !object.get("usage").isJsonObject()) {
            return null;
        }
        String nested = getString(object.getAsJsonObject("usage"), "usage_event_id");
        return isBlank(nested) ? null : nested;
    }

    @NonNull
    private static String getString(@NonNull JsonObject jsonObject, @NonNull String key) {
        if (!jsonObject.has(key) || jsonObject.get(key).isJsonNull()) {
            return "";
        }
        try {
            return jsonObject.get(key).getAsString();
        } catch (Exception ignored) {
            return "";
        }
    }

    @Nullable
    private static Double getDouble(@NonNull JsonObject jsonObject, @NonNull String key) {
        if (!jsonObject.has(key) || jsonObject.get(key).isJsonNull()) {
            return null;
        }
        try {
            return jsonObject.get(key).getAsDouble();
        } catch (Exception ignored) {
            return null;
        }
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    static final class GatewayLocationResult {
        final LocationResult locationResult;
        @Nullable
        final String usageEventId;

        GatewayLocationResult(
                @NonNull LocationResult locationResult,
                @Nullable String usageEventId
        ) {
            this.locationResult = locationResult;
            this.usageEventId = usageEventId;
        }
    }
}
