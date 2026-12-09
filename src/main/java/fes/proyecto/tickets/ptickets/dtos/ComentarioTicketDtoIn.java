package fes.proyecto.tickets.ptickets.dtos;

import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
/**
 * DTO para la entrada de datos de un comentario asociado a un ticket.
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ComentarioTicketDtoIn {

    @NotBlank(message = "El texto del comentario es obligatorio")
    private String texto;
}