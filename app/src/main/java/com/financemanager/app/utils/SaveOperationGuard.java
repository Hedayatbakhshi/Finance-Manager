package com.financemanager.app.utils;

/**
 * One-shot guard for save operations.
 *
 * <p>Kept in the ViewModel so it survives Fragment recreation. All save entry points
 * (normal save, explicit copy and dialog confirmation) share this guard, so a second
 * write cannot be started while one is already pending.</p>
 */
public final class SaveOperationGuard {

    private boolean inFlight;
    private long currentEventId = -1;
    private long consumedEventId = -1;
    private long nextEventId;

    /** Returns false when another save is already pending; the caller must then do nothing. */
    public synchronized boolean begin() {
        if (inFlight) {
            return false;
        }
        inFlight = true;
        return true;
    }

    /** Publishes a decision event for the currently pending save. */
    public synchronized long publishEvent() {
        currentEventId = ++nextEventId;
        return currentEventId;
    }

    /** True while the event has not been acted upon (e.g. after a rotation). */
    public synchronized boolean isPendingEvent(long eventId) {
        return eventId > 0 && eventId == currentEventId && consumedEventId != eventId;
    }

    /** Consumes an event exactly once; repeated calls (or stale events) are ignored. */
    public synchronized boolean consume(long eventId) {
        if (!isPendingEvent(eventId)) {
            return false;
        }
        consumedEventId = eventId;
        return true;
    }

    public synchronized boolean isInFlight() {
        return inFlight;
    }

    public synchronized void finish() {
        inFlight = false;
    }
}
