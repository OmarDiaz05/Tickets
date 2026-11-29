package fes.proyecto.tickets.ptickets.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Apartado 5.11 — DTO para que el cliente acepte la solución (Resuelto -> Cerrado).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Datos para que el cliente acepte la solución y cierre el ticket")
public class AceptarSolucionDtoIn {

    @NotBlank(message = "Las lecciones aprendidas o retroalimentación de cierre son obligatorias")
    @Schema(description = "Lecciones aprendidas documentadas al aceptar y cerrar el ticket",
            example = "Se verificó la conectividad con el servidor y se recomienda mantener monitoreo del puerto troncal.")
    private String leccionesAprendidas;
}
