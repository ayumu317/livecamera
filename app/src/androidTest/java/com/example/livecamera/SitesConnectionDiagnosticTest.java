package com.example.livecamera;
import android.os.Bundle;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.lang.reflect.Field;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import okhttp3.*;
@RunWith(AndroidJUnit4.class)
public class SitesConnectionDiagnosticTest {
 @org.junit.Before public void requireExplicitNetworkDiagnostics() {
  org.junit.Assume.assumeTrue("Run explicitly with -e networkDiagnostics true", "true".equals(InstrumentationRegistry.getArguments().getString("networkDiagnostics")));
 }
 private void report(String message) { Bundle b=new Bundle(); b.putString("stream",message+"\n"); InstrumentationRegistry.getInstrumentation().sendStatus(0,b); }
 @Test public void compareHealthTransports() throws Exception {
  try (androidx.test.core.app.ActivityScenario<MainActivity> scenario = androidx.test.core.app.ActivityScenario.launch(MainActivity.class)) {
  android.content.Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
  String base=TourManagementBackendConfig.resolveBaseUrl(c);
  Object[] clients={new DoubaoVisionClient(c),TourManagementBackendConfig.newClient(c)};
  CountDownLatch done=new CountDownLatch(4);
  for(int i=0;i<4;i++) {
   String label=i%2==0?"vision":"account";
   Field field=clients[i%2].getClass().getDeclaredField("httpClient");field.setAccessible(true);
   OkHttpClient client=((OkHttpClient)field.get(clients[i%2])).newBuilder().callTimeout(15,TimeUnit.SECONDS).build();
   Request.Builder requestBuilder=new Request.Builder().url((i<2?base:"https://livecamera-lbs-services.aym317.chatgpt.site")+"/api/health").header("Accept", "application/json");
   if(i%2==1) requestBuilder.header("User-Agent", "LiveCamera-LBS-Android/"+BuildConfig.VERSION_NAME).header("X-Client-Platform", "android");
   Request request=requestBuilder.build();
   long started=System.nanoTime();
   client.newCall(request).enqueue(new Callback(){
    public void onFailure(Call call,java.io.IOException e){
     report(label+" host="+request.url().host()+" error="+e.getClass().getSimpleName()+" cause="+(e.getCause()==null?"none":e.getCause().getClass().getSimpleName())+" elapsedMs="+TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started));done.countDown();
    }
    public void onResponse(Call call,Response r){try(Response response=r){report(label+" host="+request.url().host()+" status="+response.code()+" contentType="+response.header("Content-Type", "unknown")+" elapsedMs="+TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started));}finally{done.countDown();}}
   });
  }
  org.junit.Assert.assertTrue("Diagnostics must terminate",done.await(22,TimeUnit.SECONDS));
  }
 }
 @Test public void verifySignedInReadRoutes() throws Exception {
  try(androidx.test.core.app.ActivityScenario<MainActivity> scenario=androidx.test.core.app.ActivityScenario.launch(MainActivity.class)) {
   android.content.Context c=InstrumentationRegistry.getInstrumentation().getTargetContext();
   SitesApiSupport support=new SitesApiSupport(c);
   OkHttpClient client=SitesHttpClientFactory.create(c,false);
   for(String route:new String[]{"api/auth/me", "api/app/theme/match", "api/app/recognition/assist"}) {
    HttpUrl.Builder url=support.newUrlBuilder(route);
    if(!route.equals("api/auth/me")) url.addQueryParameter("keyword", "日本大阪府大阪市中央区道顿堀格力高广告牌附近的桥梁与街道");
    Request request=support.newRequestBuilder(url.build()).header("User-Agent", "LiveCamera-LBS-Android/"+BuildConfig.VERSION_NAME).header("X-Client-Platform", "android").build();
    long started=System.nanoTime();
    try(Response response=client.newCall(request).execute()) {
     report(route+" status="+response.code()+" elapsedMs="+TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started));
     org.junit.Assert.assertEquals(route,200,response.code());
    }
   }
  }
 }
}
