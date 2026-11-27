package com.liroureminder.reminders;

public final class SnoozeTiming {
    private static final long BOOT_REFERENCE_TOLERANCE_MILLIS = 60_000L;

    private SnoozeTiming() {
    }

    public static Result reconcile(
            long storedTriggerElapsed,
            long reminderScheduledFor,
            long storedBootReference,
            int storedBootCount,
            long nowWall,
            long nowElapsed,
            int currentBootCount,
            boolean definitelySameBoot,
            boolean definitelyNewBoot
    ) {
        long currentBootReference = Math.subtractExact(nowWall, nowElapsed);
        boolean sameBoot = isSameBoot(
                storedBootReference,
                storedBootCount,
                currentBootReference,
                currentBootCount,
                definitelySameBoot,
                definitelyNewBoot
        );
        if (sameBoot) {
            return new Result(
                    Math.max(nowElapsed, storedTriggerElapsed),
                    storedBootReference,
                    storedBootCount
            );
        }

        long remainingWall = Math.max(0L, Math.subtractExact(reminderScheduledFor, nowWall));
        return new Result(
                Math.addExact(nowElapsed, remainingWall),
                currentBootReference,
                currentBootCount
        );
    }

    private static boolean isSameBoot(
            long storedBootReference,
            int storedBootCount,
            long currentBootReference,
            int currentBootCount,
            boolean definitelySameBoot,
            boolean definitelyNewBoot
    ) {
        if (definitelyNewBoot) {
            return false;
        }
        if (definitelySameBoot) {
            return true;
        }
        if (storedBootCount >= 0 && currentBootCount >= 0) {
            return storedBootCount == currentBootCount;
        }
        long difference = Math.subtractExact(currentBootReference, storedBootReference);
        return Math.abs(difference) <= BOOT_REFERENCE_TOLERANCE_MILLIS;
    }

    public static final class Result {
        private final long triggerElapsedRealtime;
        private final long bootReference;
        private final int bootCount;

        Result(long triggerElapsedRealtime, long bootReference, int bootCount) {
            this.triggerElapsedRealtime = triggerElapsedRealtime;
            this.bootReference = bootReference;
            this.bootCount = bootCount;
        }

        public long getTriggerElapsedRealtime() {
            return triggerElapsedRealtime;
        }

        public long getBootReference() {
            return bootReference;
        }

        public int getBootCount() {
            return bootCount;
        }
    }
}
