package co.unicauca.saberpro.question;

import co.unicauca.saberpro.common.messaging.MessagingConfig;
import co.unicauca.saberpro.common.security.ResourceServerSecurityConfig;
import co.unicauca.saberpro.common.security.SecurityExceptionHandler;
import co.unicauca.saberpro.common.web.GlobalApiExceptionHandler;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Import;

/**
 * Microservicio de preguntas: gestion, validacion estructural, ciclo de vida
 * y versiones mejoradas (puerto 8082). Es un resource server: toda peticion
 * a /api/** trae un token JWT de Keycloak.
 */
@SpringBootApplication
@Import({MessagingConfig.class, GlobalApiExceptionHandler.class, ResourceServerSecurityConfig.class,
        SecurityExceptionHandler.class})
public class QuestionServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(QuestionServiceApplication.class, args);
    }
}
