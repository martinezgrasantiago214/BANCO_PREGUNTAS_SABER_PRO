package co.unicauca.saberpro.question.domain;

import co.unicauca.saberpro.common.contract.DifficultyLevel;
import co.unicauca.saberpro.common.contract.QuestionStatus;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

/**
 * HU06: copia de solo lectura de una version anterior de una pregunta. Cuando
 * el autor saca una version mejorada de una pregunta Rechazada, la version
 * rechazada queda archivada con este objeto, para que el autor y los
 * revisores puedan ver como cambio la pregunta entre rondas.
 *
 * Es inmutable: una version archivada no se edita ni cambia de estado.
 */
public record QuestionVersion(String questionId, int version, String type, String context, String directQuestion,
                              List<String> distractors, String correctAnswer, String justification,
                              String bibliography, String competence, String topic, String subtopic,
                              DifficultyLevel difficultyLevel, QuestionStatus status, String authorLogin,
                              LocalDateTime createdAt, LocalDateTime archivedAt) {

    public QuestionVersion {
        Objects.requireNonNull(questionId, "questionId");
        Objects.requireNonNull(status, "status");
        if (version < 1) {
            throw new IllegalArgumentException("La version de una pregunta empieza en 1.");
        }
        distractors = distractors == null ? List.of() : List.copyOf(distractors);
    }

    /**
     * Archiva la version actual de la pregunta tal como esta (contenido y
     * estado), con la fecha en que se reemplazo por la version mejorada.
     */
    public static QuestionVersion of(Question question, LocalDateTime archivedAt) {
        LocalDateTime versionDate = question.getRevisedAt() != null ? question.getRevisedAt()
                : question.getCreatedAt();
        return new QuestionVersion(question.getId(), question.getVersion(), question.getType(),
                question.getContext(), question.getDirectQuestion(), question.getDistractors(),
                question.getCorrectAnswer(), question.getJustification(), question.getBibliography(),
                question.getCompetence(), question.getTopic(), question.getSubtopic(),
                question.getDifficultyLevel(), question.getStatus(), question.getAuthorLogin(), versionDate,
                Objects.requireNonNull(archivedAt, "archivedAt"));
    }
}
