package com.example.livecamera;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.concurrent.atomic.AtomicInteger;

public class AppFeedbackBarHelperTest {

    @Test
    public void initialStateIsActiveAndUnresolved() {
        AppFeedbackBarHelper.UndoSessionState state = new AppFeedbackBarHelper.UndoSessionState();
        assertTrue(state.isActive());
        assertFalse(state.isCommitted());
        assertFalse(state.isUndone());
        assertFalse(state.isDismissed());
    }

    @Test
    public void commitRunsExactlyOnceAndBlocksFutureCommitAndUndo() {
        AppFeedbackBarHelper.UndoSessionState state = new AppFeedbackBarHelper.UndoSessionState();
        AtomicInteger commitCount = new AtomicInteger(0);
        AtomicInteger undoCount = new AtomicInteger(0);

        if (state.triggerCommit()) {
            commitCount.incrementAndGet();
        }
        assertFalse(state.isActive());
        assertTrue(state.isCommitted());
        assertFalse(state.isUndone());
        assertTrue(state.isDismissed());

        // Double-trigger commit is idempotent
        assertFalse(state.triggerCommit());
        if (state.triggerCommit()) {
            commitCount.incrementAndGet();
        }

        // Commit cancels any future undo
        assertFalse(state.triggerUndo());
        if (state.triggerUndo()) {
            undoCount.incrementAndGet();
        }

        assertEquals(1, commitCount.get());
        assertEquals(0, undoCount.get());
        assertTrue(state.isCommitted());
        assertFalse(state.isUndone());
        assertTrue(state.isDismissed());
    }

    @Test
    public void undoRunsExactlyOnceAndBlocksFutureUndoAndCommit() {
        AppFeedbackBarHelper.UndoSessionState state = new AppFeedbackBarHelper.UndoSessionState();
        AtomicInteger commitCount = new AtomicInteger(0);
        AtomicInteger undoCount = new AtomicInteger(0);

        if (state.triggerUndo()) {
            undoCount.incrementAndGet();
        }
        assertFalse(state.isActive());
        assertTrue(state.isUndone());
        assertFalse(state.isCommitted());
        assertTrue(state.isDismissed());

        // Double-trigger undo is idempotent
        assertFalse(state.triggerUndo());
        if (state.triggerUndo()) {
            undoCount.incrementAndGet();
        }

        // Undo cancels any future commit
        assertFalse(state.triggerCommit());
        if (state.triggerCommit()) {
            commitCount.incrementAndGet();
        }

        assertEquals(1, undoCount.get());
        assertEquals(0, commitCount.get());
        assertTrue(state.isUndone());
        assertFalse(state.isCommitted());
        assertTrue(state.isDismissed());
    }

    @Test
    public void markDismissedDeactivatesSessionAndBlocksBothUndoAndCommit() {
        AppFeedbackBarHelper.UndoSessionState state = new AppFeedbackBarHelper.UndoSessionState();
        assertTrue(state.isActive());

        state.markDismissed();
        assertFalse(state.isActive());
        assertTrue(state.isDismissed());
        assertFalse(state.isCommitted());
        assertFalse(state.isUndone());

        assertFalse(state.triggerUndo());
        assertFalse(state.triggerCommit());
        assertFalse(state.isCommitted());
        assertFalse(state.isUndone());
    }

    @Test
    public void defaultDurationConstantsMatchContract() {
        assertEquals(3000L, AppFeedbackBarHelper.DEFAULT_DURATION_MS);
        assertEquals(4500L, AppFeedbackBarHelper.DEFAULT_UNDO_DURATION_MS);
        assertEquals(4, AppFeedbackBarHelper.Tone.values().length);
    }
}
