package com.financemanager.app.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotSame;
import static org.junit.Assert.assertTrue;

import com.financemanager.app.data.entity.TransactionEntity;

import org.junit.Test;

/** Real behaviour of the one-shot save controller used by Save, Copy and the dialog. */
public class SaveOperationGuardTest {

    @Test
    public void rapidSecondClickCannotStartAnotherSave() {
        SaveOperationGuard guard = new SaveOperationGuard();
        assertTrue(guard.begin());
        assertFalse("the second click must be ignored", guard.begin());
        guard.finish();
        assertTrue("a new operation is allowed after completion", guard.begin());
    }

    @Test
    public void duplicateButtonCannotStartASecondWriteWhileSaveIsPending() {
        SaveOperationGuard guard = new SaveOperationGuard();
        assertTrue(guard.begin()); // Save starts the duplicate check
        long eventId = guard.publishEvent();
        assertTrue(guard.isPendingEvent(eventId));
        assertFalse("copy must share the same gate", guard.begin());
        assertTrue(guard.consume(eventId));
        guard.finish();
        assertTrue(guard.begin());
    }

    @Test
    public void pendingDecisionSurvivesFragmentRecreationUntilResolved() {
        SaveOperationGuard guard = new SaveOperationGuard();
        guard.begin();
        long eventId = guard.publishEvent();

        // The ViewModel survives rotation; the event is still pending for the new Fragment.
        assertTrue(guard.isPendingEvent(eventId));
        assertTrue(guard.isPendingEvent(eventId));
        assertTrue(guard.consume(eventId));
        assertFalse(guard.isPendingEvent(eventId));
        assertFalse("a second callback must not resolve it again", guard.consume(eventId));
    }

    @Test
    public void failOpenCommitsExactlyOnce() {
        SaveOperationGuard guard = new SaveOperationGuard();
        int commits = 0;
        guard.begin();
        long eventId = guard.publishEvent(); // SAVE decision after a query error
        if (guard.consume(eventId)) {
            commits++;
        }
        if (guard.consume(eventId)) {
            commits++;
        }
        assertEquals(1, commits);
    }

    @Test
    public void saveErrorReleasesBusyStateAndAllowsRetry() {
        SaveOperationGuard guard = new SaveOperationGuard();
        assertTrue(guard.begin());
        long firstEventId = guard.publishEvent();
        assertTrue(guard.consume(firstEventId));

        // Repository reports a failed write: the ViewModel releases the guard and publishes
        // the failed result. The UI unlocks its buttons, so a second attempt must be accepted.
        guard.finish();
        assertFalse("busy state must be cleared on error", guard.isInFlight());
        assertTrue("the user must be able to retry", guard.begin());

        long retryEventId = guard.publishEvent();
        assertTrue("the retry is a fresh, unconsumed operation",
                guard.isPendingEvent(retryEventId));
        assertNotEquals(firstEventId, retryEventId);
        guard.finish();
    }

    @Test
    public void snapshotKeepsTheValuesCapturedWhenSaveStarted() {
        TransactionEntity source = new TransactionEntity();
        source.id = 7L;
        source.title = "Coffee";
        source.amountMinor = 50_000L;
        source.accountId = 1L;
        source.date = 1_000L;

        SaveSnapshot snapshot = new SaveSnapshot(source, false, false, "AFN");
        assertNotSame(source, snapshot.entity);

        // Simulate the user typing in the form after the check started.
        source.title = "Changed";
        source.amountMinor = 99_999L;
        source.accountId = 2L;

        assertEquals("Coffee", snapshot.entity.title);
        assertEquals(50_000L, snapshot.entity.amountMinor);
        assertEquals(1L, snapshot.entity.accountId);
        assertEquals(7L, snapshot.entity.id);
        assertEquals("AFN", snapshot.currency);
        assertFalse(snapshot.copy);
    }
}
