/*
 * Campana de notificaciones: contador de no leídas (se actualiza cada 30 s sin recargar),
 * menú con las últimas 10, marcar una al abrirla y marcar todas. Los PATCH envían el token
 * CSRF de la cookie XSRF-TOKEN en la cabecera X-XSRF-TOKEN.
 */
(function () {
    'use strict';

    const API = '/api/v1/notificaciones';
    const INTERVALO_MS = 30000;
    const MAXIMO_MENU = 10;
    const LARGO_MENSAJE = 90;

    const boton = document.getElementById('btnCampanaNotificaciones');
    const contador = document.getElementById('contadorNotificaciones');
    const lista = document.getElementById('listaNotificaciones');
    const botonLeerTodas = document.getElementById('btnLeerTodasNotificaciones');
    if (!boton || !contador || !lista) {
        return;
    }

    function tokenCsrf() {
        const partes = `; ${document.cookie}`.split('; XSRF-TOKEN=');
        return partes.length === 2 ? decodeURIComponent(partes.pop().split(';').shift()) : '';
    }

    async function pedir(url, metodo) {
        const opciones = { method: metodo || 'GET', credentials: 'same-origin', headers: { 'Accept': 'application/json' } };
        if (opciones.method !== 'GET') {
            opciones.headers['X-XSRF-TOKEN'] = tokenCsrf();
        }
        const resp = await fetch(url, opciones);
        if (!resp.ok) {
            throw new Error('HTTP ' + resp.status);
        }
        return resp.json();
    }

    function mostrarContador(cantidad) {
        if (cantidad > 0) {
            contador.textContent = cantidad > 99 ? '99+' : String(cantidad);
            contador.classList.remove('d-none');
            boton.setAttribute('aria-label', `Notificaciones (${cantidad} sin leer)`);
        } else {
            contador.classList.add('d-none');
            boton.setAttribute('aria-label', 'Notificaciones');
        }
    }

    async function actualizarContador() {
        if (document.hidden) {
            return;
        }
        try {
            const datos = await pedir(`${API}/no-leidas/conteo`);
            mostrarContador(datos.cantidad);
        } catch (e) {
            // Sin sesión o sin red: se reintenta en el siguiente ciclo
        }
    }

    function mensajeCorto(texto) {
        if (!texto) return '';
        // Array.from separa por caracteres completos: el recorte nunca parte un emoji
        const caracteres = Array.from(texto);
        return caracteres.length > LARGO_MENSAJE ? caracteres.slice(0, LARGO_MENSAJE - 1).join('') + '…' : texto;
    }

    function aviso(texto) {
        const div = document.createElement('div');
        div.className = 'text-muted small text-center py-3 px-3';
        div.textContent = texto;
        return div;
    }

    function crearElemento(n) {
        const item = document.createElement('button');
        item.type = 'button';
        item.className = 'dropdown-item notificacion-item' + (n.leida ? '' : ' no-leida');

        const encabezado = document.createElement('div');
        encabezado.className = 'd-flex justify-content-between align-items-start gap-2';
        const titulo = document.createElement('span');
        titulo.className = 'fw-semibold small notificacion-titulo';
        titulo.textContent = n.titulo;
        const fecha = document.createElement('span');
        fecha.className = 'text-muted notificacion-fecha flex-shrink-0';
        fecha.textContent = n.fechaRelativa || '';
        encabezado.append(titulo, fecha);

        const mensaje = document.createElement('div');
        mensaje.className = 'small text-muted notificacion-mensaje';
        mensaje.textContent = mensajeCorto(n.mensaje);

        item.append(encabezado, mensaje);
        item.addEventListener('click', () => abrir(n));
        return item;
    }

    async function cargarLista() {
        lista.replaceChildren(aviso('Cargando...'));
        try {
            const pagina = await pedir(`${API}?page=0&size=${MAXIMO_MENU}`);
            const items = pagina.contenido || [];
            lista.replaceChildren(...(items.length ? items.map(crearElemento) : [aviso('No tienes notificaciones.')]));
        } catch (e) {
            lista.replaceChildren(aviso('No se pudieron cargar las notificaciones.'));
        }
    }

    async function abrir(n) {
        try {
            if (!n.leida) {
                await pedir(`${API}/${n.id}/leer`, 'PATCH');
            }
        } catch (e) {
            // Si no se pudo marcar, igual se abre el ticket
        }
        if (n.ticketId) {
            window.location.href = `/tickets/${n.ticketId}`;
        } else {
            await Promise.all([cargarLista(), actualizarContador()]);
        }
    }

    if (botonLeerTodas) {
        botonLeerTodas.addEventListener('click', async () => {
            try {
                await pedir(`${API}/leer-todas`, 'PATCH');
            } finally {
                await Promise.all([cargarLista(), actualizarContador()]);
            }
        });
    }

    boton.addEventListener('show.bs.dropdown', cargarLista);
    document.addEventListener('visibilitychange', actualizarContador);
    actualizarContador();
    setInterval(actualizarContador, INTERVALO_MS);
})();
