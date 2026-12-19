package com.example.livecamera;

import android.content.Context;
import androidx.test.core.app.ApplicationProvider;
import com.google.gson.Gson;
import org.junit.Test;
import static org.junit.Assert.*;
import static org.junit.Assume.assumeTrue;

public class RecentOwnerDeviceTest {
    @Test public void accountSwitchDoesNotExposeLastPhoto() {
        Context context=ApplicationProvider.getApplicationContext();
        assumeTrue(context.getPackageName().equals("com.example.livecamera.mapsqa"));
        TourAuthSession session=new TourAuthSession(context);
        try {
            session.save(account(1));
            assertTrue(RecentRecognitionHelper.save(context,new RecentRecognitionHelper.Snapshot(
                "content://test/one","虹咲","东京 Big Sight","","ANIME",System.currentTimeMillis())));
            session.clear();
            assertNull(RecentRecognitionHelper.load(context));
            session.save(account(2));
            assertNull(RecentRecognitionHelper.load(context));
            session.save(account(1));
            assertEquals("虹咲",RecentRecognitionHelper.load(context).title);
        } finally {
            RecentRecognitionHelper.clear(context);
            session.clear();
        }
    }

    private TourAuthResult account(int id){
        return new Gson().fromJson("{token:'fixture',expires_in:3600,expires_at:'2099-01-01T00:00:00Z',user:{id:"+id+",username:'test"+id+"'}}",TourAuthResult.class);
    }
}
