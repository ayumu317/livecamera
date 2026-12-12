package com.example.livecamera;

import com.google.gson.Gson;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.GregorianCalendar;

import static com.example.livecamera.TravelPlanCommand.*;
import static org.junit.Assert.*;

public class TravelPlanConversationTest {
    private static TourTravelPlanOverviewResult view(int id, String stop) {
        return new Gson().fromJson("{\"plan\":{\"id\":" + id + ",\"plan_name\":\"台场\",\"destination_name\":\"东京\"},"
                + "\"attractions\":[{\"id\":3,\"attraction_name\":\"" + stop + "\"}]}",
                TourTravelPlanOverviewResult.class);
    }

    @Test public void understandsReferencesAndKeepsTargetType() {
        assertEquals(DELETE, parse("把刚才第二个计划删掉", true));
        assertEquals(LIST, parse("查看第二个", true));
        assertEquals(LIST, parse("第二个", true));
        assertEquals(EDIT, parse("把东京行程改成三天，周五出发", true));
        assertEquals(EDIT, parse("改名为「删除站点」", true));
        assertEquals(ADD_STOP, parse("加一站「秋叶原」", true));
        assertEquals(REMOVE_STOP, parse("移除第一站", true));
        assertEquals(REMOVE_STOP, parse("删除第二个站点", true));
        assertEquals(REPLACE_STOP, parse("把第三站换成秋叶原", true));
        assertEquals(REPLACE_STOP, parse("第一站改成秋叶原", true));
        assertEquals(MOVE_STOPS, parse("把第2站和第3站移到另一个计划", true));
        assertEquals("秋叶原", TravelPlanConversation.replacementName("把第三站换成「秋叶原」"));
        assertEquals("秋叶原", TravelPlanConversation.addedStopName("加一站「秋叶原」"));
        assertEquals("神田神社", TravelPlanConversation.addedStopName("给这个计划新增一个站点神田神社"));
    }

    @Test public void doesNotInterceptOtherTopicsOrActOnAmbiguity() {
        assertNull(parse("第二个", false));
        assertNull(parse("把第三站换成秋叶原", false));
        assertNull(parse("先不要删除第二个计划", true));
        assertNull(parse("删除第二个计划？", true));
        assertNull(parse("这个模型改成什么", true));
        assertNull(parse("把主题改成深色", true));
        assertNull(parse("把当前识别的机位加入计划", true));
        assertEquals(CLARIFY, parse("删除第一站和第二站", true));
        assertEquals(CLARIFY, parse("删除第一、二个计划", true));
        assertEquals(CLARIFY, parse("新建行程然后删除另一个计划", true));
        assertEquals(CLARIFY, parse("删除所有计划", true));
        assertEquals(LIST, parse("列出所有行程", true));
        assertEquals(LIST, parse("查看计划「刚才第二个计划删掉」", true));
    }

    @Test public void usesOriginalIdsAndClearsOnChatOrLoginSwitch() {
        TravelPlanConversation context = new TravelPlanConversation();
        context.bind("chat", "login");
        TourTravelPlanResult one = view(71, "甲").getPlan();
        TourTravelPlanResult two = view(12, "乙").getPlan();
        context.showList(Arrays.asList(one, two));
        context.showDetail(view(71, "甲"));
        assertEquals(12, context.resolve("把刚才第二个计划删掉", DELETE).getId());
        assertEquals(71, context.resolve("删除第二个站点", REMOVE_STOP).getId());
        assertEquals(71, context.resolve("改成三天", EDIT).getId());
        assertEquals(71, context.resolve("把第三站移到第二个计划", MOVE_STOPS).getId());
        assertNull(context.resolve("把台场的两个机位移到东京计划", MOVE_STOPS));
        assertThrows(IllegalArgumentException.class, () -> context.resolve("删除第二个", DELETE));
        assertNull(context.resolve("查看我的计划", LIST));
        assertTrue(context.matchesDisplayedStops(view(71, "甲")));
        assertFalse(context.matchesDisplayedStops(view(71, "新")));
        assertFalse(context.matchesDisplayedStops(view(72, "甲")));
        context.bind("chat", "other");
        assertFalse(context.hasContext());
        context.showList(Collections.singletonList(one));
        context.bind("new", "other");
        assertFalse(context.hasContext());
    }

    @Test public void refusesInvalidOrConflictingTargets() {
        TravelPlanConversation context = new TravelPlanConversation();
        context.showList(Collections.singletonList(view(81, "甲").getPlan()));
        for (String text : Arrays.asList("删除第0个计划", "删除第二个计划", "删除第一个计划「神田」",
                "删除第88888888888888个计划", "删除这个计划")) {
            assertThrows(IllegalArgumentException.class, () -> context.resolve(text, DELETE));
        }
        assertEquals(23, TravelPlanConversation.stopNumber("移除第二十三站"));
        assertEquals(2, TravelPlanConversation.stopNumber("删除第2个站点"));
        assertEquals(-1, TravelPlanConversation.stopNumber("删除计划「第三站」"));
    }

    @Test public void previewsDatesUsingPhoneCalendarAndInclusiveDays() {
        TourTravelPlanResult plan = view(1, "甲").getPlan();
        Calendar today = new GregorianCalendar(2026, Calendar.DECEMBER, 12);
        String[] fields = TravelPlanEdit.suggest(plan, "把东京行程改成三天，周五出发", today);
        assertArrayEquals(new String[]{"台场", "东京", "2026-12-18", "3"}, fields);
        TravelPlanEdit edit = new TravelPlanEdit(plan, fields[0], fields[1], fields[2], fields[3]);
        assertEquals(3, edit.changes.size());
        assertEquals("2026-12-20", edit.changes.get("end_date"));
        assertTrue(edit.preview().contains("2026-12-18"));
        assertEquals("2028-03-01", new TravelPlanEdit(plan, "行程", "东京", "2028-02-29", "2").changes.get("end_date"));
        assertEquals("2027-01-01", new TravelPlanEdit(plan, "行程", "东京", "2026-12-31", "2").changes.get("end_date"));
        assertEquals("2026-12-14", TravelPlanEdit.suggest(plan, "改到下周一", today)[2]);
        assertEquals("2027-02-01", TravelPlanEdit.suggest(plan, "改到2027年2月1日", today)[2]);
    }

    @Test public void onlyUpdatesChangedFieldsAndRejectsImpossibleValues() {
        TourTravelPlanResult plan = view(1, "甲").getPlan();
        String[] fields = TravelPlanEdit.suggest(plan, "改名为「周五三天」", Calendar.getInstance());
        assertArrayEquals(new String[]{"周五三天", "东京", "", ""}, fields);
        assertEquals(Collections.singletonMap("plan_name", "周五三天"),
                new TravelPlanEdit(plan, fields[0], fields[1], "", "").changes);
        assertThrows(IllegalArgumentException.class, () -> new TravelPlanEdit(plan, "", "东京", "", "3"));
        assertThrows(IllegalArgumentException.class, () -> new TravelPlanEdit(plan, "台场", "东京", "", ""));
        assertThrows(IllegalArgumentException.class, () -> new TravelPlanEdit(plan, "台场", "东京", "2027-02-29", "1"));
        assertThrows(IllegalArgumentException.class, () -> new TravelPlanEdit(plan, "台场", "东京", "2027-01-01", ""));
        assertThrows(IllegalArgumentException.class, () -> new TravelPlanEdit(plan, "台场", "东京", "", "91"));
    }
}
