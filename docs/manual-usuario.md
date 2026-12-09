# Manual de Usuario — Sistema de Tickets de Fallas de Redes

Guía práctica para operar la aplicación web desde el navegador (`http://localhost:8081`).

---

## 1. Registro e inicio de sesión

### Registro como Cliente
1. En la pantalla `/login`, haz clic en **Crear cuenta como Cliente**.
2. Completa tu nombre completo, correo electrónico, teléfono (opcional) y contraseña (mínimo 6 caracteres).
3. Al enviar el formulario, el sistema crea tu cuenta, genera un código de verificación de 6 dígitos y te redirige automáticamente a la pantalla de verificación de correo.

### Registro como Administrador
1. En `/login`, haz clic en **Registrarse como Administrador**.
2. Ingresa un **número de empleado autorizado de 9 dígitos** (cada clave solo puede usarse una vez), junto con tus datos y contraseña.
3. Si el número es inválido, inactivo o ya fue utilizado, el sistema muestra un mensaje claro rechazando el registro.

### Inicio de sesión
1. En `/login`, ingresa tu correo electrónico y contraseña y presiona **Entrar**.
2. La redirección es automática según tu rol:
   - **Cliente:** accede a **Mis Tickets** (`/tickets/mis-tickets`).
   - **Administrador:** accede al **Panel Administrador** (`/tickets/admin`).
3. Para cerrar sesión de forma segura, haz clic en **Salir** en la esquina superior derecha.

---

## 2. Verificación de correo electrónico

- Un cliente puede iniciar sesión antes de verificar su correo, pero **no podrá crear tickets** hasta completar la verificación.
- En `/verificar-correo`, ingresa el correo registrado y el **código de 6 dígitos** recibido (si el envío SMTP no está habilitado en desarrollo, el código aparece impreso en la consola del servidor).
- El código tiene una vigencia de **10 minutos** y un máximo de **5 intentos fallidos** (al superarlos, la cuenta espera 5 minutos antes de pedir otro código).
- Si necesitas un nuevo código, presiona **Reenviar código de verificación** (existe una espera mínima de 60 segundos entre envíos).

---

## 3. Creación y consulta de tickets (Cliente)

### Crear un nuevo ticket
1. Desde la barra de navegación o el botón **Reportar Nueva Falla** (`/tickets/crear`), selecciona:
   - **Categoría de la falla** (`Conectividad`, `Enrutamiento`, `Servicio web`, `DNS`, `Red inalámbrica`).
   - **Nivel de prioridad** (`Baja`, `Media`, `Alta`, `Crítica`).
   - **Descripción detallada del problema**.
   - **¿Desde cuándo ocurre?** (no se permiten fechas futuras).
   - **Área afectada**, **Servicio impactado** y **Medio de transmisión** (opcional).
2. Al presionar **Enviar y Abrir Ticket**, el sistema asigna automáticamente el folio `FESA-AAAA-NNN`, establece el estado inicial **Abierto**, asigna un administrador activo al azar y abre la pantalla de detalle.

### Consultar tus tickets
- En **Mis Tickets** (`/tickets/mis-tickets`) puedes buscar por texto, filtrar por estado sin recargar la página y presionar **Actualizar** para consultar los cambios más recientes.
- Haz clic en el folio o en **Ver Detalle** para abrir el seguimiento de cualquier reporte.

---

## 4. Seguimiento, hilo de comentarios y avisos en pantalla

Dentro del detalle de un ticket (`/tickets/{id}`):
- En la parte superior aparece la **barra de progreso (stepper)** que indica las 6 etapas del ciclo de vida.
- En la tarjeta **Hilo de Seguimiento** puedes escribir mensajes y adjuntar opcionalmente capturas (por ejemplo `ping`, `ipconfig` o logs).
- El chat se sincroniza automáticamente cada 5 segundos sin recargar la página.
- Cuando llega un comentario nuevo o cambia el estado del ticket, aparece un **aviso emergente (toast)** en la esquina inferior derecha.

---

## 5. Subida y vista previa de evidencias adjuntas

En la tarjeta **Evidencias y Archivos Adjuntos** (disponible mientras el ticket no esté `Cerrado`):
1. Selecciona un archivo permitido: imágenes (`JPG`, `PNG`, `GIF`, `WEBP`), documentos `PDF` o archivos de configuración (`.txt`, `.cfg`, `.conf`, `.log`) de hasta **5 MB**.
2. Antes de subirlo, el sistema muestra una **vista previa local** (miniatura si es imagen, o icono con tamaño si es PDF/texto) y permite cancelar la selección.
3. Presiona **Subir Evidencia**: el archivo se guarda en el servidor y la galería se actualiza al instante sin recargar.
4. Haz clic sobre cualquier miniatura para ampliarla en el visor modal, o usa los enlaces **Ver** y **Descargar**.

---

## 6. Cambio de estados y cierre del ticket

### Acciones del Administrador
En la columna derecha **Acciones de Ciclo de Vida**, el sistema muestra únicamente las transiciones válidas para el estado actual:
- `Abierto → Registrado`
- `Registrado → En proceso`
- `En proceso → En pausa` *(exige escribir un **motivo obligatorio** en el cuadro emergente)* y `En pausa → En proceso`
- `En proceso → Resuelto` *(exige documentar **Causa Raíz**, **Acciones Correctivas** y **Pruebas Posteriores**)*

### Acciones del Cliente cuando el ticket está en `Resuelto`
- **Aceptar Solución y Cerrar Ticket:** solicita registrar las **Lecciones Aprendidas / Comentarios de Cierre**, cambia el ticket a estado definitivo **Cerrado** y habilita la encuesta de satisfacción.
- **Rechazar Solución:** exige indicar el **motivo del rechazo** y regresa el ticket a estado **En proceso** para continuar la atención técnica.

---

## 7. Encuesta de satisfacción

- Una vez que el ticket pasa a estado **Cerrado**, aparece la tarjeta **Encuesta de Satisfacción** en el detalle del ticket (y también en la pantalla dedicada `/tickets/{id}/encuesta`).
- El cliente titular selecciona entre **1 y 5 estrellas**, añade un comentario opcional y presiona **Enviar Calificación**.
- Cada ticket cerrado admite **una única calificación**; una vez enviada, la pantalla muestra únicamente el resultado registrado.

---

## 8. Panel de administración (`/tickets/admin`)

Exclusivo para usuarios con rol `ADMIN`:
- **Tarjetas superiores:** total de tickets, tickets en proceso, en pausa y promedio global de satisfacción.
- **Gráficas interactivas (Chart.js):**
  - *Tickets por Estado*: conteo real en los 6 estados del ciclo de vida.
  - *Promedio de Encuestas*: alterna sin recargar entre **Por categoría** y **Por administrador**.
- **Filtros sin recargar página:** combina búsqueda rápida, estado, prioridad, categoría, administrador asignado (incluyendo *Solo asignados a mí* y *Sin asignar*) y rango de fechas (*Desde* / *Hasta*), con paginación y botón **Actualizar datos**.

---

## 9. Generación de reportes técnicos

1. Desde el detalle de cualquier ticket (`/tickets/{id}`), haz clic en **Ver Reporte** (`/tickets/{id}/reporte`).
2. Se despliega el **Reporte Técnico de Falla de Red** consolidado (equivalente al formato `FESA-2026-001`) con folio, fechas, impacto, descripción inicial, bitácora completa por etapa, causa raíz, acciones correctivas, pruebas posteriores, tiempos de interrupción y atención, lecciones aprendidas, observaciones, evidencias y calificación final.
3. Haz clic en **Imprimir / Guardar PDF** para exportarlo con formato limpio de impresión (sin barra de navegación ni botones).
