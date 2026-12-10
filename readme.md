# Sistema de Tickets de Atención a Fallas de Redes (FES Aragón)

Aplicación web y API REST desarrollada con **Java 17** y **Spring Boot 4.1.2** para registrar, asignar, dar seguimiento, auditar y evaluar tickets de fallas en redes de computadoras, tomando como referencia el reporte técnico de incidentes de red (`FESA-2026-001`).

---

## 1. Descripción y objetivo del sistema

El sistema centraliza el ciclo de vida completo de reportes de fallas de red entre **Clientes** (quienes reportan incidencias y confirman la solución) y **Administradores de soporte técnico** (quienes atienden, documentan diagnóstico y resuelven fallas):

- Registro e inicio de sesión por sesión de servidor (`JSESSIONID`) con contraseñas cifradas en **BCrypt** y protección **CSRF**.
- Registro de administradores controlado mediante números de empleado autorizados de 9 dígitos y de un solo uso.
- Verificación de correo electrónico con código de 6 dígitos (`SecureRandom`), vigencia de 10 minutos, límite de intentos y espera mínima para reenvío.
- Registro de tickets con generación automática de folio (`FESA-AAAA-NNN`), idempotencia por `guid` y asignación aleatoria entre administradores activos.
- Control estricto de estados (`Abierto → Registrado → En proceso ⇄ En pausa → Resuelto → Cerrado`), auditoría completa en `historial_estados` y cálculo de tiempos de interrupción y atención.
- Hilo de seguimiento (chat) y subida de archivos adjuntos (imágenes, PDF y configuraciones de hasta 5 MB) con actualización sin recargar la página (`fetch`).
- Notificaciones por correo y avisos visuales en pantalla (toasts) ante comentarios nuevos y cambios de estado.
- Encuesta de satisfacción de 1 a 5 estrellas (una vez por ticket cerrado) y consulta de promedios por categoría y administrador.
- Panel de administración con gráficas **Chart.js** alimentadas con datos reales y filtros avanzados sin recargar.
- Reporte técnico consolidado imprimible (API y vista web) equivalente al formato `FESA-2026-001`.

---

## 2. Tecnologías utilizadas

| Componente | Tecnología / Versión |
| :--- | :--- |
| Lenguaje | Java 17 (OpenJDK / Temurin) |
| Framework backend | Spring Boot 4.1.2 (Web MVC, Data JPA, Validation, Security, Mail) |
| Motor de plantillas e interfaz | Thymeleaf, Bootstrap 5.3.3, Bootstrap Icons 1.11.3, Chart.js 4.4.3 |
| Base de datos principal | PostgreSQL (hospedada en Neon) |
| Base de datos para pruebas | H2 Database en modo compatibilidad PostgreSQL (`MODE=PostgreSQL`) |
| Documentación de API | Springdoc OpenAPI / Swagger UI 3.2.0 |
| Utilidades y compilación | Gradle 9.8.2 (wrapper incluido), Lombok |
| Pruebas automatizadas | JUnit 5, Spring Boot Test, MockMvc, Spring Security Test, Mockito |

---

## 3. Requisitos previos

- **JDK 17** instalado y disponible en el `PATH` (`java -version`).
- **Git** para gestión de versiones.
- Acceso a una base de datos **PostgreSQL** (local o en Neon) con sus credenciales en un archivo `.env`.
- *(Opcional)* Cuenta SMTP (por ejemplo Gmail con contraseña de aplicación) si se desea habilitar el envío real de correos electrónicos.

> No es necesario instalar Gradle manualmente; el proyecto incluye el wrapper `./gradlew` (Linux/macOS) y `gradlew.bat` (Windows).

---

## 4. Configuración de variables de entorno

El archivo `src/main/resources/application.properties` importa automáticamente variables desde un archivo local `.env` (ignorado en `.gitignore`). Toma como base `.env.example` y crea `.env` en la raíz del proyecto:

```properties
# Base de datos PostgreSQL (Neon o instancia local)
DB_URL=jdbc:postgresql://<host>/<nombre_bd>?sslmode=require
DB_USERNAME=<usuario_bd>
DB_PASSWORD=<contrasena_bd>

# Correo SMTP (opcional; si MAIL_HABILITADO=false los códigos se muestran en consola)
MAIL_HOST=smtp.gmail.com
MAIL_PORT=587
MAIL_USERNAME=
MAIL_PASSWORD=
MAIL_HABILITADO=false
MAIL_PROVEEDOR=smtp
MAIL_REMITENTE_NOMBRE=<definir>
# Solo con MAIL_PROVEEDOR=brevo
BREVO_API_KEY=<definir>
MAIL_REMITENTE=<definir>

# Almacenamiento de adjuntos: local (disco) o r2 (Cloudflare R2)
STORAGE_TIPO=local
# Solo con STORAGE_TIPO=r2
R2_ACCOUNT_ID=<definir>
R2_ACCESS_KEY_ID=<definir>
R2_SECRET_ACCESS_KEY=<definir>
R2_BUCKET=<definir>

# Contraseñas de los usuarios de prueba y demostración (elige tus propios valores)
APP_SEED_CLIENTE_PASSWORD=<definir>
APP_SEED_ADMIN_PASSWORD=<definir>
APP_DEMO_CLIENTE_PASSWORD=<definir>
APP_DEMO_ADMIN_PASSWORD=<definir>
```

| Variable | Obligatoria | Valor por defecto | Descripción |
| :--- | :---: | :--- | :--- |
| `DB_URL` | Sí | — | Cadena JDBC de conexión a PostgreSQL |
| `DB_USERNAME` | Sí | — | Usuario de PostgreSQL |
| `DB_PASSWORD` | Sí | — | Contraseña de PostgreSQL |
| `MAIL_HOST` | No | `smtp.gmail.com` | Servidor SMTP |
| `MAIL_PORT` | No | `587` | Puerto SMTP con STARTTLS |
| `MAIL_USERNAME` | No | *(vacío)* | Cuenta remitente SMTP |
| `MAIL_PASSWORD` | No | *(vacío)* | Contraseña de aplicación SMTP |
| `MAIL_HABILITADO` | No | `false` | `true` envía correos reales; `false` solo los registra en la consola |
| `MAIL_PROVEEDOR` | No | `smtp` | `smtp` (Gmail con contraseña de aplicación, desarrollo local) o `brevo` (API HTTPS, para despliegues donde el hosting bloquea SMTP) |
| `MAIL_REMITENTE_NOMBRE` | No | *(vacío)* | Nombre visible del remitente |
| `BREVO_API_KEY` | Con `brevo` | *(vacío)* | Clave de API de Brevo |
| `MAIL_REMITENTE` | Con `brevo` | *(vacío)* | Correo remitente verificado en Brevo (con `smtp` se usa `MAIL_USERNAME` si queda vacío) |
| `STORAGE_TIPO` | No | `local` | `local` guarda los adjuntos en disco (`UPLOAD_DIR`); `r2` los guarda en Cloudflare R2 |
| `R2_ACCOUNT_ID` | Con `r2` | *(vacío)* | Id de la cuenta de Cloudflare (endpoint `https://<id>.r2.cloudflarestorage.com`) |
| `R2_ACCESS_KEY_ID` | Con `r2` | *(vacío)* | Access key del token de API de R2 |
| `R2_SECRET_ACCESS_KEY` | Con `r2` | *(vacío)* | Secret key del token de API de R2 |
| `R2_BUCKET` | Con `r2` | *(vacío)* | Bucket privado de R2; los archivos se descargan siempre a través de la aplicación |
| `APP_SEED_CLIENTE_PASSWORD` | No | *(vacío)* | Contraseña del cliente fijo de prueba; sin valor, no se crea |
| `APP_SEED_ADMIN_PASSWORD` | No | *(vacío)* | Contraseña del administrador fijo de prueba; sin valor, no se crea |
| `APP_DEMO_CLIENTE_PASSWORD` | No | *(vacío)* | Contraseña del cliente de demostración (perfil `demo`) |
| `APP_DEMO_ADMIN_PASSWORD` | No | *(vacío)* | Contraseña del administrador de demostración (perfil `demo`) |

---

## 5. Configuración de base de datos

- El esquema lo administra **Flyway** con los scripts de `src/main/resources/db/migration`. Hibernate usa `spring.jpa.hibernate.ddl-auto=validate`: no crea ni altera tablas, y si el esquema no coincide con las entidades la aplicación no arranca e indica qué falta.
- `V1__esquema_inicial.sql` crea las 12 tablas con sus columnas, longitudes, claves únicas y foráneas.
- `V2__catalogos.sql` inserta los catálogos (solo las filas que no existan por nombre):
  - **Roles:** `Cliente`, `Administrador`.
  - **Estados del ticket:** `Abierto`, `Registrado`, `En proceso`, `En pausa`, `Resuelto`, `Cerrado`.
  - **Prioridades:** `Baja`, `Media`, `Alta`, `Crítica`.
  - **Categorías de falla:** `Conectividad`, `Enrutamiento`, `Servicio web`, `DNS`, `Red inalámbrica`.
- Al iniciar en cualquier perfil distinto de `prod`, `DataInitializer` inserta los **números de empleado autorizados** (`100000001` a `100000005` disponibles; `100000006` ya usado; `100000007` inactivo; solo si la tabla está vacía) y los **2 usuarios fijos** de prueba.
- Los archivos adjuntos se almacenan en el servidor dentro de la carpeta configurada en `app.storage.upload-dir` (`uploads/` por defecto) con límite máximo de **5 MB** por archivo.

### Migraciones de base de datos

Flyway aplica al arrancar, en orden, los scripts `V<n>__<descripcion>.sql` que aún no estén registrados en la tabla `flyway_schema_history`.

- **Base nueva** (por ejemplo, el PostgreSQL de Docker): ejecuta `V1`, `V2` y las siguientes.
- **Base existente sin historial** (la base de Neon creada antes de usar Flyway): con `spring.flyway.baseline-on-migrate=true` y `spring.flyway.baseline-version=1`, Flyway registra `V1` como *baseline* sin ejecutarla y aplica desde `V2`. Los datos existentes no se modifican.

**Crear una migración nueva**

1. Cambia la entidad JPA.
2. Crea `src/main/resources/db/migration/V3__descripcion_breve.sql` (el siguiente número libre, dos guiones bajos, descripción en minúsculas con `_`) con el SQL de PostgreSQL equivalente, por ejemplo:
   ```sql
   alter table tickets add column ubicacion varchar(100);
   ```
3. Arranca la aplicación o corre las pruebas: Flyway aplica `V3` y `validate` confirma que el esquema coincide con las entidades.

**Nunca edites una migración ya aplicada.** Flyway guarda el checksum de cada script; si cambias `V1` o `V2` después de aplicarlas, la aplicación no arranca por un error de validación. Cualquier corrección va en una migración nueva (`V4__...`).

**Revisar el historial**

```sql
select installed_rank, version, description, type, script, installed_on, success
from flyway_schema_history
order by installed_rank;
```

En Neon, la primera fila es `<< Flyway Baseline >>` (tipo `BASELINE`) y en una base nueva es `esquema inicial` (tipo `SQL`). `success = false` indica una migración que falló y debe corregirse antes de volver a arrancar.

Las pruebas automatizadas usan las mismas migraciones sobre H2 en modo PostgreSQL, con una base en memoria distinta para cada contexto de Spring.

---

## 6. Ejecución local

### Ejecutar la aplicación

En Windows (PowerShell / CMD):
```powershell
.\gradlew.bat bootRun
```

En Linux / macOS:
```bash
./gradlew bootRun
```

La aplicación arranca en **`http://localhost:8081`**:
- Interfaz web: `http://localhost:8081/login`
- Documentación interactiva Swagger UI: `http://localhost:8081/swagger-ui.html`
- Especificación OpenAPI JSON: `http://localhost:8081/v3/api-docs`

### Ejecutar con datos de demostración (perfil `demo`)

Para precargar 6 tickets sintéticos en distintos estados (incluido el caso completo `FESA-2026-001` del segmento `192.168.1.0`) y 2 encuestas de satisfacción:

```powershell
.\gradlew.bat bootRun --args="--spring.profiles.active=demo"
```

### Ejecutar pruebas automatizadas

Las pruebas utilizan automáticamente `src/test/resources/application.properties` con H2 en modo PostgreSQL (no modifican la base de datos productiva):

```powershell
.\gradlew.bat test --console=plain
```

---

## 7. Ejecución mediante Docker

El proyecto incluye `Dockerfile` (multi-stage con Java 17), `.dockerignore` y `docker-compose.yml` con **PostgreSQL 16**, healthcheck y volúmenes persistentes (`postgres_data` y `tickets_uploads`).

1. Copia `.env.example` como `.env` y define `POSTGRES_PASSWORD` (y los puertos `APP_PORT` / `DB_PORT` si deseas cambiarlos).
2. Construye e inicia los contenedores:
   ```bash
   docker compose up -d --build
   ```
3. Otros comandos útiles:
   - Ver logs: `docker compose logs -f app`
   - Detener conservando datos: `docker compose down`
   - Reiniciar: `docker compose restart`
   - Iniciar con perfil de demostración (`demo`):
     ```bash
     SPRING_PROFILES_ACTIVE=demo docker compose up -d --force-recreate app
     ```

Consulta la guía detallada en [docs/despliegue.md](docs/despliegue.md).

### Pruebas con Postman

La colección [postman/Pruebas_Completas.postman_collection.json](postman/Pruebas_Completas.postman_collection.json) recorre la API completa (77 peticiones con aserciones de código y cuerpo) contra un PostgreSQL desechable en Docker con el perfil `pruebas`. **No usa Neon ni el `docker-compose.yml` principal.**

Con el perfil `pruebas` la aplicación:
- crea 4 usuarios verificados (`cliente.fijo`, `cliente2.fijo`, `admin.fijo` y `admin2.fijo`, todos `@aragon.unam.mx`) con las contraseñas de `.env.pruebas`;
- usa un código fijo de verificación de correo (`APP_CODIGO_VERIFICACION_PRUEBAS`), que se ignora fuera de este perfil;
- deja el correo solo en el log y guarda los adjuntos en disco local.

La aplicación no arranca si `pruebas` y `prod` están activos a la vez.

**1. Variables (una sola vez).** Copia el archivo de ejemplo y reemplaza los marcadores `<definir>` con valores propios. `.env.pruebas` no se sube a Git.

```powershell
Copy-Item .env.pruebas.example .env.pruebas
```

**2. Levantar el entorno** (PostgreSQL limpio y la app en `http://localhost:8081`):

```powershell
docker compose --env-file .env.pruebas -f docker-compose.pruebas.yml up -d --build
```

**3. Correr la colección con Newman** (Node.js 18 o superior):

```powershell
cd postman
npm install
npm test
```

`npm test` espera a que la app responda, toma las contraseñas y el código de `.env.pruebas` (si falta alguno, usa el del environment de Postman), genera el archivo de más de 5 MB para la prueba de tamaño y deja el reporte HTML en `postman/reportes/` (ignorado por Git). Los cuerpos con contraseñas o códigos no se muestran en el reporte. Cada ejecución crea usuarios, tickets y guids nuevos, así que se puede correr varias veces seguidas sin reiniciar la base.

Carpetas de la colección, en orden: 01 Autenticación, 02 Registro y verificación, 03 Ciclo de vida completo, 04 Permisos, 05 Comentarios y adjuntos, 06 Notificaciones, 07 Recuperación de contraseña y 08 Errores.

**Desde la app de Postman** (con el Docker de pruebas levantado, paso 2):

1. Importa `postman/Pruebas_Completas.postman_collection.json` y `postman/pruebas.postman_environment.json`. El environment ya trae las contraseñas y el código de verificación de prueba, así que no hay que capturar nada.
2. Elige el environment **pruebas** en el selector de arriba a la derecha.
3. En *Settings → General → Working directory*, selecciona la carpeta `postman` del proyecto, para que encuentre los archivos de `postman/archivos`.
4. Corre la colección completa con *Run collection*.

La prueba de "Más de 5 MB" necesita `postman/archivos/excede-5mb.jpg`, que se genera la primera vez que corres `npm test`. Si solo usas la app de Postman, corre `npm test` una vez antes o esa petición fallará por falta del archivo.

Las contraseñas del environment son de prueba y solo sirven contra la base desechable de Docker. Deben coincidir con `.env.pruebas`: si cambias una en `.env.pruebas`, actualiza el environment y recrea la base (`down -v` y `up`), porque los usuarios fijos conservan la contraseña con la que se crearon.

**4. Apagar y borrar la base de pruebas:**

```powershell
docker compose --env-file .env.pruebas -f docker-compose.pruebas.yml down -v
```

`down -v` elimina los volúmenes de la base y de los adjuntos de prueba; sin `-v` se conservan para la siguiente ejecución.

### Pruebas de rendimiento con K6

Los scripts de [k6/](k6/) usan el mismo entorno de Docker con el perfil `pruebas` (pasos 1 y 2 de la sección anterior); no tocan Neon. Con ese perfil la aplicación crea 50 clientes verificados, `carga01@aragon.unam.mx` a `carga50@aragon.unam.mx`, con la contraseña `APP_SEED_CARGA_PASSWORD` de `.env.pruebas`. Los scripts la leen de ese archivo, o de la variable `CARGA_PASSWORD` si la defines.

| Script | Usuarios | Duración |
| :--- | :--- | :--- |
| `k6/humo.js` | 1 | 1 minuto |
| `k6/carga.js` | 20 (subida y bajada de 30 s) | 3 minutos |
| `k6/estres.js` | por etapas: 10 → 25 → 50 | 5 minutos |

Cada usuario virtual inicia sesión una vez y en cada iteración lista sus tickets, ve el detalle de uno propio y crea uno nuevo con guid único. El token CSRF se toma de la cookie `XSRF-TOKEN`. Cada petición tiene checks y la etiqueta `tipo` (`login`, `listar`, `detalle`, `crear`), y los umbrales son p95 < 800 ms y menos de 1 % de errores (`http_req_failed`), en total y por tipo.

Comandos (bash, desde la raíz del proyecto, con el Docker de pruebas levantado):

```bash
mkdir -p k6/reportes

# Humo: 1 usuario, 1 minuto
K6_WEB_DASHBOARD=true K6_WEB_DASHBOARD_EXPORT=k6/reportes/humo.html k6 run k6/humo.js

# Carga: 20 usuarios, 2 minutos (más 30 s de subida y 30 s de bajada)
K6_WEB_DASHBOARD=true K6_WEB_DASHBOARD_EXPORT=k6/reportes/carga.html k6 run k6/carga.js

# Estrés: sube por etapas hasta 50 usuarios (con métricas en CSV para analizar cada etapa)
K6_WEB_DASHBOARD=true K6_WEB_DASHBOARD_EXPORT=k6/reportes/estres.html k6 run --out csv=k6/reportes/estres-metricas.csv k6/estres.js
```

Mientras corre una prueba, el panel en vivo está en `http://localhost:5665`. Al terminar, cada prueba deja en `k6/reportes/` (ignorado por Git):

- `<prueba>.html`: el panel de K6 exportado, con gráficas de tiempos, peticiones por segundo y errores.
- `<prueba>-resumen.txt`: el resumen en texto (también sale en la consola), con p95, errores, peticiones por segundo, tiempos por tipo y el estado de cada umbral.
- `<prueba>-resumen.json`: todas las métricas del resumen.

Para apuntar a otra URL, agrega `-e BASE_URL=http://host:puerto` al comando. Cada corrida crea miles de tickets en la base de pruebas; para empezar de cero, bórrala con `down -v` y vuelve a levantarla.

---

## 8. Usuarios y datos de demostración

Todos los datos son **100% sintéticos** para fines académicos:

### Cuentas fijas cargadas por `DataInitializer` (perfil no productivo)
| Rol | Correo electrónico | Contraseña (variable de `.env`) | Número de empleado |
| :--- | :--- | :--- | :--- |
| `CLIENTE` | `cliente.fijo@aragon.unam.mx` | `APP_SEED_CLIENTE_PASSWORD` | N/A |
| `ADMIN` | `admin.fijo@aragon.unam.mx` | `APP_SEED_ADMIN_PASSWORD` | `100000000` |

### Cuentas y tickets adicionales cargados con el perfil `demo` (`DemoDataInitializer`)
| Rol | Correo electrónico | Contraseña (variable de `.env`) | Número de empleado |
| :--- | :--- | :--- | :--- |
| `CLIENTE` | `cliente.demo@aragon.unam.mx` | `APP_DEMO_CLIENTE_PASSWORD` | N/A |
| `ADMIN` | `admin.demo@aragon.unam.mx` | `APP_DEMO_ADMIN_PASSWORD` | `100000008` |

Las contraseñas no están en el código: se toman del archivo `.env`. Si una variable no está definida, ese usuario no se crea y la aplicación lo indica con un aviso en el log. Con el perfil `demo`, los tickets de ejemplo solo se cargan si existen los cuatro usuarios.

El perfil `demo` agrega 6 tickets de ejemplo (`Abierto`, `En proceso`, `En pausa`, `Resuelto` y 2 `Cerrado` con encuestas de 5 y 4 estrellas, incluyendo el reporte completo `FESA-2026-001`).

### Números de empleado para probar registro de administrador
- **Disponibles:** `100000001`, `100000002`, `100000003`, `100000004`, `100000005`
- **Ya usado (responde `409`):** `100000006`
- **Inactivo (responde `403`):** `100000007`

---

## 9. Estructura general del proyecto

```text
Tickets/
├── docs/
│   ├── capturas/                       # Capturas auténticas del sistema
│   ├── diagrama-entidad-relacion.md    # Modelo ER de las 12 tablas reales
│   ├── diagrama-estados.md             # Diagrama y reglas de transición
│   ├── endpoints-api.md                # Catálogo completo de endpoints REST y web
│   ├── manual-usuario.md               # Guía de uso para Cliente y Administrador
│   └── reporte-academico.md            # Reporte académico final (Punto 7.7)
├── postman/
│   └── 01_CRUD_Usuarios.postman_collection.json
├── src/
│   ├── main/
│   │   ├── java/fes/proyecto/tickets/ptickets/
│   │   │   ├── businessLayer/          # Reglas de negocio (Ticket, Usuario, Comentario, Adjunto, Encuesta, Verificación)
│   │   │   ├── config/                 # SecurityConfig, PasswordConfig, OpenApiConfig, DataInitializer, DemoDataInitializer
│   │   │   ├── controllers/            # Controladores REST (/api/v1/...) y AuthWebController
│   │   │   ├── core/services/          # ArchivoStorageService, EmailService, INotificacionService
│   │   │   ├── dtos/                   # DTOs de entrada, salida, filtros, métricas y reportes
│   │   │   ├── entities/               # 12 entidades JPA
│   │   │   ├── exceptions/             # Excepciones de negocio y GlobalExceptionHandler
│   │   │   ├── helpers/                # FolioGenerator y Mappers
│   │   │   ├── repositories/           # Repositorios JPA y TicketSpecifications
│   │   │   ├── security/               # UsuarioAutenticado, UsuarioDetailsService y handlers JSON 401/403
│   │   │   ├── services/               # NotificacionService
│   │   │   └── webControllers/         # TicketWebController (vistas Thymeleaf)
│   │   └── resources/
│   │       ├── static/css/estilos.css  # Hoja de estilos unificada FES Aragón
│   │       ├── templates/              # Plantillas Thymeleaf (auth, fragments, tickets)
│   │       └── application.properties
│   └── test/
│       ├── java/fes/proyecto/tickets/ptickets/   # Pruebas unitarias, integración, WebMvc y aceptación
│       └── resources/application.properties      # Configuración H2 en modo PostgreSQL para pruebas
├── .env.example
├── build.gradle
└── readme.md
```

---

## 10. Documentación adicional

- [Diagrama Entidad-Relación](docs/diagrama-entidad-relacion.md)
- [Diagrama de Estados y Reglas de Transición](docs/diagrama-estados.md)
- [Documentación de Endpoints (API REST y Swagger)](docs/endpoints-api.md)
- [Manual de Usuario](docs/manual-usuario.md)
- [Reporte Académico Final](docs/reporte-academico.md)
- [Guía de Docker y Despliegue](docs/despliegue.md)
