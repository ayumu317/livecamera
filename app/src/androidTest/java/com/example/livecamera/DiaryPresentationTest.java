package com.example.livecamera;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import androidx.core.content.ContextCompat;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.*;
import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static androidx.test.espresso.action.ViewActions.click;

@RunWith(AndroidJUnit4.class)
public class DiaryPresentationTest {
    private void capture(String name) throws Exception {
        InstrumentationRegistry.getInstrumentation().waitForIdleSync();
        android.os.SystemClock.sleep(600);
        Bitmap bitmap = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
        File file = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir(null), name+".png");
        try(FileOutputStream out=new FileOutputStream(file)){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}
        bitmap.recycle();
    }
    @Test public void filteringPreservesExportAndDetails() throws Exception {
        try(ActivityScenario<PilgrimDiaryActivity> scenario=ActivityScenario.launch(PilgrimDiaryActivity.class)) {
            android.os.SystemClock.sleep(700);
            scenario.onActivity(a -> {
                PilgrimRecord anime=new PilgrimRecord(); anime.id=-101; anime.animeName="夏日旅途（界面样例）";
                anime.locationName="海边车站"; anime.description="沿着海边步道，记下故事里的风景。离线排版样例，不是真实巡礼记录。";
                anime.timestamp=1789800000000L;
                PilgrimRecord domestic=new PilgrimRecord(); domestic.id=-102; domestic.animeName="杭州西湖";
                domestic.locationName="浙江杭州"; domestic.timestamp=1789700000000L;
                try {
                    Bitmap photo=Bitmap.createBitmap(720,400,Bitmap.Config.ARGB_8888);
                    Canvas canvas=new Canvas(photo); canvas.drawColor(0xfff5f8ff);
                    Drawable art=ContextCompat.getDrawable(a,R.drawable.illustration_journey_anime);
                    art.setBounds(40,20,680,380); art.draw(canvas);
                    File image=new File(a.getCacheDir(),"diary-ui-fixture.png");
                    try(FileOutputStream out=new FileOutputStream(image)){photo.compress(Bitmap.CompressFormat.PNG,100,out);}
                    photo.recycle(); anime.localImageUri=android.net.Uri.fromFile(image).toString();
                    Method render=PilgrimDiaryActivity.class.getDeclaredMethod("renderRecords",List.class);render.setAccessible(true);
                    render.invoke(a,Arrays.asList(anime,domestic));
                    LinearLayout rows=a.findViewById(R.id.layoutDiaryRecords);
                    assertEquals(2,rows.getChildCount());
                    EditText search=a.findViewById(R.id.etDiarySearch);
                    search.setText("西湖"); assertEquals(1,rows.getChildCount());
                    assertEquals("找到 1 / 2 篇", ((android.widget.TextView)a.findViewById(R.id.tvDiaryCount)).getText().toString());
                    assertEquals(View.VISIBLE, a.findViewById(R.id.btnDiaryClearSearch).getVisibility());
                    java.lang.reflect.Field records=PilgrimDiaryActivity.class.getDeclaredField("currentRecords");records.setAccessible(true);
                    assertEquals(2,((List<?>)records.get(a)).size());
                    search.setText("不存在的地点");
                    assertEquals(View.VISIBLE,a.findViewById(R.id.cardDiaryEmpty).getVisibility());
                    assertTrue(a.findViewById(R.id.btnExportDiary).isEnabled());
                    a.findViewById(R.id.btnDiaryEmptyAction).performClick();
                    assertEquals("", search.getText().toString());
                    assertEquals(2,rows.getChildCount());
                    assertEquals("共 2 篇日记", ((android.widget.TextView)a.findViewById(R.id.tvDiaryCount)).getText().toString());
                    search.setText("海边");
                    a.findViewById(R.id.btnDiaryClearSearch).performClick();
                    assertEquals(2, rows.getChildCount());
                    assertEquals(View.GONE, a.findViewById(R.id.btnDiaryClearSearch).getVisibility());
                    a.findViewById(R.id.mainDiary).requestFocus();
                } catch(Exception e){throw new AssertionError(e);}
            });
            capture("diary-list");
            scenario.onActivity(a -> ((LinearLayout)a.findViewById(R.id.layoutDiaryRecords)).getChildAt(0)
                    .findViewById(R.id.btnRecordDetail).performClick());
            capture("diary-detail");
            onView(withText("删除")).perform(click());
            onView(withText("取消")).perform(click());
            scenario.onActivity(a -> assertEquals(2,((LinearLayout)a.findViewById(R.id.layoutDiaryRecords)).getChildCount()));
        }
    }
}
