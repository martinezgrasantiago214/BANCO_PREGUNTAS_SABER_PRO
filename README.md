# Banco de Preguntas Saber PRO

Sistema para que los docentes de la Universidad del Cauca construyan, revisen y mejoren las
preguntas de selección múltiple de las pruebas Saber PRO. Proyecto de Ingeniería de Software II
(2026.2), construido en tres iteraciones:

| Corte | Arquitectura | Atributo principal |
|-------|--------------|--------------------|
| 1 | Monolito de escritorio en capas (Swing, MVC, Microkernel, Tuberías y Filtros) | Modificabilidad |
| 2 | Microservicios orientados a eventos (RabbitMQ), frontend separado por API REST y API Gateway | Escalabilidad |
| **3** | **+ Keycloak/JWT, arquitectura limpia (DDD + hexagonal) en el review-service, todo en Docker** | **Seguridad y modificabilidad** |

**Integrantes:** Oscar Alejandro Menza Chavisnan, Santiago Martínez Grajales, Andrés Felipe Florín Burbano.

## Documentación

- **Documento de arquitectura del tercer corte:** [`docs/ARQUITECTURA.md`](docs/ARQUITECTURA.md),
  también en [Word](docs/Documento-Arquitectura-Tercer-Corte.docx) y [PDF](docs/Documento-Arquitectura-Tercer-Corte.pdf).
- Diagramas del tercer corte (C4, DDD/hexagonal, secuencias, despliegue): [`docs/diagramas/tercer-corte/`](docs/diagramas/tercer-corte).
- Segundo corte (microservicios): [`docs/segundo-corte/`](docs/segundo-corte).
- Primer corte (monolito): [`docs/primer-corte/`](docs/primer-corte). Su código sigue en el historial de git
  (commit `74ab78d` y anteriores).
- Tablero en Jira: proyecto *Pruebas Saber Pro* (PSP).

## Requisitos funcionales (historias de usuario)

| HU | Jira | Historia | API principal (vía gateway) |
|----|------|----------|-----------------------------|
| HU01 | PSP-6 | El autor crea preguntas (validación estructural, 400 con todos los errores) | `POST /api/questions` |
| HU02 | PSP-8 | El autor envía su Borrador a *Pendiente de revisión* (patrón State) | `PATCH /api/questions/{id}/submit-review` |
| HU03 | PSP-9 | El autor lista, busca, filtra, pagina y edita sus preguntas | `GET /api/questions`, `PUT /api/questions/{id}` |
| HU04 | PSP-11 | El administrador asigna de 1 a 3 revisores; se les envía un correo | `GET /api/reviews/pending-questions`, `POST /api/reviews/assignments` |
| HU05 | PSP-44 | El revisor lista sus asignaciones y aprueba o rechaza con observaciones | `GET /api/reviews/assignments`, `POST /api/reviews/evaluations` |
| **HU06** | **PSP-51** | **El autor ve el historial de revisiones, crea la versión mejorada de una pregunta rechazada y la reenvía (ronda n+1); se notifica a los implicados** | `GET /api/reviews/history/{id}`, `POST /api/questions/{id}/revisions`, `GET /api/questions/{id}/versions` |

## Requisitos no funcionales del tercer corte

| RNF | Requisito | Cómo se cumple |
|-----|-----------|----------------|
| RNF1 | Autenticación y autorización con JWT y un sistema externo | **Keycloak** (realm `saberpro`, importado solo). El gateway y cada servicio validan el JWT; roles `ADMINISTRADOR`, `AUTOR_PREGUNTAS`, `REVISOR` y `SERVICIO`; el usuario de cada operación sale del token. Gestión de usuarios y roles por Postman. |
| RNF2 | Arquitectura limpia en un microservicio | **review-service** con DDD (agregado `QuestionReview`, objetos de valor, eventos de dominio) y arquitectura hexagonal (puertos y adaptadores), verificada con ArchUnit. |
| RNF3 | Microservicios en Docker | Dockerfile multi-etapa y `docker-compose.yml` con 8 contenedores, *healthchecks* y 5 volúmenes. |
| RNF4 | Documento final y repositorio documentado | Este README y el documento de arquitectura. |

## Tecnologías

Java 17 · Spring Boot 3.3 (Web, Security OAuth2 Resource Server, AMQP, Actuator) · Spring Cloud Gateway ·
Keycloak 25 + PostgreSQL 16 · RabbitMQ 3.13 · SQLite · Java Swing · springdoc-openapi (Swagger) ·
JUnit 5 + ArchUnit · Docker Compose · Postman/Newman.

## Arquitectura

```
                       ┌──────────── Keycloak :8180 (+ PostgreSQL) ────────────┐
                       │ login (usuario/clave)        JWKS / client credentials │
 frontend (Swing) ─────┘                                                        │
   │  Authorization: Bearer <JWT>                                               │
   └──> api-gateway :8080 (valida JWT y rol) ──┬──> user-service      (adaptador del Admin API de Keycloak)
                                               ├──> question-service  (HU01-HU03, versiones de HU06)
                                               └──> review-service    (HU04-HU06, DDD + hexagonal)

 question-service ─┐                                   ┌──> review-service       (question.submitted)
 review-service  ──┴─> RabbitMQ (saberpro.events) ────┼──> question-service     (review.evaluated)
                                                       └──> notification-service (review.assigned, review.evaluated,
                                                                                  review.resubmitted)
```

| Módulo | Qué contiene |
|--------|--------------|
| `common` | Contratos compartidos (eventos, enums del API), bus de eventos (Observer), manejo de errores y la seguridad común: `ResourceServerSecurityConfig`, conversión de roles de Keycloak, `CurrentUserProvider` y token de servicio (`ServiceTokenProvider`). |
| `user-service` | Consulta y registro de usuarios sobre el Admin API de Keycloak (ya no guarda contraseñas). |
| `question-service` | Preguntas: Builder, fábricas por tipo, validación estructural, estados (State), **versiones mejoradas** (HU06). SQLite propio. |
| `review-service` | Asignaciones, evaluaciones y **rondas de revisión** por versión. DDD + hexagonal. SQLite propio. |
| `notification-service` | Correos de HU04, HU05 y HU06 (SMTP o bandeja de salida en archivo). Escala con réplicas. |
| `api-gateway` | Única entrada, validación del JWT por rol y Swagger UI unificado. |
| `frontend` | Cliente Swing con login en Keycloak; solo habla con el gateway (`BancoPreguntasFacade`). |

## Cómo ejecutarlo con Docker

Requisito: Docker (con Docker Compose). No hace falta Maven ni JDK para el backend.

```bash
docker compose up --build -d
```

Arranca, en orden y con *healthchecks*: PostgreSQL → Keycloak (importa el realm) → RabbitMQ →
los 4 microservicios → el gateway. La primera vez tarda unos minutos.

| Recurso | URL |
|---------|-----|
| API Gateway y Swagger UI (botón *Authorize* para el JWT) | http://localhost:8080/swagger-ui.html |
| Consola de Keycloak | http://localhost:8180/admin (admin / admin) |
| Consola de RabbitMQ | http://localhost:15672 (guest / guest) |

Usuarios de prueba del realm: `admin/Admin123!`, `autor1/Autor123!`, `autor2/Autor123!`,
`rev1/Revisor123!`, `rev2/Revisor123!`, `rev3/Revisor123!`.

```bash
docker compose up -d --scale notification-service=3   # escenario de escalabilidad
docker compose ps                                     # estado de los contenedores
docker compose down                                   # apagar (los volúmenes conservan los datos)
```

Para cambiar claves o el secreto del cliente de servicio, copie `.env.example` como `.env`.

**Frontend de escritorio** (necesita JDK 17+ y Maven, con el backend arriba):

```bash
mvn -pl frontend -am package -DskipTests
java -jar frontend/target/frontend-2.0.0.jar
```

Si el gateway o Keycloak están en otra dirección: `-Dsaberpro.gateway.url=...` y `-Dsaberpro.keycloak.url=...`.

**Desde VS Code:** con `docker compose up -d keycloak rabbitmq` encendidos, abra *Run and Debug*,
elija **"Banco de Preguntas (todo el sistema)"** y dele Play (configuración en `.vscode/launch.json`).

## Postman

[`postman/BancoPreguntas-API.postman_collection.json`](postman/BancoPreguntas-API.postman_collection.json):
76 peticiones con 147 aserciones, en este orden:

0. Tokens de Keycloak (uno por rol y el token de servicio).
1. **Gestión de usuarios y roles en Keycloak** (Admin REST API): listar roles y usuarios, crear un usuario,
   asignarle el rol REVISOR, verificar su token y eliminarlo.
2. Usuarios a través del user-service.
3. Seguridad: peticiones sin token, con token alterado y con un rol que no corresponde (401/403).
4. Flujo completo HU01 → HU06 con dos rondas de revisión.
5. Documentación y salud.

Con el sistema en Docker, se ejecuta completa con el *Collection Runner* de Postman o con Newman:

```bash
npx newman run postman/BancoPreguntas-API.postman_collection.json
```

## Patrones de diseño

| Tipo | Patrón | Dónde |
|------|--------|-------|
| Creacional | **Builder** | `Question.builder()` (question-service); `reviseWith` crea la versión n+1 |
| Creacional | **Factory Method** | `QuestionFactory` y subclases, cargadas por reflexión en `QuestionFactoryRegistry` |
| Estructural | **Adapter** | `SmtpEmailChannelAdapter`, `OutboxFileChannel`; los adaptadores hexagonales del review-service |
| Estructural | **Facade** | `BancoPreguntasFacade` (frontend) |
| Comportamiento | **State** | Estados de la pregunta; HU06 agrega `startRevision()` (solo desde Rechazada) |
| Comportamiento | **Observer** | `DomainEventBus` + `RabbitEventForwarder`; `Subject`/`Observer` en el frontend |
| Arquitectura | Microservicios, API Gateway, eventos, hexagonal, DDD táctico, Client Credentials | ver el [documento de arquitectura](docs/ARQUITECTURA.md#9-patrones-de-diseño-implementados) |

## Pruebas

`mvn test` ejecuta **303 pruebas** JUnit 5 sin Keycloak, RabbitMQ ni servidor de correo (el usuario
autenticado y los puertos se simulan con dobles en memoria):

| Módulo | Pruebas |
|--------|---------|
| common | 33 |
| user-service | 19 |
| question-service | 142 |
| review-service | 53 (incluye `HexagonalArchitectureTest` con ArchUnit) |
| notification-service | 23 |
| frontend | 33 |
