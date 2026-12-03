package com.liroureminder.model;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;

public final class ModuleModelsTest {
    @Test
    public void routineActivityCopiesDoNotMutateTheOriginal() {
        RoutineActivity original = new RoutineActivity(
                0L, 1, "  Organizar a mesa  ", "   ", 8 * 60, 20, 30, true, 0L
        );
        assertEquals("Organizar a mesa", original.getTitle());
        assertNull(original.getFirstStep());
        assertNull(original.getRescueStep());
        assertEquals("organizar a mesa", original.getActivityGroupKey());
        assertFalse(original.isArchived());

        RoutineActivity saved = original
                .withId(10L)
                .withRevision(2L)
                .withActive(false)
                .withRescueStep("  Guardar só 1 item  ")
                .withWeekday(3)
                .withCreatedAt(123_456L)
                .withArchived(true);
        assertEquals(0L, original.getId());
        assertEquals(0L, original.getRevision());
        assertTrue(original.isActive());
        assertNull(original.getRescueStep());
        assertEquals(1, original.getWeekday());
        assertFalse(original.isArchived());

        assertEquals(10L, saved.getId());
        assertEquals(2L, saved.getRevision());
        assertFalse(saved.isActive());
        assertEquals("Guardar só 1 item", saved.getRescueStep());
        assertEquals(3, saved.getWeekday());
        assertEquals(123_456L, saved.getCreatedAt());
        assertTrue(saved.isArchived());
    }

    @Test
    public void routineActivityGroupKeyNormalizesWhitespaceAndCase() {
        assertEquals("estudar", RoutineActivity.normalizeGroupKey("  Estudar  "));
        assertEquals("estudar física", RoutineActivity.normalizeGroupKey("ESTUDAR   Física"));
        assertEquals("ler capítulo", RoutineActivity.normalizeGroupKey("\tLer\nCapítulo "));
        assertEquals("", RoutineActivity.normalizeGroupKey("   "));
        assertEquals("", RoutineActivity.normalizeGroupKey(null));

        RoutineActivity mon = new RoutineActivity(
                1L, 1, "Estudar", null, 9 * 60, 60, 30, true, 0L
        );
        RoutineActivity tue = new RoutineActivity(
                2L, 2, "  ESTUDAR ", null, 14 * 60, 45, 30, true, 0L
        );
        assertEquals(mon.getActivityGroupKey(), tue.getActivityGroupKey());
    }

    @Test
    public void routineDayStatusDualPathFollowupAndTerminalTransitions() {
        RoutineActivity activity = new RoutineActivity(
                4L, 1, "Estudar", "Abrir caderno", "Ler 1 parágrafo",
                9 * 60, 60, 30, true, 0L, 1_000L, false, null
        );

        // Pendente (não começou)
        RoutineDayStatus pending = new RoutineDayStatus(
                activity, "2026-12-01", false, false, false, false, false, null
        );
        assertTrue(pending.canNotifyStart());
        assertTrue(pending.canNotifyFollowup(true));
        assertTrue(pending.canNotifyFollowup(false));
        assertFalse(pending.isTerminal());
        assertFalse(pending.isDoneForDay());

        // Já começou (dual-path: depende da preferência followupAfterStartEnabled)
        RoutineDayStatus started = new RoutineDayStatus(
                activity, "2026-12-01", true, false, false, false, false, null
        );
        assertFalse(started.canNotifyStart());
        assertTrue(started.canNotifyFollowup(true));
        assertFalse(started.canNotifyFollowup(false));
        assertFalse(started.isTerminal());

        // Concluída normalmente
        RoutineDayStatus completed = new RoutineDayStatus(
                activity, "2026-12-01", true, true, false, false, false, null
        );
        assertFalse(completed.canNotifyStart());
        assertFalse(completed.canNotifyFollowup(true));
        assertTrue(completed.isTerminal());
        assertTrue(completed.isDoneForDay());

        // Modo Baixa Energia / Resgate
        RoutineDayStatus rescue = new RoutineDayStatus(
                activity, "2026-12-01", false, false, true, false, false, null
        );
        assertFalse(rescue.canNotifyStart());
        assertFalse(rescue.canNotifyFollowup(true));
        assertTrue(rescue.isTerminal());
        assertTrue(rescue.isDoneForDay());
        assertTrue(rescue.isRescueCompleted());

        // Não deu hoje (SKIPPED)
        RoutineDayStatus skipped = new RoutineDayStatus(
                activity, "2026-12-01", false, false, false, true, false, null
        );
        assertFalse(skipped.canNotifyStart());
        assertFalse(skipped.canNotifyFollowup(true));
        assertTrue(skipped.isTerminal());
        assertFalse(skipped.isDoneForDay());
        assertTrue(skipped.isSkipped());

        // Pausada pelo usuário hoje (PAUSED_BY_USER)
        RoutineDayStatus paused = new RoutineDayStatus(
                activity, "2026-12-01", true, false, false, false, true, null
        );
        assertFalse(paused.canNotifyStart());
        assertFalse(paused.canNotifyFollowup(true));
        assertTrue(paused.isTerminal());
        assertFalse(paused.isDoneForDay());
        assertTrue(paused.isPausedByUser());
    }

    @Test
    public void routineLogEntryActionsClassifyTerminalAndShowedUp() {
        assertFalse(RoutineLogEntry.Action.STARTED.isTerminalForDay());
        assertTrue(RoutineLogEntry.Action.STARTED.countsAsShowedUp());

        assertTrue(RoutineLogEntry.Action.COMPLETED.isTerminalForDay());
        assertTrue(RoutineLogEntry.Action.COMPLETED.countsAsShowedUp());

        assertTrue(RoutineLogEntry.Action.RESCUE_COMPLETED.isTerminalForDay());
        assertTrue(RoutineLogEntry.Action.RESCUE_COMPLETED.countsAsShowedUp());

        assertTrue(RoutineLogEntry.Action.SKIPPED.isTerminalForDay());
        assertFalse(RoutineLogEntry.Action.SKIPPED.countsAsShowedUp());

        assertTrue(RoutineLogEntry.Action.PAUSED_BY_USER.isTerminalForDay());
        assertFalse(RoutineLogEntry.Action.PAUSED_BY_USER.countsAsShowedUp());

        assertFalse(RoutineLogEntry.Action.SNOOZED.isTerminalForDay());
        assertFalse(RoutineLogEntry.Action.SNOOZED.countsAsShowedUp());

        RoutineLogEntry inApp = new RoutineLogEntry(
                1L, 5L, "2026-12-01", RoutineLogEntry.Action.RESCUE_COMPLETED,
                RoutineLogEntry.ReminderType.IN_APP, 500L
        );
        assertEquals(RoutineLogEntry.Action.RESCUE_COMPLETED, inApp.getAction());
        assertEquals(RoutineLogEntry.ReminderType.IN_APP, inApp.getReminderType());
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
    public void evaluationAllowsOptionalSubjectAndTracksNewFields() {
        Evaluation noSubject = new Evaluation(
                1L, "Entrega de relatório", null, EvaluationType.WORK,
                1_000_000L, null, true, 0L
        );
        assertEquals("", noSubject.getSubject());
        assertFalse(noSubject.hasSubject());
        assertEquals(Evaluation.DEFAULT_REMINDER_HOUR_MINUTES, noSubject.getReminderHourMinutes());
        assertFalse(noSubject.isArchived());
        assertFalse(noSubject.isCompleted());
        assertNull(noSubject.getCompletedAt());

        Evaluation blankSubject = new Evaluation(
                2L, "Seminário final", "   ", EvaluationType.SEMINAR,
                2_000_000L, "Observação", true, 1L, 500L, false, 18 * 60 + 30, 999L
        );
        assertEquals("", blankSubject.getSubject());
        assertFalse(blankSubject.hasSubject());
        assertEquals(18 * 60 + 30, blankSubject.getReminderHourMinutes());
        assertTrue(blankSubject.isCompleted());
        assertEquals(Long.valueOf(999L), blankSubject.getCompletedAt());
    }

    @Test
    public void evaluationMilestoneValidatesAndCopiesCleanly() {
        EvaluationMilestone milestone = new EvaluationMilestone(
                0L, 3L, "  Montar slides  ", 1, false, null
        );
        assertEquals("Montar slides", milestone.getTitle());
        assertFalse(milestone.isCompleted());
        assertNull(milestone.getCompletedAt());

        EvaluationMilestone done = milestone.withId(11L).withCompleted(true, 5_000L);
        assertEquals(11L, done.getId());
        assertTrue(done.isCompleted());
        assertEquals(Long.valueOf(5_000L), done.getCompletedAt());

        EvaluationMilestone undone = done.withCompleted(false, 9_000L);
        assertFalse(undone.isCompleted());
        assertNull(undone.getCompletedAt());
    }

    @Test
    public void historyModelsExposeExpectedSummaryValues() {
        RoutineActivity a = new RoutineActivity(1L, 1, "Estudar", null, 540, 30, 30, true, 0L);
        RoutineHistoryGroup group = new RoutineHistoryGroup(
                "estudar", "Estudar", Collections.singletonList(a),
                new LinkedHashSet<>(Arrays.asList(1, 3, 5)), 1_000L,
                Collections.<RoutineLogEntry>emptyList(), true
        );
        assertEquals("estudar", group.getGroupKey());
        assertEquals(3, group.getScheduledWeekdays().size());
        assertTrue(group.hasActiveActivity());

        MedicationDaySummary summary = new MedicationDaySummary("2026-12-01", 2, 1);
        assertTrue(summary.hasTaken());
        assertTrue(summary.hasAnyRecord());
        assertEquals(2, summary.getTakenCount());
        assertEquals(1, summary.getSnoozedCount());

        MedicationDaySummary snoozeOnly = new MedicationDaySummary("2026-12-02", 0, 1);
        assertFalse(snoozeOnly.hasTaken());
        assertTrue(snoozeOnly.hasAnyRecord());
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
    public void terminalRoutineStatesCannotKeepPendingSnooze() {
        final RoutineActivity activity = new RoutineActivity(
                4L, 1, "Atividade", null, 0, 10, 30, true, 0L
        );
        final RoutineDayStatus.PendingSnooze snooze = new RoutineDayStatus.PendingSnooze(
                4L, "2026-12-01", 2_000L, 1_000L, 500L, 3, 0L
        );
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new RoutineDayStatus(activity, "2026-12-01", true, true, snooze);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new RoutineDayStatus(activity, "2026-12-01", false, false, true, false, false, snooze);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new RoutineDayStatus(activity, "2026-12-01", false, false, false, true, false, snooze);
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new RoutineDayStatus(activity, "2026-12-01", true, false, false, false, true, snooze);
            }
        });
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
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new Evaluation(
                        1L, "Prova", null, EvaluationType.EXAM, 1_000L, "", true, 0L,
                        0L, false, 1440, null
                );
            }
        });
        assertIllegalArgument(new Runnable() {
            @Override
            public void run() {
                new EvaluationMilestone(0L, 1L, "   ", 0, false, null);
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
