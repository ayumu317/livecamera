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
        assertNull(TravelPlanCommand.parse("把当前识别的机位加入东京行程"));
        assertNull(TravelPlanCommand.parse("帮我查一下这部作品的取景地"));
    }

    @Test public void stopRequestsNeverOfferWholePlanDeletion() {
        assertEquals(TravelPlanCommand.REMOVE_STOP, TravelPlanCommand.parse("从我的台场行程里移除水之广场"));
        assertEquals(TravelPlanCommand.REMOVE_STOP, TravelPlanCommand.parse("把神田神社从行程中删除"));
        assertEquals(TravelPlanCommand.REMOVE_STOP, TravelPlanCommand.parse("删除计划里的第二站"));
        assertEquals(TravelPlanCommand.ADD_STOP, TravelPlanCommand.parse("把秋叶原加入东京行程"));
        assertEquals(TravelPlanCommand.ADD_STOP, TravelPlanCommand.parse("在行程里添加东京塔"));
    }

    @Test public void quotedTitlesAndQuestionsDoNotChangeTheAction() {
        assertEquals(TravelPlanCommand.LIST, TravelPlanCommand.parse("查看行程「东京天气」"));
        assertEquals(TravelPlanCommand.DELETE, TravelPlanCommand.parse("删除待出行计划「镰仓机位」"));
        assertEquals(TravelPlanCommand.CREATE, TravelPlanCommand.parse("新建计划「秋叶原站点」"));
        assertEquals(TravelPlanCommand.LIST, TravelPlanCommand.parse("查看计划「删除测试」"));
        assertEquals(TravelPlanCommand.MANAGE, TravelPlanCommand.parse("管理我的待出行计划"));
        assertNull(TravelPlanCommand.parse("先别删除我的行程"));
        assertEquals(TravelPlanCommand.LIST, TravelPlanCommand.parse("可以帮我查询我的行程吗？"));
        assertNull(TravelPlanCommand.parse("我能删除行程吗？"));
        assertNull(TravelPlanCommand.parse("如果删除行程会怎样？"));
        assertNull(TravelPlanCommand.parse("取消新增待出行计划"));
        assertNull(TravelPlanCommand.parse("查询一下行程的开放时间"));
    }
}
