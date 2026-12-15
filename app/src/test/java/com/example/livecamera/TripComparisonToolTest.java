package com.example.livecamera;

import org.junit.Test;
import static org.junit.Assert.*;

public class TripComparisonToolTest {
    static final String REQUEST = "东京晴空计划，现在从首站出发，90分钟内返回起点，帮我比较路线，考虑天气和爬升，少去哪一站？";
    @Test public void explicitLimitOnly() {
        assertEquals(90, TripComparisonTool.duration(REQUEST));
        assertEquals(TravelFieldQuery.COMPARE, TravelFieldQuery.match(REQUEST, false));
        for (String s : new String[]{"明天出发", "现在出发，取消", "现在出发，修改计划", "现在出发，公交"})
            assertEquals(0, TripComparisonTool.duration(REQUEST.replace("现在从首站出发",s)));
        assertEquals(0, TripComparisonTool.duration(REQUEST.replace("90", "1090")));
        assertEquals(0, TripComparisonTool.duration(REQUEST.replace("起点", "车站")));
        assertEquals(0, TripComparisonTool.duration(REQUEST + "或80分钟内返回首站"));
    }
    @Test public void requiresUnambiguousTarget() {
        TripComparisonTool tool = new TripComparisonTool(REQUEST);
        assertFalse(tool.accepts(853, 0));
        tool.matchPlan(TripReviewToolTest.plans);
        assertTrue(tool.accepts(853, 0));
        assertFalse(tool.accepts(706, 0));
        assertFalse(tool.accepts(853, 706));
        tool.matchPlan(java.util.Arrays.asList(TripReviewToolTest.plans.get(1),
                new AppAgentBridge.TravelPlanSummary(999, "东京晴空", "", "", "pending", null)));
        assertFalse(tool.accepts(853, 0));
    }

    @Test public void cannotWriteOrSelectOtherTrips() {
        assertEquals(3, AppAgentBridge.comparisonTools().size());
        assertFalse(AppAgentBridge.comparisonTools().toString().contains("propose_add"));
        TripComparisonTool tool = new TripComparisonTool(REQUEST);
        assertTrue(tool.run(0,null,null,()->true,p->true,r->fail()).contains("未修改"));
        assertTrue(tool.run(1,null,null,()->false,p->true,r->fail()).contains("未修改"));
    }
}
