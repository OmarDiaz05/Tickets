# Diagrama Entidad-Relación (Modelo de Datos Real)

Este diagrama refleja fielmente las **12 tablas** definidas mediante entidades JPA en el paquete `fes.proyecto.tickets.ptickets.entities` y persistidas en PostgreSQL.

## Diagrama ER

```mermaid
erDiagram
    ROLES {
        int id PK
        varchar nombre UK "Cliente | Administrador"
    }

    NUMEROS_EMPLEADO {
        int id PK
        varchar numero_empleado UK "9 digitos"
        varchar nombre_referencia
        boolean usado
        boolean activo
        timestamp fecha_registro
    }

    USUARIOS {
        int id PK
        varchar nombre
        varchar email UK
        varchar password "Hash BCrypt"
        varchar rol "CLIENTE | ADMIN"
        varchar numero_empleado UK "Solo ADMIN"
        varchar telefono
        boolean verificado
        varchar codigo_verificacion
        timestamp fecha_registro
        boolean activo
        varchar guid UK "Idempotencia"
    }

    CODIGOS_VERIFICACION {
        int id PK
        int usuario_id FK
        varchar codigo "6 digitos"
        timestamp vencimiento
        int intentos
        boolean usado
    }

    ESTADOS_TICKET {
        int id PK
        varchar nombre UK "Abierto..Cerrado"
        int orden "1 a 6"
    }

    PRIORIDADES {
        int id PK
        varchar nombre UK "Baja..Critica"
        int nivel "1 a 4"
    }

    CATEGORIAS_FALLA {
        int id PK
        varchar nombre UK
    }

    TICKETS {
        int id PK
        varchar folio UK "FESA-AAAA-NNN"
        varchar guid UK "Idempotencia"
        int usuario_id FK "Cliente que reporta"
        int administrador_asignado_id FK "Nullable"
        int categoria_id FK
        int prioridad_id FK
        int estado_id FK
        varchar descripcion
        timestamp desde_cuando
        varchar area_afectada
        varchar servicio_impactado
        varchar medio_transmision "Nullable"
        timestamp fecha_registro
        timestamp fecha_cierre "Nullable"
        text causa_raiz "Nullable"
        text acciones_correctivas "Nullable"
        text pruebas_posteriores "Nullable"
        text lecciones_aprendidas "Nullable"
        bigint duracion_interrupcion_minutos "Nullable"
        bigint duracion_atencion_minutos "Nullable"
        boolean encuesta_habilitada
        boolean activo
    }

    HISTORIAL_ESTADOS {
        int id PK
        int ticket_id FK
        int estado_anterior_id FK "Nullable en apertura"
        int estado_nuevo_id FK
        timestamp fecha_hora
        int usuario_id FK "Responsable del cambio"
        text motivo "Nullable"
    }

    COMENTARIOS_TICKET {
        int id PK
        int ticket_id FK
        int usuario_id FK
        text texto
        timestamp fecha
    }

    ADJUNTOS_TICKET {
        int id PK
        int ticket_id FK
        int comentario_id "Nullable, enlace opcional"
        int usuario_id FK
        varchar nombre
        varchar tipo "MIME type"
        varchar ruta "Ruta relativa en servidor"
        bigint tamano "Bytes"
        timestamp fecha
    }

    ENCUESTAS_TICKET {
        int id PK
        int ticket_id FK "UK - una por ticket"
        int estrellas "1 a 5"
        varchar comentario "Nullable"
        timestamp fecha
    }

    USUARIOS ||--o{ CODIGOS_VERIFICACION : "solicita"
    USUARIOS ||--o{ TICKETS : "reporta (usuario_id)"
    USUARIOS ||--o{ TICKETS : "atiende (administrador_asignado_id)"
    CATEGORIAS_FALLA ||--o{ TICKETS : "clasifica"
    PRIORIDADES ||--o{ TICKETS : "prioriza"
    ESTADOS_TICKET ||--o{ TICKETS : "estado actual"
    TICKETS ||--o{ HISTORIAL_ESTADOS : "audita"
    ESTADOS_TICKET ||--o{ HISTORIAL_ESTADOS : "estado anterior"
    ESTADOS_TICKET ||--o{ HISTORIAL_ESTADOS : "estado nuevo"
    USUARIOS ||--o{ HISTORIAL_ESTADOS : "registra cambio"
    TICKETS ||--o{ COMENTARIOS_TICKET : "contiene"
    USUARIOS ||--o{ COMENTARIOS_TICKET : "escribe"
    TICKETS ||--o{ ADJUNTOS_TICKET : "adjunta"
    USUARIOS ||--o{ ADJUNTOS_TICKET : "sube"
    TICKETS ||--o| ENCUESTAS_TICKET : "califica (1 a 1)"
```

## Resumen de tablas e integridad

| Tabla | Entidad Java | Propósito y restricciones principales |
| :--- | :--- | :--- |
| `usuarios` | `Usuario` | Clientes y administradores. `email`, `guid` y `numero_empleado` únicos. Contraseñas cifradas con BCrypt; baja lógica con `activo`. |
| `roles` | `Rol` | Catálogo de roles (`Cliente`, `Administrador`). |
| `numeros_empleado` | `NumeroEmpleado` | Claves autorizadas de 9 dígitos para registrar administradores; cada clave es de un solo uso (`usado`) y puede desactivarse (`activo`). |
| `estados_ticket` | `EstadoTicket` | Catálogo ordenado (`orden` 1 a 6): `Abierto`, `Registrado`, `En proceso`, `En pausa`, `Resuelto`, `Cerrado`. |
| `prioridades` | `Prioridad` | Catálogo por nivel (1 a 4): `Baja`, `Media`, `Alta`, `Crítica`. |
| `categorias_falla` | `CategoriaFalla` | Catálogo de fallas de red: `Conectividad`, `Enrutamiento`, `Servicio web`, `DNS`, `Red inalámbrica`. |
| `tickets` | `Ticket` | Registro central de incidencias de red con datos del reporte `FESA-2026-001`, tiempos calculados y bandera `encuesta_habilitada`. |
| `historial_estados` | `HistorialEstado` | Bitácora cronológica inmutable de cada transición de estado con responsable y motivo. |
| `comentarios_ticket` | `ComentarioTicket` | Hilo de seguimiento interno entre cliente titular y administradores. |
| `adjuntos_ticket` | `AdjuntoTicket` | Metadatos de evidencias almacenadas en disco del servidor; soporta enlace opcional a un comentario (`comentario_id`). |
| `encuestas_ticket` | `EncuestaTicket` | Calificación de satisfacción (1 a 5 estrellas + comentario opcional) con restricción única `ticket_id` (una sola encuesta por ticket). |
| `codigos_verificacion` | `CodigoVerificacion` | Códigos de 6 dígitos con fecha de vencimiento, contador de intentos y bandera `usado`. |
