package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class BatchIdentifyQueueHelperTest {

    @Test
    public void setBatchCapsAtMaxSixAndSkipsNullBlankAndDuplicates() {
        BatchIdentifyQueueHelper helper = new BatchIdentifyQueueHelper();
        List<String> input = Arrays.asList(
                null,
                "   ",
                "content://media/1",
                "content://media/2",
                "content://media/1",
                "content://media/3",
                "content://media/4",
                "content://media/5",
                "content://media/6",
                "content://media/7",
                "content://media/8"
        );

        int added = helper.setBatchByKeys(input);
        assertEquals(BatchIdentifyQueueHelper.MAX_BATCH_SIZE, added);
        assertEquals(6, helper.size());
        assertFalse(helper.isEmpty());
        assertEquals(0, helper.getActiveIndex());
        assertNotNull(helper.getActiveItem());
        assertEquals("content://media/1", helper.getActiveItem().uriKey);
        assertEquals("content://media/6", helper.getItems().get(5).uriKey);
    }

    @Test
    public void statusTransitionsNextPendingAndProgressLabelWork() {
        BatchIdentifyQueueHelper helper = new BatchIdentifyQueueHelper();
        int added = helper.setBatchByKeys(Arrays.asList(
                "content://photo/a",
                "content://photo/b",
                "content://photo/c",
                "content://photo/d"
        ));
        assertEquals(4, added);
        assertEquals(0, helper.countCompleted());
        assertEquals(4, helper.countPending());
        assertTrue(helper.hasPending());
        assertEquals("多图连识队列 · 0/4 已完成", helper.formatProgressLabel());

        assertTrue(helper.markRunning(0));
        assertEquals(BatchIdentifyQueueHelper.ItemStatus.RUNNING, helper.getItems().get(0).status);
        assertEquals(1, helper.findNextPendingIndex());

        assertTrue(helper.markDone(0, "灌篮高手", "镰仓高校前站"));
        assertEquals(BatchIdentifyQueueHelper.ItemStatus.DONE, helper.getItems().get(0).status);
        assertEquals("灌篮高手", helper.getItems().get(0).summaryTitle);
        assertEquals("镰仓高校前站", helper.getItems().get(0).summaryLocation);
        assertEquals(1, helper.countCompleted());
        assertEquals(3, helper.countPending());

        assertTrue(helper.selectIndex(1));
        assertTrue(helper.markRunning(1));
        assertTrue(helper.markFailed(1, "网络超时"));
        assertEquals(BatchIdentifyQueueHelper.ItemStatus.FAILED, helper.getItems().get(1).status);
        assertEquals("网络超时", helper.getItems().get(1).errorMessage);
        assertEquals(2, helper.findNextPendingIndex());

        assertTrue(helper.selectIndex(2));
        assertTrue(helper.markDone(2, "你的名字", "须贺神社台阶"));
        assertEquals(2, helper.countCompleted());
        assertEquals(1, helper.countPending());
        assertEquals("多图连识队列 · 2/4 已完成", helper.formatProgressLabel());
        assertEquals(3, helper.findNextPendingIndex());

        assertTrue(helper.selectIndex(3));
        assertTrue(helper.markDone(3, "孤独摇滚", "下北泽 SHELTER"));
        assertEquals(3, helper.countCompleted());
        assertEquals(0, helper.countPending());
        assertFalse(helper.hasPending());
        assertEquals(-1, helper.findNextPendingIndex());
        assertEquals("多图连识队列 · 3/4 已完成", helper.formatProgressLabel());
    }

    @Test
    public void findNextPendingWrapsAroundAndClearResetsState() {
        BatchIdentifyQueueHelper helper = new BatchIdentifyQueueHelper();
        helper.setBatchByKeys(Arrays.asList(
                "content://photo/1",
                "content://photo/2",
                "content://photo/3"
        ));

        assertTrue(helper.selectIndex(2));
        assertTrue(helper.markDone(2, "作品C", "地点C"));
        assertEquals(0, helper.findNextPendingIndex());
        assertFalse(helper.selectIndex(-1));
        assertFalse(helper.selectIndex(9));

        helper.clear();
        assertTrue(helper.isEmpty());
        assertEquals(0, helper.size());
        assertEquals(-1, helper.getActiveIndex());
        assertNull(helper.getActiveItem());
        assertEquals(-1, helper.findNextPendingIndex());
        assertFalse(helper.hasPending());
        assertEquals("多图连识队列", helper.formatProgressLabel());

        assertEquals(0, helper.setBatch(Collections.emptyList()));
        assertTrue(helper.isEmpty());
    }
}
