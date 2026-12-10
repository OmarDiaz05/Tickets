// Prueba de humo: 1 usuario durante 1 minuto (comprueba que el flujo funciona antes de cargar)
import { opcionesBase, iteracion, resumen } from './comun.js';

export const options = {
    ...opcionesBase,
    vus: 1,
    duration: '1m',
};

export default function () {
    iteracion();
}

export function handleSummary(data) {
    return resumen('humo', data);
}
