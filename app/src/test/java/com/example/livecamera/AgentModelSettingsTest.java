package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import android.content.SharedPreferences;

import androidx.annotation.Nullable;

import org.junit.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Pure JVM unit tests for {@link AgentModelSettings} reasoning effort defaults, label/accent mappings,
 * and settings persistence/reset behavior.
 */
public class AgentModelSettingsTest {

    @Test
    public void channelSwitch_sameModelIdKeepsProfileOrderAndRoutesToSelectedEndpoint() {
        InMemorySharedPreferences prefs = new InMemorySharedPreferences();
        prefs.edit().putBoolean("agent_legacy_opencode_migrated", true).apply();
        AgentModelSettings settings = new AgentModelSettings(prefs);
        String go = "https://opencode.ai/zen/go/v1";
        String ds = "https://api.deepseek.com";
        settings.upsertCustomProfile(new AgentModelSettings.CustomModelProfile(
                "go", "Flash", go, "shared", null, "test-go", true));
        settings.upsertCustomProfile(new AgentModelSettings.CustomModelProfile(
                "ds", "Manual", ds, "manual", null, "test-ds", true));
        settings.selectCustomProfile("go");
        settings.saveDiscoveredChannelModels(ds, java.util.Arrays.asList("shared", "pro"));
        java.util.List<AgentModelSettings.CustomModelProfile> profiles = settings.getCustomProfiles();
        assertEquals(2, profiles.size());
        assertEquals("OpenCode", profiles.get(0).channelName());
        assertEquals("DeepSeek", profiles.get(1).channelName());
        assertEquals("manual", settings.modelsForProfile(profiles.get(1)).get(0).id);
        assertEquals(go, settings.resolveActiveEndpoint().baseUrl);

        settings.switchCustomProfileModel("ds", "shared", "Flash");
        AgentModelSettings reloaded = new AgentModelSettings(prefs);
        profiles = reloaded.getCustomProfiles();
        assertEquals(2, profiles.size());
        assertEquals("go", profiles.get(0).id);
        assertEquals("ds", reloaded.resolveCustomProfile(profiles).id);
        assertEquals(ds, reloaded.resolveActiveEndpoint().baseUrl);
        assertEquals("test-ds", reloaded.resolveActiveEndpoint().credential);
        java.util.List<AgentModelSettings.ModelOption> options = reloaded.modelsForProfile(profiles.get(1));
        assertEquals(2, options.size());
        assertEquals("shared", options.get(0).id);
        assertEquals("pro", options.get(1).id);
        reloaded.selectCustomProfile("go");
        assertEquals("test-go", reloaded.resolveActiveEndpoint().credential);
    }

    @Test
    public void defaultEffort_mapsToBalancedMiddleStop() {
        assertEquals("low", AgentModelSettings.DEFAULT_EFFORT);
        assertEquals(2, AgentModelSettings.DEFAULT_EFFORT_INDEX);
        assertEquals(2, AgentModelSettings.effortIndexForValue(AgentModelSettings.DEFAULT_EFFORT));
        assertEquals("中", AgentModelSettings.effortLabelForIndex(AgentModelSettings.DEFAULT_EFFORT_INDEX));
        assertTrue(AgentModelSettings.EFFORT_DESCRIPTIONS[AgentModelSettings.DEFAULT_EFFORT_INDEX].contains("均衡思考"));
    }

    @Test
    public void effortArraysAndStaticMappings_areConsistentAndClamped() {
        int count = AgentModelSettings.EFFORT_VALUES.length;
        assertEquals(6, count);
        assertEquals(count, AgentModelSettings.EFFORT_LABELS.length);
        assertEquals(count, AgentModelSettings.EFFORT_DESCRIPTIONS.length);
        assertEquals(count, AgentModelSettings.EFFORT_ACCENT_COLORS.length);
        assertEquals(count, AgentModelSettings.EFFORT_ACCENT_COLORS_DARK.length);

        assertEquals("轻度", AgentModelSettings.effortLabelForIndex(-10));
        assertEquals("Ultra", AgentModelSettings.effortLabelForIndex(99));
        for (int i = 0; i < count; i++) {
            assertEquals(i, AgentModelSettings.effortIndexForValue(AgentModelSettings.EFFORT_VALUES[i]));
            assertEquals(AgentModelSettings.EFFORT_LABELS[i], AgentModelSettings.effortLabelForIndex(i));
            assertEquals(AgentModelSettings.EFFORT_ACCENT_COLORS[i], AgentModelSettings.effortAccentColorForIndex(i));
            assertEquals(AgentModelSettings.EFFORT_ACCENT_COLORS[i], AgentModelSettings.effortAccentColorForIndex(i, false));
            assertEquals(AgentModelSettings.EFFORT_ACCENT_COLORS_DARK[i], AgentModelSettings.effortAccentColorForIndex(i, true));
            assertNotEquals(
                    AgentModelSettings.effortAccentColorForIndex(i, false),
                    AgentModelSettings.effortAccentColorForIndex(i, true)
            );
        }

        // Clamping on accent colors for out-of-range indices
        assertEquals(AgentModelSettings.EFFORT_ACCENT_COLORS[0], AgentModelSettings.effortAccentColorForIndex(-1, false));
        assertEquals(AgentModelSettings.EFFORT_ACCENT_COLORS[count - 1], AgentModelSettings.effortAccentColorForIndex(count + 5, false));
        assertEquals(AgentModelSettings.EFFORT_ACCENT_COLORS_DARK[0], AgentModelSettings.effortAccentColorForIndex(-1, true));
        assertEquals(AgentModelSettings.EFFORT_ACCENT_COLORS_DARK[count - 1], AgentModelSettings.effortAccentColorForIndex(count + 5, true));

        // Unknown/null effort values fall back to balanced index 2 ("中")
        assertEquals(2, AgentModelSettings.effortIndexForValue(null));
        assertEquals(2, AgentModelSettings.effortIndexForValue("unknown_level"));
    }

    @Test
    public void freshSettings_defaultsToBalancedAndResetReturnsToBalanced() {
        InMemorySharedPreferences prefs = new InMemorySharedPreferences();
        AgentModelSettings settings = new AgentModelSettings(prefs);

        assertEquals("low", settings.getReasoningEffort());
        assertEquals(2, settings.getReasoningEffortIndex());
        assertEquals("中", settings.getReasoningEffortLabel());
        assertFalse(settings.isUltraFastEnabled());

        settings.setReasoningEffortByIndex(5);
        settings.setUltraFastEnabled(true);
        assertEquals("xhigh", settings.getReasoningEffort());
        assertEquals(5, settings.getReasoningEffortIndex());
        assertEquals("Ultra", settings.getReasoningEffortLabel());
        assertTrue(settings.isUltraFastEnabled());

        settings.resetReasoningEffort();
        assertEquals("low", settings.getReasoningEffort());
        assertEquals(2, settings.getReasoningEffortIndex());
        assertEquals("中", settings.getReasoningEffortLabel());
        assertFalse(settings.isUltraFastEnabled());
    }

    @Test
    public void existingSavedMediumSelection_isPreservedUnchanged() {
        InMemorySharedPreferences prefs = new InMemorySharedPreferences();
        prefs.edit().putString("agent_reasoning_effort", "medium").commit();

        AgentModelSettings settings = new AgentModelSettings(prefs);
        assertEquals("medium", settings.getReasoningEffort());
        assertEquals(3, settings.getReasoningEffortIndex());
        assertEquals("高", settings.getReasoningEffortLabel());
    }

    @Test
    public void numericAndBooleanSettings_persistAndClampCleanly() {
        InMemorySharedPreferences prefs = new InMemorySharedPreferences();
        AgentModelSettings settings = new AgentModelSettings(prefs);

        settings.setContextWindowTokens(1_000_000);
        assertEquals(1_000_000, settings.getContextWindowTokens());
        assertEquals("1M", settings.getContextWindowDisplayLabel());

        settings.setContextWindowTokens(1_000);
        assertEquals(AgentModelSettings.MIN_CONTEXT_WINDOW_TOKENS, settings.getContextWindowTokens());

        settings.setAutoCompactThresholdPercent(99);
        assertEquals(95, settings.getAutoCompactThresholdPercent());
        settings.setAutoCompactThresholdPercent(10);
        assertEquals(50, settings.getAutoCompactThresholdPercent());

        settings.setShowReasoningChainEnabled(false);
        settings.setAutoCompactEnabled(false);
        settings.setAppTakeoverEnabled(false);
        settings.setAdvancedDirectModelEnabled(true);

        AgentModelSettings reloaded = new AgentModelSettings(prefs);
        assertFalse(reloaded.isShowReasoningChainEnabled());
        assertFalse(reloaded.isAutoCompactEnabled());
        assertFalse(reloaded.isAppTakeoverEnabled());
        assertTrue(reloaded.isAdvancedDirectModelEnabled());
    }

    private static final class InMemorySharedPreferences implements SharedPreferences {
        private final Map<String, Object> data = new HashMap<>();

        @Override
        public Map<String, ?> getAll() {
            return new HashMap<>(data);
        }

        @Nullable
        @Override
        public String getString(String key, @Nullable String defValue) {
            Object val = data.get(key);
            return val instanceof String ? (String) val : defValue;
        }

        @Nullable
        @Override
        @SuppressWarnings("unchecked")
        public Set<String> getStringSet(String key, @Nullable Set<String> defValues) {
            Object val = data.get(key);
            return val instanceof Set ? new HashSet<>((Set<String>) val) : defValues;
        }

        @Override
        public int getInt(String key, int defValue) {
            Object val = data.get(key);
            return val instanceof Integer ? (Integer) val : defValue;
        }

        @Override
        public long getLong(String key, long defValue) {
            Object val = data.get(key);
            return val instanceof Long ? (Long) val : defValue;
        }

        @Override
        public float getFloat(String key, float defValue) {
            Object val = data.get(key);
            return val instanceof Float ? (Float) val : defValue;
        }

        @Override
        public boolean getBoolean(String key, boolean defValue) {
            Object val = data.get(key);
            return val instanceof Boolean ? (Boolean) val : defValue;
        }

        @Override
        public boolean contains(String key) {
            return data.containsKey(key);
        }

        @Override
        public Editor edit() {
            return new InMemoryEditor();
        }

        @Override
        public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        }

        @Override
        public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener listener) {
        }

        private final class InMemoryEditor implements Editor {
            private final Map<String, Object> staged = new HashMap<>();
            private final Set<String> removals = new HashSet<>();
            private boolean clearAll = false;

            @Override
            public Editor putString(String key, @Nullable String value) {
                if (value == null) {
                    return remove(key);
                }
                removals.remove(key);
                staged.put(key, value);
                return this;
            }

            @Override
            public Editor putStringSet(String key, @Nullable Set<String> values) {
                if (values == null) {
                    return remove(key);
                }
                removals.remove(key);
                staged.put(key, new HashSet<>(values));
                return this;
            }

            @Override
            public Editor putInt(String key, int value) {
                removals.remove(key);
                staged.put(key, value);
                return this;
            }

            @Override
            public Editor putLong(String key, long value) {
                removals.remove(key);
                staged.put(key, value);
                return this;
            }

            @Override
            public Editor putFloat(String key, float value) {
                removals.remove(key);
                staged.put(key, value);
                return this;
            }

            @Override
            public Editor putBoolean(String key, boolean value) {
                removals.remove(key);
                staged.put(key, value);
                return this;
            }

            @Override
            public Editor remove(String key) {
                staged.remove(key);
                removals.add(key);
                return this;
            }

            @Override
            public Editor clear() {
                clearAll = true;
                staged.clear();
                removals.clear();
                return this;
            }

            @Override
            public boolean commit() {
                if (clearAll) {
                    data.clear();
                }
                for (String key : removals) {
                    data.remove(key);
                }
                data.putAll(staged);
                return true;
            }

            @Override
            public void apply() {
                commit();
            }
        }
    }
}
