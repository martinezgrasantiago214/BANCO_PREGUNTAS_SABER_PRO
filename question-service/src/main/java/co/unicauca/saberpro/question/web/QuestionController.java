package co.unicauca.saberpro.question.web;

import co.unicauca.saberpro.common.contract.QuestionStatus;
import co.unicauca.saberpro.common.contract.Role;
import co.unicauca.saberpro.common.security.AuthenticatedUser;
import co.unicauca.saberpro.common.security.CurrentUserProvider;
import co.unicauca.saberpro.question.access.QuestionFilterCriteria;
import co.unicauca.saberpro.question.application.QuestionApplicationService;
import co.unicauca.saberpro.question.web.QuestionDtos.PageResponse;
import co.unicauca.saberpro.question.web.QuestionDtos.QuestionInput;
import co.unicauca.saberpro.question.web.QuestionDtos.QuestionResponse;
import co.unicauca.saberpro.question.web.QuestionDtos.QuestionTypeResponse;
import co.unicauca.saberpro.question.web.QuestionDtos.QuestionVersionResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * API REST de preguntas (HU01, HU02, HU03 y HU06).
 *
 * Tercer corte (RNF1): el autor ya no viaja en el JSON; sale del token JWT de
 * Keycloak a traves de {@link CurrentUserProvider}. Si el cuerpo trae un
 * "authorLogin" se ignora. Solo el rol Autor de preguntas crea, edita, envia
 * a revision y saca versiones mejoradas, siempre de sus propias preguntas
 * (esa regla fina la aplica el caso de uso: 403 si no es el autor).
 */
@RestController
@RequestMapping("/api/questions")
@Tag(name = "Preguntas")
public class QuestionController {

    private final QuestionApplicationService service;
    private final CurrentUserProvider currentUser;

    public QuestionController(QuestionApplicationService service, CurrentUserProvider currentUser) {
        this.service = service;
        this.currentUser = currentUser;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AUTOR_PREGUNTAS')")
    @Operation(summary = "HU01: el autor autenticado crea una pregunta (queda en Borrador) [PSP-16/17/18]")
    public QuestionResponse create(@RequestBody QuestionInput input) {
        return QuestionResponse.from(service.create(input.toRequest(author())));
    }

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "HU03: lista preguntas con filtros y paginacion; un autor solo ve las suyas [PSP-24..27]")
    public PageResponse<QuestionResponse> search(@RequestParam(required = false) String author,
                                                 @RequestParam(required = false) QuestionStatus status,
                                                 @RequestParam(required = false) String topic,
                                                 @RequestParam(required = false) String keyword,
                                                 @RequestParam(defaultValue = "1") int page,
                                                 @RequestParam(defaultValue = "10") int size) {
        AuthenticatedUser user = currentUser.current();
        String authorFilter = user.isAdministrator() ? author : user.login();
        QuestionFilterCriteria criteria = new QuestionFilterCriteria()
                .setAuthorLogin(authorFilter).setStatus(status).setTopic(topic).setKeyword(keyword)
                .setPage(page).setPageSize(size);
        return PageResponse.from(service.search(criteria));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Consulta una pregunta por id (autor, revisor o administrador)")
    public QuestionResponse findById(@PathVariable String id) {
        return QuestionResponse.from(service.findById(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('AUTOR_PREGUNTAS')")
    @Operation(summary = "HU03: el autor edita su pregunta en Borrador [PSP-28]")
    public QuestionResponse update(@PathVariable String id, @RequestBody QuestionInput input) {
        return QuestionResponse.from(service.update(id, input.toRequest(author())));
    }

    @PatchMapping("/{id}/submit-review")
    @PreAuthorize("hasRole('AUTOR_PREGUNTAS')")
    @Operation(summary = "HU02: el autor envia su Borrador a Pendiente de revision [PSP-21]")
    public QuestionResponse submitForReview(@PathVariable String id) {
        return QuestionResponse.from(service.submitForReview(id, author()));
    }

    @PostMapping("/{id}/revisions")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('AUTOR_PREGUNTAS')")
    @Operation(summary = "HU06: el autor crea la version mejorada de su pregunta Rechazada (Borrador, version + 1)")
    public QuestionResponse revise(@PathVariable String id, @RequestBody QuestionInput input) {
        return QuestionResponse.from(service.revise(id, input.toRequest(author())));
    }

    @GetMapping("/{id}/versions")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "HU06: versiones de una pregunta, de la primera a la actual")
    public List<QuestionVersionResponse> versions(@PathVariable String id) {
        List<QuestionVersionResponse> versions = new ArrayList<>(service.listVersions(id).stream()
                .map(QuestionVersionResponse::archived).toList());
        versions.add(QuestionVersionResponse.current(service.findById(id)));
        return versions;
    }

    @GetMapping("/types")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Tipos de pregunta disponibles (fabricas cargadas por reflexion)")
    public List<QuestionTypeResponse> types() {
        return service.availableTypes().stream().map(QuestionTypeResponse::from).toList();
    }

    /** Login del autor autenticado (sale del token, no del cuerpo de la peticion). */
    private String author() {
        AuthenticatedUser user = currentUser.current();
        return user.hasRole(Role.AUTOR_PREGUNTAS) ? user.login() : null;
    }
}
