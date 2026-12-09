package fes.proyecto.tickets.ptickets.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Datos de entrada para registrar la encuesta de satisfacción de un ticket cerrado (Punto 6.13).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Calificación de satisfacción del cliente para un ticket cerrado")
public class EncuestaTicketDtoIn {

    @NotNull(message = "La calificación en estrellas es obligatoria")
    @Min(value = 1, message = "La calificación mínima es 1 estrella")
    @Max(value = 5, message = "La calificación máxima es 5 estrellas")
    @Schema(description = "Calificación de 1 a 5 estrellas", example = "5")
    private Integer estrellas;

    @Size(max = 1000, message = "El comentario no debe exceder 1000 caracteres")
    @Schema(description = "Comentario opcional sobre la atención recibida", example = "Excelente tiempo de respuesta y solución definitiva.")
    private String comentario;
}
