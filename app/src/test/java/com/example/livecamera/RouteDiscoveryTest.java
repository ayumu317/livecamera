package com.example.livecamera;

import com.google.gson.JsonParser;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class RouteDiscoveryTest {
    @Test public void measuresSegmentsAndNeverConnectsDisjointLegs(){
        List<List<double[]>> lines=Arrays.asList(
                Arrays.asList(new double[]{0,0},new double[]{2,0}),
                Arrays.asList(new double[]{4,0},new double[]{4,0}));
        assertEquals(.2,RouteDiscovery.distance(1,.2,lines),1e-6);
        assertEquals(1,RouteDiscovery.distance(3,0,lines),1e-6);
    }
    private RouteDiscovery.Option option(int walk,int wait,String risk){
        return new RouteDiscovery.Option(1,JsonParser.parseString(
            "{current:{items:[{leg:{meters:200,seconds:"+walk+"},wait_minutes:"+wait+
            ",risk:'"+risk+"'}],back:{seconds:120,meters:180}}}").getAsJsonObject());
    }
    @Test public void countsReturnWaitAndStayAndPrefersSafeArrival(){
        RouteDiscovery.Option base=option(180,0,"open"),trial=option(300,2,"open");
        assertEquals(420,trial.seconds);
        assertTrue(trial.delta(base,15).contains("+19.0"));
        assertTrue(trial.betterThan(option(160,10,"open")));
        assertTrue(trial.betterThan(option(60,0,"closing_soon")));
    }
}
