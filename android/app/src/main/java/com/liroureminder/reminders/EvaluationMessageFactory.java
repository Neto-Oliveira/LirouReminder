package com.liroureminder.reminders;

import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationReminder;
import com.liroureminder.model.EvaluationType;

import java.util.Objects;

public final class EvaluationMessageFactory {
    private EvaluationMessageFactory() {
    }

    public static String create(Evaluation evaluation, int daysBefore) {
        Objects.requireNonNull(evaluation, "Informe a avaliação.");
        return create(
                evaluation.getType(), evaluation.getTitle(), evaluation.getSubject(), daysBefore
        );
    }

    public static String create(
            EvaluationType type,
            String title,
            String subject,
            int daysBefore
    ) {
        Objects.requireNonNull(type, "Informe o tipo da avaliação.");
        if (!EvaluationReminder.isAllowedDaysBefore(daysBefore)) {
            throw new IllegalArgumentException("O lembrete deve ser de 7, 5, 3 ou 1 dia antes.");
        }
        String cleanTitle = requireText(title, "Informe o título da avaliação.");
        String cleanSubject = requireText(subject, "Informe a disciplina ou o assunto.");
        String topic = cleanTitle.equalsIgnoreCase(cleanSubject)
                ? cleanSubject
                : cleanSubject + " — " + cleanTitle;

        String opening;
        if (daysBefore == 1) {
            opening = tomorrowOpening(type) + topic + ". ";
        } else {
            opening = "Faltam " + daysBefore + " dias para " + futureOpening(type) + topic + ". ";
        }
        return opening + guidance(type, daysBefore);
    }

    private static String futureOpening(EvaluationType type) {
        switch (type) {
            case EXAM:
                return "a prova de ";
            case SEMINAR:
                return "o seminário de ";
            case PRESENTATION:
                return "a apresentação de ";
            case WORK:
                return "a entrega do trabalho de ";
            default:
                throw new IllegalArgumentException("Tipo de avaliação desconhecido: " + type);
        }
    }

    private static String tomorrowOpening(EvaluationType type) {
        switch (type) {
            case EXAM:
                return "É amanhã: prova de ";
            case SEMINAR:
                return "É amanhã: seminário de ";
            case PRESENTATION:
                return "É amanhã: apresentação de ";
            case WORK:
                return "É amanhã: entrega do trabalho de ";
            default:
                throw new IllegalArgumentException("Tipo de avaliação desconhecido: " + type);
        }
    }

    private static String guidance(EvaluationType type, int daysBefore) {
        switch (type) {
            case EXAM:
                switch (daysBefore) {
                    case 7:
                        return "Comece revisando os conteúdos principais.";
                    case 5:
                        return "Resolva exercícios e marque as dúvidas.";
                    case 3:
                        return "Faça uma revisão leve e organize o material.";
                    default:
                        return "Deixe o material separado e revise com tranquilidade.";
                }
            case SEMINAR:
                switch (daysBefore) {
                    case 7:
                        return "Comece pela estrutura dos slides e divida as próximas etapas.";
                    case 5:
                        return "Avance os slides e revise a ordem do conteúdo.";
                    case 3:
                        return "Finalize os slides e ensaie a apresentação.";
                    default:
                        return "Deixe os slides prontos e faça um último ensaio.";
                }
            case PRESENTATION:
                switch (daysBefore) {
                    case 7:
                        return "Defina o roteiro e comece pela primeira parte da preparação.";
                    case 5:
                        return "Monte o material e revise a sequência das ideias.";
                    case 3:
                        return "Ensaie a apresentação e ajuste os pontos principais.";
                    default:
                        return "Faça um último ensaio e deixe o material separado.";
                }
            case WORK:
                switch (daysBefore) {
                    case 7:
                        return "Divida o trabalho em etapas e comece pela primeira.";
                    case 5:
                        return "Avance uma etapa e registre o que ainda falta.";
                    case 3:
                        return "Revise o conteúdo e prepare a versão final.";
                    default:
                        return "Faça a revisão final e deixe a entrega organizada.";
                }
            default:
                throw new IllegalArgumentException("Tipo de avaliação desconhecido: " + type);
        }
    }

    private static String requireText(String value, String message) {
        Objects.requireNonNull(value, message);
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return trimmed;
    }
}
