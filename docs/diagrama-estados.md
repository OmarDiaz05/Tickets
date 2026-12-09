# Diagrama de Estados y Reglas de Transición del Ticket

Todas las reglas de transición viven centralizadas en `TicketBusinessLayer.TRANSICIONES_PERMITIDAS` y se validan en el servidor antes de persistir cualquier cambio.

## Diagrama de Estados

```mermaid
stateDiagram-v2
    [*] --> Abierto: Cliente verificado crea ticket\n(asignación aleatoria a ADMIN activo)

    Abierto --> Registrado: ADMIN acepta y despacha reporte
    Registrado --> EnProceso: ADMIN inicia diagnóstico técnico

    state "En proceso" as EnProceso
    state "En pausa" as EnPausa

    EnProceso --> EnPausa: ADMIN pausa\n(motivo obligatorio)
    EnPausa --> EnProceso: ADMIN reanuda atención

    EnProceso --> Resuelto: ADMIN resuelve\n(causa raíz, acciones correctivas\ny pruebas posteriores obligatorias)

    Resuelto --> EnProceso: CLIENTE titular rechaza solución\n(motivo obligatorio)
    Resuelto --> Cerrado: CLIENTE titular acepta solución\n(lecciones aprendidas obligatorias;\nse habilita encuesta 1-5 estrellas)

    Cerrado --> [*]: Estado definitivo\n(no admite más transiciones)
```

## Tabla oficial de transiciones permitidas

| Estado actual | Estado destino | Rol autorizado | Requisitos obligatorios | Efectos automáticos en el sistema |
| :--- | :--- | :--- | :--- | :--- |
| *(Apertura)* | `Abierto` | `CLIENTE` con correo verificado | Categoría, prioridad, descripción, desde cuándo, área, servicio, `guid` | Genera folio `FESA-AAAA-NNN`, asigna administrador activo al azar, crea registro inicial en `historial_estados`. |
| `Abierto` | `Registrado` | `ADMIN` | Ninguno adicional (motivo opcional) | Registra transición en `historial_estados` y notifica al cliente. |
| `Registrado` | `En proceso` | `ADMIN` | Ninguno adicional (motivo opcional) | Registra transición en `historial_estados` y notifica al cliente. |
| `En proceso` | `En pausa` | `ADMIN` | **Motivo obligatorio** | Registra transición con motivo en `historial_estados` y notifica al cliente. |
| `En pausa` | `En proceso` | `ADMIN` | Ninguno adicional (motivo opcional) | Reanuda atención, guarda auditoría y notifica al cliente. |
| `En proceso` | `Resuelto` | `ADMIN` | **Causa raíz**, **acciones correctivas** y **pruebas posteriores** obligatorias | Calcula `duracionInterrupcionMinutos` y `duracionAtencionMinutos`, registra auditoría y notifica al cliente. |
| `Resuelto` | `En proceso` | `CLIENTE` titular (`POST .../rechazar-solucion`) | **Motivo obligatorio** del rechazo | Deshabilita encuesta (`false`), registra rechazo en `historial_estados` y notifica al administrador. |
| `Resuelto` | `Cerrado` | `CLIENTE` titular (`POST .../aceptar-solucion`) | **Lecciones aprendidas** obligatorias | Registra `fechaCierre`, activa `encuestaHabilitada = true`, guarda auditoría y notifica cierre. |
| `Cerrado` | *(Ninguno)* | Ninguno | — | Estado terminal; cualquier intento de cambio responde `409 Conflict`. |

## Restricciones y códigos de error

- **Saltos de estado no permitidos** (por ejemplo `Abierto → Cerrado` o `Abierto → En proceso`): rechazados con **`409 Conflict`**.
- **Pausa sin motivo** (`En proceso → En pausa` con motivo vacío o nulo): rechazada con **`409 Conflict`**.
- **Resolución incompleta** (sin causa raíz, acciones correctivas o pruebas posteriores): rechazada con **`409 Conflict`**.
- **Cierre por administrador o por otro cliente distinto al titular**: rechazado con **`403 Forbidden`**.
- **Modificación tras cierre** (`Cerrado → cualquier estado`): rechazada con **`409 Conflict`**.
