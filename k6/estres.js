// Prueba de estrés: sube por etapas de 10 a 25 y a 50 usuarios (uno por cada cliente de carga)
import { opcionesBase, iteracion, resumen } from './comun.js';

export const options = {
    ...opcionesBase,
    stages: [
        { duration: '30s', target: 10 },
        { duration: '1m', target: 10 },
        { duration: '30s', target: 25 },
        { duration: '1m', target: 25 },
        { duration: '30s', target: 50 },
        { duration: '1m', target: 50 },
        { duration: '30s', target: 0 },
    ],
};

export default function () {
    iteracion();
}

export function handleSummary(data) {
    return resumen('estres', data);
}
