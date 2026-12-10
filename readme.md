# Sistema de Tickets de Atención a Fallas de Redes (Proyecto Tickets — FES Aragón)

Aplicación web y API REST desarrollada con **Java 17**, **Spring Boot 4.1.2**, **Spring Security**, **Spring Data JPA**, **Thymeleaf** y **PostgreSQL** para gestionar el ciclo de vida completo de incidencias en infraestructura de redes de computadoras, tomando como referencia el reporte técnico institucional **`FESA-2026-001`**.

> **Institución:** Facultad de Estudios Superiores Aragón, UNAM — Ingeniería en Computación  
> **Repositorio:** `OmarDiaz05/Tickets`

---

## Tabla de contenido

1. [Nombre y presentación del proyecto](#1-nombre-y-presentación-del-proyecto)
2. [Descripción general](#2-descripción-general)
3. [Objetivos](#3-objetivos)
4. [Características principales](#4-características-principales)
5. [Tecnologías utilizadas](#5-tecnologías-utilizadas)
6. [Arquitectura del sistema](#6-arquitectura-del-sistema)
7. [Esquemas y diagramas](#7-esquemas-y-diagramas)
8. [Explicación del funcionamiento](#8-explicación-del-funcionamiento)
9. [Estructura del proyecto](#9-estructura-del-proyecto)
10. [Base de datos](#10-base-de-datos)
11. [Instalación y configuración](#11-instalación-y-configuración)
12. [Instrucciones para ejecutar la aplicación](#12-instrucciones-para-ejecutar-la-aplicación)
13. [Estado actual del desarrollo](#13-estado-actual-del-desarrollo)
14. [Autores y colaboradores](#14-autores-y-colaboradores)

---

## 1. Nombre y presentación del proyecto

**Proyecto Tickets — Sistema de Tickets de Atención a Fallas (Redes)** es una plataforma de mesa de ayuda (*Help Desk*) orientada a la atención ordenada, trazable y auditable de fallas en redes universitarias (conectividad, enrutamiento, servicios web, DNS y red inalámbrica).

La solución integra en un mismo backend una **interfaz web responsiva construida con Thymeleaf y Bootstrap 5** y una **API REST documentada con OpenAPI / Swagger UI**, respaldadas por persistencia relacional en **PostgreSQL** y contenedorización con **Docker Compose**.

---

## 2. Descripción general

### ¿Qué es Proyecto Tickets?
Es un sistema integral que conecta a **Clientes** (usuarios que detectan y reportan una falla de red) con **Administradores de soporte técnico** (personal autorizado que diagnostica, atiende y documenta la solución) bajo reglas de negocio estrictas aplicadas desde el servidor.

### ¿Qué problema resuelve?
En la operación diaria de laboratorios y áreas de red sin una mesa de ayuda centralizada se presentan cuatro problemas recurrentes:
- **Pérdida de trazabilidad:** no queda constancia exacta de cuándo inició la falla, quién la atendió, cuánto duró la interrupción ni qué acciones correctivas se aplicaron.
- **Saltos de estado y cierres unilaterales:** se cierran reportes sin diagnóstico documentado o sin confirmación del usuario afectado.
- **Evidencias dispersas:** capturas de `ping`, `traceroute`, configuraciones `.cfg`/`.log` o documentos PDF quedan repartidos en correos o chats informales.
- **Ausencia de métricas:** no existe visibilidad en tiempo real sobre cuántos tickets hay por estado ni cuál es la satisfacción por categoría de falla o por administrador.

### Caso de referencia (`FESA-2026-001`)
El sistema modela y valida de extremo a extremo el reporte técnico **`FESA-2026-001`** (falla de ruta estática hacia el segmento `192.168.1.0/24`), cubriendo apertura, despacho, diagnóstico, pausa justificada, liquidación con causa raíz/acciones/pruebas, clausura con lecciones aprendidas, cálculo de tiempos y encuesta de satisfacción.

---

## 3. Objetivos

### Objetivo general
Desarrollar una aplicación web y API REST con Java y Spring Boot que permita registrar, asignar, dar seguimiento, auditar, resolver y evaluar tickets de fallas de red de manera segura, trazable y verificada mediante pruebas automatizadas.

### Objetivos específicos
1. Persistir en **PostgreSQL** un esquema relacional con usuarios, catálogos, tickets, historial de estados, comentarios, adjuntos, códigos de verificación y encuestas.
2. Proteger la plataforma mediante **Spring Security** con sesiones HTTP de servidor (`JSESSIONID`), contraseñas cifradas con **BCrypt**, protección **CSRF**, control de acceso por roles (`ROLE_CLIENTE`, `ROLE_ADMIN`), protección contra **IDOR** y registro de administradores validado por números de empleado autorizados de un solo uso.
3. Imponer una máquina de estados controlada en la capa de negocio (`Abierto → Registrado → En proceso ⇄ En pausa → Resuelto → Cerrado`), con asignación aleatoria a administradores activos y confirmación o rechazo obligatorio por el cliente titular.
4. Proveer comunicación interactiva (hilo de comentarios sin recargar la página, subida/descarga/previsualización de evidencias de hasta 5 MB), notificaciones por correo y avisos visuales en pantalla (*toasts*).
5. Habilitar un panel administrativo con filtros combinados sin recargar, gráficas **Chart.js** alimentadas con datos reales y reporte técnico consolidado imprimible.
6. Garantizar reproducibilidad y despliegue sencillo mediante **Gradle**, pruebas automatizadas con **H2** en modo PostgreSQL y contenedores **Docker Compose**.

---

## 4. Características principales

- **Autenticación segura sin JWT:** inicio de sesión por formulario web y API REST mediante sesión de servidor (`JSESSIONID`), hash **BCrypt** y protección **CSRF** con cookie `XSRF-TOKEN` y cabecera `X-XSRF-TOKEN`.
- **Registro diferenciado por rol:**
  - Registro abierto para **Clientes** con verificación obligatoria por correo electrónico (código de 6 dígitos generado con `SecureRandom`, vigencia de 10 minutos, máximo 5 intentos fallidos, bloqueo temporal de 5 minutos y espera de 60 segundos entre reenvíos).
  - Registro controlado para **Administradores** mediante números de empleado de 9 dígitos previamente autorizados y de un solo uso.
- **Gestión de tickets con folio automático e idempotencia:** generación de folios `FESA-<año>-<consecutivo base36>`, protección contra envíos duplicados mediante `guid` (HTTP `208` / `409`) y asignación aleatoria a un administrador activo (`elegirAdministradorAlAzar()`).
- **Ciclo de vida auditable y cálculo de tiempos:** transiciones validadas por tabla (`TRANSICIONES_PERMITIDAS`), registro automático de cada cambio en `historial_estados` y cálculo de `duracionAtencionMinutos` y `duracionInterrupcionMinutos` descontando pausas.
- **Confirmación del cliente:** en estado `Resuelto`, solo el cliente titular puede **aceptar la solución** (registrando lecciones aprendidas, cerrando el ticket y habilitando la encuesta) o **rechazarla** (regresando el ticket a `En proceso` con motivo obligatorio).
- **Chat y evidencias técnicas:** hilo de comentarios actualizado dinámicamente mediante `fetch`, con adjuntos de imágenes (`JPG`, `PNG`, `GIF`, `WEBP`), `PDF` y archivos de configuración (`.txt`, `.cfg`, `.conf`, `.log`) de hasta **5 MB**.
- **Encuestas y panel de métricas:** calificación única de 1 a 5 estrellas al cerrar el ticket, promedios por categoría y administrador, y gráficas **Chart.js** en el panel de administración.
- **Reporte técnico consolidado:** endpoint `/api/v1/tickets/{id}/reporte` y vista imprimible `/tickets/{id}/reporte` equivalente al formato `FESA-2026-001`.
- **API documentada y manejo uniforme de errores:** Swagger UI (`/swagger-ui.html`) con soporte CSRF y respuestas JSON consistentes mediante `ErrorDto` (`400`, `401`, `403`, `404`, `405`, `409`, `500`).

---

## 5. Tecnologías utilizadas

Todas las tecnologías listadas a continuación están **verificadas directamente en `build.gradle`, `Dockerfile`, `docker-compose.yml` y las plantillas HTML**:

| Categoría | Tecnología / Librería | Versión / Detalle real | Uso en el proyecto |
| :--- | :--- | :--- | :--- |
| **Lenguaje** | Java (OpenJDK / Eclipse Temurin) | Java 17 (Toolchain) | Lenguaje principal del backend |
| **Framework Backend** | Spring Boot | 4.1.2 | Base de la aplicación (`PticketsApplication`) |
| **Capa Web y API** | Spring Web MVC | Incluido en Boot 4.1.2 | Controladores REST (`/api/v1/*`) y controladores web |
| **Seguridad** | Spring Security | Incluido en Boot 4.1.2 | Sesiones `JSESSIONID`, BCrypt, CSRF y autorización por rol |
| **Persistencia ORM** | Spring Data JPA / Hibernate | Incluido en Boot 4.1.2 | Repositorios, `@EntityGraph`, `Specification` y `ddl-auto=update` |
| **Validación** | Spring Validation (Jakarta) | Incluido en Boot 4.1.2 | Validación declarativa de DTOs (`@Valid`, `@NotBlank`, `@Email`) |
| **Correo electrónico** | Spring Boot Starter Mail | Incluido en Boot 4.1.2 | Envío de correos HTML con `JavaMailSender` (SMTP + STARTTLS) |
| **Motor de plantillas** | Thymeleaf | Incluido en Boot 4.1.2 | Renderizado de las 14 vistas HTML del servidor |
| **Frontend UI** | Bootstrap & Bootstrap Icons | Bootstrap 5.3.3 / Icons 1.11.3 | Diseño responsivo, formularios, modales, badges y toasts |
| **Gráficas y dinamismo** | Chart.js & Fetch API (JS) | Chart.js 4.4.3 | Gráficas del panel admin, filtros y chat sin recargar página |
| **Base de datos** | PostgreSQL | PostgreSQL 16 (Docker) / Neon Tech | Base relacional principal (`tickets_db` / `neondb`) |
| **BD de pruebas** | H2 Database | `testRuntimeOnly` (`MODE=PostgreSQL`) | Ejecución aislada de la suite de pruebas sin alterar PostgreSQL |
| **Documentación API** | Springdoc OpenAPI / Swagger UI | 3.2.0 | Interfaz interactiva `/swagger-ui.html` y `/v3/api-docs` |
| **Compilación y utilidades** | Gradle Wrapper & Lombok | Gradle 9.8.2 | Construcción, ejecución, pruebas y reducción de boilerplate |
| **Pruebas automatizadas** | JUnit 5, Mockito, MockMvc | Spring Boot Test / Security Test | 28 clases de pruebas unitarias, integración, WebMvc y aceptación |
| **Contenedorización** | Docker & Docker Compose | `Dockerfile` multi-etapa + `postgres:16-alpine` | Empaquetado y despliegue reproducible con volúmenes persistentes |

---

## 6. Arquitectura del sistema

El sistema sigue una **arquitectura en capas monolítica modular** sobre Spring Boot, desplegable localmente o mediante **Docker Compose** (dos contenedores: `tickets-app` y `tickets-postgres`):

1. **Capa Cliente (Navegador Web y Clientes REST):**
   - El navegador renderiza vistas **Thymeleaf** estilizadas con **Bootstrap 5.3.3** y `estilos.css`, y consume la API interna con JavaScript (`fetch`) para filtrar tickets, actualizar comentarios, subir adjuntos y graficar métricas con **Chart.js**.
   - Herramientas como **Swagger UI** o **Postman** consumen directamente los endpoints bajo `/api/v1/*` enviando las cookies `JSESSIONID` y `XSRF-TOKEN` (junto con la cabecera `X-XSRF-TOKEN`).
2. **Capa de Seguridad (`config/SecurityConfig.java` y `security/*`):**
   - Intercepta cada solicitud antes de llegar a los controladores.
   - Valida el token CSRF en peticiones de escritura (`POST`, `PUT`, `PATCH`, `DELETE`), autentica con `UsuarioDetailsService` + `BCryptPasswordEncoder` y aplica reglas de acceso por ruta y rol.
   - Diferencia automáticamente entre peticiones HTML (redirecciones a `/login`, `/tickets/admin`, `/tickets/mis-tickets`) y peticiones API REST (respuestas JSON con `RespuestaJson`, `NoAutenticadoEntryPoint` HTTP `401` y `AccesoDenegadoHandler` HTTP `403`).
3. **Capa de Presentación y API (`controllers/` y `webControllers/`):**
   - **Controladores Web:** `AuthWebController` (login, registro, verificación) y `TicketWebController` (creación, listado, detalle, encuesta y reporte imprimible).
   - **Controladores REST (`/api/v1`):** `UsuarioController`, `TicketController`, `ComentarioController`, `AdjuntoController` y `EncuestaController`.
   - `GlobalExceptionHandler` captura excepciones de negocio y validación devolviendo un formato uniforme (`ErrorDto`).
4. **Capa de Negocio (`businessLayer/`):**
   - Concentra las reglas del dominio en 6 servicios (`UsuarioBusinessLayer`, `VerificacionCorreoBusinessLayer`, `TicketBusinessLayer`, `ComentarioBusinessLayer`, `AdjuntoBusinessLayer`, `EncuestaBusinessLayer`): idempotencia, protección IDOR, validación de números de empleado, máquina de transiciones de estado, cálculo de duraciones y promedios de calidad.
5. **Servicios Core y Auxiliares (`core/services/` y `helpers/`):**
   - `EmailService` (correos HTML SMTP con respaldo en log local si `MAIL_HABILITADO=false`), `ArchivoStorageService` (validación MIME/extensión/5 MB y almacenamiento en disco/volumen `/app/uploads`), `FolioGenerator` y `Mappers`.
6. **Capa de Acceso a Datos (`repositories/` y `entities/`):**
   - 12 interfaces `JpaRepository`, consultas dinámicas con `TicketSpecifications` / `TicketFiltro` y carga optimizada con `@EntityGraph` sobre las 12 entidades JPA persistidas en **PostgreSQL**.

---

## 7. Esquemas y diagramas

Todos los diagramas fueron generados a partir de la auditoría del código fuente real y se almacenan en [`docs/diagramas/`](docs/diagramas/) tanto en imagen PNG como en código editable PlantUML (`.puml`). Para el detalle técnico completo de cada vista puede consultarse [`docs/diagramas/README_DIAGRAMAS.md`](docs/diagramas/README_DIAGRAMAS.md).

---

### 7.1. Diagrama de Casos de Uso

![Diagrama de Casos de Uso](docs/diagramas/01_casos_uso.png)

- **Fuente editable:** [`docs/diagramas/01_casos_uso.puml`](docs/diagramas/01_casos_uso.puml)
- **Qué representa:** las 22 funcionalidades implementadas en el sistema y los permisos exactos de cada actor, siguiendo la notación UML 2.5 (generalización de actores, asociaciones convencionales y dirección estricta de `<<include>>` y `<<extend>>`).
- **Componentes que intervienen:**
  - **Visitante (No autenticado):** registro de cliente/administrador, verificación y reenvío de código, inicio de sesión y consulta de Swagger.
  - **Usuario Autenticado** (actor generalizado del que heredan **Cliente `ROLE_CLIENTE`** y **Administrador `ROLE_ADMIN`**): cierre de sesión, consulta de usuarios, actualización de perfil (con protección IDOR), historial/reporte y comentarios/adjuntos.
  - **Cliente (`ROLE_CLIENTE`):** creación de tickets (precondición: correo verificado), consulta de sus tickets, aceptación/rechazo de solución y encuesta de satisfacción.
  - **Administrador (`ROLE_ADMIN`):** gestión de bajas/reactivaciones de usuarios, listado global con filtros, cambios de estado técnico y consulta de métricas/promedios.
  - **Servidor SMTP (`EmailService`):** actor externo para el envío de notificaciones y códigos de verificación.
- **Relación con la aplicación web:** refleja directamente las reglas de autorización de `SecurityConfig.java`, las rutas de `AuthWebController` y `TicketWebController`, y los endpoints de los 5 controladores REST.

---

### 7.2. Diagrama de Arquitectura General

![Diagrama de Arquitectura General](docs/diagramas/02_arquitectura.png)

- **Fuente editable:** [`docs/diagramas/02_arquitectura.puml`](docs/diagramas/02_arquitectura.puml)
- **Qué representa:** la arquitectura multicapa de `PticketsApplication` y su topología real de despliegue con **Docker Compose**, diferenciando gráficamente las conexiones internas de Spring Boot (azul), las conexiones internas de contenedores/volúmenes Docker (verde azulado) y las integraciones externas o alternativas configurables (ámbar punteado).
- **Componentes que intervienen:** Capa Cliente (Navegador Thymeleaf/Bootstrap/Chart.js + Swagger/Postman), contenedor `tickets-app` (puerto `8081` con las 5 capas de Spring Boot y volumen `tickets_uploads`), contenedor `tickets-postgres` (PostgreSQL 16 en puerto `5432` con volumen `postgres_data` y `healthcheck`), y servicios externos/alternativos (SMTP Gmail y PostgreSQL en la nube Neon Tech).
- **Relación con la aplicación web:** explica cómo una acción del usuario en el navegador atraviesa los filtros de Spring Security, controladores, capa de negocio y repositorios hasta persistirse en PostgreSQL y en el almacenamiento de evidencias `/app/uploads`.

---

### 7.3. Diagrama de Clases UML — Parte A: Modelo de Dominio y Entidades JPA

![Diagrama de Clases UML - Modelo de Dominio y Entidades](docs/diagramas/03a_clases_dominio.png)

- **Fuente editable:** [`docs/diagramas/03a_clases_dominio.puml`](docs/diagramas/03a_clases_dominio.puml)
- **Qué representa:** la estructura estática de las **12 entidades JPA** agrupadas en Catálogos, Núcleo del Dominio, Seguridad/Registro y Seguimiento/Calidad, con todos sus atributos, tipos y multiplicidades verificadas en el código.
- **Componentes que intervienen:** `Usuario`, `Ticket`, `CategoriaFalla`, `Prioridad`, `EstadoTicket`, `Rol`, `NumeroEmpleado`, `CodigoVerificacion`, `HistorialEstado`, `ComentarioTicket`, `AdjuntoTicket` y `EncuestaTicket`.
- **Relación con la aplicación web:** representa los objetos Java que Hibernate mapea a la base de datos y sobre los cuales operan todas las pantallas web y respuestas JSON (vía `Mappers` y DTOs).

---

### 7.4. Diagrama de Clases UML — Parte B: Servicios, Seguridad, Excepciones y Helpers

![Diagrama de Clases UML - Servicios, Seguridad y Excepciones](docs/diagramas/03b_clases_servicios_seguridad.png)

- **Fuente editable:** [`docs/diagramas/03b_clases_servicios_seguridad.puml`](docs/diagramas/03b_clases_servicios_seguridad.puml)
- **Qué representa:** la capa de servicios (`businessLayer`), los servicios compartidos (`core.services`), las utilidades (`helpers`), las clases de configuración y seguridad (`config`, `security`) y la jerarquía real de excepciones (`exceptions`).
- **Componentes que intervienen:** los 6 servicios de negocio (`Usuario`, `VerificacionCorreo`, `Ticket`, `Comentario`, `Adjunto`, `Encuesta`), `EmailService`, `ArchivoStorageService`, `FolioGenerator`, `Mappers`, `SecurityConfig`, `PasswordConfig`, `UsuarioAutenticado` (hereda de `User`), `UsuarioDetailsService` (implementa `UserDetailsService`), `NoAutenticadoEntryPoint`, `AccesoDenegadoHandler`, `RespuestaJson`, `GlobalExceptionHandler` y las 6 excepciones personalizadas (incluyendo `RecursoDuplicadoException extends ReglaNegocioException`).
- **Relación con la aplicación web:** concentra toda la lógica que gobierna formularios, validaciones, cálculo de métricas, permisos por rol y respuestas de error consistentes tanto en la web como en la API REST.

---

### 7.5. Diagrama Entidad-Relación (Esquema Real en PostgreSQL)

![Diagrama Entidad-Relación](docs/diagramas/04_entidad_relacion.png)

- **Fuente editable:** [`docs/diagramas/04_entidad_relacion.puml`](docs/diagramas/04_entidad_relacion.puml)
- **Qué representa:** el esquema físico real generado en **PostgreSQL** por Hibernate (`ddl-auto=update`) a partir de las entidades JPA, distinguiendo entre restricciones `FOREIGN KEY` físicas (línea azul continua) y referencias lógicas gestionadas por código (línea ámbar punteada).
- **Componentes que intervienen:** las 12 tablas reales (`usuarios`, `roles`, `numeros_empleado`, `codigos_verificacion`, `categorias_falla`, `prioridades`, `estados_ticket`, `tickets`, `historial_estados`, `comentarios_ticket`, `adjuntos_ticket`, `encuestas_ticket`), sus llaves primarias (`PK`), llaves únicas (`UK`), llaves foráneas (`FK`) y cardinalidades.
- **Relación con la aplicación web:** sustenta toda la persistencia de cuentas, sesiones validadas, tickets, bitácoras de estados, chat, evidencias y estadísticas de calidad mostradas en el panel administrativo.

---

### 7.6. Diagrama de Secuencia — Proceso de Autenticación

![Diagrama de Secuencia de Autenticación](docs/diagramas/05_secuencia_autenticacion.png)

- **Fuente editable:** [`docs/diagramas/05_secuencia_autenticacion.puml`](docs/diagramas/05_secuencia_autenticacion.puml)
- **Qué representa:** el intercambio cronológico y numerado (`[01]`–`[31]`) de mensajes durante el inicio de sesión en el sistema, cubriendo las 4 fases reales: obtención del formulario y cookie CSRF, envío de credenciales, validación de usuario/BCrypt y emisión de respuesta diferenciada para navegador web o cliente REST.
- **Componentes que intervienen:** `Usuario`, `Navegador Web / Cliente REST`, `AuthWebController`, `SecurityFilterChain (SecurityConfig + CSRF)`, `DaoAuthenticationProvider`, `UsuarioDetailsService`, `PasswordEncoder (BCrypt)`, `IUsuarioRepository` y `PostgreSQL (usuarios)`.
- **Relación con la aplicación web:** documenta exactamente cómo `/login` protege contra CSRF (HTTP `403`), rechaza contraseñas inválidas o cuentas deshabilitadas (redirect `/login?error=true` o HTTP `401`) y redirige tras autenticar hacia `/tickets/admin` o `/tickets/mis-tickets` (o responde `200 OK` con `IdDto` y cookie `JSESSIONID` en llamadas API).

---

### 7.7. Diagrama de Actividades — Ciclo de Vida Real de un Ticket

![Diagrama de Actividades del Ciclo de Vida del Ticket](docs/diagramas/06_actividades_ticket.png)

- **Fuente editable:** [`docs/diagramas/06_actividades_ticket.puml`](docs/diagramas/06_actividades_ticket.puml)
- **Qué representa:** el flujo operativo completo de una incidencia de red de principio a fin, organizado en tres carriles de responsabilidad (*swimlanes*): **Cliente (`ROLE_CLIENTE`)**, **Sistema (`TicketBusinessLayer / EmailService`)** y **Administrador (`ROLE_ADMIN`)**.
- **Componentes que intervienen:** validaciones de entrada e idempotencia (`208` / `409`), bloqueo de cuentas no verificadas (`403`), generación de folio `FESA`, asignación aleatoria de administrador, transiciones `Abierto → Registrado → En proceso ⇄ En pausa → Resuelto → Cerrado`, bucle de rechazo de solución, cálculo de duraciones y encuesta de satisfacción opcional tras el cierre.
- **Relación con la aplicación web:** describe el comportamiento en vivo de las vistas `tickets/crear.html`, `tickets/admin.html`, `tickets/detalle.html` y `tickets/encuesta.html`, así como de los endpoints `/api/v1/tickets/*`.

---

### 7.8. Diagrama de Componentes

![Diagrama de Componentes](docs/diagramas/07_componentes.png)

- **Fuente editable:** [`docs/diagramas/07_componentes.puml`](docs/diagramas/07_componentes.puml)
- **Qué representa:** la descomposición modular del proyecto organizada en 6 capas horizontales más 1 capa transversal de seguridad y configuración, mostrando las dependencias reales entre paquetes Java, vistas Thymeleaf e infraestructura Docker.
- **Componentes que intervienen:** Vistas Web (`templates/`, `static/`), Controladores Web y REST, Capa Transversal (`SecurityConfig`, `GlobalExceptionHandler`, `OpenApiConfig`, `DataInitializer`, `DemoDataInitializer`), 6 servicios `businessLayer`, Servicios Core/Helpers/DTOs, Repositorios + Entidades JPA e Infraestructura (`PostgreSQL`, `/app/uploads`, `SMTP`).
- **Relación con la aplicación web:** sirve como mapa técnico para localizar qué paquete y clase respalda cada ruta web o endpoint de la API, incluyendo la nota de auditoría sobre las clases placeholder vacías (`INotificacionService`, `NotificacionService`, `NotificacionDto`).

---

## 8. Explicación del funcionamiento

A continuación se detalla cómo operan los módulos **realmente implementados** en el código fuente de la aplicación web y la API REST:

### 8.1. Inicio de sesión y seguridad (`SecurityConfig`, `AuthWebController`, `UsuarioDetailsService`)
- Al visitar `/` o `/login`, el usuario recibe la pantalla `templates/login.html` junto con la cookie `XSRF-TOKEN`.
- Al enviar `POST /login` (`username` = correo electrónico, `password`), Spring Security valida el token CSRF, busca al usuario por correo normalizado (`trim().toLowerCase()`), verifica que `activo == true` y compara la contraseña con **BCrypt**.
- Si es un navegador web (`Accept: text/html`), redirige automáticamente a `/tickets/admin` (si tiene `ROLE_ADMIN`) o `/tickets/mis-tickets` (si tiene `ROLE_CLIENTE`). Si es una petición API REST, devuelve JSON (`200 OK` con `IdDto` o `401 Unauthorized` con `ErrorDto`).
- El cierre de sesión (`POST /logout`) invalida la sesión de servidor y elimina la cookie `JSESSIONID`.

### 8.2. Registro de usuarios y verificación de correo (`UsuarioBusinessLayer`, `VerificacionCorreoBusinessLayer`)
- **Clientes (`/registro/cliente` o `POST /api/v1/usuarios` con `rol: "CLIENTE"`):** registro abierto con idempotencia por `guid`, validación de correo único y cifrado BCrypt. Al registrarse, se genera un código aleatorio de 6 dígitos (`SecureRandom`) guardado en `codigos_verificacion` con vigencia de **10 minutos** y se redirige a `/verificar-correo`.
- **Verificación (`/verificar-correo`, `POST /api/v1/usuarios/verificar-correo` y `/reenviar-codigo`):** valida el código con máximo **5 intentos fallidos** (al superarlos bloquea reenvíos durante **5 minutos**) y exige **60 segundos** mínimos entre solicitudes de reenvío. Un cliente con `verificado = false` no puede crear tickets (recibe HTTP `403`).
- **Administradores (`/registro/admin` o `POST /api/v1/usuarios` con `rol: "ADMIN"`):** exige un `numeroEmpleado` de **9 dígitos** que exista en `numeros_empleado`, esté activo (`activo = true`, si no devuelve `403`) y no haya sido usado (`usado = false`, si ya se usó devuelve `409`). Al completar el registro, la clave se marca permanentemente como usada.

### 8.3. Gestión de usuarios y roles (`UsuarioController`, `UsuarioBusinessLayer`)
- Los roles del sistema son **`ROLE_CLIENTE`** y **`ROLE_ADMIN`**.
- **Consultas (`GET /api/v1/usuarios` y `/usuarios/{id}`):** disponibles para usuarios autenticados (devuelven `UsuarioDto` sin exponer contraseñas).
- **Actualización (`PUT /api/v1/usuarios/{id}`):** implementa protección contra **IDOR**; un `CLIENTE` solo puede modificar su propio ID, mientras que un `ADMIN` puede actualizar cualquier cuenta. Permite conservar el propio correo y rechaza colisiones con terceros (`409 Conflict`).
- **Baja lógica y reactivación (`DELETE /api/v1/usuarios/{id}` y `PATCH /api/v1/usuarios/{id}/activar`):** exclusivas de `ROLE_ADMIN`; modifican la bandera `activo` sin borrar registros históricos.

### 8.4. Creación de tickets y asignación de responsables (`TicketWebController`, `TicketController`, `TicketBusinessLayer`)
- Exclusiva para usuarios con rol **`ROLE_CLIENTE`** y **correo verificado**.
- Desde `/tickets/crear` o `POST /api/v1/tickets`, el cliente captura categoría, prioridad, descripción, fecha/hora de inicio (`desdeCuando`), área afectada, servicio impactado y medio de transmisión opcional.
- El sistema realiza automáticamente:
  1. Validación de idempotencia por `guid` (mismo cliente repite `guid` → HTTP `208`; otro cliente usa el mismo `guid` → HTTP `409`).
  2. Generación de folio consecutivo anual en base 36 mediante `FolioGenerator` (`FESA-2026-001`, ..., `FESA-2026-ZZZ`, `FESA-2026-1000`).
  3. **Asignación aleatoria** a uno de los administradores activos (`usuarioRepository.findByRolAndActivoTrue("ADMIN")`); si no hubiera ninguno disponible, el ticket se guarda sin asignar (`null`).
  4. Registro en estado inicial **`Abierto`** y creación de la primera entrada en `historial_estados`.

### 8.5. Seguimiento, prioridades y máquina de estados (`TicketBusinessLayer`)
- **Prioridades:** catálogo ordenado por nivel (`1: Baja`, `2: Media`, `3: Alta`, `4: Crítica`), mostrado con insignias de color unificadas en las vistas.
- **Tabla de transiciones permitidas (`TRANSICIONES_PERMITIDAS`):** cualquier salto inválido (como `Abierto → Cerrado`) es rechazado con HTTP `409 Conflict`:

| Estado actual | Estados destino permitidos | Rol autorizado | Requisitos obligatorios en código |
| :--- | :--- | :--- | :--- |
| `Abierto` | `Registrado` | `ADMIN` | Revisión y despacho del reporte |
| `Registrado` | `En proceso` | `ADMIN` | Inicio del diagnóstico técnico |
| `En proceso` | `En pausa`, `Resuelto` | `ADMIN` | En `En pausa`: **motivo** obligatorio. En `Resuelto`: **causa raíz, acciones correctivas y pruebas posteriores** obligatorias (calcula duraciones descontando pausas) |
| `En pausa` | `En proceso` | `ADMIN` | Reanudación de atención |
| `Resuelto` | `Cerrado`, `En proceso` | `CLIENTE` (titular) | Aceptar solución (`/aceptar-solucion`): **lecciones aprendidas** obligatorias, fija `fechaCierre` y activa `encuestaHabilitada = true`. Rechazar (`/rechazar-solucion`): **motivo** obligatorio y regresa a `En proceso` |
| `Cerrado` | *(ninguno — estado terminal)* | — | Ticket concluido y auditable |

### 8.6. Comentarios y adjuntos de evidencias (`ComentarioBusinessLayer`, `AdjuntoBusinessLayer`, `ArchivoStorageService`)
- Accesibles únicamente para el **cliente titular** del ticket y los **administradores**.
- **Hilo de comentarios:** en `tickets/detalle.html`, los mensajes se consultan y publican mediante `fetch` hacia `/api/v1/tickets/{id}/comentarios` (en formato JSON o `multipart/form-data` con evidencia adjunta) sin recargar la página.
- **Adjuntos (`/api/v1/tickets/{id}/adjuntos` y `/api/v1/adjuntos/{id}/descargar|ver`):** valida extensión, tipo MIME, sanitización contra *path traversal* y tamaño máximo de **5 MB** (`jpg`, `jpeg`, `png`, `gif`, `webp`, `pdf`, `txt`, `cfg`, `conf`, `log`). Los archivos se guardan por subcarpeta `ticket-<id>/` en el directorio `UPLOAD_DIR` (`/app/uploads` en Docker).

### 8.7. Notificaciones (`EmailService` y avisos en pantalla)
- **Notificaciones por correo electrónico:** `EmailService` construye correos HTML y los envía mediante `JavaMailSender` (SMTP + STARTTLS) ante códigos de verificación, cambios de estado y nuevos comentarios. Un error SMTP se registra en log y nunca bloquea la operación principal. Cuando `MAIL_HABILITADO=false` (por defecto en local), los correos se imprimen en consola (`[MODO LOCAL CORREO]`).
- **Avisos visuales en interfaz:** las vistas `tickets/admin.html` y `tickets/detalle.html` muestran notificaciones *toast* de Bootstrap en tiempo real tras acciones interactivas.
- *Nota de auditoría:* las clases `INotificacionService`, `NotificacionService` y `NotificacionDto` existen como placeholders vacíos sin implementación; las notificaciones en base de datos (historial persistente dentro de la página) no están implementadas.

### 8.8. Encuestas de satisfacción, reporte técnico y panel administrativo (`EncuestaBusinessLayer`, `tickets/admin.html`, `tickets/reporte.html`)
- **Encuesta de satisfacción:** habilitada exclusivamente cuando el ticket está en estado `Cerrado`. El cliente titular puede calificar una sola vez de **1 a 5 estrellas** con comentario opcional (máximo 1000 caracteres) desde `/tickets/{id}/encuesta` o `POST /api/v1/tickets/{id}/encuesta`.
- **Panel administrativo (`/tickets/admin`):**
  - Muestra tarjetas resumen (Total, En proceso, En pausa, Satisfacción promedio).
  - Renderiza dos gráficas **Chart.js** en vivo: **Tickets por Estado** (`/api/v1/tickets/metricas/estados`) y **Promedio de Encuestas** con conmutador *Por categoría* / *Por administrador* (`/api/v1/encuestas/resumen`).
  - Incluye barra de filtros combinados sin recargar página vía `fetch` a `/api/v1/tickets` (estado, prioridad, categoría, administrador asignado, solo míos, sin asignar, rango de fechas y búsqueda rápida de texto) con paginación.
- **Reporte técnico consolidado:** disponible en JSON (`GET /api/v1/tickets/{id}/reporte`) y como vista imprimible (`GET /tickets/{id}/reporte`) con datos del cliente, técnico asignado, diagnóstico completo, tiempos calculados, bitácora por etapa, comentarios, adjuntos y calificación final.

### Vista previa de pantallas reales del sistema

| Inicio de sesión | Panel del Administrador con Gráficas Chart.js |
| :---: | :---: |
| ![Pantalla de Login](docs/capturas/01_login.png) | ![Panel Admin con Gráficas](docs/capturas/06_panel_admin_graficas.png) |

| Detalle de Ticket (`FESA-2026-001`) | Reporte Técnico Consolidado |
| :---: | :---: |
| ![Detalle de Ticket](docs/capturas/04_detalle_ticket_fesa_001.png) | ![Reporte Técnico FESA-2026-001](docs/capturas/05_reporte_fesa_001.png) |

---

## 9. Estructura del proyecto

```text
Tickets/
├── .dockerignore
├── .env.example                                  # Plantilla de variables de entorno (BD, Docker, SMTP)
├── .gitignore
├── Dockerfile                                    # Imagen multi-etapa (JDK 17 build -> JRE 17 runtime)
├── docker-compose.yml                            # Orquestación de tickets-app + tickets-postgres (PG 16)
├── build.gradle                                  # Dependencias Spring Boot 4.1.2, Java 17, JPA, Security, Mail
├── gradlew / gradlew.bat                         # Gradle Wrapper 9.8.2
├── readme.md                                     # Documentación técnica principal del repositorio
├── docs/
│   ├── capturas/                                 # 7 capturas reales de la aplicación y Swagger UI
│   ├── diagramas/                                # 8 diagramas UML/ER finales (.png + .puml) y README_DIAGRAMAS.md
│   ├── despliegue.md                             # Guía detallada de Docker Compose y despliegue externo
│   ├── diagrama-entidad-relacion.md              # Documentación textual del modelo ER
│   ├── diagrama-estados.md                       # Documentación de la máquina de estados
│   ├── endpoints-api.md                          # Catálogo de endpoints REST y web
│   ├── manual-usuario.md                         # Manual de usuario para Cliente y Administrador
│   └── reporte-academico.md                      # Reporte académico final
├── postman/
│   └── 01_CRUD_Usuarios.postman_collection.json  # Colección Postman con manejo de sesión y CSRF
└── src/
    ├── main/
    │   ├── java/fes/proyecto/tickets/ptickets/
    │   │   ├── PticketsApplication.java
    │   │   ├── businessLayer/                    # 6 servicios de lógica de negocio
    │   │   ├── config/                           # SecurityConfig, PasswordConfig, OpenApiConfig, DataInitializer, DemoDataInitializer
    │   │   ├── controllers/                      # 5 controladores REST (/api/v1) + AuthWebController
    │   │   ├── core/services/                    # EmailService, ArchivoStorageService, INotificacionService (placeholder)
    │   │   ├── dtos/                             # 23 DTOs de entrada, salida, filtros, métricas y errores
    │   │   ├── entities/                         # 12 entidades JPA
    │   │   ├── exceptions/                       # GlobalExceptionHandler + 6 excepciones de dominio
    │   │   ├── helpers/                          # FolioGenerator, Mappers
    │   │   ├── repositories/                     # 12 repositorios JPA + TicketFiltro + TicketSpecifications
    │   │   ├── security/                         # UsuarioAutenticado, UsuarioDetailsService, handlers JSON 401/403
    │   │   ├── services/                         # NotificacionService (placeholder)
    │   │   └── webControllers/                   # TicketWebController (vistas Thymeleaf)
    │   └── resources/
    │       ├── application.properties
    │       ├── static/css/estilos.css            # Estilos institucionales FES Aragón
    │       └── templates/                        # 14 plantillas Thymeleaf (auth, fragments, tickets)
    └── test/
        ├── java/fes/proyecto/tickets/ptickets/   # 28 clases de pruebas unitarias, integración, WebMvc y aceptación
        └── resources/application.properties      # Configuración H2 en modo PostgreSQL para tests
```

---

## 10. Base de datos

- **Motor principal:** PostgreSQL 16 (en contenedor Docker `tickets-postgres`) o PostgreSQL gestionado en la nube (**Neon Tech**) mediante `DB_URL`.
- **Estrategia de esquema:** Hibernate `spring.jpa.hibernate.ddl-auto=update` con dialecto `PostgreSQLDialect`.
- **Base para pruebas:** H2 en memoria configurada con `MODE=PostgreSQL` en `src/test/resources/application.properties`.

### Tablas reales en PostgreSQL (12 tablas)

| Tabla | Entidad JPA | Propósito | Relaciones principales |
| :--- | :--- | :--- | :--- |
| `usuarios` | `Usuario` | Cuentas de clientes y administradores | PK `id`; UK `email`, `guid`, `numero_empleado` |
| `roles` | `Rol` | Catálogo de roles (`Cliente`, `Administrador`) | PK `id`; UK `nombre` *(catálogo sin FK física)* |
| `numeros_empleado` | `NumeroEmpleado` | Claves autorizadas de 9 dígitos para admins | PK `id`; UK `numero_empleado` *(validación lógica)* |
| `codigos_verificacion` | `CodigoVerificacion` | Códigos de 6 dígitos, vigencia e intentos | FK `usuario_id → usuarios(id)` |
| `categorias_falla` | `CategoriaFalla` | Catálogo de tipos de falla de red | PK `id`; UK `nombre` |
| `prioridades` | `Prioridad` | Niveles de urgencia (`Baja` a `Crítica`, 1–4) | PK `id`; UK `nombre` |
| `estados_ticket` | `EstadoTicket` | Estados ordenados del ciclo de vida (1–6) | PK `id`; UK `nombre` |
| `tickets` | `Ticket` | Reportes de falla, diagnóstico, tiempos y cierre | FKs `usuario_id`, `administrador_asignado_id`, `categoria_id`, `prioridad_id`, `estado_id`; UK `folio`, `guid` |
| `historial_estados` | `HistorialEstado` | Bitácora auditable de cada transición de estado | FKs `ticket_id`, `estado_anterior_id`, `estado_nuevo_id`, `usuario_id` |
| `comentarios_ticket` | `ComentarioTicket` | Hilo de conversación cronológico del ticket | FKs `ticket_id`, `usuario_id` |
| `adjuntos_ticket` | `AdjuntoTicket` | Metadatos de archivos físicos guardados en disco | FKs `ticket_id`, `usuario_id`; columna lógica `comentario_id` |
| `encuestas_ticket` | `EncuestaTicket` | Calificación única (1–5 estrellas) al cierre | FK+UK `ticket_id → tickets(id)` (relación `1:0..1`) |

### Datos iniciales automáticos (`DataInitializer` en perfil `!prod`)
Al iniciar la aplicación fuera de producción, si las tablas están vacías se precargan automáticamente:
- **Roles:** `Cliente`, `Administrador`.
- **Estados:** `Abierto` (1), `Registrado` (2), `En proceso` (3), `En pausa` (4), `Resuelto` (5), `Cerrado` (6).
- **Prioridades:** `Baja` (1), `Media` (2), `Alta` (3), `Crítica` (4).
- **Categorías de falla:** `Conectividad`, `Enrutamiento`, `Servicio web`, `DNS`, `Red inalámbrica`.
- **Números de empleado de prueba:** disponibles `100000001`–`100000005`; ya usado `100000006` (responde `409`); inactivo `100000007` (responde `403`).

### Notas de auditoría sobre el esquema real
1. `usuarios.rol` es `VARCHAR(20)` (`"CLIENTE"` / `"ADMIN"`) sin FK física hacia `roles`.
2. `numeros_empleado` se valida por coincidencia de texto en `UsuarioBusinessLayer` (sin FK física hacia `usuarios`).
3. `adjuntos_ticket.comentario_id` es una columna `INTEGER` anulable sin restricción `FOREIGN KEY` hacia `comentarios_ticket`.
4. `usuarios.codigo_verificacion` existe físicamente en `usuarios`, pero el flujo activo de verificación opera sobre `codigos_verificacion`.

---

## 11. Instalación y configuración

### Requisitos previos
- **Opción A (Ejecución local):** **JDK 17** (`java -version`), **Git** y una instancia accesible de **PostgreSQL** (local o Neon Tech). *No es necesario instalar Gradle; el repositorio incluye el wrapper.*
- **Opción B (Ejecución con Docker):** **Docker Desktop** o **Docker Engine + Docker Compose v2**.

### Configuración de variables de entorno (`.env`)
El archivo `src/main/resources/application.properties` carga automáticamente un archivo local `.env` (ignorado por `.gitignore` y `.dockerignore`). Copia `.env.example` como `.env` en la raíz del proyecto:

```powershell
Copy-Item .env.example .env
```

```properties
# Base de datos PostgreSQL (ejecución local o Neon)
DB_URL=jdbc:postgresql://<host>/<nombre_bd>?sslmode=require
DB_USERNAME=<usuario_bd>
DB_PASSWORD=<contrasena_bd>

# Configuración para Docker Compose
POSTGRES_DB=tickets_db
POSTGRES_USER=tickets_user
POSTGRES_PASSWORD=cambiar_en_env
APP_PORT=8081
DB_PORT=5432

# Correo SMTP (opcional; con MAIL_HABILITADO=false los correos se imprimen en consola)
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=
MAIL_PASSWORD=
MAIL_HABILITADO=false
```

| Variable | Obligatoria | Valor por defecto | Descripción |
| :--- | :---: | :--- | :--- |
| `DB_URL` | Sí (local) | — | Cadena JDBC de conexión a PostgreSQL |
| `DB_USERNAME` | Sí (local) | — | Usuario de PostgreSQL |
| `DB_PASSWORD` | Sí (local) | — | Contraseña de PostgreSQL |
| `APP_PORT` | No | `8081` | Puerto HTTP de la aplicación |
| `UPLOAD_DIR` | No | `uploads` (`/app/uploads` en Docker) | Directorio de archivos adjuntos (límite 5 MB) |
| `MAIL_HOST` | No | `smtp.gmail.com` | Servidor SMTP |
| `MAIL_PORT` | No | `587` | Puerto SMTP con STARTTLS |
| `MAIL_USERNAME` | No | *(vacío)* | Cuenta remitente SMTP |
| `MAIL_PASSWORD` | No | *(vacío)* | Contraseña de aplicación SMTP |
| `MAIL_HABILITADO` | No | `false` | `true` para envío real; `false` imprime códigos/avisos en log |

### Cuentas de prueba y demostración (datos 100 % sintéticos)

| Origen | Rol | Correo electrónico | Contraseña | Núm. Empleado |
| :--- | :--- | :--- | :--- | :--- |
| `DataInitializer` (`!prod`) | `CLIENTE` | `cliente.fijo@aragon.unam.mx` | `Password123` | N/A |
| `DataInitializer` (`!prod`) | `ADMIN` | `admin.fijo@aragon.unam.mx` | `AdminPass123` | `100000000` |
| `DemoDataInitializer` (`demo`) | `CLIENTE` | `cliente.demo@aragon.unam.mx` | `DemoPass123` | N/A |
| `DemoDataInitializer` (`demo`) | `ADMIN` | `admin.demo@aragon.unam.mx` | `AdminDemo123` | `100000008` |

---

## 12. Instrucciones para ejecutar la aplicación

### Opción A: Ejecución local con Gradle

1. **Clonar el repositorio:**
   ```bash
   git clone https://github.com/OmarDiaz05/Tickets.git
   cd Tickets
   ```
2. **Configurar `.env`** con las credenciales de PostgreSQL.
3. **Arrancar la aplicación:**
   - En Windows (PowerShell / CMD):
     ```powershell
     .\gradlew.bat bootRun
     ```
   - En Linux / macOS:
     ```bash
     ./gradlew bootRun
     ```
4. **Arrancar con datos sintéticos de demostración (perfil `demo`):** precarga 6 tickets en distintos estados (incluido el caso completo `FESA-2026-001`) y 2 encuestas:
   ```powershell
   .\gradlew.bat bootRun --args="--spring.profiles.active=demo"
   ```

### Opción B: Ejecución con Docker Compose (recomendada)

1. Copia `.env.example` como `.env` y define `POSTGRES_PASSWORD`.
2. Construye y levanta los contenedores (`tickets-app` + `tickets-postgres` con volúmenes persistentes `postgres_data` y `tickets_uploads`):
   ```bash
   docker compose up -d --build
   ```
3. Para iniciar con el perfil `demo` en Docker:
   ```bash
   SPRING_PROFILES_ACTIVE=demo docker compose up -d --force-recreate app
   ```
4. Comandos útiles:
   - Ver logs en tiempo real: `docker compose logs -f app`
   - Detener conservando datos: `docker compose down`
   - Reiniciar contenedores: `docker compose restart`

Consulta la guía completa en [`docs/despliegue.md`](docs/despliegue.md).

### Accesos una vez iniciada la aplicación
- **Interfaz web (Login):** `http://localhost:8081/login`
- **Documentación interactiva Swagger UI:** `http://localhost:8081/swagger-ui.html`
- **Especificación OpenAPI JSON:** `http://localhost:8081/v3/api-docs`

### Ejecutar la suite de pruebas automatizadas
Las pruebas se ejecutan de forma aislada sobre **H2 en modo PostgreSQL** sin tocar tu base de datos:
```powershell
.\gradlew.bat test --console=plain
```

---

## 13. Estado actual del desarrollo

| Módulo / Elemento | Estado real en el repositorio | Detalle |
| :--- | :---: | :--- |
| Autenticación, sesiones HTTP, BCrypt y CSRF | **Implementado** | `SecurityConfig`, `UsuarioDetailsService`, `UsuarioAutenticado` |
| CRUD de usuarios, roles, IDOR y baja lógica | **Implementado** | `UsuarioController`, `UsuarioBusinessLayer` |
| Registro de admins con número de empleado único | **Implementado** | `NumeroEmpleado`, `DataInitializer` |
| Verificación de correo con código de 6 dígitos | **Implementado** | `VerificacionCorreoBusinessLayer`, `CodigoVerificacion` |
| Gestión completa de tickets y máquina de estados | **Implementado** | `TicketController`, `TicketBusinessLayer`, `FolioGenerator`, `HistorialEstado` |
| Chat de comentarios y adjuntos (<= 5 MB) | **Implementado** | `ComentarioBusinessLayer`, `AdjuntoBusinessLayer`, `ArchivoStorageService` |
| Notificaciones por correo HTML y toasts web | **Implementado** | `EmailService` (SMTP o log local) + avisos Bootstrap en UI |
| Encuestas de satisfacción y promedios | **Implementado** | `EncuestaController`, `EncuestaBusinessLayer` |
| Interfaz Thymeleaf + Bootstrap + Chart.js | **Implementado** | 14 plantillas, filtros `fetch` sin recargar, gráficas y reporte imprimible |
| Pruebas automatizadas (28 clases) y Postman | **Implementado** | Unitarias, integración, seguridad, WebMvc y aceptación `FESA-2026-001` |
| Contenedorización Docker y Docker Compose | **Implementado** | `Dockerfile` multi-etapa + `docker-compose.yml` con PostgreSQL 16 |
| Clases `INotificacionService` / `NotificacionService` / `NotificacionDto` | **Placeholder vacío** | Existen sin código; las notificaciones operan directamente con `EmailService` |
| Exportación binaria directa a PDF / Excel | **Pendiente** | Actualmente existe vista web imprimible (`tickets/reporte.html`) y JSON (`/reporte`) |
| Pruebas de rendimiento con K6 | **Pendiente** | No hay scripts K6 integrados en el repositorio |
| Despliegue productivo permanente en la nube | **Opcional / Pendiente** | `Dockerfile` listo para Render/Railway + Neon (`docs/despliegue.md`) |

---

## 14. Autores y colaboradores

Colaboradores registrados en el historial del repositorio **`OmarDiaz05/Tickets`**:

- **Omar Díaz** (`@OmarDiaz05`)
- **Fernando Manjarrez** (`@Feralvarezmp3`)
- **Laura** (`@lauudenn`)

### Documentación complementaria del repositorio
- [Documentación detallada de Diagramas UML](docs/diagramas/README_DIAGRAMAS.md)
- [Diagrama Entidad-Relación (texto y tablas)](docs/diagrama-entidad-relacion.md)
- [Diagrama de Estados y Reglas de Transición](docs/diagrama-estados.md)
- [Catálogo de Endpoints REST y Web](docs/endpoints-api.md)
- [Manual de Usuario (Cliente y Administrador)](docs/manual-usuario.md)
- [Reporte Académico Final](docs/reporte-academico.md)
- [Guía de Docker y Despliegue](docs/despliegue.md)
