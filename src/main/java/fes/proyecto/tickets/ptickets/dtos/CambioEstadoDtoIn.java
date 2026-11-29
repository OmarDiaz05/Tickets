package fes.proyecto.tickets.ptickets.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * DTO de entrada para solicitud de cambio de estado de un ticket (Apartado 5.5).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Datos para solicitar el cambio de estado de un ticket")
public class CambioEstadoDtoIn {

    @NotBlank(message = "El nuevo estado es obligatorio")
    @Schema(description = "Nuevo estado al que transitará el ticket", example = "En proceso", allowableValues = {
            "Abierto", "Registrado", "En proceso", "En pausa", "Resuelto", "Cerrado"
    })
    private String nuevoEstado;

    @Schema(description = "Motivo del cambio de estado. Obligatorio si el nuevo estado es 'En pausa' o al rechazar solución", example = "Esperando refacción de switch")
    private String motivo;

    @Schema(description = "Causa raíz identificada de la falla. Requerida al pasar a Resuelto", example = "Falla física en puerto del switch troncal")
    private String causaRaiz;

    @Schema(description = "Acciones correctivas realizadas para resolver la falla", example = "Reemplazo de patch cord y migración a puerto secundario")
    private String accionesCorrectivas;

    @Schema(description = "Pruebas posteriores para validar la solución", example = "Ping continuo sin pérdida y verificación de throughput")
    private String pruebasPosteriores;

    @Schema(description = "Lecciones aprendidas documentadas al cerrar el ticket", example = "Incluir verificación periódica de cableado estructurado en rack")
    private String leccionesAprendidas;
}
