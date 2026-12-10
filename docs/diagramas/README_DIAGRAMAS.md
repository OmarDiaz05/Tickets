# Documentación Técnica y Diagramas UML (Versión Final) — Sistema de Tickets de Fallas de Redes

Este directorio contiene la **versión final revisada y optimizada** de los diagramas técnicos y UML del proyecto **Sistema de Tickets de Atención a Fallas (Redes) — FES Aragón**, elaborados estrictamente a partir de la auditoría del código fuente real (Java 17, Spring Boot 4.1.2, Spring Security, Spring Data JPA, Thymeleaf, PostgreSQL 16 / Neon y Docker Compose).

Los archivos originales de la primera iteración se conservan intactos como respaldo en la carpeta padre (`documentacion/diagramas/`).

---

## Inventario de Entregables (`version_final/`)

| # | Diagrama | Código PlantUML | Imagen PNG |
| :---: | :--- | :--- | :--- |
| 1 | Diagrama de Casos de Uso | `01_casos_uso.puml` | `01_casos_uso.png` |
| 2 | Diagrama de Arquitectura General | `02_arquitectura.puml` | `02_arquitectura.png` |
| 3A | Diagrama de Clases UML — Modelo de Dominio y Entidades | `03a_clases_dominio.puml` | `03a_clases_dominio.png` |
| 3B | Diagrama de Clases UML — Servicios, Seguridad, Excepciones y Helpers | `03b_clases_servicios_seguridad.puml` | `03b_clases_servicios_seguridad.png` |
| 4 | Diagrama Entidad-Relación (Esquema Real en PostgreSQL) | `04_entidad_relacion.puml` | `04_entidad_relacion.png` |
| 5 | Diagrama de Secuencia — Autenticación (Spring Security) | `05_secuencia_autenticacion.puml` | `05_secuencia_autenticacion.png` |
| 6 | Diagrama de Actividades — Ciclo de Vida Real del Ticket | `06_actividades_ticket.puml` | `06_actividades_ticket.png` |
| 7 | Diagrama de Componentes (Arquitectura Modular por Capas) | `07_componentes.puml` | `07_componentes.png` |

---

## Mejoras Aplicadas en esta Versión Final

### 1. Diagrama de Casos de Uso (`01_casos_uso.png` / `.puml`)
- **Generalización UML de actores:** Se incorporó el actor general `Usuario Autenticado` del cual heredan `Cliente (ROLE_CLIENTE)` y `Administrador (ROLE_ADMIN)`, eliminando líneas duplicadas hacia casos de uso compartidos (`UC-07`, `UC-09`, `UC-10`, `UC-18`, `UC-19`) y reduciendo drásticamente los cruces.
- **Asociaciones UML convencionales:** Se utilizan líneas sólidas sin punta (`--`) entre actores primarios y casos de uso, reservando la flecha dirigida (`-->`) únicamente hacia el sistema externo `Servidor SMTP (EmailService)`.
- **Dirección estricta UML 2.5 de `<<include>>` y `<<extend>>`:**
  - `<<include>>` (azul, Base → Incluido): `UC-01 → UC-22`, `UC-03 → UC-22`, `UC-04 → UC-05`.
  - `<<extend>>` (verde, Extensión → Base): `UC-03 → UC-02`, `UC-20 → UC-16`, y `UC-22 → UC-15 / UC-16 / UC-17 / UC-19`.
  - Se aclaró `[Precondición: correo verificado]` en `UC-12` (crear ticket) en lugar de usar un `<<include>>` impropio hacia verificación.
- **Separación visual de paquetes:** Tres bloques diferenciados por color (`1. Autenticación y Registro`, `2. Gestión de Usuarios` y `3. Gestión de Tickets y Seguimiento`) con leyenda UML.
- **Respaldo en código:** `SecurityConfig.java`, `AuthWebController.java`, `TicketWebController.java`, `UsuarioController.java`, `TicketController.java`, `ComentarioController.java`, `AdjuntoController.java`, `EncuestaController.java`, `UsuarioBusinessLayer.java`, `TicketBusinessLayer.java`.

### 2. Diagrama de Arquitectura General (`02_arquitectura.png` / `.puml`)
- **Distribución vertical limpia y mayor legibilidad:** Se aumentó el tamaño de fuente (`12 pt`, `150 dpi`) y se ordenaron las 5 capas internas de `PticketsApplication` dentro del contenedor `tickets-app`.
- **Diferenciación explícita de conexiones (con leyenda):**
  - Azul sólido (`━━▶`): Comunicación interna entre capas de Spring Boot.
  - Verde azulado grueso (`━━▶`): Comunicación interna de Docker (`tickets-app` ↔ `tickets-postgres` y volúmenes `tickets_uploads` y `postgres_data`).
  - Ámbar punteado (`┈┈▶`): Comunicación externa del cliente HTTP o integraciones externas/alternativas configurables (`SMTP Gmail` y `PostgreSQL Neon Tech`).
  - Gris punteado (`┈┈▶`): Dependencias transversales (`GlobalExceptionHandler` y carga directa de catálogos en `TicketWebController`).
- **Respaldo en código:** `Dockerfile`, `docker-compose.yml`, `build.gradle`, `application.properties`, `PticketsApplication.java`, `SecurityConfig.java`.

### 3. Diagrama de Clases UML — Dividido en Parte A y Parte B
Para eliminar la saturación visual y los cruces innecesarios manteniendo el 100 % de los atributos, métodos, herencias y multiplicidades reales:
- **Parte A (`03a_clases_dominio.png` / `.puml`) — Modelo de Dominio y Entidades JPA:**
  - Organiza las **12 entidades reales** en cuatro paquetes temáticos: Catálogos (`CategoriaFalla`, `Prioridad`, `EstadoTicket`, `Rol`), Núcleo (`Usuario`, `Ticket`), Seguridad (`CodigoVerificacion`, `NumeroEmpleado`) y Seguimiento/Calidad (`HistorialEstado`, `ComentarioTicket`, `AdjuntoTicket`, `EncuestaTicket`).
  - Muestra todas las asociaciones JPA (`@ManyToOne` y `@OneToOne`) con sus multiplicidades verificadas y distingue en ámbar punteado las referencias lógicas sin asociación ORM (`AdjuntoTicket.comentarioId`, `Usuario.numeroEmpleado`).
- **Parte B (`03b_clases_servicios_seguridad.png` / `.puml`) — Servicios, Seguridad, Excepciones y Helpers:**
  - Documenta los 6 servicios de `businessLayer` con sus métodos clave, los servicios core (`EmailService`, `ArchivoStorageService`), los helpers (`FolioGenerator`, `Mappers`), la arquitectura de seguridad (`SecurityConfig`, `PasswordConfig`, `UsuarioAutenticado <|-- User`, `UsuarioDetailsService <|.. UserDetailsService`, `NoAutenticadoEntryPoint <|.. AuthenticationEntryPoint`, `AccesoDenegadoHandler <|.. AccessDeniedHandler`, `RespuestaJson`) y la jerarquía completa de excepciones (`GlobalExceptionHandler` + `RuntimeException <|-- ReglaNegocioException <|-- RecursoDuplicadoException`, etc.).
- **Respaldo en código:** `entities/*.java`, `businessLayer/*.java`, `core/services/*.java`, `helpers/*.java`, `security/*.java`, `config/SecurityConfig.java`, `config/PasswordConfig.java`, `exceptions/*.java`.

### 4. Diagrama Entidad-Relación (`04_entidad_relacion.png` / `.puml`)
- Mantiene las **12 tablas reales en PostgreSQL** generadas por Hibernate (`ddl-auto=update`), con todas sus columnas, tipos, `<<PK>>`, `<<FK>>`, `<<UK>>` y nulabilidad (`*`).
- **Diferenciación visual y paleta por función:** Tablas núcleo (azul), catálogos (verde), seguridad/verificación (rojo suave) y seguimiento/calidad (ámbar suave), con relaciones físicas `FOREIGN KEY` en azul continuo y referencias lógicas sin restricción física en ámbar punteado (`numeros_empleado ↔ usuarios` y `comentarios_ticket ↔ adjuntos_ticket`).
- Conserva la nota de auditoría sobre `roles`, `numeros_empleado`, `adjuntos_ticket.comentario_id` y `usuarios.codigo_verificacion`.
- **Respaldo en código:** Anotaciones `@Table`, `@Column` y `@JoinColumn` en `entities/*.java`.

### 5. Diagrama de Secuencia — Autenticación (`05_secuencia_autenticacion.png` / `.puml`)
- Incorpora **numeración automática de pasos (`[01]` a `[25]`)**, cajas agrupadoras por capa (*Capa Web*, *Pipeline de Spring Security*, *Persistencia*) y barras de activación (`activate`/`deactivate`) para facilitar la explicación oral ante el profesor.
- Divide claramente el proceso en 4 fases: obtención de formulario/CSRF, validación CSRF, verificación de identidad + BCrypt y respuesta diferenciada (HTML `302 Redirect` vs API REST `200 IdDto` / `401 ErrorDto` / `403 ErrorDto`).
- Resalta en verde suave los flujos exitosos y en rojo suave los escenarios de error (CSRF inválido, usuario inexistente, credenciales inválidas o cuenta inactiva).
- **Respaldo en código:** `SecurityConfig.java`, `PasswordConfig.java`, `AuthWebController.java`, `UsuarioDetailsService.java`, `UsuarioAutenticado.java`, `AccesoDenegadoHandler.java`, `RespuestaJson.java`, `IUsuarioRepository.java`.

### 6. Diagrama de Actividades — Ciclo de Vida del Ticket (`06_actividades_ticket.png` / `.puml`)
- Conserva los **3 carriles de responsabilidad** (`Cliente (ROLE_CLIENTE)`, `Sistema (TicketBusinessLayer / EmailService)` y `Administrador (ROLE_ADMIN)`).
- Refuerza la visibilidad de decisiones y caminos alternativos mediante código de color y leyenda: rombos de decisión en ámbar dorado, salidas de rechazo/error en rojo suave (`403`, `409` y rechazo de solución), estados alcanzados en verde suave (`Abierto`, `Registrado`, `En proceso`, `Resuelto`, `Cerrado`), pausas e idempotencia (`208`) en ámbar y estado terminal en azul.
- **Respaldo en código:** `TicketBusinessLayer.java`, `FolioGenerator.java`, `ComentarioBusinessLayer.java`, `AdjuntoBusinessLayer.java`, `EncuestaBusinessLayer.java`, `EmailService.java`.

### 7. Diagrama de Componentes (`07_componentes.png` / `.puml`)
- Organiza todos los módulos reales en **6 capas horizontales apiladas + 1 capa transversal** (*Vistas Web*, *Controladores Web y REST*, *Capa Transversal*, *Lógica de Negocio*, *Servicios Core/Helpers/DTOs*, *Persistencia* e *Infraestructura Docker*).
- Alinea cada controlador sobre su respectivo servicio de negocio y repositorio para minimizar los cruces, diferenciando visualmente las dependencias inyectadas por Spring DI (azul sólido), integraciones Docker/persistencia (verde azulado grueso), dependencias transversales (gris punteado) y accesos directos a catálogos o SMTP (ámbar punteado).
- Mantiene la nota de auditoría sobre las clases vacías `INotificacionService`, `NotificacionService` y `NotificacionDto`.
- **Respaldo en código:** Estructura completa bajo `src/main/java/fes/proyecto/tickets/ptickets/` y `src/main/resources/`.
