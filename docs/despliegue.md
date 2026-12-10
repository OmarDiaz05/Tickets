# Guía de Ejecución con Docker y Despliegue (Punto 7.8)

Esta guía explica cómo construir y ejecutar el **Sistema de Tickets de Atención a Fallas de Redes** junto con **PostgreSQL** mediante Docker y Docker Compose, manteniendo compatibilidad con la ejecución local tradicional y con despliegues externos (como Render o Railway con Neon PostgreSQL).

---

## 1. Requisitos previos

- **Docker Desktop** (Windows/macOS) o **Docker Engine + Docker Compose v2** (Linux) instalados y en ejecución.
- Verificar que el demonio de Docker está activo:
  ```bash
  docker --version
  docker compose version
  docker info
  ```

---

## 2. Configuración inicial de variables de entorno

1. Copia `.env.example` como `.env` en la raíz del repositorio (`.env` está ignorado por `.gitignore` y `.dockerignore`):
   ```powershell
   Copy-Item .env.example .env
   ```
2. Edita `.env` y define al menos una contraseña local para `POSTGRES_PASSWORD` (y opcionalmente ajusta `APP_PORT` o `DB_PORT` si los puertos `8081` o `5432` están ocupados).

> Si deseas que el contenedor `app` se conecte a una base externa (por ejemplo **Neon PostgreSQL**) en lugar del contenedor `db`, define `DOCKER_DB_URL` con la URL JDBC de Neon y sus credenciales correspondientes.

---

## 3. Volúmenes persistentes configurados

El archivo `docker-compose.yml` declara dos volúmenes nombrados para evitar pérdida de datos al reiniciar o recrear contenedores:
- **`postgres_data`** → montado en `/var/lib/postgresql/data` (conserva las 12 tablas y registros de PostgreSQL).
- **`tickets_uploads`** → montado en `/app/uploads` (conserva las evidencias y archivos adjuntos subidos a los tickets).

---

## 4. Comandos principales de Docker Compose

### Construir las imágenes
```bash
docker compose build
```

### Iniciar los contenedores (construyendo si hay cambios)
```bash
docker compose up -d --build
```
El servicio `app` espera automáticamente a que el `healthcheck` de `db` (`pg_isready`) reporte PostgreSQL listo antes de arrancar.

Una vez arriba, accede a:
- Aplicación web: `http://localhost:8081/login` (o el puerto definido en `APP_PORT`)
- Swagger UI: `http://localhost:8081/swagger-ui.html`

### Consultar logs en tiempo real
```bash
docker compose logs -f app
```

### Detener los contenedores (conservando datos y volúmenes)
```bash
docker compose stop
```
O detener y eliminar los contenedores manteniendo intactos los volúmenes persistentes:
```bash
docker compose down
```

### Reiniciar los contenedores
```bash
docker compose restart
```

### Reinicio limpio eliminando también los volúmenes (borra base local y adjuntos)
```bash
docker compose down -v
```

---

## 5. Ejecutar con perfil `demo` sin afectar el funcionamiento normal

Por defecto, `docker-compose.yml` usa `SPRING_PROFILES_ACTIVE=default` (solo catálogos, cargados por la migración `V2__catalogos.sql` de Flyway, y cuentas fijas de `DataInitializer`).  
Para levantar una sesión con los **6 tickets sintéticos y 2 encuestas** de `DemoDataInitializer` sin modificar el archivo `docker-compose.yml` ni `.env`:

En PowerShell (Windows):
```powershell
$env:SPRING_PROFILES_ACTIVE="demo"
docker compose up -d --force-recreate app
Remove-Item Env:\SPRING_PROFILES_ACTIVE
```

En Bash (Linux / macOS):
```bash
SPRING_PROFILES_ACTIVE=demo docker compose up -d --force-recreate app
```

Al volver a iniciar sin esa variable (`docker compose up -d --force-recreate app`), el contenedor regresa automáticamente al perfil `default`.

---

## 6. Despliegue externo opcional (Render / Railway + Neon)

El `Dockerfile` multi-stage incluido es compatible con plataformas de contenedores en la nube:
1. Conectar el repositorio `OmarDiaz05/Tickets` (rama integrada) eligiendo despliegue con **Docker**.
2. Configurar en la plataforma las variables de entorno:
   - `PORT` (asignado automáticamente por la plataforma; `application.properties` lee `${APP_PORT:${PORT:8081}}`)
   - `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` (credenciales de Neon PostgreSQL)
   - `SPRING_PROFILES_ACTIVE=prod` (o `demo` únicamente para exposición académica)
   - `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_HABILITADO`
   - `MAIL_PROVEEDOR=brevo`, `BREVO_API_KEY`, `MAIL_REMITENTE`, `MAIL_REMITENTE_NOMBRE` (en hostings gratuitos que bloquean SMTP; el remitente debe estar verificado en Brevo)
   - `APP_SEED_CLIENTE_PASSWORD`, `APP_SEED_ADMIN_PASSWORD`, `APP_DEMO_CLIENTE_PASSWORD`, `APP_DEMO_ADMIN_PASSWORD` (solo si se usan los usuarios de prueba o el perfil `demo`; sin valor, esos usuarios no se crean)
3. Para conservar los adjuntos entre reinicios: usar `STORAGE_TIPO=r2` con `R2_ACCOUNT_ID`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY` y `R2_BUCKET` (bucket privado de Cloudflare R2; si falta alguna, la aplicación no arranca e indica cuál), o montar un disco persistente en `/app/uploads` con `UPLOAD_DIR=/app/uploads`.
