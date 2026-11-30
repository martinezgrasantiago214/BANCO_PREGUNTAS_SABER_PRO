package co.unicauca.saberpro.question.web;

import co.unicauca.saberpro.common.contract.QuestionStatus;
import co.unicauca.saberpro.common.contract.Role;
import co.unicauca.saberpro.common.events.DomainEventBus;
import co.unicauca.saberpro.common.security.AuthenticatedUser;
import co.unicauca.saberpro.common.web.GlobalApiExceptionHandler;
import co.unicauca.saberpro.question.TestData;
import co.unicauca.saberpro.question.access.SQLiteQuestionRepository;
import co.unicauca.saberpro.question.application.QuestionApplicationService;
import co.unicauca.saberpro.question.domain.Question;
import co.unicauca.saberpro.question.domain.factory.QuestionFactoryRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.nio.file.Path;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** HU02 (PSP-8) a traves del API REST: la peticion 12 de Postman y sus codigos 200, 403, 409 y 404. */
class QuestionControllerHu02Test {

    @TempDir
    Path tempDir;

    private SQLiteQuestionRepository repository;
    private MockMvc mvc;
    /** Usuario del token (en ejecucion lo da Keycloak). */
    private AuthenticatedUser user;

    @BeforeEach
    void setUp() {
        repository = new SQLiteQuestionRepository("jdbc:sqlite:" + tempDir.resolve("api02.db"));
        mvc = MockMvcBuilders.standaloneSetup(new QuestionController(
                        new QuestionApplicationService(repository, new QuestionFactoryRegistry(), new DomainEventBus()),
                        () -> user))
                .setControllerAdvice(new GlobalApiExceptionHandler()).build();
        user = AuthenticatedUser.of("autor1", Role.AUTOR_PREGUNTAS);
    }

    @AfterEach
    void tearDown() {
        repository.close();
    }

    private Question guardadaEn(QuestionStatus status) {
        Question q = Question.builder().type("MULTIPLE_CHOICE").fromRequest(TestData.validRequest("MULTIPLE_CHOICE"))
                .status(status).build();
        repository.save(q);
        return q;
    }

    /** El autor autenticado (token) envia la pregunta; ya no viaja en el cuerpo. */
    private org.springframework.test.web.servlet.ResultActions enviar(String id, String author) throws Exception {
        user = AuthenticatedUser.of(author, Role.AUTOR_PREGUNTAS);
        return mvc.perform(patch("/api/questions/" + id + "/submit-review"));
    }

    @Test
    void peticion12PasaElBorradorAPendienteDeRevisionConSuColor() throws Exception {
        Question q = guardadaEn(QuestionStatus.BORRADOR);

        enviar(q.getId(), "autor1")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDIENTE_REVISION"))
                .andExpect(jsonPath("$.statusLabel").value("Pendiente de revision"))
                .andExpect(jsonPath("$.statusColor").value("#90CAF9"))
                .andExpect(jsonPath("$.editable").value(false));
    }

    // ---- HU06: version mejorada y versiones ----

    private static final String VERSION_MEJORADA = "{\"context\":\"Contexto corregido.\","
            + "\"directQuestion\":\"¿Que patron permite agregar plugins sin modificar el nucleo?\","
            + "\"distractors\":[\"Microkernel\",\"Cliente-Servidor\",\"Pipeline\",\"Broker\"],"
            + "\"correctAnswer\":\"Microkernel\",\"justification\":\"El Microkernel separa el nucleo.\","
            + "\"bibliography\":\"Richards, 2015.\",\"competence\":\"Arquitectura de software\","
            + "\"topic\":\"Patrones\",\"subtopic\":\"Microkernel\",\"difficultyLevel\":\"ALTO\","
            + "\"authorLogin\":\"%s\"}";

    private org.springframework.test.web.servlet.ResultActions revisar(String id, String author) throws Exception {
        user = AuthenticatedUser.of(author, Role.AUTOR_PREGUNTAS);
        return mvc.perform(post("/api/questions/" + id + "/revisions")
                .contentType(MediaType.APPLICATION_JSON).content(VERSION_MEJORADA.formatted(author)));
    }

    @Test
    void unaPreguntaRechazadaEsRevisableYSuVersionMejoradaResponde201EnBorrador() throws Exception {
        Question q = guardadaEn(QuestionStatus.RECHAZADA);
        mvc.perform(get("/api/questions/" + q.getId()))
                .andExpect(jsonPath("$.version").value(1))
                .andExpect(jsonPath("$.revisable").value(true));

        revisar(q.getId(), "autor1")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(q.getId()))
                .andExpect(jsonPath("$.version").value(2))
                .andExpect(jsonPath("$.status").value("BORRADOR"))
                .andExpect(jsonPath("$.editable").value(true))
                .andExpect(jsonPath("$.revisable").value(false))
                .andExpect(jsonPath("$.revisedAt").isNotEmpty())
                .andExpect(jsonPath("$.context").value("Contexto corregido."));
    }

    @Test
    void lasVersionesSeListanDeLaPrimeraALaActual() throws Exception {
        Question q = guardadaEn(QuestionStatus.RECHAZADA);
        revisar(q.getId(), "autor1");

        mvc.perform(get("/api/questions/" + q.getId() + "/versions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].version").value(1))
                .andExpect(jsonPath("$[0].current").value(false))
                .andExpect(jsonPath("$[0].status").value("RECHAZADA"))
                .andExpect(jsonPath("$[0].archivedAt").isNotEmpty())
                .andExpect(jsonPath("$[1].version").value(2))
                .andExpect(jsonPath("$[1].current").value(true))
                .andExpect(jsonPath("$[1].status").value("BORRADOR"))
                .andExpect(jsonPath("$[1].context").value("Contexto corregido."));
    }

    @Test
    void laVersionMejoradaRespondeConLosCodigosDeError() throws Exception {
        revisar(guardadaEn(QuestionStatus.RECHAZADA).getId(), "autor2").andExpect(status().isForbidden());
        revisar(guardadaEn(QuestionStatus.APROBADA).getId(), "autor1")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.messages[0]")
                        .value("No se puede crear una version mejorada de una pregunta en estado Aprobada."));
        revisar("no-existe", "autor1").andExpect(status().isNotFound());
        mvc.perform(get("/api/questions/no-existe/versions")).andExpect(status().isNotFound());
    }

    @Test
    void otroAutorResponde403() throws Exception {
        enviar(guardadaEn(QuestionStatus.BORRADOR).getId(), "autor2").andExpect(status().isForbidden());
    }

    @Test
    void unaPreguntaQueNoEstaEnBorradorResponde409() throws Exception {
        enviar(guardadaEn(QuestionStatus.APROBADA).getId(), "autor1")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.messages[0]").value("No se puede enviar a revision una pregunta en estado Aprobada."));
    }

    @Test
    void unaPreguntaInexistenteResponde404() throws Exception {
        enviar("no-existe", "autor1").andExpect(status().isNotFound());
    }
}
