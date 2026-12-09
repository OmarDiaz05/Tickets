# Documentación de Endpoints (API REST y Swagger)

La especificación interactiva completa está disponible al ejecutar la aplicación en:
- **Swagger UI:** `http://localhost:8081/swagger-ui.html`
- **OpenAPI 3 JSON:** `http://localhost:8081/v3/api-docs`

## Autenticación y protección CSRF

- La aplicación utiliza **sesión de servidor** (`JSESSIONID`) mediante Spring Security (sin JWT).
- Todas las operaciones de escritura (`POST`, `PUT`, `PATCH`, `DELETE`) requieren token **CSRF**:
  - Al realizar cualquier petición, el servidor entrega la cookie `XSRF-TOKEN` (`HttpOnly=false`).
  - El cliente debe reenviar ese valor en la cabecera `X-XSRF-TOKEN` (Swagger UI lo hace automáticamente al estar configurado `springdoc.swagger-ui.csrf.enabled=true`).
- Todas las respuestas de error usan el formato uniforme `ErrorDto`:
  ```json
  {
    "status": 409,
    "mensaje": "Descripción clara del error",
    "fechaHora": "2026-12-08T18:30:00",
    "detalles": []
  }
  ```

---

## 1. Autenticación y Sesión

| Método | Ruta | Autenticación / Rol | Descripción | Códigos |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/login` | Público + CSRF | Inicia sesión con `username` (correo) y `password` (`application/x-www-form-urlencoded`). Devuelve `IdDto` JSON en llamadas API o redirige según rol en HTML. | `200`, `401`, `403` |
| `POST` | `/logout` | Autenticado + CSRF | Invalida sesión y elimina `JSESSIONID`. | `200`, `403` |

---

## 2. Usuarios y Verificación de Correo (`/api/v1/usuarios`)

| Método | Ruta | Rol | Descripción | Códigos |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/usuarios` | Público + CSRF | Registra un cliente o administrador (requiere `numeroEmpleado` autorizado de 9 dígitos si `rol=ADMIN`). Idempotente por `guid`. | `201`, `208`, `400`, `403`, `409` |
| `POST` | `/api/v1/usuarios/verificar-correo` | Público + CSRF | Valida el código de 6 dígitos enviado al correo. Bloquea tras 5 intentos fallidos. | `200`, `400`, `404`, `409` |
| `POST` | `/api/v1/usuarios/reenviar-codigo?email=...` | Público + CSRF | Reenvía un nuevo código respetando la espera mínima de 60 s y el bloqueo de 5 min tras 5 fallos. | `200`, `400`, `404`, `409` |
| `GET` | `/api/v1/usuarios` | `CLIENTE`, `ADMIN` | Lista usuarios activos. | `200`, `401` |
| `GET` | `/api/v1/usuarios/{id}` | `CLIENTE`, `ADMIN` | Consulta usuario por id. | `200`, `401`, `404` |
| `PUT` | `/api/v1/usuarios/{id}` | `CLIENTE` (propio), `ADMIN` | Actualiza datos de usuario (con protección IDOR). | `200`, `400`, `401`, `403`, `404`, `409` |
| `DELETE` | `/api/v1/usuarios/{id}` | `ADMIN` | Baja lógica (`activo = false`). | `200`, `401`, `403`, `404` |
| `PATCH` | `/api/v1/usuarios/{id}/activar` | `ADMIN` | Reactiva un usuario deshabilitado (`activo = true`). | `200`, `401`, `403`, `404` |

**Ejemplo — Verificar correo (`POST /api/v1/usuarios/verificar-correo`):**
```json
{
  "email": "cliente@aragon.unam.mx",
  "codigo": "482913"
}
```
Respuesta `200 OK`:
```json
{
  "id": 3,
  "mensaje": "Correo verificado correctamente. Ya puedes iniciar sesión y crear tickets."
}
```

---

## 3. Tickets, Estados, Métricas y Reportes (`/api/v1/tickets`)

| Método | Ruta | Rol | Descripción | Códigos |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/tickets` | `CLIENTE` verificado + CSRF | Crea ticket en estado `Abierto`, genera folio `FESA-AAAA-NNN` y asigna administrador activo al azar. Idempotente por `guid`. | `201`, `208`, `400`, `401`, `403`, `409` |
| `GET` | `/api/v1/tickets` | `CLIENTE`, `ADMIN` | Lista paginada (`page`, `size <= 50`) con filtros `estadoId`, `prioridadId`, `categoriaId`, `administradorId`, `soloMios`, `sinAsignar`, `fechaDesde`, `fechaHasta`. El cliente solo ve sus propios tickets. | `200`, `400`, `401` |
| `GET` | `/api/v1/tickets/mis-tickets` | `CLIENTE` | Lista todos los tickets activos del cliente autenticado. | `200`, `401`, `403` |
| `GET` | `/api/v1/tickets/{id}` | `CLIENTE` (titular), `ADMIN` | Detalle completo del ticket incluyendo `transicionesPermitidas`. | `200`, `400`, `401`, `403`, `404` |
| `PATCH` | `/api/v1/tickets/{id}/estado` | `ADMIN` (y reglas por rol) + CSRF | Cambia estado validando la tabla de transiciones, motivo de pausa y diagnóstico en `Resuelto`. | `200`, `400`, `401`, `403`, `404`, `409` |
| `GET` | `/api/v1/tickets/{id}/historial` | `CLIENTE` (titular), `ADMIN` | Bitácora cronológica de cambios de estado (`HistorialEstadoDto`). | `200`, `401`, `403`, `404` |
| `POST` | `/api/v1/tickets/{id}/aceptar-solucion` | `CLIENTE` titular + CSRF | Pasa de `Resuelto` a `Cerrado` registrando `leccionesAprendidas` y habilitando la encuesta. | `200`, `400`, `401`, `403`, `404`, `409` |
| `POST` | `/api/v1/tickets/{id}/rechazar-solucion` | `CLIENTE` titular + CSRF | Regresa de `Resuelto` a `En proceso` con `motivo` obligatorio. | `200`, `400`, `401`, `403`, `404`, `409` |
| `GET` | `/api/v1/tickets/metricas/estados` | `ADMIN` | Conteo real de tickets activos por estado (usado por Chart.js en el panel admin). | `200`, `401`, `403` |
| `GET` | `/api/v1/tickets/{id}/reporte` | `CLIENTE` (titular), `ADMIN` | Reporte técnico consolidado (`ReporteTicketDto`) equivalente a `FESA-2026-001`. | `200`, `401`, `403`, `404` |

**Ejemplo — Crear ticket (`POST /api/v1/tickets`):**
```json
{
  "categoriaId": 2,
  "prioridadId": 3,
  "descripcion": "Pérdida de conectividad hacia el segmento 192.168.1.0/24 por ruta estática ausente.",
  "desdeCuando": "2026-12-08T10:30:00",
  "areaAfectada": "Laboratorio de Redes - Edificio A2",
  "servicioImpactado": "Conectividad entre subredes / VLANs",
  "medioTransmision": "Cableado Ethernet UTP Cat 6",
  "guid": "guid-ticket-192-168-1-0"
}
```
Respuesta `201 Created`:
```json
{
  "id": 1,
  "mensaje": "Ticket FESA-2026-001 creado"
}
```

**Ejemplo — Resolver ticket (`PATCH /api/v1/tickets/1/estado`):**
```json
{
  "nuevoEstado": "Resuelto",
  "motivo": "Ruta estática restaurada",
  "causaRaiz": "Ausencia de ruta estática hacia 192.168.1.0/24 tras reinicio del router.",
  "accionesCorrectivas": "Se aplicó ip route 192.168.1.0 255.255.255.0 10.0.0.2 y guardado en NVRAM.",
  "pruebasPosteriores": "Ping y traceroute exitosos con 0% pérdida desde Laboratorio de Redes."
}
```

---

## 4. Adjuntos (`/api/v1/tickets/{ticketId}/adjuntos` y `/api/v1/adjuntos`)

| Método | Ruta | Rol | Descripción | Códigos |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/tickets/{ticketId}/adjuntos` | `CLIENTE` (titular), `ADMIN` + CSRF | Sube archivo `multipart/form-data` (`archivo`). Límite 5 MB. Formatos: JPG, PNG, GIF, WEBP, PDF, TXT, CFG, CONF, LOG. | `201`, `400`, `401`, `403`, `404`, `409` |
| `GET` | `/api/v1/tickets/{ticketId}/adjuntos` | `CLIENTE` (titular), `ADMIN` | Lista los archivos adjuntos del ticket. | `200`, `401`, `403`, `404` |
| `GET` | `/api/v1/adjuntos/{adjuntoId}/ver` | `CLIENTE` (titular), `ADMIN` | Devuelve el archivo con `Content-Disposition: inline` para previsualización. | `200`, `401`, `403`, `404` |
| `GET` | `/api/v1/adjuntos/{adjuntoId}/descargar` | `CLIENTE` (titular), `ADMIN` | Descarga el archivo con `Content-Disposition: attachment`. | `200`, `401`, `403`, `404` |

---

## 5. Hilo de Comentarios (`/api/v1/tickets/{ticketId}/comentarios`)

| Método | Ruta | Rol | Descripción | Códigos |
| :--- | :--- | :--- | :--- | :--- |
| `GET` | `/api/v1/tickets/{ticketId}/comentarios` | `CLIENTE` (titular), `ADMIN` | Lista comentarios en orden cronológico ascendente, incluyendo adjunto vinculado si existe. | `200`, `401`, `403`, `404` |
| `POST` | `/api/v1/tickets/{ticketId}/comentarios` (`multipart/form-data`) | `CLIENTE` (titular), `ADMIN` + CSRF | Publica comentario (`texto`) con archivo opcional (`archivo`). Notifica por correo al cliente si comenta un admin. | `201`, `400`, `401`, `403`, `404`, `409` |
| `POST` | `/api/v1/tickets/{ticketId}/comentarios` (`application/json`) | `CLIENTE` (titular), `ADMIN` + CSRF | Publica comentario de solo texto (`{"texto": "..."}`). | `201`, `400`, `401`, `403`, `404`, `409` |

---

## 6. Encuesta de Satisfacción y Promedios (`/api/v1/tickets/{ticketId}/encuesta` y `/api/v1/encuestas`)

| Método | Ruta | Rol | Descripción | Códigos |
| :--- | :--- | :--- | :--- | :--- |
| `POST` | `/api/v1/tickets/{ticketId}/encuesta` | `CLIENTE` titular + CSRF | Registra calificación de 1 a 5 estrellas con comentario opcional. Solo en estado `Cerrado` y una sola vez por ticket. | `201`, `400`, `401`, `403`, `404`, `409` |
| `GET` | `/api/v1/tickets/{ticketId}/encuesta` | `CLIENTE` (titular), `ADMIN` | Consulta la encuesta registrada de un ticket. | `200`, `401`, `403`, `404` |
| `GET` | `/api/v1/encuestas/promedios/categorias` | `ADMIN` | Promedio real de estrellas y total de encuestas agrupado por categoría. | `200`, `401`, `403` |
| `GET` | `/api/v1/encuestas/promedios/administradores` | `ADMIN` | Promedio real de estrellas y total de encuestas agrupado por administrador asignado. | `200`, `401`, `403` |
| `GET` | `/api/v1/encuestas/resumen` | `ADMIN` | Promedio global, total de encuestas y ambos desgloses (consumido por Chart.js). | `200`, `401`, `403` |

**Ejemplo — Registrar encuesta (`POST /api/v1/tickets/1/encuesta`):**
```json
{
  "estrellas": 5,
  "comentario": "Conectividad restablecida de forma definitiva."
}
```
Respuesta `201 Created`:
```json
{
  "id": 1,
  "ticketId": 1,
  "ticketFolio": "FESA-2026-001",
  "categoriaNombre": "Enrutamiento",
  "administradorAsignadoNombre": "Administrador Fijo de Prueba",
  "estrellas": 5,
  "comentario": "Conectividad restablecida de forma definitiva.",
  "fecha": "2026-12-08T18:35:00"
}
```

---

## 7. Rutas Web Thymeleaf principales

| Ruta | Rol | Vista |
| :--- | :--- | :--- |
| `GET /login`, `GET /registro/cliente`, `GET /registro/admin`, `GET /verificar-correo` | Público | Pantallas de autenticación y verificación |
| `GET /tickets/mis-tickets`, `GET /tickets/crear` | `CLIENTE` | Listado personal y formulario de reporte de falla |
| `GET /tickets/admin` | `ADMIN` | Panel de administración con gráficas Chart.js y filtros en vivo |
| `GET /tickets/{id}` | `CLIENTE` (titular), `ADMIN` | Detalle con stepper, adjuntos, chat automático, encuesta y acciones |
| `GET /tickets/{id}/encuesta` | `CLIENTE` (titular), `ADMIN` | Pantalla dedicada de encuesta de satisfacción |
| `GET /tickets/{id}/reporte` | `CLIENTE` (titular), `ADMIN` | Reporte técnico imprimible equivalente a `FESA-2026-001` |
