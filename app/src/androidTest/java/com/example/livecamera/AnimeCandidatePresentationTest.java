package com.example.livecamera;

import android.view.View;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.RadioButton;
import android.widget.TextView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

/** Offline fixture; verifies grouping and name selection without sending recognition requests. */
@RunWith(AndroidJUnit4.class)
public class AnimeCandidatePresentationTest {
    @Test public void automaticAnimeRouteKeepsLocationWhenTheWorkListIsEmpty() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                try {
                    Field client = MainActivity.class.getDeclaredField("tourInfoApiClient");
                    client.setAccessible(true);
                    Object savedClient = client.get(activity);
                    client.set(activity, null);
                    try {
                        activity.findViewById(R.id.btnModeAuto).performClick();
                        Method generation = MainActivity.class.getDeclaredMethod("beginNewSearchGeneration");
                        generation.setAccessible(true);
                        Class<?> modeClass = Class.forName("com.example.livecamera.MainActivity$IdentifyMode");
                        Method handle = MainActivity.class.getDeclaredMethod(
                                "handleDoubaoSuccess", String.class, int.class, modeClass, String.class);
                        handle.setAccessible(true);
                        Object auto = java.util.Arrays.stream(modeClass.getEnumConstants())
                                .filter(mode -> "AUTO".equals(((Enum<?>) mode).name())).findFirst().get();

                        com.google.gson.JsonObject result = new com.google.gson.JsonObject();
                        result.addProperty("is_domestic", false);
                        result.addProperty("location_name", "镰仓高校前站");
                        result.addProperty("description", "画面有铁路道口和站牌。");
                        result.addProperty("reason", "境外地点，不符合国内旅行的判定条件。");
                        com.google.gson.JsonArray works = new com.google.gson.JsonArray();
                        works.add("灌篮高手");
                        result.add("anime_names", works);
                        handle.invoke(activity, result.toString(), generation.invoke(activity), auto, null);
                        LinearLayout candidates = activity.findViewById(R.id.layoutAnimeCandidateList);
                        assertEquals(2, candidates.getChildCount());
                        assertEquals("自动判断 · 动漫巡礼", text(activity, R.id.chipConfidence));
                        assertFalse(text(activity, R.id.tv_desc).contains("国内旅行"));

                        result.addProperty("location_name", "大阪城音乐厅");
                        result.addProperty("description", "招牌上写有 OSAKA-JO HALL。");
                        com.google.gson.JsonArray placeholders = new com.google.gson.JsonArray();
                        placeholders.add("候选作品一的完整名称");
                        placeholders.add("候选作品二的完整名称");
                        result.add("anime_names", placeholders);
                        handle.invoke(activity, result.toString(), generation.invoke(activity), auto, null);
                        assertEquals(View.VISIBLE, activity.findViewById(R.id.layoutOverseasContent).getVisibility());
                        assertEquals(View.GONE, activity.findViewById(R.id.layoutDomesticContent).getVisibility());
                        assertEquals(View.VISIBLE, activity.findViewById(R.id.layoutAnimeRematch).getVisibility());
                        assertEquals("自动判断 · 动漫巡礼", text(activity, R.id.chipConfidence));
                        assertEquals("作品待确认", text(activity, R.id.chipResultState));
                        assertTrue(text(activity, R.id.tvLocationName).contains("大阪城音乐厅"));
                        assertTrue(text(activity, R.id.tv_result).contains("已进入动漫巡礼"));
                        assertFalse(text(activity, R.id.tv_result).contains("切换自动判断"));
                        assertTrue(text(activity, R.id.tv_desc).contains("OSAKA-JO HALL"));
                        assertFalse(text(activity, R.id.tv_desc).contains("国内旅行"));
                        assertEquals(0, candidates.getChildCount());

                        works = new com.google.gson.JsonArray();
                        works.add("lovelive");
                        works.add("候选作品一的完整名称");
                        works.add("LoveLive! Superstar!!");
                        works.add("候选作品二的完整名称");
                        result.add("anime_names", works);
                        result.addProperty("personal_correction_work", "lovelive");
                        handle.invoke(activity, result.toString(), generation.invoke(activity), auto, "test-photo");
                        assertEquals(3, candidates.getChildCount());
                        assertEquals("作品候选", ((TextView) candidates.getChildAt(0)).getText().toString());
                        LinearLayout personalCard = (LinearLayout) ((android.view.ViewGroup) candidates.getChildAt(1)).getChildAt(0);
                        assertEquals("lovelive", ((TextView) personalCard.getChildAt(0)).getText().toString());
                        assertEquals("来自你对这张照片的纠正", ((TextView) personalCard.getChildAt(1)).getText().toString());

                        result.remove("personal_correction_work");
                        result.addProperty("location_name", "镰仓高校前站");
                        result.add("anime_names", new com.google.gson.JsonArray());
                        com.google.gson.JsonArray sourced = com.google.gson.JsonParser.parseString(
                                "[{\"name_cn\":\"灌篮高手\",\"bangumi_subject_id\":1608},"
                                        + "{\"name_cn\":\"青春猪头少年不会梦到兔女郎学姐\",\"bangumi_subject_id\":240038},"
                                        + "{\"name_cn\":\"Love Live! 第二季\",\"bangumi_subject_id\":75989,"
                                        + "\"landmark_relation\":\"scene\",\"landmark_episode\":1,\"landmark_scene\":\"神田神社境内\"},"
                                        + "{\"name_cn\":\"刀剑神域\",\"bangumi_subject_id\":23686,"
                                        + "\"landmark_relation\":\"collaboration\"}]"
                        ).getAsJsonArray();
                        result.add("anime_candidates", sourced);
                        handle.invoke(activity, result.toString(), generation.invoke(activity), auto, null);
                        assertEquals(5, candidates.getChildCount());
                        assertEquals("作品候选", ((TextView) candidates.getChildAt(0)).getText().toString());
                        LinearLayout sourcedCard = (LinearLayout) ((android.view.ViewGroup) candidates.getChildAt(1)).getChildAt(0);
                        assertEquals("地标关联 · Bangumi 已校验", ((TextView) sourcedCard.getChildAt(1)).getText().toString());
                        LinearLayout sceneCard = (LinearLayout) ((android.view.ViewGroup) candidates.getChildAt(3)).getChildAt(0);
                        assertEquals("取景 · 第 1 集 · 神田神社境内", ((TextView) sceneCard.getChildAt(1)).getText().toString());
                        LinearLayout collabCard = (LinearLayout) ((android.view.ViewGroup) candidates.getChildAt(4)).getChildAt(0);
                        assertEquals("官方联名或展览", ((TextView) collabCard.getChildAt(1)).getText().toString());
                    } finally {
                        client.set(activity, savedClient);
                    }
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
        }
    }

    private static String text(MainActivity activity, int id) {
        return ((TextView) activity.findViewById(id)).getText().toString();
    }

    @Test public void arbitraryStructuredWorksKeepLanguagesAcrossRouteAndRematchCopies() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> {
                try {
                    com.google.gson.JsonObject data = new com.google.gson.JsonObject();
                    com.google.gson.JsonArray groups = new com.google.gson.JsonArray();
                    for (String[] names : new String[][] {{"测试作品甲", "テスト作品甲"}, {"测试作品甲 第二季", "テスト作品甲 第2期"}}) {
                        com.google.gson.JsonObject work = new com.google.gson.JsonObject();
                        work.addProperty("name_cn", names[0]); work.addProperty("name_ja", names[1]);
                        com.google.gson.JsonArray aliases = new com.google.gson.JsonArray(); aliases.add("共享简称");
                        work.add("aliases", aliases); groups.add(work);
                    }
                    data.add("anime_candidates", groups);
                    data.addProperty("location_name", "测试地点"); data.addProperty("description", "离线测试");
                    data.addProperty("is_domestic", false);
                    Method parse = MainActivity.class.getDeclaredMethod("parseStructuredResult", com.google.gson.JsonObject.class);
                    parse.setAccessible(true); Object result = parse.invoke(a, data);
                    Class<?> type = result.getClass();
                    Method copy = MainActivity.class.getDeclaredMethod("copyParsedResultWithRoute", type, boolean.class);
                    copy.setAccessible(true); result = copy.invoke(a, result, false);
                    Method rematch = MainActivity.class.getDeclaredMethod("normalizeRematchResult", type, String.class, String.class);
                    rematch.setAccessible(true); result = rematch.invoke(a, result, "テスト作品甲 第2期", "测试地点");
                    Method render = MainActivity.class.getDeclaredMethod("renderInitialAnimeCandidates", type);
                    render.setAccessible(true); render.invoke(a, result);
                    LinearLayout list = a.findViewById(R.id.layoutAnimeCandidateList);
                    assertEquals("two editions must remain separate", 3, list.getChildCount());
                    for (int i = 1; i <= 2; i++) {
                        android.view.ViewGroup card = (android.view.ViewGroup)list.getChildAt(i);
                        LinearLayout content = (LinearLayout)card.getChildAt(0);
                        RadioGroup names = (RadioGroup)content.getChildAt(0);
                        assertEquals(2, names.getChildCount());
                        RadioButton japanese = (RadioButton)names.getChildAt(1);
                        japanese.performClick(); assertTrue(japanese.isChecked());
                        assertEquals(i == 1 ? "テスト作品甲" : "テスト作品甲 第2期", japanese.getText().toString());
                    }
                } catch (Exception error) { throw new AssertionError(error); }
            });
        }
    }

    @Test public void fourAliasesShareOneCardAndLanguageSelection() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(a -> {
                try {
                    Class<?> type = Class.forName("com.example.livecamera.MainActivity$ParsedResult");
                    Constructor<?> constructor = type.getDeclaredConstructor(List.class, String.class, String.class, String.class, boolean.class);
                    constructor.setAccessible(true);
                    Object result = constructor.newInstance(Arrays.asList(
                            "LoveLive! 莲之空女学院学园偶像俱乐部", "ラブライブ！蓮ノ空女学院スクールアイドルクラブ",
                            "莲之空", "莲之空女学院学园偶像俱乐部"), "莲之空", "金泽", "离线候选测试", false);
                    Method render = MainActivity.class.getDeclaredMethod("renderInitialAnimeCandidates", type);
                    render.setAccessible(true);
                    render.invoke(a, result);
                    LinearLayout list = a.findViewById(R.id.layoutAnimeCandidateList);
                    assertEquals("heading and one work card", 2, list.getChildCount());
                    android.view.ViewGroup card = (android.view.ViewGroup) list.getChildAt(1);
                    LinearLayout content = (LinearLayout) card.getChildAt(0);
                    RadioGroup names = (RadioGroup) content.getChildAt(0);
                    assertEquals(2, names.getChildCount());
                    RadioButton chinese = (RadioButton) names.getChildAt(0);
                    RadioButton japanese = (RadioButton) names.getChildAt(1);
                    assertTrue(chinese.isChecked());
                    japanese.performClick();
                    assertTrue(japanese.isChecked());
                    assertFalse(chinese.isChecked());
                    assertEquals("使用此作品匹配", ((TextView)content.getChildAt(content.getChildCount()-1)).getText().toString());
                    a.findViewById(R.id.cardResult).setVisibility(View.VISIBLE);
                } catch (Exception error) { throw new AssertionError(error); }
            });
            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            android.os.SystemClock.sleep(350);
            scenario.onActivity(a -> {
                View list = a.findViewById(R.id.layoutAnimeCandidateList);
                assertTrue(list.getWidth() > 0);
                android.graphics.Bitmap image = android.graphics.Bitmap.createBitmap(list.getWidth(), list.getHeight(), android.graphics.Bitmap.Config.ARGB_8888);
                list.draw(new android.graphics.Canvas(image));
                try (java.io.FileOutputStream stream = new java.io.FileOutputStream(new java.io.File(a.getExternalFilesDir(null), "candidate-aliases.png"))) {
                    image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream);
                } catch (java.io.IOException error) { throw new AssertionError(error); }
                finally { image.recycle(); }
            });
        }
    }
}
