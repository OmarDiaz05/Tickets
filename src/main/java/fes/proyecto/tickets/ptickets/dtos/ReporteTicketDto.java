package fes.proyecto.tickets.ptickets.dtos;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Reporte técnico consolidado de un ticket (equivalente al formato FESA-2026-001, Punto 7.4).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class ReporteTicketDto {

    private TicketDto ticket;
    private List<HistorialEstadoDto> bitacora;
    private List<ComentarioTicketDto> comentarios;
    private List<AdjuntoTicketDto> adjuntos;
    private EncuestaTicketDto encuesta;
}
