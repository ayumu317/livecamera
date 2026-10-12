package com.example.livecamera;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.view.View;
import android.widget.ImageView;
import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

/** Loads local synthetic pictures through the real preview path; no API calls or diary writes. */
@RunWith(AndroidJUnit4.class)
public class PreviewPresentationTest {
    private void set(MainActivity a, String name, Object value) throws Exception {
        Field field = MainActivity.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(a, value);
    }
    private void call(MainActivity a, String name, Class<?>[] types, Object... args) throws Exception {
        Method method = MainActivity.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        method.invoke(a, args);
    }
    @Test public void adaptsToSelectedImageAndRetainsOriginal() throws Exception {
        try (ActivityScenario<MainActivity> scenario = ActivityScenario.launch(MainActivity.class)) {
            android.os.SystemClock.sleep(700);
            for (int[] dimensions : new int[][]{{1200,800}, {800,1200}, {900,900}, {1600,400}}) {
                final Uri[] original = new Uri[1];
                scenario.onActivity(a -> {
                    try {
                        Bitmap photo = Bitmap.createBitmap(dimensions[0], dimensions[1], Bitmap.Config.ARGB_8888);
                        Canvas canvas = new Canvas(photo);
                        canvas.drawColor(Color.rgb(174,214,229));
                        Paint paint = new Paint();
                        paint.setColor(Color.rgb(71,139,122));
                        canvas.drawRect(0,dimensions[1]*.65f,dimensions[0],dimensions[1],paint);
                        paint.setColor(Color.rgb(255,226,141));
                        canvas.drawCircle(dimensions[0]*.5f,dimensions[1]*.4f,dimensions[0]*.12f,paint);
                        File file = new File(a.getCacheDir(), "preview-fixture-"+dimensions[0]+"x"+dimensions[1]+".png");
                        try(FileOutputStream out = new FileOutputStream(file)) { photo.compress(Bitmap.CompressFormat.PNG,100,out); }
                        photo.recycle();
                        original[0] = Uri.fromFile(file);
                        set(a,"selectedImageUri",original[0]);
                        set(a,"previewMode","fill");
                        call(a,"renderSelectedImage",new Class<?>[]{Uri.class},original[0]);
                    } catch(Exception e) { throw new AssertionError(e); }
                });
                AtomicBoolean ready = new AtomicBoolean();
                for(int i=0; i<80 && !ready.get(); i++) {
                    InstrumentationRegistry.getInstrumentation().waitForIdleSync();
                    scenario.onActivity(a -> ready.set(a.findViewById(R.id.btn_identify).isEnabled()
                            && ((ImageView)a.findViewById(R.id.iv_preview)).getDrawable()!=null
                            && a.findViewById(R.id.ivPreviewIllustration).getVisibility()==View.GONE));
                    if(!ready.get()) android.os.SystemClock.sleep(100);
                }
                assertTrue("Image must finish loading",ready.get());
                android.os.SystemClock.sleep(300);
                scenario.onActivity(a -> {
                    ImageView image = a.findViewById(R.id.iv_preview);
                    View container = a.findViewById(R.id.layoutPreviewContent);
                    float density = a.getResources().getDisplayMetrics().density;
                    int maxHeight = Math.round(Math.max(200,Math.min(480,
                            Math.round(a.getResources().getConfiguration().screenHeightDp*.55f)))*density);
                    int expected = Math.max(Math.round(200*density),Math.min(maxHeight,
                            Math.round(container.getWidth()*(float)dimensions[1]/dimensions[0])));
                    assertEquals(expected,container.getHeight(),2);
                    assertEquals(container.getHeight(),image.getHeight());
                    assertEquals(ImageView.ScaleType.CENTER_CROP,image.getScaleType());
                    assertEquals((float)dimensions[0]/dimensions[1],
                            (float)image.getDrawable().getIntrinsicWidth()/image.getDrawable().getIntrinsicHeight(),.02f);
                    try {
                        Field uri = MainActivity.class.getDeclaredField("selectedImageUri"); uri.setAccessible(true);
                        assertEquals(original[0],uri.get(a));
                    } catch(Exception e) {throw new AssertionError(e);}
                });
                Bitmap screen = InstrumentationRegistry.getInstrumentation().getUiAutomation().takeScreenshot();
                File output = new File(InstrumentationRegistry.getInstrumentation().getTargetContext().getExternalFilesDir(null),
                        "preview-"+dimensions[0]+"x"+dimensions[1]+".png");
                try(FileOutputStream out = new FileOutputStream(output)){screen.compress(Bitmap.CompressFormat.PNG,100,out);}
                screen.recycle();
                scenario.onActivity(a -> {
                    try {
                        set(a,"previewMode","fit");
                        call(a,"applyPreviewMode",new Class<?>[]{});
                        assertEquals(ImageView.ScaleType.FIT_CENTER,((ImageView)a.findViewById(R.id.iv_preview)).getScaleType());
                    } catch(Exception e) {throw new AssertionError(e);}
                });
            }
        }
    }
}
