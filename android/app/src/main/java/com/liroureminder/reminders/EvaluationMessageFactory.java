package com.liroureminder.reminders;

import com.liroureminder.model.Evaluation;
import com.liroureminder.model.EvaluationReminder;
import com.liroureminder.model.EvaluationType;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class EvaluationMessageFactory {
    private static final List<String> EXAM_MILESTONES = Collections.unmodifiableList(Arrays.asList(
            "Revisar tópicos",
            "Fazer exercícios",
            "Revisão final"
    ));
    private static final List<String> SEMINAR_MILESTONES = Collections.unmodifiableList(Arrays.asList(
            "Definir roteiro",
            "Montar slides",
            "Ensaiar apresentação"
    ));
    private static final List<String> PRESENTATION_MILESTONES = Collections.unmodifiableList(Arrays.asList(
            "Estruturar pontos-chave",
            "Preparar apoio visual",
            "Treinar fala"
    ));
    private static final List<String> WORK_MILESTONES = Collections.unmodifiableList(Arrays.asList(
            "Dividir entregas",
            "Fazer primeira versão",
            "Revisar e finalizar"
    ));

    private EvaluationMessageFactory() {
    }

    /** Templates padrão de micro-etapas sugeridas ao criar uma avaliação ou entrega. */
    public static List<String> defaultMilestones(EvaluationType type) {
        Objects.requireNonNull(type, "Informe o tipo da avaliação.");
        switch (type) {
            case EXAM:
                return EXAM_MILESTONES;
            case SEMINAR:
                return SEMINAR_MILESTONES;
            case PRESENTATION:
                return PRESENTATION_MILESTONES;
            case WORK:
                return WORK_MILESTONES;
            default:
                throw new IllegalArgumentException("Tipo de avaliação desconhecido: " + type);
        }
    }

    public static String create(Evaluation evaluation, int daysBefore) {
        return create(evaluation, daysBefore, null);
    }

    public static String create(
            Evaluation evaluation,
            int daysBefore,
            String nextPendingMilestoneTitle
    ) {
        Objects.requireNonNull(evaluation, "Informe a avaliação.");
        return create(
                evaluation.getType(),
                evaluation.getTitle(),
                evaluation.getSubject(),
                daysBefore,
                nextPendingMilestoneTitle
        );
    }

    public static String create(
            EvaluationType type,
            String title,
            String subject,
            int daysBefore
    ) {
        return create(type, title, subject, daysBefore, null);
    }

    public static String create(
            EvaluationType type,
            String title,
            String subject,
            int daysBefore,
            String nextPendingMilestoneTitle
    ) {
        Objects.requireNonNull(type, "Informe o tipo da avaliação.");
        if (!EvaluationReminder.isAllowedDaysBefore(daysBefore)) {
            throw new IllegalArgumentException("O lembrete deve ser de 7, 5, 3 ou 1 dia antes.");
        }
        String cleanTitle = requireText(title, "Informe o título da avaliação.");
        String cleanSubject = normalizeOptional(subject);
        String cleanMilestone = normalizeOptional(nextPendingMilestoneTitle);

        String opening = buildOpening(type, cleanTitle, cleanSubject, daysBefore);
        String body = guidance(type, daysBefore);
        if (cleanMilestone != null) {
            String suffix = cleanMilestone.endsWith(".")
                    || cleanMilestone.endsWith("!")
                    || cleanMilestone.endsWith("?")
                    ? cleanMilestone
                    : cleanMilestone + ".";
            return opening + body + " Próximo passo: " + suffix;
        }
        return opening + body;
    }

    private static String buildOpening(
            EvaluationType type,
            String cleanTitle,
            String cleanSubject,
            int daysBefore
    ) {
        if (cleanSubject == null) {
            if (startsWithTypeWord(cleanTitle, type)) {
                return daysBefore == 1
                        ? "É amanhã: " + cleanTitle + ". "
                        : "Faltam " + daysBefore + " dias para " + cleanTitle + ". ";
            }
            return daysBefore == 1
                    ? tomorrowOpeningNoSubject(type) + cleanTitle + ". "
                    : "Faltam " + daysBefore + " dias para "
                            + futureOpeningNoSubject(type) + cleanTitle + ". ";
        }

        if (cleanTitle.equalsIgnoreCase(cleanSubject)) {
            return daysBefore == 1
                    ? tomorrowOpening(type) + cleanSubject + ". "
                    : "Faltam " + daysBefore + " dias para "
                            + futureOpening(type) + cleanSubject + ". ";
        }

        if (containsIgnoreCase(cleanTitle, cleanSubject)) {
            if (startsWithTypeWord(cleanTitle, type)) {
                return daysBefore == 1
                        ? "É amanhã: " + cleanTitle + ". "
                        : "Faltam " + daysBefore + " dias para " + cleanTitle + ". ";
            }
            return daysBefore == 1
                    ? tomorrowOpening(type) + cleanTitle + ". "
                    : "Faltam " + daysBefore + " dias para "
                            + futureOpening(type) + cleanTitle + ". ";
        }

        String topic = cleanSubject + " — " + cleanTitle;
        return daysBefore == 1
                ? tomorrowOpening(type) + topic + ". "
                : "Faltam " + daysBefore + " dias para " + futureOpening(type) + topic + ". ";
    }

    private static boolean containsIgnoreCase(String text, String part) {
        return text.toLowerCase(Locale.ROOT).contains(part.toLowerCase(Locale.ROOT));
    }

    private static boolean startsWithTypeWord(String title, EvaluationType type) {
        String lower = title.toLowerCase(Locale.ROOT);
        switch (type) {
            case EXAM:
                return lower.startsWith("prova") || lower.startsWith("avaliação")
                        || lower.startsWith("avaliacao") || lower.startsWith("exame");
            case SEMINAR:
                return lower.startsWith("seminário") || lower.startsWith("seminario");
            case PRESENTATION:
                return lower.startsWith("apresentação") || lower.startsWith("apresentacao");
            case WORK:
                return lower.startsWith("trabalho") || lower.startsWith("entrega");
            default:
                return false;
        }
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

    private static String futureOpeningNoSubject(EvaluationType type) {
        switch (type) {
            case EXAM:
                return "a prova: ";
            case SEMINAR:
                return "o seminário: ";
            case PRESENTATION:
                return "a apresentação: ";
            case WORK:
                return "o trabalho: ";
            default:
                throw new IllegalArgumentException("Tipo de avaliação desconhecido: " + type);
        }
    }

    private static String tomorrowOpeningNoSubject(EvaluationType type) {
        switch (type) {
            case EXAM:
                return "É amanhã: prova — ";
            case SEMINAR:
                return "É amanhã: seminário — ";
            case PRESENTATION:
                return "É amanhã: apresentação — ";
            case WORK:
                return "É amanhã: trabalho — ";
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

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
