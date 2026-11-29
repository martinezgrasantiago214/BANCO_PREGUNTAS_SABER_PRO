package co.unicauca.saberpro.frontend.client;

import co.unicauca.saberpro.common.contract.Role;
import co.unicauca.saberpro.frontend.model.Models.UserView;

import java.util.List;

/** Operaciones del user-service (via gateway). */
public interface UserApi {

    /** Inicia sesion en Keycloak y devuelve los datos del usuario autenticado. */
    UserView login(String login, String password);

    /**
     * Cierra la sesion (olvida los tokens). Por defecto no hace nada: las
     * implementaciones que guardan tokens (AuthSession) lo sobrescriben.
     */
    default void logout() {
    }

    UserView register(String login, String fullName, String email, Role role, String password);

    List<UserView> listReviewers();
}
