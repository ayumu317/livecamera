package com.example.livecamera;

import android.graphics.Bitmap;
import android.view.View;
import android.widget.TextView;
import androidx.core.widget.NestedScrollView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import static org.junit.Assert.*;

/** Offline presentation fixtures: no recognition request or diary write. */
@RunWith(AndroidJUnit4.class)
public class ResultPresentationTest {
    private void mode(MainActivity activity, String name) {
        try {
            Class<?> type = Class.forName("com.example.livecamera.MainActivity$ResultMode");
            Method method = MainActivity.class.getDeclaredMethod("switchResultMode", type);
            method.setAccessible(true);
            method.invoke(activity, Enum.valueOf((Class) type, name));
        } catch (Exception e) { throw new AssertionError(e); }
    }
    private void text(MainActivity activity, int id, String value) {
        ((TextView) activity.findViewById(id)).setText(value);
    }
    private void capture(String name) throws Exception {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        android.os.SystemClock.sleep(600);
        Bitmap image = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        assertNotNull(image);
        File file = new File(InstrumentationRegistry.getInstrumentation().getTargetContext()
                .getExternalFilesDir(null), name + ".png");
        try (FileOutputStream stream = new FileOutputStream(file)) {
            image.compress(Bitmap.CompressFormat.PNG, 100, stream);
        }
        image.recycle();
    }
    @Test public void resultActionsAndCommentaryRemainUsable() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            android.os.SystemClock.sleep(700);
            scenario.onActivity(a -> {
                mode(a, "OVERSEAS");
                text(a, R.id.tv_desc, "");
                text(a, R.id.chipResultState, "待确认");
                text(a, R.id.chipConfidence, "界面样例");
                a.findViewById(R.id.cardResult).setVisibility(View.VISIBLE);
                text(a, R.id.tvAnimeTitle, "夏日旅途：通往海边车站的故事（界面测试）");
                text(a, R.id.tvLocationName, "海边车站 · 南侧步行道");
                text(a, R.id.tv_result, "沿着海边步道寻找镜头中的风景。\n站台、铁轨与远处海面构成画面的主要层次。\n这里是离线排版测试内容。\n展开后仍可阅读完整解说。\n请以实际识别资料为准。");
                a.findViewById(R.id.btnConfirmAnimeResult).setVisibility(View.VISIBLE);
                a.findViewById(R.id.btnNextOption).setVisibility(View.VISIBLE);
                text(a, R.id.btnNextOption, "查看其他候选（5）");
                a.findViewById(R.id.layoutWorkInfo).setVisibility(View.VISIBLE);
                text(a, R.id.tvWorkInfo, "夏日旅途\nTV 动画 · 离线界面测试资料");
                assertEquals(3, ((TextView)a.findViewById(R.id.tv_result)).getMaxLines());
                a.findViewById(R.id.tvCommentaryLabel).performClick();
                assertEquals(Integer.MAX_VALUE, ((TextView)a.findViewById(R.id.tv_result)).getMaxLines());
                a.findViewById(R.id.tvCommentaryLabel).performClick();
                assertEquals(3, ((TextView)a.findViewById(R.id.tv_result)).getMaxLines());
                a.findViewById(R.id.cardResult).post(() -> {
                    View card = a.findViewById(R.id.cardResult);
                    View parent = (View)card.getParent().getParent();
                    ((NestedScrollView)parent).scrollTo(0, card.getTop());
                });
            });
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            capture("result-anime");
            scenario.onActivity(a -> {
                mode(a, "DOMESTIC");
                text(a, R.id.chipResultState, "国内旅行");
                text(a, R.id.tvAnimeTitle, "杭州西湖（界面测试）");
                a.findViewById(R.id.tvLocationName).setVisibility(View.GONE);
                a.findViewById(R.id.btnSaveRecord).setVisibility(View.VISIBLE);
                text(a, R.id.btnSaveRecord, "保存到巡礼日记");
                a.findViewById(R.id.btnNavigateSpot).setVisibility(View.VISIBLE);
                text(a, R.id.tvDomesticAddress, "浙江省杭州市西湖区");
                text(a, R.id.tvDomesticIntro, "湖面、山色与沿岸步道交织成西湖的风景。这是用于检查国内旅行排版的离线测试内容。");
            });
            capture("result-domestic");
            scenario.onActivity(a -> {
                for (int id : new int[]{R.id.btnSaveRecord, R.id.btnNavigateSpot}) {
                    TextView button = a.findViewById(id);
                    assertNotNull(button.getLayout());
                    assertTrue("Button text must fit vertically", button.getLayout().getHeight()
                            + button.getCompoundPaddingTop() + button.getCompoundPaddingBottom()
                            <= button.getHeight());
                }
            });
            scenario.onActivity(a -> {
                mode(a, "NONE");
                assertEquals(Integer.MAX_VALUE, ((TextView)a.findViewById(R.id.tv_result)).getMaxLines());
                assertEquals(View.GONE, a.findViewById(R.id.tvCommentaryLabel).getVisibility());
                try {
                    Method error = MainActivity.class.getDeclaredMethod("renderError",
                            String.class, Exception.class, boolean.class);
                    error.setAccessible(true);
                    error.invoke(a, "测试错误：请检查连接。\n详情一\n详情二\n详情三\n详情四", null, false);
                } catch (Exception e) { throw new AssertionError(e); }
                assertEquals(Integer.MAX_VALUE, ((TextView)a.findViewById(R.id.tv_result)).getMaxLines());
                assertEquals(View.GONE, a.findViewById(R.id.cardReferenceFrame).getVisibility());
            });
        }
    }
}
