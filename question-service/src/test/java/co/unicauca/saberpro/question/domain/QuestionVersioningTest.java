package co.unicauca.saberpro.question.domain;

import co.unicauca.saberpro.common.contract.DifficultyLevel;
import co.unicauca.saberpro.common.contract.QuestionStatus;
import co.unicauca.saberpro.question.TestData;
import co.unicauca.saberpro.question.domain.state.InvalidStateTransitionException;
import co.unicauca.saberpro.question.domain.state.QuestionState;
import co.unicauca.saberpro.question.domain.state.QuestionStates;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** HU06 (#57): versiones mejoradas de una pregunta Rechazada (entidad y estados). */
class QuestionVersioningTest {

    private static final LocalDateTime CREATED = LocalDateTime.of(2026, 10, 1, 8, 0);
    private static final LocalDateTime REVISED = LocalDateTime.of(2026, 11, 20, 10, 30);

    private static Question question(QuestionStatus status) {
        return Question.builder().id("q-1").type("MULTIPLE_CHOICE").fromRequest(TestData.validRequest("x"))
                .createdAt(CREATED).status(status).build();
    }

    /** Contenido corregido por el autor despues de leer las observaciones del revisor. */
    private static QuestionRequest improved(String author) {
        return new QuestionRequest("CASE", "Contexto corregido con un escenario mas preciso.",
                "¿Que patron permite agregar plugins sin modificar el nucleo?",
                Arrays.asList("Microkernel", "Cliente-Servidor", "Pipeline", "Broker"), "Microkernel",
                "El Microkernel separa el nucleo de los plugins.", "Richards, M. 2015.",
                "Arquitectura de software", "Patrones arquitectonicos", "Microkernel", DifficultyLevel.ALTO, author);
    }

    // ---- Version de la pregunta ----

    @Test
    void unaPreguntaNuevaEsLaVersionUnoSinFechaDeRevision() {
        Question q = Question.builder().type("MULTIPLE_CHOICE").build();

        assertEquals(1, q.getVersion());
        assertNull(q.getRevisedAt());
    }

    @Test
    void laVersionSeConservaAlReconstruirLaPreguntaYEmpiezaEnUno() {
        Question q = Question.builder().type("MULTIPLE_CHOICE").version(3).revisedAt(REVISED).build();

        assertEquals(3, q.getVersion());
        assertEquals(REVISED, q.getRevisedAt());
        assertThrows(IllegalArgumentException.class, () -> Question.builder().version(0));
    }

    // ---- Version mejorada ----

    @Test
    void deUnaPreguntaRechazadaSaleUnaVersionMejoradaEnBorradorConVersionMasUno() {
        Question rejected = question(QuestionStatus.RECHAZADA);

        Question v2 = rejected.revise(improved("autor1"), REVISED);

        assertEquals(2, v2.getVersion());
        assertEquals(QuestionStatus.BORRADOR, v2.getStatus());
        assertTrue(v2.isEditable());
        assertEquals(REVISED, v2.getRevisedAt());
        assertEquals("Contexto corregido con un escenario mas preciso.", v2.getContext());
        assertEquals(List.of("Microkernel", "Cliente-Servidor", "Pipeline", "Broker"), v2.getDistractors());
        assertEquals(DifficultyLevel.ALTO, v2.getDifficultyLevel());
    }

    @Test
    void laVersionMejoradaEsLaMismaPreguntaDelMismoAutor() {
        Question rejected = question(QuestionStatus.RECHAZADA);

        Question v2 = rejected.revise(improved("otro-autor"), REVISED);

        assertEquals("q-1", v2.getId());
        assertEquals("MULTIPLE_CHOICE", v2.getType());
        assertEquals("autor1", v2.getAuthorLogin());
        assertEquals(CREATED, v2.getCreatedAt());
    }

    @Test
    void laPreguntaRechazadaNoCambiaAlSacarLaVersionMejorada() {
        Question rejected = question(QuestionStatus.RECHAZADA);

        rejected.revise(improved("autor1"), REVISED);

        assertEquals(1, rejected.getVersion());
        assertEquals(QuestionStatus.RECHAZADA, rejected.getStatus());
        assertEquals("Una empresa necesita que su banco de preguntas admita nuevos tipos.", rejected.getContext());
    }

    @Test
    void sePuedenEncadenarVersionesTrasVariosRechazos() {
        Question v2 = question(QuestionStatus.RECHAZADA).revise(improved("autor1"), REVISED);
        v2.submitForReview();
        v2.reject();

        Question v3 = v2.revise(improved("autor1"), REVISED.plusDays(3));

        assertEquals(3, v3.getVersion());
        assertEquals(QuestionStatus.BORRADOR, v3.getStatus());
    }

    @ParameterizedTest
    @EnumSource(value = QuestionStatus.class, names = "RECHAZADA", mode = EnumSource.Mode.EXCLUDE)
    void soloUnaPreguntaRechazadaSePuedeRevisar(QuestionStatus status) {
        Question q = question(status);

        assertFalse(q.isRevisable());
        InvalidStateTransitionException ex = assertThrows(InvalidStateTransitionException.class,
                () -> q.revise(improved("autor1"), REVISED));
        assertTrue(ex.getMessage().contains("version mejorada"));
        assertEquals(status, q.getStatus());
    }

    @Test
    void sinContenidoOSinFechaNoSeRevisa() {
        Question rejected = question(QuestionStatus.RECHAZADA);

        assertThrows(NullPointerException.class, () -> rejected.revise(null, REVISED));
        assertThrows(NullPointerException.class, () -> rejected.revise(improved("autor1"), null));
    }

    // ---- Estados (patron State) ----

    @Test
    void elEstadoRechazadaEsRevisableYLaNuevaVersionNaceEnBorrador() {
        QuestionState rejected = QuestionStates.from(QuestionStatus.RECHAZADA);

        assertTrue(rejected.isRevisable());
        assertEquals(QuestionStatus.BORRADOR, rejected.startRevision().status());
    }

    @ParameterizedTest
    @EnumSource(value = QuestionStatus.class, names = "RECHAZADA", mode = EnumSource.Mode.EXCLUDE)
    void losDemasEstadosNoPermitenRevisar(QuestionStatus status) {
        QuestionState state = QuestionStates.from(status);

        assertFalse(state.isRevisable());
        assertThrows(InvalidStateTransitionException.class, state::startRevision);
    }

    // ---- Version archivada ----

    @Test
    void laVersionArchivadaGuardaElContenidoYElEstadoDeLaVersionAnterior() {
        Question rejected = question(QuestionStatus.RECHAZADA);

        QuestionVersion archived = QuestionVersion.of(rejected, REVISED);

        assertEquals("q-1", archived.questionId());
        assertEquals(1, archived.version());
        assertEquals(QuestionStatus.RECHAZADA, archived.status());
        assertEquals(rejected.getContext(), archived.context());
        assertEquals(rejected.getDirectQuestion(), archived.directQuestion());
        assertEquals(rejected.getDistractors(), archived.distractors());
        assertEquals("Microkernel", archived.correctAnswer());
        assertEquals("autor1", archived.authorLogin());
        assertEquals(CREATED, archived.createdAt());
        assertEquals(REVISED, archived.archivedAt());
    }

    @Test
    void laFechaDeUnaVersionArchivadaMayorQueUnoEsLaDeSuRevision() {
        Question v2 = question(QuestionStatus.RECHAZADA).revise(improved("autor1"), REVISED);
        v2.submitForReview();
        v2.reject();

        QuestionVersion archived = QuestionVersion.of(v2, REVISED.plusDays(3));

        assertEquals(2, archived.version());
        assertEquals(REVISED, archived.createdAt());
    }

    @Test
    void laVersionArchivadaEsInmutable() {
        QuestionVersion archived = QuestionVersion.of(question(QuestionStatus.RECHAZADA), REVISED);

        assertThrows(UnsupportedOperationException.class, () -> archived.distractors().add("Otra"));
        assertThrows(IllegalArgumentException.class, () -> new QuestionVersion("q-1", 0, "MULTIPLE_CHOICE", null,
                null, null, null, null, null, null, null, null, null, QuestionStatus.RECHAZADA, null, null, REVISED));
    }
}
