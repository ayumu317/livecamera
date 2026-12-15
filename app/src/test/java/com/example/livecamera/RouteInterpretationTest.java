package com.example.livecamera;

import org.junit.Test;
import java.util.GregorianCalendar;
import static org.junit.Assert.*;

public class RouteInterpretationTest {
    @Test public void changesOnlyRequestedFieldsAcrossYearBoundary() {
        RouteDialogue d = new RouteDialogue();
        GregorianCalendar now = new GregorianCalendar(2026,11,30);
        String first = "明晚八点半动身，隔天早上七点一刻之前赶到东京站，第二站不去了，尽量少爬坡";
        assertTrue(d.accepts(first));
        String parsed = RouteInterpretation.parse("{\"day\":\"明天\",\"depart\":\"20:30\",\"returnDay\":\"次日\","
                + "\"by\":\"07:15\",\"place\":\"东京站\",\"skip\":2,\"prefer\":\"少爬坡\"}",first);
        assertEquals("",d.update(parsed,"白桥",4,now));
        assertEquals("2027-01-01 07:15",d.deadline());
        String change = "返程推迟半小时，终点换到上野站";
        assertTrue(d.accepts(change));
        assertEquals("",d.update(RouteInterpretation.parse("{\"by\":\"07:45\",\"place\":\"上野站\"}",change),"白桥",4,now));
        assertEquals("2027-01-01 07:45",d.deadline());
        assertEquals("2026-12-31 20:30",d.departure());
        assertEquals(2,d.skip);
        assertEquals("少爬坡",d.preference());
        assertEquals("上野站",d.destination);
        assertEquals("",d.update("返回起点","白桥",4,now));
        assertEquals("",d.destination);
    }

    @Test public void rejectsUnrequestedLocationsAndActions() {
        for (String raw : new String[]{"{\"place\":\"京都站\"}", "{\"delete\":true}", "{\"by\":\"25:30\"}",
                "{\"skip\":1}", "{\"latitude\":23}", "not json"})
            assertEquals("", RouteInterpretation.parse(raw, "终点换到上野站"));
    }

    @Test public void manuallyAdjustedDeadlinePersists() {
        RouteDialogue d = new RouteDialogue();
        d.confirm("2026-12-30 23:00","2027-01-01 01:00");
        assertEquals("2027-01-01 01:00", d.deadline());
    }
}
