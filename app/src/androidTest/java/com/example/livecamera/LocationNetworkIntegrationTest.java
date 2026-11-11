package com.example.livecamera;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.util.Base64;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** One real recognition followed by a guarded location lookup. No secrets in APK. */
@RunWith(AndroidJUnit4.class)
public class LocationNetworkIntegrationTest {
    @Test public void recognitionSessionCanQueryLocationCandidates() throws Exception {
        org.junit.Assume.assumeTrue("Explicit live-service test only", "true".equals(
                InstrumentationRegistry.getArguments().getString("locationNetwork")));
        Context context=InstrumentationRegistry.getInstrumentation().getTargetContext();
        Bitmap image=Bitmap.createBitmap(64,64,Bitmap.Config.ARGB_8888);image.eraseColor(Color.RED);
        ByteArrayOutputStream png=new ByteArrayOutputStream();image.compress(Bitmap.CompressFormat.PNG,100,png);image.recycle();
        CountDownLatch vision=new CountDownLatch(1);
        AtomicReference<String> error=new AtomicReference<>();
        new DoubaoVisionClient(context).identifyLocation(Base64.encodeToString(png.toByteArray(),Base64.NO_WRAP),null,"domestic",new DoubaoVisionClient.Callback(){
            public void onSuccess(String result){if(!result.contains("is_domestic"))error.set("missing recognition schema");vision.countDown();}
            public void onFailure(Exception failure){error.set(failure.getMessage());vision.countDown();}
        });
        assertTrue("vision must finish",vision.await(95,TimeUnit.SECONDS));assertNull(error.get());
        CountDownLatch lookup=new CountDownLatch(1);
        AtomicReference<LocationSearchClient.LocationResult> found=new AtomicReference<>();
        new LocationSearchClient(context).search("鎌倉高校前駅",false,new LocationSearchClient.Callback(){
            public void onSuccess(LocationSearchClient.LocationResult value){found.set(value);lookup.countDown();}
            public void onNotFound(){error.set("location not found");lookup.countDown();}
            public void onFailure(Exception failure){error.set(failure.getMessage());lookup.countDown();}
        });
        assertTrue("location must finish",lookup.await(20,TimeUnit.SECONDS));assertNull(error.get());
        assertNotNull(found.get());assertFalse(found.get().hasNavigableCoordinates());
        assertFalse(found.get().getCandidates().isEmpty());
        assertEquals("WGS84",found.get().getCandidates().get(0).getCoordinateType());
    }
}
