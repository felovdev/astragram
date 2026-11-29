package com.astragram.core.tasks;

/**
 * Computes the next time a reminder should fire for a deadline.
 *
 * <p>Schedules are "due time first, then every {@code repeatMinutes}": the first trigger is the
 * deadline itself, repeats continue while the task stays open. {@link #nextTrigger} never returns
 * an instant in the past and returns {@link #NO_TRIGGER} when nothing else will fire.</p>
 */
public final class ReminderEngine {

    public static final long NO_TRIGGER = 0L;

    private ReminderEngine() {
    }

    /**
     * @param dueAt          deadline in epoch millis, {@code <= 0} means "no deadline"
     * @param repeatMinutes  repeat interval, {@code <= 0} means "once"
     * @param nowMillis      current time
     * @return next trigger in epoch millis or {@link #NO_TRIGGER}
     */
    public static long nextTrigger(long dueAt, int repeatMinutes, long nowMillis) {
        if (dueAt <= 0) {
            return NO_TRIGGER;
        }
        if (repeatMinutes <= 0) {
            return dueAt > nowMillis ? dueAt : NO_TRIGGER;
        }
        long period = repeatMinutes * 60000L;
        if (period <= 0) {
            return dueAt > nowMillis ? dueAt : NO_TRIGGER;
        }
        if (dueAt > nowMillis) {
            return dueAt;
        }
        long elapsed = nowMillis - dueAt;
        long steps = elapsed / period;
        if (steps > (Long.MAX_VALUE - dueAt) / period) {
            return NO_TRIGGER;
        }
        long candidate = dueAt + steps * period;
        if (candidate < nowMillis) {
            if (candidate > Long.MAX_VALUE - period) {
                return NO_TRIGGER;
            }
            candidate += period;
        }
        return candidate <= 0 ? NO_TRIGGER : candidate;
    }

    /** {@code true} when a reminder exists at or after {@code now}. */
    public static boolean hasUpcoming(long dueAt, int repeatMinutes, long nowMillis) {
        return nextTrigger(dueAt, repeatMinutes, nowMillis) != NO_TRIGGER;
    }

    /** Builds the next {@code count} trigger instants (bounded, for UI previews and tests). */
    public static long[] plan(long dueAt, int repeatMinutes, long nowMillis, int count) {
        int limit = Math.max(0, Math.min(count, 100));
        long[] result = new long[limit];
        long cursor = nowMillis;
        for (int i = 0; i < limit; i++) {
            long next = nextTrigger(dueAt, repeatMinutes, cursor);
            if (next == NO_TRIGGER) {
                break;
            }
            result[i] = next;
            if (next == Long.MAX_VALUE) {
                break;
            }
            cursor = next + 1;
        }
        return result;
    }

    /** Time until the deadline; negative when already overdue. */
    public static long millisUntil(long dueAt, long nowMillis) {
        if (dueAt <= 0) {
            return Long.MAX_VALUE;
        }
        return dueAt - nowMillis;
    }
}
