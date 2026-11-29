package fes.proyecto.tickets.ptickets.dtos;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * DTO de entrada para la creación de un nuevo ticket de soporte de redes (Fase 5).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Datos para crear un nuevo ticket de falla de redes")
public class TicketDtoIn {

    @NotNull(message = "La categoría de la falla es obligatoria")
    @Schema(description = "ID de la categoría de la falla", example = "1")
    private Integer categoriaId;

    @NotNull(message = "La prioridad de la falla es obligatoria")
    @Schema(description = "ID del nivel de prioridad", example = "2")
    private Integer prioridadId;

    @NotBlank(message = "La descripción de la falla es obligatoria")
    @Schema(description = "Descripción detallada del problema o síntomas detectados", example = "Pérdida de conectividad intermitente con el servidor DNS")
    private String descripcion;

    @Schema(description = "Momento o desde cuándo se presenta la falla", example = "Hoy a las 08:30 hrs")
    private String desdeCuando;

    @Schema(description = "Área, edificio o laboratorio afectado", example = "Laboratorio L4 - Edificio A1")
    private String areaAfectada;

    @Schema(description = "Servicio o aplicación con impacto", example = "Navegación web e intranet académica")
    private String servicioImpactado;

    @Schema(description = "Medio de transmisión utilizado", example = "Cableado Ethernet UTP Cat 6")
    private String medioTransmision;

    @Schema(description = "Identificador único de la solicitud (idempotencia)", example = "guid-ticket-001")
    private String guid;
}
