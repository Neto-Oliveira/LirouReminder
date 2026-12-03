package com.liroureminder.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

public final class ModuleModelsTest {
    @Test
    public void routineActivityCopiesDoNotMutateTheOriginal() {
        RoutineActivity original = new RoutineActivity(
                0L, 1, "  Organizar a mesa  ", "   ", 8 * 60, 20, 30, true, 0L
        );
        assertEquals("Organizar a mesa", original.getTitle());
        assertNull(original.getFirstStep());

        RoutineActivity saved = original.withId(10L).withRevision(2L).withActive(false);
        assertEquals(0L, original.getId());
        assertEquals(0L, original.getRevision());
        assertTrue(original.isActive());
        assertEquals(10L, saved.getId());
        assertEquals(2L, saved.getRevision());
        assertFalse(saved.isActive());
    }

    @Test
    public void pendingSnoozeTimingCopyPreservesIdentityAndRevision() {
        RoutineDayStatus.PendingSnooze original = new RoutineDayStatus.PendingSnooze(
                4L, "2026-12-01", 2_000L, 1_000L, 500L, 3, 7L
        );
        RoutineDayStatus.PendingSnooze updated = original.withTiming(1_500L, 600L, 4);
        assertEquals(1_000L, original.getTriggerElapsedRealtime());
        assertEquals(1_500L, updated.getTriggerElapsedRealtime());
        assertEquals(4L, updated.getActivityId());
        assertEquals("2026-12-01", updated.getOccurrenceDate());
        assertEquals(7L, updated.getRevision());
    }

    @Test
    public void evaluationReminderFiredCopyKeepsOriginalUnfired() {
        EvaluationReminder original = new EvaluationReminder(
                2L, 1L, 7, 1_000L, "evaluation:1:revision:0:days:7", null, 0L
        );
        EvaluationReminder fired = original.markFired(1_500L);
        assertFalse(original.isFired());
        assertNull(original.getFiredAt());
        assertTrue(fired.isFired());
        assertEquals(Long.valueOf(1_500L), fired.getFiredAt());
    }

    @Test
    public void completedRoutineCannotKeepPendingSnooze() {
        RoutineActivity activity = new RoutineActivity(
                4L, 1, "Atividade", null, 0, 10, 30, true, 0L
        );
        RoutineDayStatus.PendingSnooze snooze = new RoutineDayStatus.PendingSnooze(
                4L, "2026-12-01", 2_000L, 1_000L, 500L, 3, 0L
        );
        try {
            new RoutineDayStatus(activity, "2026-12-01", true, true, snooze);
            fail("Uma ocorrência concluída não deve manter adiamento pendente.");
        } catch (IllegalArgumentException expected) {
            // Esperado.
        }
    }

    @Test
    public void invalidModelConstraintsAreRejected() {
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new RoutineActivity(0L, 0, "Atividade", null, 0, 10, 30, true, 0L);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new RoutineActivity(0L, 1, "Atividade", null, 1440, 10, 30, true, 0L);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new RoutineActivity(0L, 1, "Atividade", null, 0, 0, 30, true, 0L);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new EvaluationReminder(
                        0L, 1L, 2, 1_000L, "key", null, 0L
                );
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new RoutineLogEntry(
                        0L, 1L, "01/12/2026", RoutineLogEntry.Action.STARTED,
                        RoutineLogEntry.ReminderType.START, 0L
                );
            }
        });
    }

    private static void assertIllegalArgument(Runnable runnable) {
        try {
            runnable.run();
            fail("Era esperada IllegalArgumentException.");
        } catch (IllegalArgumentException expected) {
            // Esperado.
        }
    }
}
