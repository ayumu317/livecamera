package com.example.livecamera;

import android.Manifest;
import android.content.Context;
import android.location.Criteria;
import android.location.Location;
import android.location.LocationManager;
import android.os.Handler;
import android.os.Looper;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.junit.Assert.*;

/** Run only on the isolated QA emulator with mock-location app-op enabled. */
@RunWith(AndroidJUnit4.class)
public class NativeLocationIntegrationTest {
    @org.junit.Rule public androidx.test.ext.junit.rules.ActivityScenarioRule<MainActivity> activity =
            new androidx.test.ext.junit.rules.ActivityScenarioRule<>(MainActivity.class);
    @Test public void systemGpsReturnsWgs84OnceWithoutVendorKey() throws Exception {
        org.junit.Assume.assumeTrue("Explicit isolated-emulator test only",
                "true".equals(InstrumentationRegistry.getArguments().getString("locationMock")));
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission(context.getPackageName(), Manifest.permission.ACCESS_COARSE_LOCATION);
        InstrumentationRegistry.getInstrumentation().getUiAutomation()
                .grantRuntimePermission(context.getPackageName(), Manifest.permission.ACCESS_FINE_LOCATION);
        LocationManager manager = (LocationManager)context.getSystemService(Context.LOCATION_SERVICE);
        manager.addTestProvider(LocationManager.GPS_PROVIDER, false,false,false,false,
                true,true,true, Criteria.POWER_LOW, Criteria.ACCURACY_FINE);
        manager.setTestProviderEnabled(LocationManager.GPS_PROVIDER,true);
        NativeLocationHelper helper = new NativeLocationHelper(context,3000);
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<String> error = new AtomicReference<>();
        AtomicInteger calls = new AtomicInteger();
        try {
            Location sample = new Location(LocationManager.GPS_PROVIDER);
            sample.setLatitude(35.3);sample.setLongitude(139.5);sample.setAccuracy(5);
            sample.setTime(System.currentTimeMillis());sample.setElapsedRealtimeNanos(android.os.SystemClock.elapsedRealtimeNanos());
            manager.setTestProviderLocation(LocationManager.GPS_PROVIDER,sample);
            helper.startSingleLocation(new DeviceLocationProvider.LocationCallback(){
                public void onSuccess(double lat,double lon,String address){
                    if(Math.abs(lat-35.3)>.000001||Math.abs(lon-139.5)>.000001)error.set("wrong coordinates");
                    calls.incrementAndGet(); latch.countDown();
                }
                public void onFailure(String reason){error.set(reason);calls.incrementAndGet();latch.countDown();}
            });
            assertTrue("native GPS request must finish",latch.await(5,TimeUnit.SECONDS));
            assertNull(error.get());
            helper.stop();
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            assertEquals(1,calls.get());
        } finally {helper.stop();manager.removeTestProvider(LocationManager.GPS_PROVIDER);}
    }
}
