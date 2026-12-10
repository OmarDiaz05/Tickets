/*
 * Código compartido de las pruebas de rendimiento con K6 contra docker-compose.pruebas.yml (perfil "pruebas").
 *
 * - Cada usuario virtual (VU) inicia sesión una sola vez, con su propio cliente de carga
 *   (carga01..carga50@aragon.unam.mx), y conserva la sesión entre iteraciones (noCookiesReset).
 * - CSRF: el token de la cookie XSRF-TOKEN (cookie jar del VU) se envía en la cabecera X-XSRF-TOKEN.
 * - Cada iteración: listar tickets, ver el detalle de uno propio y crear un ticket con guid único.
 * - Las peticiones llevan la etiqueta "tipo" (login, listar, detalle, crear) para ver sus tiempos por separado.
 */
import http from 'k6/http';
import { check, sleep } from 'k6';

export const BASE_URL = __ENV.BASE_URL || 'http://localhost:8081';
const REPORTES = __ENV.REPORTES_DIR || 'k6/reportes';
const TIPOS = ['login', 'listar', 'detalle', 'crear'];
const TOTAL_USUARIOS_CARGA = 50;

/** Contraseña de los usuarios de carga: variable CARGA_PASSWORD o APP_SEED_CARGA_PASSWORD de .env.pruebas. */
function leerPasswordCarga() {
    if (__ENV.CARGA_PASSWORD) {
        return __ENV.CARGA_PASSWORD;
    }
    try {
        const texto = open('../.env.pruebas');
        const m = texto.match(/^\s*APP_SEED_CARGA_PASSWORD\s*=\s*(.*)$/m);
        if (m && m[1].trim()) {
            return m[1].trim().replace(/^["']|["']$/g, '');
        }
    } catch (e) {
        // sin .env.pruebas: se exige la variable de entorno
    }
    throw new Error('Define CARGA_PASSWORD o APP_SEED_CARGA_PASSWORD en .env.pruebas.');
}

const PASSWORD_CARGA = leerPasswordCarga();

// Umbrales: p95 < 800 ms y menos de 1% de errores, en total y por tipo de petición
const umbrales = {
    http_req_duration: ['p(95)<800'],
    http_req_failed: ['rate<0.01'],
    checks: ['rate>0.99'],
};
TIPOS.forEach(tipo => {
    umbrales[`http_req_duration{tipo:${tipo}}`] = ['p(95)<800'];
    umbrales[`http_req_failed{tipo:${tipo}}`] = ['rate<0.01'];
    umbrales[`http_reqs{tipo:${tipo}}`] = ['count>=0']; // solo para que el resumen muestre el conteo por tipo
});

export const opcionesBase = {
    thresholds: umbrales,
    noCookiesReset: true, // la sesión (JSESSIONID) y el token CSRF se conservan entre iteraciones
    summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)'],
};

// ---------- Estado de cada VU ----------

let sesionIniciada = false;
let ultimoTicketCreado = null;

function emailDelVU() {
    const numero = ((__VU - 1) % TOTAL_USUARIOS_CARGA) + 1;
    return `carga${String(numero).padStart(2, '0')}@aragon.unam.mx`;
}

function tokenCsrf() {
    const cookies = http.cookieJar().cookiesForURL(BASE_URL);
    return (cookies['XSRF-TOKEN'] || [])[0] || '';
}

function guidUnico() {
    if (globalThis.crypto && typeof globalThis.crypto.randomUUID === 'function') {
        return globalThis.crypto.randomUUID();
    }
    const azar = () => Math.floor(Math.random() * 0x100000000).toString(16).padStart(8, '0');
    return `k6-${__VU}-${__ITER}-${Date.now().toString(16)}-${azar()}${azar()}`;
}

function json(respuesta) {
    try {
        return respuesta.json();
    } catch (e) {
        return null;
    }
}

// ---------- Peticiones ----------

function iniciarSesion() {
    // GET /login entrega la cookie XSRF-TOKEN; el POST la envía en la cabecera
    const pagina = http.get(`${BASE_URL}/login`, { tags: { tipo: 'login', name: 'GET /login' } });
    check(pagina, { 'login: la página entrega el token CSRF': () => tokenCsrf() !== '' });

    const respuesta = http.post(`${BASE_URL}/login`,
        { username: emailDelVU(), password: PASSWORD_CARGA },
        { headers: { 'X-XSRF-TOKEN': tokenCsrf() }, tags: { tipo: 'login', name: 'POST /login' } });
    sesionIniciada = check(respuesta, {
        'login: 200': r => r.status === 200,
        'login: sesión iniciada': r => (json(r) || {}).mensaje === 'Inicio de sesión exitoso',
    });
}

function listarTickets() {
    const respuesta = http.get(`${BASE_URL}/api/v1/tickets?page=0&size=10`,
        { tags: { tipo: 'listar', name: 'GET /api/v1/tickets' } });
    const cuerpo = json(respuesta);
    check(respuesta, {
        'listar: 200': r => r.status === 200,
        'listar: página con contenido': () => cuerpo !== null && Array.isArray(cuerpo.contenido),
    });
    return cuerpo && Array.isArray(cuerpo.contenido) ? cuerpo.contenido : [];
}

function verDetalle(ticketId) {
    const respuesta = http.get(`${BASE_URL}/api/v1/tickets/${ticketId}`,
        { tags: { tipo: 'detalle', name: 'GET /api/v1/tickets/{id}' } });
    const cuerpo = json(respuesta);
    check(respuesta, {
        'detalle: 200': r => r.status === 200,
        'detalle: es el ticket pedido': () => cuerpo !== null && cuerpo.id === ticketId,
        'detalle: es del propio cliente': () => cuerpo !== null && cuerpo.usuarioEmail === emailDelVU(),
    });
}

function crearTicket() {
    const cuerpoTicket = {
        categoriaId: 1,
        prioridadId: 3,
        descripcion: `Prueba de rendimiento K6 (VU ${__VU}, iteración ${__ITER})`,
        desdeCuando: new Date(Date.now() - 3600 * 1000).toISOString().slice(0, 19),
        areaAfectada: 'Laboratorio de carga',
        servicioImpactado: 'Internet',
        medioTransmision: 'Cableado UTP Cat 6',
        guid: guidUnico(),
    };
    const respuesta = http.post(`${BASE_URL}/api/v1/tickets`, JSON.stringify(cuerpoTicket), {
        headers: { 'Content-Type': 'application/json', 'X-XSRF-TOKEN': tokenCsrf() },
        tags: { tipo: 'crear', name: 'POST /api/v1/tickets' },
    });
    const cuerpo = json(respuesta);
    check(respuesta, {
        'crear: 201': r => r.status === 201,
        'crear: folio asignado': () => cuerpo !== null && /^Ticket FESA-\d{4}-[0-9A-Z]+ creado$/.test(cuerpo.mensaje || ''),
    });
    if (respuesta.status === 201 && cuerpo) {
        ultimoTicketCreado = cuerpo.id;
    }
}

/** Una iteración de un cliente: listar, ver uno propio y crear otro. */
export function iteracion() {
    if (!sesionIniciada) {
        iniciarSesion();
        if (!sesionIniciada) {
            sleep(1);
            return;
        }
    }

    const propios = listarTickets();
    const elegido = propios.length > 0
        ? propios[Math.floor(Math.random() * propios.length)].id
        : ultimoTicketCreado;
    if (elegido !== null) {
        verDetalle(elegido);
    }
    crearTicket();

    sleep(1); // tiempo de lectura entre acciones
}

// ---------- Resumen en texto ----------

function ms(valor) {
    return valor === undefined ? '-' : `${valor.toFixed(1)} ms`;
}

function pct(valor) {
    return valor === undefined ? '-' : `${(valor * 100).toFixed(2)} %`;
}

function umbralesDe(metrica) {
    if (!metrica || !metrica.thresholds) return '';
    return Object.entries(metrica.thresholds)
        .map(([regla, r]) => `${regla} ${r.ok ? 'OK' : 'NO CUMPLE'}`)
        .join(', ');
}

/** handleSummary: resumen en texto (consola y archivo) y datos completos en JSON en k6/reportes. */
export function resumen(nombre, data) {
    const m = data.metrics;
    const dur = m.http_req_duration.values;
    const reqs = m.http_reqs.values;
    const lineas = [
        `Prueba de rendimiento: ${nombre}`,
        `Objetivo: ${BASE_URL}`,
        `Fecha: ${new Date().toISOString()}`,
        `Duración: ${(data.state.testRunDurationMs / 1000).toFixed(1)} s | VUs máximos: ${m.vus_max ? m.vus_max.values.max : '-'} | Iteraciones: ${m.iterations ? m.iterations.values.count : 0}`,
        '',
        `Peticiones: ${reqs.count} (${reqs.rate.toFixed(2)} por segundo)`,
        `Tiempo de respuesta: promedio ${ms(dur.avg)} | mediana ${ms(dur.med)} | p90 ${ms(dur['p(90)'])} | p95 ${ms(dur['p(95)'])} | p99 ${ms(dur['p(99)'])} | máx ${ms(dur.max)}`,
        `Errores (http_req_failed): ${pct(m.http_req_failed.values.rate)}`,
        `Checks correctos: ${pct(m.checks ? m.checks.values.rate : undefined)}`,
        '',
        'Por tipo de petición:',
        '  tipo      peticiones   promedio     p95          máx          errores',
    ];
    TIPOS.forEach(tipo => {
        const d = (m[`http_req_duration{tipo:${tipo}}`] || {}).values || {};
        const c = (m[`http_reqs{tipo:${tipo}}`] || {}).values || {};
        const f = (m[`http_req_failed{tipo:${tipo}}`] || {}).values || {};
        lineas.push(`  ${tipo.padEnd(9)} ${String(c.count || 0).padStart(10)}   ${ms(d.avg).padEnd(12)} ${ms(d['p(95)']).padEnd(12)} ${ms(d.max).padEnd(12)} ${pct(f.rate)}`);
    });
    lineas.push('', 'Umbrales:');
    Object.entries(m)
        .filter(([nombreMetrica, metrica]) => metrica.thresholds && !nombreMetrica.startsWith('http_reqs{'))
        .forEach(([nombreMetrica, metrica]) => lineas.push(`  ${nombreMetrica}: ${umbralesDe(metrica)}`));
    const fallidos = Object.values(m).filter(metrica => metrica.thresholds
        && Object.values(metrica.thresholds).some(r => !r.ok)).length;
    lineas.push('', fallidos === 0 ? 'Resultado: todos los umbrales se cumplen.' : `Resultado: ${fallidos} métricas no cumplen sus umbrales.`, '');

    const texto = lineas.join('\n');
    return {
        stdout: texto + '\n',
        [`${REPORTES}/${nombre}-resumen.txt`]: texto,
        [`${REPORTES}/${nombre}-resumen.json`]: JSON.stringify(data, null, 2),
    };
}
