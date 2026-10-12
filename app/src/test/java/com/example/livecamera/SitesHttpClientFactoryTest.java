package com.example.livecamera;
import okhttp3.OkHttpClient;
import org.junit.Test;
import static org.junit.Assert.*;
public class SitesHttpClientFactoryTest {
 @Test public void accountWaitIsBoundedAndRecognitionHasSeparateBudget() {
  OkHttpClient account=SitesHttpClientFactory.create(null,false);
  OkHttpClient vision=SitesHttpClientFactory.create(null,true);
  assertEquals(15000,account.callTimeoutMillis());
  assertEquals(90000,vision.callTimeoutMillis());
  assertFalse(vision.retryOnConnectionFailure());
  assertNotSame(account.dispatcher(),vision.dispatcher());
 }
}
