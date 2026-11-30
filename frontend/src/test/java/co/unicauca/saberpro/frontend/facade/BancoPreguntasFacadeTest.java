package co.unicauca.saberpro.frontend.facade;

import co.unicauca.saberpro.common.contract.DifficultyLevel;
import co.unicauca.saberpro.common.contract.EvaluationVerdict;
import co.unicauca.saberpro.common.contract.QuestionStatus;
import co.unicauca.saberpro.common.contract.Role;
import co.unicauca.saberpro.frontend.client.QuestionApi;
import co.unicauca.saberpro.frontend.client.ReviewApi;
import co.unicauca.saberpro.frontend.client.UserApi;
import co.unicauca.saberpro.frontend.model.Models.AssignmentView;
import co.unicauca.saberpro.frontend.model.Models.EvaluationView;
import co.unicauca.saberpro.frontend.model.Models.PageView;
import co.unicauca.saberpro.frontend.model.Models.PendingQuestionView;
import co.unicauca.saberpro.frontend.model.Models.QuestionForm;
import co.unicauca.saberpro.frontend.model.Models.QuestionVersionView;
import co.unicauca.saberpro.frontend.model.Models.QuestionView;
import co.unicauca.saberpro.frontend.model.Models.ReviewHistoryView;
import co.unicauca.saberpro.frontend.model.Models.RoundView;
import co.unicauca.saberpro.frontend.model.Models.UserView;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Patron Facade: las pantallas solo hablan con la fachada; aqui se usa con APIs falsas. */
class BancoPreguntasFacadeTest {

    private static final UserView AUTOR = new UserView("u-1", "autor1", "Autor Uno", "a@x.co", Role.AUTOR_PREGUNTAS,
            "ACTIVO");

    private final FakeUserApi users = new FakeUserApi();
    private final FakeQuestionApi questions = new FakeQuestionApi();
    private final FakeReviewApi reviews = new FakeReviewApi();
    private final BancoPreguntasFacade facade = new BancoPreguntasFacade(users, questions, reviews);

    private QuestionForm form() {
        return new QuestionForm("MULTIPLE_CHOICE", "Contexto", "¿Pregunta directa?", List.of("a", "b", "c", "d"),
                "a", "Justificacion", "Bibliografia", "Competencia", "Tema", "Subtema", DifficultyLevel.BAJO, null);
    }

    @Test
    void elLoginGuardaLaSesionYElLogoutLaBorraYCierraLaSesionDeKeycloak() {
        assertEquals(AUTOR, facade.login("autor1", "Autor123!"));
        assertEquals("autor1", facade.getCurrentUser().login());

        facade.logout();
        assertNull(facade.getCurrentUser());
        assertTrue(users.loggedOut);
    }

    @Test
    void alCrearUnaPreguntaLaFachadaPoneComoAutorAlUsuarioAutenticado() {
        facade.login("autor1", "Autor123!");
        facade.createQuestion(form());

        assertEquals("autor1", questions.lastForm.authorLogin());
    }

    @Test
    void lasPantallasSuscritasSeEnteranDeLosCambiosEnPreguntas() {
        facade.login("autor1", "Autor123!");
        int[] avisos = {0};
        facade.questionChanges().agregarObserver(() -> avisos[0]++);

        facade.createQuestion(form());
        facade.submitForReview("q-1");
        facade.reviseQuestion("q-1", form());

        assertEquals(3, avisos[0]);
    }

    @Test
    void lasOperacionesDelUsuarioUsanElLoginDeLaSesion() {
        facade.login("autor1", "Autor123!");

        facade.searchMyQuestions(QuestionStatus.BORRADOR, null, null, 1, 10);
        assertEquals("autor1", questions.lastAuthor);

        facade.evaluate("q-1", EvaluationVerdict.APROBADA, "Bien");
        assertEquals("autor1", reviews.lastReviewer);
    }

    @Test
    void sinSesionNoSePuedenHacerOperacionesDeUsuario() {
        assertThrows(IllegalStateException.class, () -> facade.createQuestion(form()));
        assertThrows(IllegalStateException.class, facade::listMyAssignments);
        assertThrows(IllegalStateException.class, () -> facade.submitForReview("q-1"));
        assertThrows(IllegalStateException.class, () -> facade.reviseQuestion("q-1", form()));
        assertThrows(IllegalStateException.class, () -> facade.reviewHistory("q-1"));
    }

    // ---- HU06 ----

    @Test
    void laVersionMejoradaSeEnviaANombreDelAutorYDevuelveLaNuevaVersion() {
        facade.login("autor1", "Autor123!");

        QuestionView revised = facade.reviseQuestion("q-1", form());

        assertEquals("q-1", questions.lastRevisedId);
        assertEquals("autor1", questions.lastForm.authorLogin());
        assertEquals(2, revised.version());
        assertEquals(QuestionStatus.BORRADOR, revised.status());
    }

    @Test
    void elHistorialYLasVersionesLlegandelBackend() {
        facade.login("autor1", "Autor123!");

        ReviewHistoryView history = facade.reviewHistory("q-1");
        List<QuestionVersionView> versions = facade.listQuestionVersions("q-1");

        assertEquals("q-1", history.questionId());
        assertEquals("Falta precision.", history.latestObservations());
        assertEquals(List.of(1, 2), versions.stream().map(QuestionVersionView::version).toList());
    }

    // ---- APIs falsas ----

    private static final class FakeUserApi implements UserApi {
        boolean loggedOut;

        @Override
        public UserView login(String login, String password) {
            return AUTOR;
        }

        @Override
        public void logout() {
            loggedOut = true;
        }

        @Override
        public UserView register(String login, String fullName, String email, Role role, String password) {
            return new UserView("u-2", login, fullName, email, role, "ACTIVO");
        }

        @Override
        public List<UserView> listReviewers() {
            return List.of();
        }
    }

    private static final class FakeQuestionApi implements QuestionApi {
        QuestionForm lastForm;
        String lastAuthor;
        String lastRevisedId;

        private QuestionView view(String id, int version) {
            return new QuestionView(id, "MULTIPLE_CHOICE", null, null, List.of(), null, null, null, null, null,
                    null, DifficultyLevel.BAJO, QuestionStatus.BORRADOR, "Borrador", "#FFE082", true, "autor1", null,
                    version, false, null);
        }

        @Override
        public QuestionView create(QuestionForm form) {
            lastForm = form;
            return view("q-1", 1);
        }

        @Override
        public QuestionView update(String id, QuestionForm form) {
            lastForm = form;
            return view(id, 1);
        }

        @Override
        public QuestionView findById(String id) {
            return view(id, 1);
        }

        @Override
        public PageView<QuestionView> search(String author, QuestionStatus status, String topic, String keyword,
                                             int page, int size) {
            lastAuthor = author;
            return new PageView<>(List.of(), page, size, 0, 1);
        }

        @Override
        public QuestionView submitForReview(String id) {
            return view(id, 1);
        }

        @Override
        public QuestionView revise(String id, QuestionForm form) {
            lastRevisedId = id;
            lastForm = form;
            return view(id, 2);
        }

        @Override
        public List<QuestionVersionView> versions(String id) {
            return List.of(
                    new QuestionVersionView(id, 1, false, null, "¿V1?", List.of(), null, null, null, null, null, null,
                            null, QuestionStatus.RECHAZADA, "Rechazada", "#EF9A9A", null, "2026-11-20T10:00"),
                    new QuestionVersionView(id, 2, true, null, "¿V2?", List.of(), null, null, null, null, null, null,
                            null, QuestionStatus.BORRADOR, "Borrador", "#FFE082", null, null));
        }
    }

    private static final class FakeReviewApi implements ReviewApi {
        String lastReviewer;

        @Override
        public List<PendingQuestionView> pendingQuestions() {
            return List.of();
        }

        @Override
        public List<AssignmentView> assign(String questionId, List<String> reviewers, String assignedBy) {
            return List.of();
        }

        @Override
        public List<AssignmentView> assignedTo(String reviewerLogin) {
            lastReviewer = reviewerLogin;
            return List.of();
        }

        @Override
        public EvaluationView evaluate(String questionId, String reviewerLogin, EvaluationVerdict verdict,
                                       String observations) {
            lastReviewer = reviewerLogin;
            return new EvaluationView("e-1", questionId, reviewerLogin, verdict, observations, null, 1, 1);
        }

        @Override
        public List<EvaluationView> evaluations(String questionId) {
            return List.of();
        }

        @Override
        public ReviewHistoryView history(String questionId) {
            EvaluationView rejected = new EvaluationView("e-1", questionId, "rev1", EvaluationVerdict.RECHAZADA,
                    "Falta precision.", null, 1, 1);
            return new ReviewHistoryView(questionId, "autor1", 1, 1, "RECHAZADA", "Rechazada",
                    List.of(new RoundView(1, 1, "¿V1?", null, "RECHAZADA", "Rechazada", List.of(), rejected)));
        }
    }
}
