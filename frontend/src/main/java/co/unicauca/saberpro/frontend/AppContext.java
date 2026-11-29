package co.unicauca.saberpro.frontend;

import co.unicauca.saberpro.common.contract.Role;
import co.unicauca.saberpro.frontend.client.ApiClient;
import co.unicauca.saberpro.frontend.client.ApiException;
import co.unicauca.saberpro.frontend.client.AuthSession;
import co.unicauca.saberpro.frontend.client.KeycloakAuthClient;
import co.unicauca.saberpro.frontend.client.RestApis.RestQuestionApi;
import co.unicauca.saberpro.frontend.client.RestApis.RestReviewApi;
import co.unicauca.saberpro.frontend.client.RestApis.RestUserApi;
import co.unicauca.saberpro.frontend.client.UserApi;
import co.unicauca.saberpro.frontend.facade.BancoPreguntasFacade;
import co.unicauca.saberpro.frontend.model.Models.UserView;
import com.fasterxml.jackson.core.type.TypeReference;

import java.util.List;

/**
 * Contenedor de dependencias del frontend: se construye una vez al arrancar
 * y se comparte entre todas las ventanas. Las ventanas solo usan la fachada.
 *
 * La URL del API Gateway se puede cambiar con -Dsaberpro.gateway.url=...
 * y la de Keycloak con -Dsaberpro.keycloak.url=... (tercer corte).
 */
public final class AppContext {

    public static final String DEFAULT_GATEWAY_URL = "http://localhost:8080";
    public static final String DEFAULT_KEYCLOAK_URL = "http://localhost:8180";
    public static final String REALM = "saberpro";
    public static final String CLIENT_ID = "saberpro-frontend";

    private final BancoPreguntasFacade facade;

    public AppContext() {
        this(System.getProperty("saberpro.gateway.url", DEFAULT_GATEWAY_URL),
                System.getProperty("saberpro.keycloak.url", DEFAULT_KEYCLOAK_URL));
    }

    public AppContext(String gatewayUrl, String keycloakUrl) {
        AuthSession session = new AuthSession(new KeycloakAuthClient(keycloakUrl, REALM, CLIENT_ID));
        ApiClient client = new ApiClient(gatewayUrl, session);
        this.facade = new BancoPreguntasFacade(new KeycloakUserApi(client, session, new RestUserApi(client)),
                new RestQuestionApi(client), new RestReviewApi(client));
    }

    public AppContext(BancoPreguntasFacade facade) {
        this.facade = facade;
    }

    public BancoPreguntasFacade getFacade() {
        return facade;
    }

    /**
     * Login con Keycloak: la clave se envia solo a Keycloak (AuthSession) y
     * luego se piden los datos del usuario al user-service con el token recien
     * emitido (GET /api/users/me). El registro y la consulta de revisores se
     * delegan en RestUserApi.
     *
     * Transitorio (#55): cuando #61 mueva este login a RestUserApi(client, session),
     * esta clase se elimina y aqui queda {@code new RestUserApi(client, session)}.
     */
    static final class KeycloakUserApi implements UserApi {
        private final ApiClient client;
        private final AuthSession session;
        private final UserApi delegate;

        KeycloakUserApi(ApiClient client, AuthSession session, UserApi delegate) {
            this.client = client;
            this.session = session;
            this.delegate = delegate;
        }

        @Override
        public UserView login(String login, String password) {
            session.login(login, password);
            try {
                return client.get("/api/users/me", new TypeReference<>() { });
            } catch (ApiException ex) {
                session.logout();
                throw ex;
            }
        }

        @Override
        public void logout() {
            session.logout();
        }

        @Override
        public UserView register(String login, String fullName, String email, Role role, String password) {
            return delegate.register(login, fullName, email, role, password);
        }

        @Override
        public List<UserView> listReviewers() {
            return delegate.listReviewers();
        }
    }
}
