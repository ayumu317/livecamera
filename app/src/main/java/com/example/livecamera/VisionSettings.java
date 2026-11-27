package com.example.livecamera;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.List;

final class VisionSettings {
    static final String DEFAULT = "default";
    static final String ENABLED = "enabled";
    static final String DISABLED = "disabled";
    private static final String PROFILE = "vision_model_profile";
    private static final String PROFILE_LABEL = "vision_model_label";
    private static final String THINKING = "vision_thinking";

    private final SharedPreferences settings;

    VisionSettings(Context context) {
        settings = context.getApplicationContext().getSharedPreferences(
                TourManagementBackendConfig.PREFS_NAME, Context.MODE_PRIVATE);
    }

    String profile() {
        return settings.getString(PROFILE, DEFAULT);
    }

    String modelLabel() {
        return DEFAULT.equals(profile()) ? "跟随服务器" : settings.getString(PROFILE_LABEL, profile());
    }

    void setProfile(String id, String label) {
        settings.edit().putString(PROFILE, id).putString(PROFILE_LABEL, label).apply();
    }

    String thinking() {
        String value = settings.getString(THINKING, DEFAULT);
        return ENABLED.equals(value) || DISABLED.equals(value) ? value : DEFAULT;
    }

    void setThinking(String value) {
        settings.edit().putString(THINKING, value).apply();
    }

    void applyTo(JSONObject request) throws JSONException {
        String profile = profile();
        String thinking = thinking();
        if (!DEFAULT.equals(profile)) request.put("vision_profile", profile);
        if (!DEFAULT.equals(thinking)) request.put("vision_thinking", thinking);
    }

    static final class Catalog {
        String default_label;
        List<Option> items;
    }

    static final class Option {
        String id;
        String label;
        String description;
    }
}
