package co.unicauca.saberpro.notification.application;

import co.unicauca.saberpro.common.contract.EvaluationVerdict;
import co.unicauca.saberpro.common.events.QuestionEvaluatedEvent;
import co.unicauca.saberpro.common.events.QuestionResubmittedForReviewEvent;
import co.unicauca.saberpro.common.events.ReviewersAssignedEvent;
import co.unicauca.saberpro.notification.channel.NotificationChannel;
import co.unicauca.saberpro.notification.directory.UserDirectory;
import co.unicauca.saberpro.notification.domain.DeliveryResult;
import co.unicauca.saberpro.notification.domain.Notification;
import co.unicauca.saberpro.notification.domain.Recipient;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Envia las notificaciones que disparan los eventos. Intenta primero el canal
 * principal (SMTP) y, si falla, deja el mensaje en el canal de respaldo
 * (bandeja de salida en archivo), como hacia el primer corte.
 */
public class NotificationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationChannel primary;
    private final NotificationChannel fallback;
    private final UserDirectory users;

    public NotificationService(NotificationChannel primary, NotificationChannel fallback, UserDirectory users) {
        this.primary = primary;
        this.fallback = fallback;
        this.users = users;
    }

    /** Entrega una notificacion por el canal principal o, si falla, por el de respaldo. */
    public DeliveryResult deliver(Notification notification) {
        DeliveryResult result = primary.send(notification);
        if (result.delivered() || fallback == null) {
            return result;
        }
        DeliveryResult fallbackResult = fallback.send(notification);
        return new DeliveryResult(fallbackResult.delivered(), fallbackResult.channel(),
                fallbackResult.detail() + " (" + primary.name() + ": " + result.detail() + ")");
    }

    /**
     * HU04 (PSP-34): avisa por correo a cada revisor asignado. Si no se
     * encuentra a un revisor o falla su envio, se intenta igual con los demas.
     *
     * @return el resultado del envio a cada revisor encontrado.
     */
    public List<DeliveryResult> onReviewersAssigned(ReviewersAssignedEvent event) {
        List<String> logins = event.reviewerLogins() == null ? List.of() : event.reviewerLogins();
        List<DeliveryResult> results = new ArrayList<>();
        for (String login : new LinkedHashSet<>(logins)) {
            Optional<Recipient> reviewer = findQuietly(login);
            if (reviewer.isEmpty()) {
                LOGGER.warn("No se encontro al revisor {} para avisarle la asignacion de la pregunta {}",
                        login, event.questionId());
                continue;
            }
            results.add(safeDeliver(assignmentNotice(reviewer.get(), event)));
        }
        return results;
    }

    private Optional<Recipient> findQuietly(String login) {
        try {
            return users.findByLogin(login);
        } catch (RuntimeException ex) {
            LOGGER.error("Error al consultar al usuario {}", login, ex);
            return Optional.empty();
        }
    }

    /**
     * HU05 (PSP-49): avisa al autor y a los administradores del resultado de
     * la evaluacion, con el veredicto y las observaciones del revisor.
     *
     * Cada destinatario recibe un solo correo, aunque el autor tambien sea
     * administrador. Si un envio falla, se intenta igual con los demas.
     *
     * @return el resultado del envio a cada destinatario encontrado.
     */
    public List<DeliveryResult> onQuestionEvaluated(QuestionEvaluatedEvent event) {
        Map<String, Recipient> recipients = new LinkedHashMap<>();
        findQuietly(event.authorLogin()).ifPresentOrElse(
                author -> recipients.put(author.login(), author),
                () -> LOGGER.warn("No se encontro al autor {} para avisarle la evaluacion de la pregunta {}",
                        event.authorLogin(), event.questionId()));
        for (Recipient admin : administratorsQuietly()) {
            recipients.putIfAbsent(admin.login(), admin);
        }
        if (recipients.isEmpty()) {
            LOGGER.warn("Nadie a quien avisar la evaluacion de la pregunta {}", event.questionId());
        }

        List<DeliveryResult> results = new ArrayList<>();
        for (Recipient recipient : recipients.values()) {
            boolean isAuthor = recipient.login().equals(event.authorLogin());
            results.add(safeDeliver(evaluationNotice(recipient, isAuthor, event)));
        }
        return results;
    }

    /**
     * HU06: llego a revision una version mejorada de una pregunta rechazada.
     * Se avisa a los implicados, un correo por persona aunque tenga varios
     * papeles:
     * <ul>
     *   <li>los administradores, que deben asignar revisores otra vez;</li>
     *   <li>los revisores de la ronda anterior, para que sepan que su
     *       observacion se atendio;</li>
     *   <li>el autor, como constancia de que su version quedo en revision.</li>
     * </ul>
     * Si no se encuentra a alguien o falla su envio, se intenta igual con los demas.
     *
     * @return el resultado del envio a cada destinatario encontrado.
     */
    public List<DeliveryResult> onQuestionResubmitted(QuestionResubmittedForReviewEvent event) {
        Map<String, Recipient> recipients = new LinkedHashMap<>();
        Map<String, ResubmissionRole> roles = new LinkedHashMap<>();
        for (Recipient admin : administratorsQuietly()) {
            recipients.putIfAbsent(admin.login(), admin);
            roles.putIfAbsent(admin.login(), ResubmissionRole.ADMINISTRATOR);
        }
        for (String login : event.previousReviewers()) {
            findQuietly(login).ifPresentOrElse(reviewer -> {
                recipients.putIfAbsent(reviewer.login(), reviewer);
                roles.putIfAbsent(reviewer.login(), ResubmissionRole.PREVIOUS_REVIEWER);
            }, () -> LOGGER.warn("No se encontro al revisor {} para avisarle la version {} de la pregunta {}",
                    login, event.questionVersion(), event.questionId()));
        }
        findQuietly(event.authorLogin()).ifPresentOrElse(author -> {
            recipients.putIfAbsent(author.login(), author);
            // El autor recibe su propio texto aunque tambien sea administrador o revisor.
            roles.put(author.login(), ResubmissionRole.AUTHOR);
        }, () -> LOGGER.warn("No se encontro al autor {} para avisarle la version {} de la pregunta {}",
                event.authorLogin(), event.questionVersion(), event.questionId()));

        List<DeliveryResult> results = new ArrayList<>();
        for (Recipient recipient : recipients.values()) {
            results.add(safeDeliver(resubmissionNotice(recipient, roles.get(recipient.login()), event)));
        }
        return results;
    }

    /** Papel de cada destinatario en el aviso de version mejorada; decide el texto del correo. */
    private enum ResubmissionRole { ADMINISTRATOR, PREVIOUS_REVIEWER, AUTHOR }

    private List<Recipient> administratorsQuietly() {
        try {
            return users.findAdministrators();
        } catch (RuntimeException ex) {
            LOGGER.error("Error al consultar los administradores", ex);
            return List.of();
        }
    }

    private DeliveryResult safeDeliver(Notification notification) {
        try {
            DeliveryResult result = deliver(notification);
            if (result.delivered()) {
                LOGGER.info("Notificacion enviada a {} por {}", notification.recipientEmail(), result.channel());
            } else {
                LOGGER.warn("No se pudo notificar a {}: {}", notification.recipientEmail(), result.detail());
            }
            return result;
        } catch (RuntimeException ex) {
            LOGGER.error("Error al notificar a {}", notification.recipientEmail(), ex);
            return DeliveryResult.failed("ERROR", ex.getMessage());
        }
    }

    private static Notification assignmentNotice(Recipient reviewer, ReviewersAssignedEvent event) {
        String question = event.directQuestion() != null && !event.directQuestion().isBlank()
                ? event.directQuestion() : event.questionId();

        StringBuilder body = new StringBuilder();
        body.append("Hola ").append(reviewer.fullName()).append(",\n\n");
        body.append("El administrador");
        if (event.assignedBy() != null && !event.assignedBy().isBlank()) {
            body.append(" (").append(event.assignedBy()).append(')');
        }
        body.append(" le asigno una pregunta para revisar.\n\n");
        body.append("Pregunta: ").append(question).append('\n');
        body.append("Identificador: ").append(event.questionId()).append("\n\n");
        body.append("Ingrese al Banco de Preguntas Saber PRO, en \"Preguntas asignadas\", para aprobarla o "
                + "rechazarla con sus observaciones.\n\n");
        body.append("Banco de Preguntas Saber PRO");

        return new Notification(reviewer.email(), reviewer.fullName(),
                "Nueva pregunta para revisar: " + abbreviate(question), body.toString());
    }

    private static Notification evaluationNotice(Recipient recipient, boolean isAuthor, QuestionEvaluatedEvent event) {
        String verdict = event.verdict().getLabel();
        String question = event.directQuestion() != null && !event.directQuestion().isBlank()
                ? event.directQuestion() : event.questionId();
        String observations = event.observations() == null || event.observations().isBlank()
                ? "(el revisor no dejo observaciones)" : event.observations();

        StringBuilder body = new StringBuilder();
        body.append("Hola ").append(recipient.fullName()).append(",\n\n");
        body.append(isAuthor ? "Su pregunta fue evaluada" : "Se evaluo una pregunta del banco")
                .append(" y quedo en estado ").append(verdict).append(".\n\n");
        body.append("Pregunta: ").append(question).append('\n');
        body.append("Identificador: ").append(event.questionId()).append('\n');
        if (!isAuthor) {
            body.append("Autor: ").append(event.authorLogin()).append('\n');
        }
        body.append("Version evaluada: ").append(event.questionVersion()).append('\n');
        body.append("Revisor: ").append(event.reviewerLogin()).append("\n\n");
        body.append("Observaciones del revisor:\n").append(observations).append("\n\n");
        if (isAuthor && event.verdict() == EvaluationVerdict.RECHAZADA) {
            body.append("Puede consultar las observaciones en el Banco de Preguntas Saber PRO y crear una version "
                    + "mejorada desde \"Mis preguntas\" (boton \"Crear version mejorada\"). La version mejorada "
                    + "vuelve a Borrador para que la corrija y la envie otra vez a revision.\n\n");
        }
        body.append("Banco de Preguntas Saber PRO");

        return new Notification(recipient.email(), recipient.fullName(), "Pregunta " + verdict + ": " + abbreviate(question),
                body.toString());
    }

    private static Notification resubmissionNotice(Recipient recipient, ResubmissionRole role,
                                                   QuestionResubmittedForReviewEvent event) {
        String question = event.directQuestion() != null && !event.directQuestion().isBlank()
                ? event.directQuestion() : event.questionId();
        int previousVersion = Math.max(event.questionVersion() - 1, 1);

        StringBuilder body = new StringBuilder();
        body.append("Hola ").append(recipient.fullName()).append(",\n\n");
        switch (role) {
            case AUTHOR -> body.append("La version ").append(event.questionVersion())
                    .append(" de su pregunta quedo en revision. El administrador le asignara revisores.\n\n");
            case PREVIOUS_REVIEWER -> body.append("El autor atendio sus observaciones y envio la version ")
                    .append(event.questionVersion()).append(" de una pregunta que usted rechazo en la version ")
                    .append(previousVersion).append(".\n\n");
            case ADMINISTRATOR -> body.append("Llego a revision la version ").append(event.questionVersion())
                    .append(" de una pregunta que habia sido rechazada. Debe asignarle revisores para la ronda ")
                    .append(event.round()).append(".\n\n");
        }
        body.append("Pregunta: ").append(question).append('\n');
        body.append("Identificador: ").append(event.questionId()).append('\n');
        body.append("Version: ").append(event.questionVersion()).append(" (ronda ").append(event.round())
                .append(")\n");
        if (role != ResubmissionRole.AUTHOR) {
            body.append("Autor: ").append(event.authorLogin()).append('\n');
        }
        if (!event.previousReviewers().isEmpty()) {
            body.append("Revisores de la ronda anterior: ").append(String.join(", ", event.previousReviewers()))
                    .append('\n');
        }
        if (event.previousObservations() != null && !event.previousObservations().isBlank()) {
            body.append("\nObservaciones de la version anterior:\n").append(event.previousObservations()).append('\n');
        }
        body.append('\n');
        if (role == ResubmissionRole.ADMINISTRATOR) {
            body.append("Ingrese al Banco de Preguntas Saber PRO, en \"Asignar revisores\", para asignarla.\n\n");
        } else {
            body.append("Puede ver el historial de revisiones en el Banco de Preguntas Saber PRO.\n\n");
        }
        body.append("Banco de Preguntas Saber PRO");

        return new Notification(recipient.email(), recipient.fullName(),
                "Version mejorada (v" + event.questionVersion() + ") en revision: " + abbreviate(question),
                body.toString());
    }

    private static String abbreviate(String text) {
        return text.length() <= 60 ? text : text.substring(0, 57) + "...";
    }
}
