package fes.proyecto.tickets.ptickets.dtos;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Notificación de la campana del usuario de la sesión. */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class NotificacionDto {
    private int id;
    private String titulo;
    private String mensaje;
    private Integer ticketId;     // null si la notificación no es de un ticket
    private String ticketFolio;
    private boolean leida;
    private LocalDateTime fecha;
    private String fechaRelativa; // "hace 5 min", calculada en el servidor con su mismo reloj
}
