package fes.proyecto.tickets.ptickets.dtos;

import java.time.LocalDateTime;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class AdjuntoTicketDto {
    private Integer id;
    private Integer ticketId;
    private Integer comentarioId;
    private String nombre;
    private String tipo;
    private long tamano;
    private String tamanoFormateado;
    private boolean esImagen;
    private String subidoPor;
    private LocalDateTime fecha;
    private String urlDescarga;
    private String urlVistaPrevia;
}