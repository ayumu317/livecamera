package com.example.livecamera;

import static androidx.test.espresso.Espresso.onView;
import static androidx.test.espresso.assertion.ViewAssertions.matches;
import static androidx.test.espresso.matcher.RootMatchers.isDialog;
import static androidx.test.espresso.matcher.ViewMatchers.isDisplayed;
import static androidx.test.espresso.matcher.ViewMatchers.withText;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.test.core.app.ActivityScenario;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.android.material.button.MaterialButton;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

@RunWith(AndroidJUnit4.class)
public class Stage4FeedbackAndBackupTest {

    @Test
    public void glassFeedbackBarShowsAndTriggersUndoWithoutCommit() {
        AtomicBoolean undoCalled = new AtomicBoolean(false);
        AtomicBoolean commitCalled = new AtomicBoolean(false);

        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            scenario.onActivity(activity -> {
                AppFeedbackBarHelper.Handle handle = AppFeedbackBarHelper.showUndo(
                        activity,
                        "已移出「下北泽 SHELTER」",
                        "撤销",
                        AppFeedbackBarHelper.DEFAULT_UNDO_DURATION_MS,
                        () -> undoCalled.set(true),
                        () -> commitCalled.set(true)
                );
                assertNotNull("Expected non-null feedback handle", handle);
                assertTrue("Expected feedback bar handle to report showing", handle.isShowing());

                View barCard = activity.findViewById(R.id.cardAppFeedbackBar);
                TextView tvMessage = activity.findViewById(R.id.tvFeedbackMessage);
                MaterialButton btnAction = activity.findViewById(R.id.btnFeedbackAction);

                assertNotNull("Expected cardAppFeedbackBar in activity content", barCard);
                assertNotNull("Expected tvFeedbackMessage", tvMessage);
                assertNotNull("Expected btnFeedbackAction", btnAction);
                assertEquals("已移出「下北泽 SHELTER」", tvMessage.getText().toString());
                assertEquals(View.VISIBLE, btnAction.getVisibility());
                assertEquals("撤销", btnAction.getText().toString());

                btnAction.performClick();

                assertTrue("Clicking 撤销 must invoke undo callback", undoCalled.get());
                assertFalse("Commit callback must NOT run after undo", commitCalled.get());
                assertFalse("Handle must no longer report showing after undo", handle.isShowing());

                // Dismissing afterwards with commitPendingIfAny=true must still not run commit
                handle.dismiss(true);
                assertFalse("Commit callback must remain uninvoked after dismiss(true)", commitCalled.get());
            });
        }
    }

    @Test
    public void settingsDisplaysDiaryBackupRowAndOpensBackupSheet() {
        try (ActivityScenario<SettingsActivity> scenario = ActivityScenario.launch(SettingsActivity.class)) {
            scenario.onActivity(activity -> {
                View rowBackup = activity.findViewById(R.id.rowDiaryBackupRestore);
                assertNotNull("Expected rowDiaryBackupRestore in SettingsActivity", rowBackup);
                assertEquals(View.VISIBLE, rowBackup.getVisibility());

                TextView tvTitle = rowBackup.findViewById(R.id.tvSettingTitle);
                TextView tvBadge = rowBackup.findViewById(R.id.tvSettingBadge);
                assertNotNull(tvTitle);
                assertNotNull(tvBadge);
                assertEquals("手帐完整备份与恢复", tvTitle.getText().toString());
                assertEquals(View.VISIBLE, tvBadge.getVisibility());
                assertEquals("安全", tvBadge.getText().toString());

                PilgrimBackupSheet.show(
                        activity,
                        3,
                        2,
                        new PilgrimBackupSheet.Callbacks() {
                            @Override
                            public void onRequestExportZip() {
                            }

                            @Override
                            public void onRequestImportBackup() {
                            }
                        }
                );
            });

            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            onView(withText("巡礼手帐备份与恢复"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("导出完整备份 (.zip)"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
            onView(withText("从备份恢复 (.zip / .json)"))
                    .inRoot(isDialog())
                    .check(matches(isDisplayed()));
        }
    }

    @Test
    public void diaryUndoDeleteRestoresRecordInPlace() throws Exception {
        try (ActivityScenario<PilgrimDiaryActivity> scenario = ActivityScenario.launch(PilgrimDiaryActivity.class)) {
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();
            SystemClock.sleep(500L);
            InstrumentationRegistry.getInstrumentation().waitForIdleSync();

            scenario.onActivity(activity -> {
                try {
                    PilgrimRecord first = new PilgrimRecord();
                    first.id = -201;
                    first.animeName = "孤独摇滚！（离线样例）";
                    first.locationName = "下北泽 SHELTER";
                    first.description = "撤销删除测试样例 1";
                    first.timestamp = 1789900000000L;

                    PilgrimRecord second = new PilgrimRecord();
                    second.id = -202;
                    second.animeName = "灌篮高手（离线样例）";
                    second.locationName = "镰仓高校前平交道";
                    second.description = "撤销删除测试样例 2";
                    second.timestamp = 1789800000000L;

                    Method renderMethod = PilgrimDiaryActivity.class.getDeclaredMethod("renderRecords", List.class);
                    renderMethod.setAccessible(true);
                    renderMethod.invoke(activity, Arrays.asList(first, second));

                    LinearLayout rows = activity.findViewById(R.id.layoutDiaryRecords);
                    assertNotNull("Expected layoutDiaryRecords", rows);
                    assertEquals(2, rows.getChildCount());

                    Method deleteMethod = PilgrimDiaryActivity.class.getDeclaredMethod("deleteRecord", PilgrimRecord.class);
                    deleteMethod.setAccessible(true);
                    deleteMethod.invoke(activity, first);

                    assertEquals("Optimistic delete should immediately drop row count to 1", 1, rows.getChildCount());

                    View barCard = activity.findViewById(R.id.cardAppFeedbackBar);
                    TextView tvMessage = activity.findViewById(R.id.tvFeedbackMessage);
                    MaterialButton btnAction = activity.findViewById(R.id.btnFeedbackAction);
                    assertNotNull("Expected undo feedback bar to be attached", barCard);
                    assertNotNull(tvMessage);
                    assertNotNull(btnAction);
                    assertTrue(
                            "Expected undo message to mention deleted record, got: " + tvMessage.getText(),
                            tvMessage.getText().toString().contains("孤独摇滚")
                    );
                    assertEquals(View.VISIBLE, btnAction.getVisibility());
                    assertEquals("撤销", btnAction.getText().toString());

                    btnAction.performClick();

                    assertEquals("Undo must restore layoutDiaryRecords back to 2 rows", 2, rows.getChildCount());

                    Field recordsField = PilgrimDiaryActivity.class.getDeclaredField("currentRecords");
                    recordsField.setAccessible(true);
                    List<?> currentList = (List<?>) recordsField.get(activity);
                    assertNotNull(currentList);
                    assertEquals("currentRecords should be restored to 2 entries", 2, currentList.size());
                    PilgrimRecord restoredFirst = (PilgrimRecord) currentList.get(0);
                    assertEquals(
                            "Restored record should return to its original index",
                            first.animeName,
                            restoredFirst.animeName
                    );

                    Field pendingField = PilgrimDiaryActivity.class.getDeclaredField("pendingDeleteState");
                    pendingField.setAccessible(true);
                    assertNull("Pending delete state must be cleared after undo so no DB commit leaks",
                            pendingField.get(activity));

                    AppFeedbackBarHelper.dismissActive(activity, false);
                } catch (Exception e) {
                    throw new AssertionError("Failed diary undo delete verification", e);
                }
            });
        }
    }
}
