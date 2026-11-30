package co.unicauca.saberpro.question.domain.state;

import co.unicauca.saberpro.common.contract.QuestionStatus;

/**
 * La pregunta fue rechazada por un revisor (HU05); el autor lee las observaciones.
 *
 * HU06: es el unico estado del que se puede sacar una version mejorada. La
 * nueva version vuelve a Borrador para que el autor la corrija y la envie
 * otra vez a revision.
 */
public class RechazadaState extends AbstractQuestionState {

    @Override
    public QuestionStatus status() {
        return QuestionStatus.RECHAZADA;
    }

    @Override
    public boolean isRevisable() {
        return true;
    }

    @Override
    public QuestionState startRevision() {
        return new BorradorState();
    }
}
