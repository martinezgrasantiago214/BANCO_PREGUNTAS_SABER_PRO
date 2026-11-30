package co.unicauca.saberpro.frontend.client;

import co.unicauca.saberpro.common.contract.QuestionStatus;
import co.unicauca.saberpro.frontend.model.Models.PageView;
import co.unicauca.saberpro.frontend.model.Models.QuestionForm;
import co.unicauca.saberpro.frontend.model.Models.QuestionVersionView;
import co.unicauca.saberpro.frontend.model.Models.QuestionView;

import java.util.List;

/**
 * Operaciones del question-service (via gateway). Desde el tercer corte el
 * autor sale del token de la sesion: no hace falta enviarlo.
 */
public interface QuestionApi {

    QuestionView create(QuestionForm form);

    QuestionView update(String id, QuestionForm form);

    QuestionView findById(String id);

    PageView<QuestionView> search(String author, QuestionStatus status, String topic, String keyword,
                                  int page, int size);

    QuestionView submitForReview(String id);

    /** HU06: version mejorada de una pregunta Rechazada (vuelve a Borrador con version + 1). */
    QuestionView revise(String id, QuestionForm form);

    /** HU06: versiones de la pregunta, de la primera a la actual. */
    List<QuestionVersionView> versions(String id);
}
