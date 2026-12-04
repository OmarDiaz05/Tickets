package fes.proyecto.tickets.ptickets.dtos;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * DTO para el registro cronológico de estados en el historial del ticket (Apartado 5.6).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class HistorialEstadoDto {
    private int id;
    private int ticketId;
    private String ticketFolio;
    private String estadoAnterior;
    private String estadoNuevo;
    private LocalDateTime fechaHora;
    private int usuarioId;
    private String usuarioNombre;
    private String motivo;
}
