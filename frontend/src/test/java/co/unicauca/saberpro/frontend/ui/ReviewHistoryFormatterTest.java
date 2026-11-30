package co.unicauca.saberpro.frontend.ui;

import co.unicauca.saberpro.common.contract.EvaluationVerdict;
import co.unicauca.saberpro.common.contract.QuestionStatus;
import co.unicauca.saberpro.frontend.model.Models.AssignmentView;
import co.unicauca.saberpro.frontend.model.Models.EvaluationView;
import co.unicauca.saberpro.frontend.model.Models.QuestionVersionView;
import co.unicauca.saberpro.frontend.model.Models.ReviewHistoryView;
import co.unicauca.saberpro.frontend.model.Models.RoundView;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** HU06 (#61): texto del historial de revisiones (rondas, veredictos, observaciones y versiones). */
class ReviewHistoryFormatterTest {

    private static AssignmentView assigned(String reviewer, int round, boolean active) {
        return new AssignmentView("q-1", reviewer, "admin", null, round, round, "EN_REVISION", active);
    }

    private static final RoundView ROUND_1 = new RoundView(1, 1, "¿Version uno?", null, "RECHAZADA", "Rechazada",
            List.of(assigned("rev1", 1, false), assigned("rev2", 1, false)),
            new EvaluationView("e-1", "q-1", "rev1", EvaluationVerdict.RECHAZADA, "El distractor C es obvio.", null,
                    1, 1));

    private static final RoundView ROUND_2 = new RoundView(2, 2, "¿Version dos?", null, "PENDIENTE",
            "Pendiente de revision", List.of(), null);

    private static ReviewHistoryView history(RoundView... rounds) {
        RoundView last = rounds[rounds.length - 1];
        return new ReviewHistoryView("q-1", "autor1", last.round(), last.questionVersion(), last.status(),
                last.statusLabel(), List.of(rounds));
    }

    @Test
    void muestraCadaRondaConSuVersionRevisoresVeredictoYObservaciones() {
        String text = ReviewHistoryFormatter.format(history(ROUND_1, ROUND_2), List.of());

        assertTrue(text.startsWith("Estado actual: Pendiente de revision (ronda 2, version 2)"));
        assertTrue(text.contains("RONDA 1 - version 1 - Rechazada"));
        assertTrue(text.contains("  Pregunta: ¿Version uno?"));
        assertTrue(text.contains("  Revisores: rev1, rev2"));
        assertTrue(text.contains("  Evaluacion: Rechazada por rev1"));
        assertTrue(text.contains("  Observaciones: El distractor C es obvio."));
        assertTrue(text.contains("RONDA 2 - version 2 - Pendiente de revision"));
        assertTrue(text.contains("  Revisores: (sin asignar)"));
        assertTrue(text.contains("  Evaluacion: pendiente"));
        assertTrue(text.indexOf("RONDA 1") < text.indexOf("RONDA 2"));
    }

    @Test
    void unaEvaluacionSinObservacionesLoIndica() {
        RoundView approved = new RoundView(1, 1, "¿P?", null, "APROBADA", "Aprobada", List.of(assigned("rev1", 1, false)),
                new EvaluationView("e-1", "q-1", "rev1", EvaluationVerdict.APROBADA, "", null, 1, 1));

        assertTrue(ReviewHistoryFormatter.format(history(approved), null).contains("Observaciones: (sin observaciones)"));
    }

    @Test
    void sinRondasDiceQueLaPreguntaNoHaPasadoPorRevision() {
        assertEquals(ReviewHistoryFormatter.NO_ROUNDS, ReviewHistoryFormatter.format(null, null));
        assertEquals(ReviewHistoryFormatter.NO_ROUNDS,
                ReviewHistoryFormatter.format(new ReviewHistoryView("q-1", "autor1", 1, 1, null, null, null), null));
    }

    @Test
    void listaLasVersionesDeLaPreguntaSoloSiHayMasDeUna() {
        QuestionVersionView v1 = new QuestionVersionView("q-1", 1, false, "C", "¿Version uno?",
                List.of("A", "B", "C", "D"), "A", null, null, null, null, null, null, QuestionStatus.RECHAZADA,
                "Rechazada", "#EF9A9A", "2026-10-01T08:00", "2026-11-20T10:30");
        QuestionVersionView v2 = new QuestionVersionView("q-1", 2, true, "C", "¿Version dos?",
                List.of("A", "B", "X", "D"), "A", null, null, null, null, null, null, QuestionStatus.BORRADOR,
                "Borrador", "#FFE082", "2026-11-20T10:30", null);

        String text = ReviewHistoryFormatter.format(history(ROUND_1), List.of(v1, v2));

        assertTrue(text.contains("VERSIONES DE LA PREGUNTA"));
        assertTrue(text.contains("Version 1 - Rechazada - archivada el 2026-11-20 10:30"));
        assertTrue(text.contains("Opciones: A | B | C | D (correcta: A)"));
        assertTrue(text.contains("Version 2 (actual) - Borrador"));
        assertFalse(ReviewHistoryFormatter.format(history(ROUND_1), List.of(v2)).contains("VERSIONES"));
    }

    @Test
    void lasObservacionesMasRecientesSonLasDeLaUltimaRondaEvaluada() {
        assertEquals("El distractor C es obvio.", history(ROUND_1, ROUND_2).latestObservations());
        assertNull(history(ROUND_2).latestObservations());
    }
}
