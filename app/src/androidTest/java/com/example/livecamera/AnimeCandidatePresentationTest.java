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
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;

/** Offline fixture; verifies grouping and name selection without sending recognition requests. */
@RunWith(AndroidJUnit4.class)
public class AnimeCandidatePresentationTest {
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
