/*
 * Corre la colección "Pruebas completas" con Newman contra la app en Docker (perfil "pruebas")
 * y deja el reporte HTML en postman/reportes.
 *
 * Las contraseñas y el código de verificación se toman de ../.env.pruebas (lo que usa Docker) y,
 * si ese archivo no existe o le falta un valor, del environment pruebas.postman_environment.json.
 * El reporte HTML no muestra los cuerpos de las peticiones que llevan contraseñas o códigos.
 *
 * Uso (desde la carpeta postman):  npm install   y luego   npm test
 */
'use strict';

const fs = require('fs');
const path = require('path');
const newman = require('newman');

const RAIZ = path.resolve(__dirname, '..');
const COLECCION = path.join(__dirname, 'Pruebas_Completas.postman_collection.json');
const ENTORNO = path.join(__dirname, 'pruebas.postman_environment.json');
const ARCHIVO_GRANDE = path.join(__dirname, 'archivos', 'excede-5mb.jpg');
const REPORTES = path.join(__dirname, 'reportes');

function leerEnvPruebas() {
    const ruta = path.join(RAIZ, '.env.pruebas');
    if (!fs.existsSync(ruta)) {
        console.warn('No existe .env.pruebas: se usan los valores del environment de Postman.');
        return {};
    }
    const valores = {};
    for (const linea of fs.readFileSync(ruta, 'utf8').split(/\r?\n/)) {
        const m = linea.match(/^\s*([A-Z0-9_]+)\s*=\s*(.*)\s*$/);
        if (m) valores[m[1]] = m[2].replace(/^["']|["']$/g, '');
    }
    return valores;
}

/** Un valor vacío o un marcador como <definir> no cuenta como valor. */
function tieneValor(valor) {
    return typeof valor === 'string' && valor.trim() !== '' && !/^<.*>$/.test(valor.trim());
}

function leerEnvironmentPostman() {
    const entorno = JSON.parse(fs.readFileSync(ENTORNO, 'utf8'));
    return Object.fromEntries(entorno.values.filter(v => v.enabled !== false).map(v => [v.key, v.value]));
}

/** Valor de .env.pruebas; si falta, el del environment de Postman; si tampoco está, error claro. */
function resolver(envPruebas, environment, variableEnv, clavePostman) {
    const deEnv = envPruebas[variableEnv];
    const dePostman = environment[clavePostman];
    if (tieneValor(deEnv)) {
        if (tieneValor(dePostman) && dePostman !== deEnv) {
            console.warn(`${clavePostman}: el environment de Postman no coincide con ${variableEnv} de .env.pruebas; se usa .env.pruebas.`);
        }
        return deEnv;
    }
    if (tieneValor(dePostman)) {
        return dePostman;
    }
    throw new Error(`Falta ${variableEnv} en .env.pruebas y ${clavePostman} en pruebas.postman_environment.json.`);
}

const CREDENCIALES = [
    ['APP_SEED_CLIENTE_PASSWORD', 'passwordCliente'],
    ['APP_SEED_CLIENTE2_PASSWORD', 'passwordCliente2'],
    ['APP_SEED_ADMIN_PASSWORD', 'passwordAdmin'],
    ['APP_SEED_ADMIN2_PASSWORD', 'passwordAdmin2'],
    ['APP_CODIGO_VERIFICACION_PRUEBAS', 'codigoVerificacion']
];

/** Imagen de 5 MB + 1 KB para probar el límite de tamaño (se genera aquí para no subirla al repositorio). */
function prepararArchivoGrande() {
    const tamano = 5 * 1024 * 1024 + 1024;
    if (fs.existsSync(ARCHIVO_GRANDE) && fs.statSync(ARCHIVO_GRANDE).size === tamano) return;
    const contenido = Buffer.alloc(tamano, 0x41);
    contenido.writeUInt16BE(0xffd8, 0); // encabezado JPEG
    fs.writeFileSync(ARCHIVO_GRANDE, contenido);
}

async function esperarApp(baseUrl, segundos) {
    const limite = Date.now() + segundos * 1000;
    while (Date.now() < limite) {
        try {
            const resp = await fetch(`${baseUrl}/login`);
            if (resp.ok) return;
        } catch (e) {
            // la app todavía no responde
        }
        await new Promise(r => setTimeout(r, 2000));
    }
    throw new Error(`La app no respondió en ${baseUrl} después de ${segundos} s. ¿Está arriba docker-compose.pruebas.yml?`);
}

/** Nombres de las peticiones cuyo cuerpo lleva contraseñas o códigos: el reporte no lo muestra. */
function peticionesConSecretos(coleccion) {
    const nombres = [];
    const recorrer = items => items.forEach(item => {
        if (item.item) return recorrer(item.item);
        const cuerpo = JSON.stringify(item.request.body || {});
        if (/assword|codigo/i.test(cuerpo)) nombres.push(item.name);
    });
    recorrer(coleccion.item);
    return [...new Set(nombres)];
}

async function main() {
    const env = leerEnvPruebas();
    const environment = leerEnvironmentPostman();
    const baseUrl = process.env.BASE_URL
        || (env.APP_PORT ? `http://localhost:${env.APP_PORT}` : null)
        || environment.baseUrl
        || 'http://localhost:8081';
    const envVar = [{ key: 'baseUrl', value: baseUrl }].concat(
        CREDENCIALES.map(([variableEnv, clavePostman]) => ({
            key: clavePostman,
            value: resolver(env, environment, variableEnv, clavePostman)
        })));

    prepararArchivoGrande();
    fs.mkdirSync(REPORTES, { recursive: true });
    console.log(`Esperando a la app en ${baseUrl} ...`);
    await esperarApp(baseUrl, 240);

    const coleccion = JSON.parse(fs.readFileSync(COLECCION, 'utf8'));
    const marca = new Date().toISOString().replace(/[:.]/g, '-').slice(0, 19);
    const reporte = path.join(REPORTES, `reporte-pruebas-${marca}.html`);

    const resumen = await new Promise((resolve, reject) => newman.run({
        collection: coleccion,
        environment: ENTORNO,
        envVar,
        workingDir: __dirname,
        reporters: ['cli', 'htmlextra'],
        reporter: {
            htmlextra: {
                export: reporte,
                title: 'Pruebas completas - Sistema de Tickets FES Aragón',
                browserTitle: 'Pruebas Postman - Tickets',
                hideRequestBody: peticionesConSecretos(coleccion),
                skipHeaders: ['Cookie', 'Set-Cookie', 'X-XSRF-TOKEN'],
                showEnvironmentData: false,
                showGlobalData: false
            }
        }
    }, (err, summary) => (err ? reject(err) : resolve(summary))));

    const stats = resumen.run.stats;
    console.log('\nPeticiones: %d | Aserciones: %d (fallidas: %d)',
        stats.requests.total, stats.assertions.total, stats.assertions.failed);
    console.log('Reporte HTML: %s', path.relative(RAIZ, reporte));
    if (resumen.run.failures.length > 0) {
        process.exitCode = 1;
    }
}

main().catch(err => {
    console.error(err.message);
    process.exitCode = 1;
});
