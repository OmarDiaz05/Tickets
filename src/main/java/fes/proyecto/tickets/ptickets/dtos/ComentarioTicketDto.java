package fes.proyecto.tickets.ptickets.dtos;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
/**
 * DTO para la representación de un comentario asociado a un ticket.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ComentarioTicketDto {
    private Integer id;
    private Integer ticketId;
    private int usuarioId;
    private String usuarioNombre;
    private String usuarioRol;
    private String texto;
    private LocalDateTime fecha;
    private AdjuntoTicketDto adjunto;
}