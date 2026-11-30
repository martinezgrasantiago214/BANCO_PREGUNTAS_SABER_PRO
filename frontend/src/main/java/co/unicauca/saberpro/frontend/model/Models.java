package co.unicauca.saberpro.frontend.model;

import co.unicauca.saberpro.common.contract.DifficultyLevel;
import co.unicauca.saberpro.common.contract.EvaluationVerdict;
import co.unicauca.saberpro.common.contract.QuestionStatus;
import co.unicauca.saberpro.common.contract.Role;

import java.util.List;

/** Modelos del cliente: espejo del JSON que devuelve el API Gateway. */
public final class Models {

    private Models() {
    }

    /** Usuario del user-service. Tercer corte: el id es el de Keycloak (un UUID en texto). */
    public record UserView(String id, String login, String fullName, String email, Role role, String status) {
    }

    /** Datos que el autor captura en el formulario de pregunta (HU01). */
    public record QuestionForm(String type, String context, String directQuestion, List<String> distractors,
                               String correctAnswer, String justification, String bibliography,
                               String competence, String topic, String subtopic,
                               DifficultyLevel difficultyLevel, String authorLogin) {

        public QuestionForm withAuthor(String login) {
            return new QuestionForm(type, context, directQuestion, distractors, correctAnswer, justification,
                    bibliography, competence, topic, subtopic, difficultyLevel, login);
        }
    }

    /**
     * Pregunta del question-service. HU06: version (empieza en 1), si se puede
     * sacar una version mejorada (solo si esta Rechazada) y la fecha de esa version.
     */
    public record QuestionView(String id, String type, String context, String directQuestion,
                               List<String> distractors, String correctAnswer, String justification,
                               String bibliography, String competence, String topic, String subtopic,
                               DifficultyLevel difficultyLevel, QuestionStatus status, String statusLabel,
                               String statusColor, boolean editable, String authorLogin, String createdAt,
                               int version, boolean revisable, String revisedAt) {

        public QuestionView {
            version = Math.max(version, 1);
        }
    }

    /**
     * HU06: una version de la pregunta (GET /api/questions/{id}/versions). Las
     * anteriores estan archivadas; la ultima de la lista es la actual.
     */
    public record QuestionVersionView(String questionId, int version, boolean current, String context,
                                      String directQuestion, List<String> distractors, String correctAnswer,
                                      String justification, String bibliography, String competence, String topic,
                                      String subtopic, DifficultyLevel difficultyLevel, QuestionStatus status,
                                      String statusLabel, String statusColor, String createdAt,
                                      String archivedAt) {
    }

    public record PageView<T>(List<T> items, int page, int pageSize, long totalItems, int totalPages) {
    }

    /**
     * HU04: pregunta Pendiente de revision con los revisores que ya tiene
     * asignados en la ronda actual. HU06: la ronda y la version de la pregunta.
     */
    public record PendingQuestionView(String questionId, String authorLogin, String directQuestion,
                                      String submittedAt, List<String> assignedReviewers, int round,
                                      int questionVersion) {

        public PendingQuestionView {
            assignedReviewers = assignedReviewers == null ? List.of() : List.copyOf(assignedReviewers);
            round = Math.max(round, 1);
            questionVersion = Math.max(questionVersion, 1);
        }
    }

    /**
     * Revisor asignado a una pregunta. HU06: la ronda, la version revisada y si
     * la asignacion sigue abierta (active = el revisor aun puede evaluarla).
     */
    public record AssignmentView(String questionId, String reviewerLogin, String assignedBy, String assignedAt,
                                 int round, int questionVersion, String roundStatus, boolean active) {

        public AssignmentView {
            round = Math.max(round, 1);
            questionVersion = Math.max(questionVersion, 1);
        }
    }

    public record EvaluationView(String id, String questionId, String reviewerLogin, EvaluationVerdict verdict,
                                 String observations, String evaluatedAt, int round, int questionVersion) {

        public EvaluationView {
            round = Math.max(round, 1);
            questionVersion = Math.max(questionVersion, 1);
        }
    }

    /** HU06: una ronda del historial de revisiones, con sus revisores y su evaluacion (null si no hay). */
    public record RoundView(int round, int questionVersion, String directQuestion, String submittedAt,
                            String status, String statusLabel, List<AssignmentView> reviewers,
                            EvaluationView evaluation) {

        public RoundView {
            reviewers = reviewers == null ? List.of() : List.copyOf(reviewers);
        }
    }

    /** HU06: historial de revisiones de una pregunta (GET /api/reviews/history/{id}), de la ronda 1 a la actual. */
    public record ReviewHistoryView(String questionId, String authorLogin, int currentRound,
                                    int currentQuestionVersion, String currentStatus, String currentStatusLabel,
                                    List<RoundView> rounds) {

        public ReviewHistoryView {
            rounds = rounds == null ? List.of() : List.copyOf(rounds);
        }

        /** Observaciones de la evaluacion mas reciente, o null si ninguna ronda tiene evaluacion. */
        public String latestObservations() {
            for (int i = rounds.size() - 1; i >= 0; i--) {
                EvaluationView evaluation = rounds.get(i).evaluation();
                if (evaluation != null) {
                    return evaluation.observations();
                }
            }
            return null;
        }
    }
}
