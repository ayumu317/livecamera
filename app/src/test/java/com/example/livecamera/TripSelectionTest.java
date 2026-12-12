package com.example.livecamera;

import com.google.gson.Gson;
import org.junit.Test;
import static org.junit.Assert.*;

public class TripSelectionTest {
    @Test public void oldStopsNeedConfirmationUnlessKnownReference(){
        Gson g=new Gson();
        for(String ref:new String[]{"","null","{}","{bad","{\"coordinate_type\":\"WGS84\",\"stay_minutes\":5}"}){
            TourTravelAttractionResult item=g.fromJson("{\"map_ref\":"+g.toJson(ref)+"}",TourTravelAttractionResult.class);
            assertNull(MapsTripSheet.savedPoint(item));
        }
        String ref="{\"place_id\":\"ChIJ0123456789\",\"stay_minutes\":15}";
        TourTravelAttractionResult item=g.fromJson("{\"id\":2,\"map_ref\":"+g.toJson(ref)+"}",TourTravelAttractionResult.class);
        assertEquals(2,MapsTripSheet.savedPoint(item).get("id").getAsInt());
    }
    @Test public void mercatorRouteAndTruncation(){
        java.util.List<double[]> points=WalkingMap.decode("_p~iF~ps|U_ulLnnqC_mqNvxq"+(char)96+"@");
        assertEquals(3,points.size());
        assertEquals(.5-120.2/360,points.get(0)[0],1e-5);
        assertTrue(points.get(2)[1]<points.get(0)[1]);
        try{WalkingMap.decode("_p~iF~ps|U_ulLnnq");fail();}catch(IllegalArgumentException expected){}
    }
}
