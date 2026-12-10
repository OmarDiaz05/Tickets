// Prueba de carga: 20 usuarios durante 2 minutos, con subida y bajada de 30 s
import { opcionesBase, iteracion, resumen } from './comun.js';

export const options = {
    ...opcionesBase,
    stages: [
        { duration: '30s', target: 20 },
        { duration: '2m', target: 20 },
        { duration: '30s', target: 0 },
    ],
};

export default function () {
    iteracion();
}

export function handleSummary(data) {
    return resumen('carga', data);
}
