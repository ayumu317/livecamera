package com.example.livecamera;

import java.util.Calendar;
import java.util.GregorianCalendar;
import com.google.gson.JsonParser;
import org.junit.Test;
import static org.junit.Assert.*;

public class RouteDialogueTest {
    Calendar now = new GregorianCalendar(2026,11,31,10,30);
    RouteDialogue d = new RouteDialogue();
    String ask(String s) {
        assertTrue(s,d.accepts(s));
        return d.update(s,"东京站",4,now);
    }
    @Test public void followsPartialTimesAndKeepsSkip() {
        assertTrue(ask("明天下午出发").contains("几点"));
        assertTrue(ask("五点前回车站").contains("几点"));
        assertTrue(ask("第二站不去了").contains("跳过"));
        assertEquals("",ask("两点半"));
        assertEquals("2027-01-01 14:30",d.departure());
        assertEquals("2027-01-01 17:00",d.deadline());
        assertEquals(2,d.skip);
        assertEquals("",ask("保留全部站点"));
        assertEquals(0,d.skip);
    }
    @Test public void shortReplyAnswersLastQuestion() {
        assertTrue(ask("明天下午两点出发").contains("最晚"));
        assertEquals("", ask("五点"));
        assertEquals("2027-01-01 14:00",d.departure());
        assertEquals("2027-01-01 17:00",d.deadline());
        assertEquals("",ask("09:30出发"));
        assertEquals("2027-01-01 09:30",d.departure());
        assertTrue(ask("下午五点返回酒店").contains("另选"));
    }
    @Test public void oneWayAndTimeChange() {
        ask("后天上午九点出发");
        assertEquals("",ask("单程"));
        assertEquals("",ask("跳过第三站"));
        assertEquals("",ask("10:20出发"));
        assertEquals("2027-01-02 10:20",d.departure());
        assertEquals("",d.deadline());
    }
    @Test public void asksInsteadOfAssuming() {
        assertTrue(ask("明天五点出发").contains("上午"));
        assertTrue(ask("第一站不去了").contains("非起点"));
        assertTrue(ask("下午三点出发，下午两点返回起点").contains("晚于"));
        assertFalse(d.accepts("删除第二站"));
        assertFalse(d.accepts("不要跳过第二站"));
        assertFalse(d.accepts(TripComparisonToolTest.REQUEST));
    }
    @Test public void stationIsNotAnArbitraryOrigin() {
        assertTrue(d.update("明天下午两点出发，五点回车站","公园",4,now).contains("另选"));
        assertEquals("",d.update("返回起点","公园",4,now));
    }
    @Test public void isolatedBySessionAndAccount() {
        TravelPlanConversation c = new TravelPlanConversation();
        c.bind("one","abc");
        c.route.update("明天下午出发","东京站",4,now);
        assertTrue(c.route.accepts("三点"));
        c.bind("one","xyz");
        assertFalse(c.route.accepts("三点"));
    }
    @Test public void unknownHoursPreventSaving() {
        String json="{\"current\":{\"status\":\"scheduled\",\"end\":\"time\",\"items\":[{\"leg\":{},\"hours\":\"全天\",\"risk\":\"\"}]}}";
        assertTrue(RouteDialogue.verified(JsonParser.parseString(json).getAsJsonObject(),false));
        assertFalse(RouteDialogue.verified(JsonParser.parseString(json).getAsJsonObject(),true));
        assertFalse(RouteDialogue.verified(JsonParser.parseString(json.replace(":\"\"",":\"unknown\"")).getAsJsonObject(),false));
    }
}
