package com.liroureminder.reminders;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationType;

import org.junit.Test;

public final class EvaluationMessageFactoryTest {
    @Test
    public void examMessagesUseRequiredPortugueseOpenings() {
        Evaluation exam = evaluation(EvaluationType.EXAM);

        for (int days : new int[]{7, 5, 3}) {
            String message = EvaluationMessageFactory.create(exam, days);
            assertTrue(
                    message,
                    message.startsWith(
                            "Faltam " + days + " dias para a prova de Matemática — Prova bimestral."
                    )
            );
        }

        assertTrue(
                EvaluationMessageFactory.create(exam, 1).startsWith(
                        "É amanhã: prova de Matemática — Prova bimestral."
                )
        );
    }

    @Test
    public void seminarAlwaysGuidesTheNextSlideStep() {
        Evaluation seminar = evaluation(EvaluationType.SEMINAR);
        for (int days : new int[]{7, 5, 3, 1}) {
            String message = EvaluationMessageFactory.create(seminar, days);
            assertTrue(message, message.contains("seminário de Matemática"));
            assertTrue(message, message.contains("slides"));
        }
    }

    @Test
    public void presentationAndWorkHaveEquivalentActionableMessages() {
        String presentation = EvaluationMessageFactory.create(
                evaluation(EvaluationType.PRESENTATION), 3
        );
        assertTrue(presentation.startsWith("Faltam 3 dias para a apresentação de Matemática"));
        assertTrue(presentation.contains("Ensaie"));

        String work = EvaluationMessageFactory.create(evaluation(EvaluationType.WORK), 1);
        assertTrue(work.startsWith("É amanhã: entrega do trabalho de Matemática"));
        assertTrue(work.contains("revisão final"));
    }

    @Test
    public void equalTitleAndSubjectAreNotRepeated() {
        Evaluation evaluation = new Evaluation(
                1L, "Matemática", "Matemática", EvaluationType.EXAM,
                1_000_000L, null, true, 0L
        );
        String message = EvaluationMessageFactory.create(evaluation, 7);
        assertEquals(
                "Faltam 7 dias para a prova de Matemática. "
                        + "Comece revisando os conteúdos principais.",
                message
        );
    }

    @Test
    public void messagesContainNoMedicationGuidance() {
        for (EvaluationType type : EvaluationType.values()) {
            String message = EvaluationMessageFactory.create(evaluation(type), 3)
                    .toLowerCase();
            assertFalse(message.contains("medic"));
            assertFalse(message.contains("dose"));
            assertFalse(message.contains("tratamento"));
        }
    }

    @Test
    public void unsupportedAntecedenceIsRejected() {
        for (int days : new int[]{0, 2, 4, 6, 8, -1}) {
            try {
                EvaluationMessageFactory.create(evaluation(EvaluationType.EXAM), days);
                fail("Antecedência inválida aceita: " + days);
            } catch (IllegalArgumentException expected) {
                // Esperado.
            }
        }
    }

    private static Evaluation evaluation(EvaluationType type) {
        return new Evaluation(
                1L, "Prova bimestral", "Matemática", type,
                1_000_000L, "", true, 0L
        );
    }
}
