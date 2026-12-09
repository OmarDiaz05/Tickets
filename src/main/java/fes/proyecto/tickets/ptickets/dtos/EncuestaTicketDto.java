package fes.proyecto.tickets.ptickets.dtos;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Representación de salida de la encuesta de satisfacción de un ticket (Punto 6.13).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class EncuestaTicketDto {

    private int id;
    private int ticketId;
    private String ticketFolio;
    private String categoriaNombre;
    private String administradorAsignadoNombre;
    private int estrellas;
    private String comentario;
    private LocalDateTime fecha;
}
