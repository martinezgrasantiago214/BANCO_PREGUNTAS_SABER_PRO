package co.unicauca.saberpro.frontend.ui;

import co.unicauca.saberpro.frontend.model.Models.AssignmentView;
import co.unicauca.saberpro.frontend.model.Models.EvaluationView;
import co.unicauca.saberpro.frontend.model.Models.QuestionVersionView;
import co.unicauca.saberpro.frontend.model.Models.ReviewHistoryView;
import co.unicauca.saberpro.frontend.model.Models.RoundView;

import java.util.List;

/**
 * HU06: arma el texto del historial de revisiones de una pregunta: cada ronda
 * con la version revisada, los revisores, el veredicto y las observaciones; y
 * las versiones de la pregunta. Es Java puro (sin Swing) para poder probarlo.
 */
public final class ReviewHistoryFormatter {

    static final String NO_ROUNDS = "La pregunta aun no ha pasado por revision.";

    private ReviewHistoryFormatter() {
    }

    /** Texto completo del historial: las rondas de revision y, si las hay, las versiones de la pregunta. */
    public static String format(ReviewHistoryView history, List<QuestionVersionView> versions) {
        StringBuilder text = new StringBuilder();
        if (history == null || history.rounds().isEmpty()) {
            text.append(NO_ROUNDS).append('\n');
        } else {
            text.append("Estado actual: ").append(history.currentStatusLabel())
                    .append(" (ronda ").append(history.currentRound())
                    .append(", version ").append(history.currentQuestionVersion()).append(")\n\n");
            for (RoundView round : history.rounds()) {
                appendRound(text, round);
            }
        }
        if (versions != null && versions.size() > 1) {
            text.append("VERSIONES DE LA PREGUNTA\n");
            for (QuestionVersionView v : versions) {
                appendVersion(text, v);
            }
        }
        return text.toString().stripTrailing();
    }

    private static void appendRound(StringBuilder text, RoundView round) {
        text.append("RONDA ").append(round.round()).append(" - version ").append(round.questionVersion())
                .append(" - ").append(round.statusLabel()).append('\n');
        if (round.submittedAt() != null) {
            text.append("  Enviada a revision: ").append(Formats.dateTime(round.submittedAt())).append('\n');
        }
        if (round.directQuestion() != null && !round.directQuestion().isBlank()) {
            text.append("  Pregunta: ").append(round.directQuestion()).append('\n');
        }
        text.append("  Revisores: ").append(reviewers(round.reviewers())).append('\n');
        EvaluationView evaluation = round.evaluation();
        if (evaluation == null) {
            text.append("  Evaluacion: pendiente\n");
        } else {
            text.append("  Evaluacion: ").append(evaluation.verdict().getLabel())
                    .append(" por ").append(evaluation.reviewerLogin());
            if (evaluation.evaluatedAt() != null) {
                text.append(" el ").append(Formats.dateTime(evaluation.evaluatedAt()));
            }
            text.append('\n');
            String observations = evaluation.observations();
            text.append("  Observaciones: ")
                    .append(observations == null || observations.isBlank() ? "(sin observaciones)" : observations)
                    .append('\n');
        }
        text.append('\n');
    }

    private static String reviewers(List<AssignmentView> reviewers) {
        if (reviewers.isEmpty()) {
            return "(sin asignar)";
        }
        StringBuilder names = new StringBuilder();
        for (AssignmentView a : reviewers) {
            if (!names.isEmpty()) {
                names.append(", ");
            }
            names.append(a.reviewerLogin());
        }
        return names.toString();
    }

    private static void appendVersion(StringBuilder text, QuestionVersionView v) {
        text.append("Version ").append(v.version()).append(v.current() ? " (actual)" : "")
                .append(" - ").append(v.statusLabel());
        if (v.archivedAt() != null) {
            text.append(" - archivada el ").append(Formats.localDateTime(v.archivedAt()));
        }
        text.append('\n');
        text.append("  Pregunta: ").append(v.directQuestion()).append('\n');
        if (v.distractors() != null && !v.distractors().isEmpty()) {
            text.append("  Opciones: ").append(String.join(" | ", v.distractors()))
                    .append(" (correcta: ").append(v.correctAnswer()).append(")\n");
        }
        text.append('\n');
    }
}
