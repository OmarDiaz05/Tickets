# Reporte Académico Final — Sistema de Tickets de Atención a Fallas de Redes (FES Aragón)

**Proyecto:** Sistema de Tickets de Atención a Fallas de Redes de Computadoras  
**Institución:** Facultad de Estudios Superiores Aragón, UNAM — Ingeniería en Computación  
**Repositorio:** `OmarDiaz05/Tickets` (rama de trabajo `desarrollo/6.13-7.8`)  
**Stack principal:** Java 17, Spring Boot 4.1.2, Gradle 9.8.2, PostgreSQL (Neon), Thymeleaf, Bootstrap 5.3.3, Chart.js 4.4.3  

---

## 1. Introducción

La gestión de fallas en infraestructura de redes dentro de entornos universitarios (laboratorios de cómputo, enlaces entre edificios, servicios DNS, red inalámbrica y portales internos) exige trazabilidad clara desde el momento en que un usuario detecta una interrupción hasta que se documenta la solución definitiva y se mide la satisfacción del servicio.

Este proyecto implementa una aplicación web integral respaldada por una API REST con **Spring Boot**, diseñada bajo una arquitectura por capas sencilla y mantenible (inspirada en el proyecto de referencia `javaSpring_pizza`), con autenticación por sesión de servidor, auditoría de cambios de estado, intercambio de comentarios y evidencias sin recargar la página, encuestas de satisfacción, gráficas de indicadores y generación de reportes técnicos equivalentes al caso institucional **`FESA-2026-001`**.

---

## 2. Objetivos

### 2.1 Objetivo general
Desarrollar una plataforma web y API REST con Java y Spring Boot que permita registrar, asignar, dar seguimiento, auditar, resolver y evaluar incidencias de fallas de red de manera segura, trazable y verificada mediante pruebas automatizadas.

### 2.2 Objetivos específicos
1. Modelar y persistir en PostgreSQL un esquema relacional normalizado para usuarios, catálogos, tickets, historial de estados, comentarios, adjuntos, códigos de verificación y encuestas.
2. Implementar autenticación por sesión de servidor con contraseñas cifradas en BCrypt, protección CSRF, control de acceso por roles (`CLIENTE` y `ADMIN`), registro de administradores mediante números de empleado de un solo uso y verificación de correo electrónico.
3. Aplicar reglas estrictas de transición de estados en la capa de negocio, incluyendo asignación aleatoria a administradores activos, pausas justificadas, documentación de causa raíz/acciones/pruebas y confirmación o rechazo por el cliente titular.
4. Habilitar comunicación interactiva (chat automático, subida de adjuntos con vista previa local y avisos en pantalla), encuesta de satisfacción única al cierre y promedios de calidad por categoría y administrador.
5. Unificar la interfaz web bajo la identidad visual de FES Aragón con adaptación a dispositivos móviles, panel de administración con gráficas **Chart.js** y filtros en vivo sin recargar la página.
6. Validar las funciones críticas y el caso de aceptación del segmento `192.168.1.0` (`FESA-2026-001`) mediante pruebas automatizadas reproducibles y documentación técnica completa.

---

## 3. Descripción del problema

En la atención cotidiana de fallas de red sin un sistema centralizado suelen presentarse los siguientes problemas:
- Pérdida de trazabilidad sobre cuándo inició la falla, quién la atendió, cuánto tiempo estuvo interrumpido el servicio y qué acciones correctivas se aplicaron.
- Cambios de estado desordenados o cierres unilaterales sin confirmación del usuario afectado.
- Evidencias técnicas (capturas de `ping`, `traceroute`, configuraciones de router o archivos PDF) dispersas en correos o mensajería informal.
- Falta de métricas objetivas para conocer la distribución de incidencias por estado y el nivel de satisfacción por categoría de falla o administrador asignado.

Como caso guía de validación se toma el reporte institucional **`FESA-2026-001`**: una falla de ruta estática hacia el segmento **`192.168.1.0/24`** que debe quedar documentada de principio a fin (apertura, despacho, diagnóstico y solución, liquidación, clausura, causa raíz, acciones correctivas, pruebas posteriores, tiempos y lecciones aprendidas).

---

## 4. Análisis y diseño del sistema

### 4.1 Actores y roles
- **Cliente (`ROLE_CLIENTE`):** se registra libremente, verifica su correo electrónico, levanta tickets, adjunta evidencias, participa en el hilo de seguimiento, acepta o rechaza la solución cuando el ticket llega a `Resuelto` y califica el servicio (1 a 5 estrellas) al cerrarse. Solo puede consultar y actuar sobre sus propios tickets.
- **Administrador (`ROLE_ADMIN`):** se registra exclusivamente con un número de empleado autorizado de 9 dígitos y de un solo uso; visualiza y filtra todos los tickets, gestiona las transiciones operativas, documenta el diagnóstico técnico, participa en el chat, consulta las gráficas del panel y revisa los promedios de calidad.

### 4.2 Modelo de datos
El sistema persiste **12 tablas** en PostgreSQL: `usuarios`, `roles`, `numeros_empleado`, `estados_ticket`, `prioridades`, `categorias_falla`, `tickets`, `historial_estados`, `comentarios_ticket`, `adjuntos_ticket`, `encuestas_ticket` y `codigos_verificacion`. El diagrama completo y actualizado se encuentra en [diagrama-entidad-relacion.md](diagrama-entidad-relacion.md).

### 4.3 Ciclo de vida del ticket
El ciclo de vida consta de 6 estados ordenados (`Abierto → Registrado → En proceso ⇄ En pausa → Resuelto → Cerrado`), con rechazo de saltos no autorizados, motivo obligatorio en pausas y rechazos, documentación técnica obligatoria al resolver y cierre exclusivo por el cliente titular. El diagrama y matriz de reglas están detallados en [diagrama-estados.md](diagrama-estados.md).

---

## 5. Tecnologías utilizadas

- **Backend:** Java 17, Spring Boot 4.1.2, Spring Web MVC, Spring Data JPA (Hibernate), Spring Security, Spring Validation (Jakarta Bean Validation), Spring Boot Starter Mail, Lombok.
- **Persistencia:** PostgreSQL (Neon en ejecución) y H2 Database en modo `MODE=PostgreSQL` exclusivamente para la ejecución de pruebas automatizadas y captura de demostración.
- **Frontend:** Thymeleaf, Bootstrap 5.3.3, Bootstrap Icons 1.11.3, CSS institucional unificado (`estilos.css`), JavaScript moderno con `fetch` API y **Chart.js 4.4.3**.
- **Documentación y pruebas:** Springdoc OpenAPI / Swagger UI 3.2.0, Gradle 9.8.2, JUnit 5, MockMvc, Mockito y Spring Security Test.

---

## 6. Arquitectura y funcionamiento

Se mantuvo una arquitectura por capas directa y coherente con el proyecto de referencia `javaSpring_pizza`, evitando abstracciones innecesarias:

1. **`controllers` y `webControllers`:** reciben peticiones HTTP REST (`/api/v1/...`) o vistas Thymeleaf (`/login`, `/tickets/...`), validan formatos de entrada (`@Valid`) y delegan al negocio sin contener reglas de dominio.
2. **`businessLayer`:** concentra todas las reglas de negocio (`UsuarioBusinessLayer`, `VerificacionCorreoBusinessLayer`, `TicketBusinessLayer`, `ComentarioBusinessLayer`, `AdjuntoBusinessLayer`, `EncuestaBusinessLayer`).
3. **`repositories`:** interfaces `JpaRepository` y `JpaSpecificationExecutor` para acceso a PostgreSQL, filtros dinámicos (`TicketSpecifications`) y consultas agregadas JPQL (promedios de encuestas y conteo por estado).
4. **`entities` y `dtos`:** separación clara entre entidades JPA y objetos de transferencia, apoyada en `helpers/Mappers` y `helpers/FolioGenerator`.
5. **`core/services`:** servicios reutilizables para envío de correo (`EmailService`) y almacenamiento seguro de archivos en servidor (`ArchivoStorageService`).
6. **`config`, `security` y `exceptions`:** configuración centralizada de Spring Security, Swagger, carga de números de empleado y usuarios fijos de prueba (`DataInitializer`; los catálogos los carga Flyway con `V2__catalogos.sql`), datos sintéticos de demostración (`DemoDataInitializer`) y manejo uniforme de errores (`GlobalExceptionHandler` con `ErrorDto`).

---

## 7. Implementación de módulos

- **Usuarios, roles y verificación de correo (Fases 3, 4 y 6.1–6.6):** CRUD con baja lógica e idempotencia por `guid`, validación de número de empleado de 9 dígitos de un solo uso para `ADMIN`, y códigos de verificación de 6 dígitos (`SecureRandom`) con vigencia de 10 minutos, 5 intentos máximos y espera de 60 s para reenvío.
- **Tickets y ciclo de vida (Fase 5):** folio consecutivo anual `FESA-AAAA-NNN` en base 36, asignación aleatoria entre administradores activos, filtros paginados en backend, transiciones controladas, bitácora en `historial_estados`, cálculo de duraciones de atención e interrupción, y aceptación/rechazo de solución.
- **Adjuntos, comentarios y notificaciones (Puntos 6.7–6.12, 6.15–6.16):** almacenamiento físico en `uploads/ticket-<id>/` limitado a 5 MB y formatos permitidos, previsualización inline y descarga, chat con actualización automática vía `fetch` cada 5 segundos, vista previa local antes de subir imágenes, avisos toast en pantalla y notificaciones por correo.
- **Encuesta de satisfacción y promedios (Puntos 6.13, 6.14 y 6.16):** calificación de 1 a 5 estrellas con comentario opcional habilitada únicamente al cerrarse el ticket, restringida al cliente titular y a una sola respuesta por ticket, más consultas reales de promedios por categoría y por administrador.
- **Diseño unificado, gráficas Chart.js, filtros en vivo y reportes (Puntos 7.1–7.4):** identidad visual azul FES Aragón unificada en `estilos.css`, navbar diferenciada por rol, adaptación móvil (incluyendo stepper vertical), gráficas **Chart.js** de tickets por estado y promedios de encuesta en `/tickets/admin`, filtros avanzados conectados por `fetch` a `/api/v1/tickets` con paginación y estados de carga, y reporte técnico consolidado (`GET /api/v1/tickets/{id}/reporte` y vista imprimible `/tickets/{id}/reporte`).

---

## 8. Seguridad y control de acceso

- **Cifrado de credenciales:** contraseñas almacenadas con **BCrypt** (`PasswordConfig`); nunca se exponen en respuestas JSON.
- **Sesión y CSRF:** autenticación por sesión HTTP (`JSESSIONID`) sin JWT, con cookie `XSRF-TOKEN` (`HttpOnly=false`) validada mediante cabecera `X-XSRF-TOKEN` en `POST`, `PUT`, `PATCH` y `DELETE`.
- **Autorización por rol (`SecurityConfig` + capas de negocio):**
  - Rutas públicas: `/login`, `/registro/**`, `/verificar-correo/**`, `/swagger-ui/**`, `/v3/api-docs/**` y registro/verificación de usuarios.
  - Exclusivas de `CLIENTE`: crear ticket (`POST /api/v1/tickets`, además exige correo verificado), aceptar/rechazar solución y registrar encuesta.
  - Exclusivas de `ADMIN`: panel `/tickets/admin`, métricas `/api/v1/tickets/metricas/**`, promedios `/api/v1/encuestas/**`, baja y reactivación de usuarios.
- **Protección contra IDOR:** tanto en consulta/edición de usuarios como en detalle de tickets, historial, reporte, adjuntos, comentarios y encuestas se valida que un cliente solo acceda a sus propios recursos (`403 Forbidden` ante accesos cruzados).
- **Seguridad en archivos adjuntos:** validación de tamaño (5 MB), extensión y MIME type permitidos, nombres normalizados con UUID y verificación contra ataques de *path traversal* (`..`).

---

## 9. Pruebas realizadas y resultados reales

Las pruebas se ejecutaron con `./gradlew test --console=plain` usando H2 en modo compatibilidad PostgreSQL (`src/test/resources/application.properties`), conservando intactas todas las pruebas previas del repositorio sin eliminar ni deshabilitar ninguna.

### 9.1 Resumen real de ejecución
- **Total de pruebas ejecutadas:** **351 pruebas** (302 base del repositorio + 49 pruebas nuevas incorporadas en los apartados 6.13 a 7.7).
- **Pruebas aprobadas:** **343** (294 base + 49 nuevas — **100 % de las pruebas nuevas aprobadas**).
- **Fallos nuevos introducidos:** **0**.
- **Fallos heredados del commit base `88bf184` (conservados y documentados sin alterar pruebas existentes):** **8**
  - 7 pruebas en `TicketBusinessLayerTest` (`agregar_*`) escritas en Fase 5 con clientes mock `verificado = false`, anteriores a la incorporación de la regla oficial 6.5 que exige correo verificado.
  - 1 prueba en `TicketWebControllerTest` (`guardarTicket_Exitoso_RedirigeADetalle`) escrita en Fase 5 que omite campos obligatorios hoy exigidos por `@Valid TicketDtoIn`.

### 9.2 Pruebas nuevas incorporadas (49 pruebas, 49 aprobadas)

| Clase de prueba | Apartado | Pruebas | Resultado | Cobertura principal |
| :--- | :---: | :---: | :---: | :--- |
| `EncuestaBusinessLayerTest` | 6.13–6.14 | 9 | 9/9 OK | Reglas de encuesta única en `Cerrado`, rango 1–5, IDOR y promedios |
| `EncuestaIntegracionTest` | 6.13–6.14 | 1 | 1/1 OK | Persistencia real en `encuestas_ticket` y cálculo SQL de promedios |
| `EncuestaControllerTest` | 6.13–6.14 | 7 | 7/7 OK | Endpoints REST, `@Valid`, CSRF, `401`/`403`/`409` por rol |
| `TicketDetalleYEncuestaWebTest` | 6.15–6.16 | 6 | 6/6 OK | Renderizado de chat, adjuntos `fetch`, encuesta inline/dedicada y toasts |
| `DisenoUnificadoWebTest` | 7.1 | 4 | 4/4 OK | Carga de `estilos.css`, navbar por rol e insignias unificadas |
| `TicketMetricasIntegracionTest` | 7.2 | 1 | 1/1 OK | Conteo real por estado en BD y exclusión de inactivos |
| `PanelAdminGraficasYInteractividadTest` | 7.2–7.3 | 3 | 3/3 OK | Endpoint de métricas, Chart.js, filtros completos y estados de carga |
| `AceptacionFesa2026001Test` | 7.4 | 1 | 1/1 OK | Flujo completo de falla de ruta estática `192.168.1.0` (`Abierto → Cerrado → Reporte FESA-2026-001`) |
| `VerificacionCorreoBusinessLayerTest` | 7.5 | 7 | 7/7 OK | Generación 6 dígitos, verificación, expiración, 5 intentos y espera de reenvío |
| `ArchivoStorageYAdjuntosTest` | 7.5 | 3 | 3/3 OK | Almacenamiento físico real, recuperación byte a byte, límites y path traversal |
| `FuncionesCriticasIntegracionTest` | 7.5 | 6 | 6/6 OK | Login HTML, registro admin con número empleado, verificación + tickets, estados, asignación aleatoria activa, IDOR y adjuntos HTTP |
| `DemoDataInitializerTest` | 7.7 | 1 | 1/1 OK | Carga idempotente de 6 tickets sintéticos y 2 encuestas bajo perfil `demo` |

---

## 10. Capturas de pantalla auténticas del sistema

Todas las capturas fueron obtenidas directamente de la aplicación en ejecución con datos sintéticos cargados por `DemoDataInitializer` (`--spring.profiles.active=demo`).

### 10.1 Inicio de sesión unificado (`/login`)
![Pantalla de inicio de sesión](capturas/01_login.png)

### 10.2 Listado de tickets del cliente (`/tickets/mis-tickets`)
![Listado de mis tickets](capturas/02_mis_tickets_cliente.png)

### 10.3 Formulario de reporte de falla (`/tickets/crear`)
![Formulario para reportar una falla](capturas/03_crear_ticket.png)

### 10.4 Detalle del ticket `FESA-2026-001` con stepper, diagnóstico, encuesta, chat e historial (`/tickets/1`)
![Detalle completo del ticket FESA-2026-001](capturas/04_detalle_ticket_fesa_001.png)

### 10.5 Reporte técnico consolidado imprimible equivalente a `FESA-2026-001` (`/tickets/1/reporte`)
![Reporte técnico FESA-2026-001](capturas/05_reporte_fesa_001.png)

### 10.6 Panel de administración con gráficas Chart.js y filtros en vivo (`/tickets/admin`)
![Panel de administración con gráficas Chart.js](capturas/06_panel_admin_graficas.png)

### 10.7 Documentación interactiva de la API en Swagger UI (`/swagger-ui.html`)
![Documentación interactiva Swagger UI](capturas/07_swagger_api.png)

---

## 11. Guía rápida de demostración con datos de ejemplo

Para demostrar en clase todos los flujos sin utilizar datos personales reales:

1. Ejecutar la aplicación activando el perfil de demostración:
   ```powershell
   .\gradlew.bat bootRun --args="--spring.profiles.active=demo"
   ```
2. **Flujo Administrador (`admin.fijo@aragon.unam.mx`, contraseña definida en `APP_SEED_ADMIN_PASSWORD` del `.env`):**
   - Revisar en `/tickets/admin` las gráficas **Chart.js** de distribución por estado (6 tickets) y promedio de encuestas (4.50 ★ por categoría y por administrador).
   - Aplicar filtros combinados sin recargar página (por estado, prioridad, categoría, administrador o rango de fechas).
   - Gestionar el ticket `FESA-2026-006` (`Abierto → Registrado → En proceso → En pausa → Resuelto`).
3. **Flujo Cliente (`cliente.fijo@aragon.unam.mx`, contraseña definida en `APP_SEED_CLIENTE_PASSWORD` del `.env`):**
   - En `/tickets/mis-tickets`, abrir `FESA-2026-003` (en estado `Resuelto`) para demostrar *Aceptar* o *Rechazar* solución y posteriormente contestar la encuesta de 1 a 5 estrellas.
   - Abrir `FESA-2026-001` (`Cerrado`) para mostrar el stepper completo, el hilo de seguimiento, la calificación registrada y el botón **Ver Reporte** (`/tickets/1/reporte`).
4. **Flujo API REST:** abrir `/swagger-ui.html` y consultar `GET /api/v1/tickets/1/reporte` y `GET /api/v1/encuestas/resumen`.

---

## 12. Conclusiones

La implementación completada cubre de forma coherente y verificable el ciclo completo de gestión de fallas de red solicitado en el plan de trabajo, desde la seguridad basada en roles y verificación de correo hasta la encuesta de satisfacción, las gráficas de calidad y la generación de reportes técnicos equivalentes a `FESA-2026-001`.

Mantener una arquitectura sencilla y alineada con el proyecto de referencia `javaSpring_pizza` permitió integrar nuevas funcionalidades sin introducir complejidad innecesaria, conservar todos los avances previos del equipo y respaldar cada módulo crítico con evidencia real de pruebas automatizadas y capturas auténticas del sistema.

---

## 13. Referencias

1. Spring Boot Reference Documentation (v4.x) — https://docs.spring.io/spring-boot/
2. Spring Security Reference Documentation — https://docs.spring.io/spring-security/reference/
3. Spring Data JPA Reference Documentation — https://docs.spring.io/spring-data/jpa/reference/
4. Thymeleaf Documentation — https://www.thymeleaf.org/documentation.html
5. Bootstrap 5.3 Documentation — https://getbootstrap.com/docs/5.3/
6. Chart.js 4 Documentation — https://www.chartjs.org/docs/latest/
7. Springdoc OpenAPI / Swagger UI Documentation — https://springdoc.org/
8. Repositorio de referencia académico `javaSpring_pizza` — https://github.com/vmartinez1984/javaSpring_pizza
9. Plan de trabajo oficial: *Sistema de Tickets de Atención a Fallas (Redes)* — FES Aragón, UNAM.
