package fes.proyecto.tickets.ptickets.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Apartado 5.11 — DTO para que el cliente rechace la solución (Resuelto -> En proceso con motivo obligatorio).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Datos para que el cliente rechace la solución y regrese el ticket a En proceso")
public class RechazarSolucionDtoIn {

    @NotBlank(message = "El motivo del rechazo de la solución es obligatorio")
    @Schema(description = "Justificación obligatoria de por qué la falla persiste",
            example = "Persiste intermitencia en el switch del laboratorio al enviar paquetes ICMP de más de 1500 bytes.")
    private String motivo;
}
