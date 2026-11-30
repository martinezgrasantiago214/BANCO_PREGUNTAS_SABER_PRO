package co.unicauca.saberpro.question.application;

import co.unicauca.saberpro.common.contract.DifficultyLevel;
import co.unicauca.saberpro.common.contract.QuestionStatus;
import co.unicauca.saberpro.common.events.DomainEvent;
import co.unicauca.saberpro.common.events.DomainEventBus;
import co.unicauca.saberpro.common.events.EventTopics;
import co.unicauca.saberpro.common.events.QuestionRevisedEvent;
import co.unicauca.saberpro.common.events.QuestionSubmittedForReviewEvent;
import co.unicauca.saberpro.common.web.BusinessException;
import co.unicauca.saberpro.common.web.ConflictException;
import co.unicauca.saberpro.common.web.ForbiddenOperationException;
import co.unicauca.saberpro.common.web.ResourceNotFoundException;
import co.unicauca.saberpro.question.TestData;
import co.unicauca.saberpro.question.access.SQLiteQuestionRepository;
import co.unicauca.saberpro.question.domain.Question;
import co.unicauca.saberpro.question.domain.QuestionRequest;
import co.unicauca.saberpro.question.domain.QuestionVersion;
import co.unicauca.saberpro.question.domain.factory.QuestionFactoryRegistry;
import co.unicauca.saberpro.question.domain.factory.QuestionValidationException;
import co.unicauca.saberpro.question.domain.state.InvalidStateTransitionException;
import co.unicauca.saberpro.question.testdoubles.InMemoryQuestionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** HU06 (#58): version mejorada de una pregunta Rechazada (caso de uso y persistencia). */
class ReviseQuestionTest {

    private final List<DomainEvent> published = new ArrayList<>();
    private InMemoryQuestionRepository repository;
    private QuestionApplicationService service;

    @BeforeEach
    void setUp() {
        repository = new InMemoryQuestionRepository();
        service = serviceWith(repository);
    }

    private QuestionApplicationService serviceWith(co.unicauca.saberpro.question.access.IQuestionRepository repo) {
        DomainEventBus bus = new DomainEventBus();
        bus.subscribe(published::add);
        return new QuestionApplicationService(repo, new QuestionFactoryRegistry(), bus);
    }

    private Question savedWithStatus(QuestionStatus status) {
        Question q = Question.builder().type("MULTIPLE_CHOICE").fromRequest(TestData.validRequest("x"))
                .status(status).build();
        repository.save(q);
        return q;
    }

    /** Contenido corregido por el autor despues de leer las observaciones del revisor. */
    private static QuestionRequest improved(String author) {
        return new QuestionRequest("MULTIPLE_CHOICE", "  Contexto corregido: el banco debe admitir plugins.  ",
                "¿Que patron permite agregar plugins sin modificar el nucleo?",
                Arrays.asList("Microkernel", "Cliente-Servidor", "Pipeline", "Broker"), "Microkernel",
                "El Microkernel separa el nucleo de los plugins.", "Richards, M. 2015.",
                "Arquitectura de software", "Patrones arquitectonicos", "Microkernel", DifficultyLevel.ALTO, author);
    }

    // ---- Version mejorada ----

    @Test
    void elAutorSacaLaVersionMejoradaDeSuPreguntaRechazada() {
        Question rejected = savedWithStatus(QuestionStatus.RECHAZADA);

        Question v2 = service.revise(rejected.getId(), improved("autor1"));

        assertEquals(rejected.getId(), v2.getId());
        assertEquals(2, v2.getVersion());
        assertEquals(QuestionStatus.BORRADOR, v2.getStatus());
        assertNotNull(v2.getRevisedAt());
        assertEquals("Contexto corregido: el banco debe admitir plugins.", v2.getContext());
        assertEquals(DifficultyLevel.ALTO, v2.getDifficultyLevel());

        Question saved = service.findById(rejected.getId());
        assertEquals(2, saved.getVersion());
        assertEquals(QuestionStatus.BORRADOR, saved.getStatus());
    }

    @Test
    void laVersionAnteriorQuedaArchivadaComoRechazada() {
        Question rejected = savedWithStatus(QuestionStatus.RECHAZADA);

        service.revise(rejected.getId(), improved("autor1"));

        List<QuestionVersion> versions = service.listVersions(rejected.getId());
        assertEquals(1, versions.size());
        QuestionVersion v1 = versions.get(0);
        assertEquals(1, v1.version());
        assertEquals(QuestionStatus.RECHAZADA, v1.status());
        assertEquals(rejected.getContext(), v1.context());
        assertEquals(rejected.getDistractors(), v1.distractors());
    }

    @Test
    void publicaQuestionRevisedConLaNuevaVersion() {
        Question rejected = savedWithStatus(QuestionStatus.RECHAZADA);

        service.revise(rejected.getId(), improved("autor1"));

        assertEquals(1, published.size());
        QuestionRevisedEvent event = assertInstanceOf(QuestionRevisedEvent.class, published.get(0));
        assertEquals(EventTopics.QUESTION_REVISED, event.routingKey());
        assertEquals(rejected.getId(), event.questionId());
        assertEquals(2, event.questionVersion());
        assertEquals("autor1", event.authorLogin());
        assertEquals("¿Que patron permite agregar plugins sin modificar el nucleo?", event.directQuestion());
    }

    @Test
    void laVersionMejoradaSeEditaYSeEnviaARevisionConSuVersion() {
        Question rejected = savedWithStatus(QuestionStatus.RECHAZADA);
        service.revise(rejected.getId(), improved("autor1"));
        published.clear();

        Question edited = service.update(rejected.getId(), TestData.validRequest("MULTIPLE_CHOICE"));
        assertEquals(2, edited.getVersion());
        service.submitForReview(rejected.getId(), "autor1");

        QuestionSubmittedForReviewEvent event = assertInstanceOf(QuestionSubmittedForReviewEvent.class,
                published.get(0));
        assertEquals(2, event.questionVersion());
    }

    @Test
    void trasDosRechazosQuedanArchivadasLasVersionesUnoYDos() {
        Question rejected = savedWithStatus(QuestionStatus.RECHAZADA);
        service.revise(rejected.getId(), improved("autor1"));
        service.submitForReview(rejected.getId(), "autor1");
        Question v2 = service.findById(rejected.getId());
        v2.reject();
        repository.update(v2);

        Question v3 = service.revise(rejected.getId(), improved("autor1"));

        assertEquals(3, v3.getVersion());
        assertEquals(List.of(1, 2), service.listVersions(rejected.getId()).stream()
                .map(QuestionVersion::version).toList());
    }

    @Test
    void elTipoYElAutorNoCambianAunqueLaSolicitudTraigaOtros() {
        Question rejected = savedWithStatus(QuestionStatus.RECHAZADA);
        QuestionRequest r = improved("autor1");
        QuestionRequest otherType = new QuestionRequest("CASE", r.getContext(), r.getDirectQuestion(),
                r.getDistractors(), r.getCorrectAnswer(), r.getJustification(), r.getBibliography(),
                r.getCompetence(), r.getTopic(), r.getSubtopic(), r.getDifficultyLevel(), "autor1");

        Question v2 = service.revise(rejected.getId(), otherType);

        assertEquals("MULTIPLE_CHOICE", v2.getType());
        assertEquals("autor1", v2.getAuthorLogin());
    }

    // ---- Reglas ----

    @Test
    void soloElAutorPuedeSacarLaVersionMejorada() {
        Question rejected = savedWithStatus(QuestionStatus.RECHAZADA);

        assertThrows(ForbiddenOperationException.class, () -> service.revise(rejected.getId(), improved("autor2")));
        assertThrows(ForbiddenOperationException.class, () -> service.revise(rejected.getId(), improved(null)));
        assertNothingChanged(rejected);
    }

    @ParameterizedTest
    @EnumSource(value = QuestionStatus.class, names = "RECHAZADA", mode = EnumSource.Mode.EXCLUDE)
    void soloUnaPreguntaRechazadaSePuedeRevisar(QuestionStatus status) {
        Question q = savedWithStatus(status);

        ConflictException ex = assertThrows(InvalidStateTransitionException.class,
                () -> service.revise(q.getId(), improved("autor1")));

        assertTrue(ex.getMessage().contains("version mejorada"));
        assertNothingChanged(q);
    }

    @Test
    void elEstadoSeValidaAntesQueElContenido() {
        Question approved = savedWithStatus(QuestionStatus.APROBADA);
        QuestionRequest invalid = TestData.withCorrectAnswer(improved("autor1"), "No esta entre las opciones");

        assertThrows(InvalidStateTransitionException.class, () -> service.revise(approved.getId(), invalid));
    }

    @Test
    void elContenidoNuevoPasaPorLaValidacionEstructural() {
        Question rejected = savedWithStatus(QuestionStatus.RECHAZADA);
        QuestionRequest invalid = TestData.withCorrectAnswer(improved("autor1"), "No esta entre las opciones");

        assertThrows(QuestionValidationException.class, () -> service.revise(rejected.getId(), invalid));
        assertNothingChanged(rejected);
    }

    @Test
    void unaPreguntaInexistenteOSinDatosSeRechaza() {
        assertThrows(ResourceNotFoundException.class, () -> service.revise("no-existe", improved("autor1")));
        assertThrows(BusinessException.class, () -> service.revise("q-1", null));
        assertThrows(ResourceNotFoundException.class, () -> service.listVersions("no-existe"));
    }

    @Test
    void siNoSePuedeGuardarNoSePublicaNada() {
        Question rejected = savedWithStatus(QuestionStatus.RECHAZADA);
        repository.failingWrites();

        assertThrows(IllegalStateException.class, () -> service.revise(rejected.getId(), improved("autor1")));
        assertNothingChanged(rejected);
    }

    @Test
    void unaPreguntaSinVersionesMejoradasNoTieneVersionesArchivadas() {
        Question draft = savedWithStatus(QuestionStatus.BORRADOR);

        assertTrue(service.listVersions(draft.getId()).isEmpty());
    }

    private void assertNothingChanged(Question original) {
        Question saved = service.findById(original.getId());
        assertEquals(original.getVersion(), saved.getVersion());
        assertEquals(original.getStatus(), saved.getStatus());
        assertTrue(service.listVersions(original.getId()).isEmpty());
        assertTrue(published.isEmpty());
    }

    // ---- Persistencia en SQLite ----

    @Nested
    class EnSQLite {

        @TempDir
        Path tempDir;

        @Test
        void laVersionMejoradaYLaArchivadaSobrevivenAUnReinicio() {
            String url = "jdbc:sqlite:" + tempDir.resolve("hu06.db");
            Question rejected = Question.builder().type("MULTIPLE_CHOICE").fromRequest(TestData.validRequest("x"))
                    .status(QuestionStatus.RECHAZADA).build();
            try (SQLiteQuestionRepository sqlite = new SQLiteQuestionRepository(url)) {
                sqlite.save(rejected);
                serviceWith(sqlite).revise(rejected.getId(), improved("autor1"));
            }

            try (SQLiteQuestionRepository reopened = new SQLiteQuestionRepository(url)) {
                Question v2 = reopened.findById(rejected.getId()).orElseThrow();
                assertEquals(2, v2.getVersion());
                assertEquals(QuestionStatus.BORRADOR, v2.getStatus());
                assertNotNull(v2.getRevisedAt());
                assertEquals("Contexto corregido: el banco debe admitir plugins.", v2.getContext());

                List<QuestionVersion> versions = reopened.findVersions(rejected.getId());
                assertEquals(1, versions.size());
                QuestionVersion v1 = versions.get(0);
                assertEquals(1, v1.version());
                assertEquals(QuestionStatus.RECHAZADA, v1.status());
                assertEquals(rejected.getDistractors(), v1.distractors());
                assertEquals(DifficultyLevel.MEDIO, v1.difficultyLevel());
                assertNotNull(v1.archivedAt());
            }
        }

        @Test
        void unaVersionYaArchivadaNoSeArchivaDosVecesYNoCambiaLaPregunta() {
            String url = "jdbc:sqlite:" + tempDir.resolve("duplicada.db");
            Question rejected = Question.builder().type("MULTIPLE_CHOICE").fromRequest(TestData.validRequest("x"))
                    .status(QuestionStatus.RECHAZADA).build();
            try (SQLiteQuestionRepository sqlite = new SQLiteQuestionRepository(url)) {
                sqlite.save(rejected);
                QuestionVersion v1 = QuestionVersion.of(rejected, java.time.LocalDateTime.now());
                Question v2 = rejected.revise(improved("autor1"));
                assertTrue(sqlite.saveRevision(v1, v2));

                Question otherV2 = rejected.revise(TestData.validRequest("x"));
                assertFalse(sqlite.saveRevision(v1, otherV2));

                assertEquals(v2.getContext(), sqlite.findById(rejected.getId()).orElseThrow().getContext());
                assertEquals(1, sqlite.findVersions(rejected.getId()).size());
            }
        }

        @Test
        void unaBaseDelSegundoCorteSeActualizaYSusPreguntasQuedanEnVersionUno() throws Exception {
            String url = "jdbc:sqlite:" + tempDir.resolve("segundo-corte.db");
            try (java.sql.Connection c = java.sql.DriverManager.getConnection(url);
                 java.sql.Statement s = c.createStatement()) {
                s.execute("CREATE TABLE Question (id TEXT PRIMARY KEY, type TEXT NOT NULL, context TEXT, "
                        + "directQuestion TEXT, distractors TEXT, correctAnswer TEXT, justification TEXT, "
                        + "bibliography TEXT, competence TEXT, topic TEXT, subtopic TEXT, difficultyLevel TEXT, "
                        + "status TEXT NOT NULL, authorLogin TEXT, createdAt TEXT)");
                s.execute("INSERT INTO Question VALUES ('q-viejo', 'MULTIPLE_CHOICE', 'Contexto', '¿P?', "
                        + "'A||B||C||D', 'A', 'J', 'B', 'C', 'T', 'S', 'MEDIO', 'RECHAZADA', 'autor1', "
                        + "'2026-10-01T08:00')");
            }

            try (SQLiteQuestionRepository migrated = new SQLiteQuestionRepository(url)) {
                Question old = migrated.findById("q-viejo").orElseThrow();
                assertEquals(1, old.getVersion());
                assertNull(old.getRevisedAt());
                assertTrue(old.isRevisable());
                assertTrue(migrated.findVersions("q-viejo").isEmpty());
            }
        }
    }
}
