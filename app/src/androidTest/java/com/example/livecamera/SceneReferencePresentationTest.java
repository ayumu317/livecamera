package com.example.livecamera;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.action.ViewActions.click;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isEnabled;
import static androidx.test.espresso.matcher.ViewMatchers.withId;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(AndroidJUnit4.class)
public class SceneReferencePresentationTest {
    @Test
    public void comparisonFollowsSelectedLandmarkAndNeverUsesWorkCover() throws Exception {
        File photo = File.createTempFile("scene-compare-", ".png",
                InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir());
        Bitmap bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.DKGRAY);
        try (FileOutputStream output = new FileOutputStream(photo)) {
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output));
        } finally {
            bitmap.recycle();
        }

        AnitabiApiClient.BangumiLiteResponse work = new AnitabiApiClient.BangumiLiteResponse();
        work.setId("126461");
        work.setCn("测试作品");
        work.setCover("https://image.anitabi.cn/bangumi/126461.jpg?plan=h160");
        AnitabiApiClient.PointDetail first = point("5qypywi9", "第二箸別バス停前", "1", "282");
        AnitabiApiClient.PointDetail second = point("5qypywou", "中歌地区その１", "3", "1273");
        AnitabiApiClient.PointDetail noFrame = new AnitabiApiClient.PointDetail();
        noFrame.setId("no-image");
        noFrame.setName("没有收录分镜的地点");
        Class<?> resultType = Class.forName("com.example.livecamera.MainActivity$ParsedResult");
        Constructor<?> constructor = resultType.getDeclaredConstructor(
                List.class, String.class, String.class, String.class, boolean.class);
        constructor.setAccessible(true);
        Object result = constructor.newInstance(Arrays.asList("测试作品"), "测试作品", first.getName(), "测试", false);
        Object unknownLocation = constructor.newInstance(
                Arrays.asList("测试作品"), "测试作品", "没有对应分镜的照片地点", "测试", false);
        Method render = MainActivity.class.getDeclaredMethod(
                "renderSpotCandidates", resultType, AnitabiApiClient.BangumiLiteResponse.class, List.class);
        render.setAccessible(true);
        Method renderUnavailable = MainActivity.class.getDeclaredMethod(
                "renderNoSpotCandidates", resultType, AnitabiApiClient.BangumiLiteResponse.class, String.class);
        renderUnavailable.setAccessible(true);
        Field selectedImage = MainActivity.class.getDeclaredField("selectedImageUri");
        selectedImage.setAccessible(true);

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                try {
                    selectedImage.set(activity, Uri.fromFile(photo));
                    render.invoke(activity, unknownLocation, work, Arrays.asList(first, second, noFrame));
                } catch (ReflectiveOperationException e) {
                    throw new AssertionError(e);
                }
            });
            awaitPointMatch(scenario);
            scenario.onActivity(activity -> {
                assertEquals(View.GONE, activity.findViewById(R.id.cardReferenceFrame).getVisibility());
                assertTrue(activity.findViewById(R.id.btnNextOption).isEnabled());
                assertFalse(text(activity, R.id.tv_result).contains("同地点参考分镜"));
                invoke(render, activity, result, work, Arrays.asList(first, second, noFrame));
            });
            awaitPointMatch(scenario);
            scenario.onActivity(activity -> {
                assertEquals("候选点位分镜", text(activity, R.id.tvReferenceLabel));
                assertEquals(first.getName() + " · 第 1 集 · 4:42", text(activity, R.id.tvReferencePointDetails));
                assertTrue(activity.findViewById(R.id.tvReferenceSource).isClickable());
                assertTrue(activity.findViewById(R.id.cardReferenceFrame).performClick());
            });
            onView(withId(R.id.tvCompareSubtitle)).inRoot(isDialog())
                    .check(matches(withText(first.getName() + " · 第 1 集 · 4:42")));
            verifyNetworkImagesWhenRequested();
            onView(withId(R.id.btnCompareClose)).inRoot(isDialog()).perform(click());

            scenario.onActivity(activity -> {
                choosePoint(activity, second.getName());
                assertEquals("点位分镜", text(activity, R.id.tvReferenceLabel));
                assertEquals(second.getName() + " · 第 3 集 · 21:13", text(activity, R.id.tvReferencePointDetails));
                assertTrue(activity.findViewById(R.id.cardReferenceFrame).performClick());
            });
            onView(withId(R.id.tvCompareSubtitle)).inRoot(isDialog())
                    .check(matches(withText(second.getName() + " · 第 3 集 · 21:13")));
            verifyNetworkImagesWhenRequested();
            onView(withId(R.id.btnCompareClose)).inRoot(isDialog()).perform(click());

            scenario.onActivity(activity -> {
                choosePoint(activity, noFrame.getName());
                assertEquals(View.GONE, activity.findViewById(R.id.cardReferenceFrame).getVisibility());
                assertEquals(View.VISIBLE, activity.findViewById(R.id.iv_work_cover).getVisibility());
                try {
                    renderUnavailable.invoke(activity, result, null, "巡礼点位服务暂时无法访问，已保留当前识别结果。");
                    assertTrue(text(activity, R.id.tv_desc).contains("暂时无法访问"));
                    assertFalse(text(activity, R.id.tv_desc).contains("点位库暂未命中"));
                    assertTrue(text(activity, R.id.tvLocationName).contains(first.getName()));
                    assertEquals(View.GONE, activity.findViewById(R.id.cardReferenceFrame).getVisibility());
                } catch (ReflectiveOperationException error) {
                    throw new AssertionError(error);
                }
            });
        } finally {
            photo.delete();
        }
    }

    @Test
    public void largeSelectedWorkLookupKeepsUiResponsiveAndDiscardsOldPoints() throws Exception {
        Method request = MainActivity.class.getDeclaredMethod("requestAnitabiSceneReferenceForSelectedWork",
                String.class, int.class, AnitabiApiClient.BangumiLiteResponse.class, int.class);
        request.setAccessible(true);
        Method beginSearch = MainActivity.class.getDeclaredMethod("beginNewSearchGeneration");
        beginSearch.setAccessible(true);
        Field client = field("anitabiApiClient");
        Field name = field("currentAnimeName");
        Field mode = field("currentResultMode");
        Field location = field("currentLocation");
        Object overseas = Arrays.stream(mode.getType().getEnumConstants())
                .filter(value -> ((Enum<?>) value).name().equals("OVERSEAS")).findFirst().orElseThrow();

        BlockingPoint first = new BlockingPoint("旧地点分镜");
        BlockingPoint second = new BlockingPoint("東京国際展示場");
        List<AnitabiApiClient.PointDetail> oldPoints = new ArrayList<>();
        List<AnitabiApiClient.PointDetail> newPoints = new ArrayList<>();
        oldPoints.add(first);
        newPoints.add(second);
        for (int i = 0; i < 2000; i++) {
            AnitabiApiClient.PointDetail point = new AnitabiApiClient.PointDetail();
            point.setName("別の撮影場所 " + i);
            point.setId("fixture-" + i);
            newPoints.add(point);
        }
        newPoints.add(null);
        AnitabiApiClient stub = new AnitabiApiClient() {
            @Override
            public void getPointsDetail(int subjectId, boolean haveImage, ApiCallback<List<PointDetail>> callback) {
                callback.onSuccess(subjectId == 100 ? oldPoints : newPoints);
            }
        };

        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            scenario.onActivity(activity -> {
                set(client, activity, stub);
                set(mode, activity, overseas);
                set(name, activity, "旧作品");
                set(location, activity, "旧地点分镜");
                int generation = (int) invoke(beginSearch, activity);
                invoke(request, activity, "旧作品", 100, null, generation);
            });
            assertTrue("Old ranking did not reach the worker", first.entered.await(5, TimeUnit.SECONDS));
            assertFalse("Old ranking ran on the UI thread", first.onMain.get());
            scenario.onActivity(activity -> {
                assertEquals(0, ((LinearLayout) activity.findViewById(R.id.layoutSpotCandidateList)).getChildCount());
                int generation = (int) invoke(beginSearch, activity);
                set(name, activity, "当前作品");
                set(location, activity, "东京 Big Sight");
                invoke(request, activity, "当前作品", 200, null, generation);
            });
            first.release.countDown();

            assertTrue("New ranking did not reach the worker", second.entered.await(5, TimeUnit.SECONDS));
            assertFalse("New ranking ran on the UI thread", second.onMain.get());
            scenario.onActivity(activity -> {
                // Main-thread work must complete while the ranking worker is blocked.
                assertEquals(0, ((LinearLayout) activity.findViewById(R.id.layoutSpotCandidateList)).getChildCount());
            });
            second.release.countDown();
            awaitPointMatch(scenario);
            scenario.onActivity(activity -> {
                LinearLayout list = activity.findViewById(R.id.layoutSpotCandidateList);
                assertEquals(10, list.getChildCount());
                ViewGroup card = (ViewGroup) list.getChildAt(2);
                ViewGroup content = (ViewGroup) card.getChildAt(0);
                assertEquals("東京国際展示場", ((TextView) content.getChildAt(1)).getText().toString());
            });
        } finally {
            first.release.countDown();
            second.release.countDown();
        }
    }

    private static final class BlockingPoint extends AnitabiApiClient.PointDetail {
        final CountDownLatch entered = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final AtomicBoolean onMain = new AtomicBoolean();

        BlockingPoint(String name) {
            setName(name);
        }

        @Override
        public String getName() {
            if (entered.getCount() > 0) {
                onMain.set(Looper.myLooper() == Looper.getMainLooper());
                entered.countDown();
                if (!onMain.get()) {
                    try {
                        release.await(10, TimeUnit.SECONDS);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                }
            }
            return super.getName();
        }
    }

    private static Field field(String name) throws ReflectiveOperationException {
        Field field = MainActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    private static void set(Field field, MainActivity activity, Object value) {
        try {
            field.set(activity, value);
        } catch (IllegalAccessException e) {
            throw new AssertionError(e);
        }
    }

    private static Object invoke(Method method, MainActivity activity, Object... args) {
        try {
            return method.invoke(activity, args);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    private static void awaitPointMatch(ActivityScenario<MainActivity> scenario) throws Exception {
        Field task = field("pointMatchTask");
        AtomicBoolean complete = new AtomicBoolean();
        long deadline = SystemClock.elapsedRealtime() + TimeUnit.SECONDS.toMillis(10);
        do {
            scenario.onActivity(activity -> {
                try {
                    complete.set(task.get(activity) == null);
                } catch (IllegalAccessException e) {
                    throw new AssertionError(e);
                }
            });
            if (complete.get()) {
                return;
            }
            SystemClock.sleep(25);
        } while (SystemClock.elapsedRealtime() < deadline);
        throw new AssertionError("Point matching did not finish");
    }

    private static AnitabiApiClient.PointDetail point(String id, String name, String episode, String seconds) {
        AnitabiApiClient.PointDetail point = new AnitabiApiClient.PointDetail();
        point.setId(id);
        point.setName(name);
        point.setImage("https://image.anitabi.cn/points/126461/" + id + ".jpg?plan=h160");
        point.setEp(episode);
        point.setS(seconds);
        point.setOrigin("Google Maps");
        point.setOriginURL("https://www.google.com/maps/d/viewer?mid=1hkF1issn0oVQDeN4BIrBPp5b5Ek");
        return point;
    }

    private static String text(MainActivity activity, int id) {
        return ((TextView) activity.findViewById(id)).getText().toString();
    }

    private static void choosePoint(MainActivity activity, String name) {
        LinearLayout list = activity.findViewById(R.id.layoutSpotCandidateList);
        if (list.getVisibility() != View.VISIBLE) {
            activity.findViewById(R.id.btnNextOption).performClick();
        }
        for (int i = 2; i < list.getChildCount(); i++) {
            ViewGroup card = (ViewGroup) list.getChildAt(i);
            ViewGroup content = (ViewGroup) card.getChildAt(0);
            if (name.contentEquals(((TextView) content.getChildAt(1)).getText())) {
                assertTrue(content.getChildAt(content.getChildCount() - 1).performClick());
                return;
            }
        }
        throw new AssertionError("Missing candidate " + name);
    }

    private static void verifyNetworkImagesWhenRequested() {
        if (!"true".equals(InstrumentationRegistry.getArguments().getString("verifyAnitabiNetwork"))) {
            return;
        }
        long deadline = SystemClock.elapsedRealtime() + TimeUnit.SECONDS.toMillis(30);
        while (true) {
            try {
                onView(withId(R.id.btnCompareOverlay)).inRoot(isDialog()).check(matches(isEnabled()));
                break;
            } catch (AssertionError e) {
                if (SystemClock.elapsedRealtime() >= deadline) {
                    throw e;
                }
                SystemClock.sleep(300);
            }
        }
        onView(withId(R.id.btnCompareOverlay)).inRoot(isDialog()).perform(click());
        onView(withId(R.id.tvCompareSliderLabel)).inRoot(isDialog()).check(matches(withText("参考图透明度")));
    }
}
