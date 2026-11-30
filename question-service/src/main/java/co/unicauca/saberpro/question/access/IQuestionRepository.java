package co.unicauca.saberpro.question.access;

import co.unicauca.saberpro.question.domain.Question;
import co.unicauca.saberpro.question.domain.QuestionVersion;

import java.util.List;
import java.util.Optional;

/**
 * Puerto de persistencia de preguntas (DIP): el servicio de aplicacion
 * depende de esta interfaz, no de SQLite.
 */
public interface IQuestionRepository {

    /** @return true si la pregunta quedo guardada. */
    boolean save(Question question);

    /** @return true si la pregunta quedo actualizada (contenido y estado). */
    boolean update(Question question);

    Optional<Question> findById(String id);

    /** HU03: listado filtrado y paginado. */
    PagedResult<Question> search(QuestionFilterCriteria criteria);

    /**
     * HU06: guarda una version mejorada en una sola operacion: archiva la
     * version anterior y reemplaza la pregunta por la nueva. Si algo falla no
     * se guarda ninguna de las dos.
     *
     * @return true si quedaron guardadas ambas.
     */
    boolean saveRevision(QuestionVersion archived, Question improved);

    /** HU06: versiones archivadas de una pregunta, de la mas antigua a la mas reciente. */
    List<QuestionVersion> findVersions(String questionId);
}
