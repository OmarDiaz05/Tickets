package fes.proyecto.tickets.ptickets.dtos;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Cantidad de notificaciones: no leídas (conteo) o recién marcadas como leídas (leer-todas). */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class ConteoNotificacionesDto {
    private long cantidad;
    private String mensaje;
}
