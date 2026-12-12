package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class TravelPlanCommandTest {
    @Test public void handlesExplicitManagementRequests() {
        assertEquals(TravelPlanCommand.LIST, TravelPlanCommand.parse("帮我查一下我的待出行计划"));
        assertEquals(TravelPlanCommand.CREATE, TravelPlanCommand.parse("新建一个「东京三日游」行程"));
        assertEquals("东京三日游", TravelPlanCommand.quotedName("新建一个「东京三日游」行程"));
        assertEquals(TravelPlanCommand.DELETE, TravelPlanCommand.parse("删除待出行计划「台场」"));
        assertEquals(TravelPlanCommand.ADD_STOP, TravelPlanCommand.parse("给台场行程新增一个站点"));
        assertEquals(TravelPlanCommand.REMOVE_STOP, TravelPlanCommand.parse("帮我从行程中移除第二站"));
    }

    @Test public void leavesPlanningAndQuestionsToExistingAssistant() {
        assertNull(TravelPlanCommand.parse("帮我看看行程怎么优化"));
        assertNull(TravelPlanCommand.parse("请不要删除行程"));
        assertNull(TravelPlanCommand.parse("查询行程附近的景点"));
        assertNull(TravelPlanCommand.parse("删除后怎么恢复计划？"));
        assertNull(TravelPlanCommand.parse("帮我加入待出行行程"));
        assertNull(TravelPlanCommand.parse("帮我查一下这部作品的取景地"));
    }
}
