package fes.proyecto.tickets.ptickets.dtos;

import java.time.LocalDateTime;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Datos que captura el cliente al levantar un ticket.
 * No incluye nombre, correo, estado, folio ni administrador: el cliente se toma
 * de la sesión y el resto lo asigna el sistema.
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "Datos para crear un nuevo ticket de falla de redes")
public class TicketDtoIn {

    @NotNull(message = "La categoría es obligatoria")
    @Schema(description = "ID de la categoría de la falla", example = "1")
    private Integer categoriaId;

    @NotNull(message = "La prioridad es obligatoria")
    @Schema(description = "ID del nivel de prioridad", example = "2")
    private Integer prioridadId;

    @NotBlank(message = "La descripción es obligatoria")
    @Size(max = 2000, message = "La descripción no debe exceder 2000 caracteres")
    @Schema(description = "Descripción detallada del problema o síntomas detectados", example = "Pérdida de conectividad intermitente con el servidor DNS")
    private String descripcion;

    @NotNull(message = "La fecha desde cuándo ocurre la falla es obligatoria")
    @PastOrPresent(message = "La fecha desde cuándo ocurre la falla no puede ser futura")
    @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime desdeCuando;

    @NotBlank(message = "El área afectada es obligatoria")
    @Size(max = 100, message = "El área afectada no debe exceder 100 caracteres")
    @Schema(description = "Área, edificio o laboratorio afectado", example = "Laboratorio L4 - Edificio A1")
    private String areaAfectada;

    @NotBlank(message = "El servicio impactado es obligatorio")
    @Size(max = 100, message = "El servicio impactado no debe exceder 100 caracteres")
    @Schema(description = "Servicio o aplicación con impacto", example = "Navegación web e intranet académica")
    private String servicioImpactado;

    @Size(max = 100, message = "El medio de transmisión no debe exceder 100 caracteres")
    @Schema(description = "Medio de transmisión utilizado (opcional)", example = "Cableado Ethernet UTP Cat 6")
    private String medioTransmision; 

    @NotBlank(message = "El guid es obligatorio")
    @Size(max = 64, message = "El guid no debe exceder 64 caracteres")
    @Schema(description = "Identificador único de la solicitud (idempotencia)", example = "guid-ticket-001")
    private String guid;
}
