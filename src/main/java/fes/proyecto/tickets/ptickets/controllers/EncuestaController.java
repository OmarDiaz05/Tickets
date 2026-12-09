package fes.proyecto.tickets.ptickets.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fes.proyecto.tickets.ptickets.businessLayer.EncuestaBusinessLayer;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDto;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.ErrorDto;
import fes.proyecto.tickets.ptickets.dtos.PromedioEncuestaDto;
import fes.proyecto.tickets.ptickets.dtos.ResumenEncuestasDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "Encuestas", description = "Encuesta de satisfacción al cerrar el ticket y consulta de promedios de calidad")
public class EncuestaController {

    private final EncuestaBusinessLayer encuestaBusinessLayer;

    public EncuestaController(EncuestaBusinessLayer encuestaBusinessLayer) {
        this.encuestaBusinessLayer = encuestaBusinessLayer;
    }

    @Operation(
            summary = "Registrar encuesta de satisfacción (Punto 6.13)",
            description = "Permite al cliente titular calificar un ticket cerrado de 1 a 5 estrellas con comentario opcional, una sola vez por ticket.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Encuesta registrada exitosamente"),
        @ApiResponse(responseCode = "400", description = "Calificación fuera de rango o comentario demasiado largo",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Solo el cliente titular puede responder la encuesta",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Ticket no encontrado",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "409", description = "El ticket no está cerrado o ya tiene encuesta registrada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PostMapping("/tickets/{ticketId}/encuesta")
    public ResponseEntity<EncuestaTicketDto> registrarEncuesta(
            @Parameter(description = "Id del ticket cerrado", example = "1") @PathVariable("ticketId") int ticketId,
            @Valid @RequestBody EncuestaTicketDtoIn dtoIn) {
        EncuestaTicketDto creada = encuestaBusinessLayer.registrarEncuesta(ticketId, dtoIn);
        return ResponseEntity.status(HttpStatus.CREATED).body(creada);
    }

    @Operation(
            summary = "Consultar encuesta de un ticket (Punto 6.13)",
            description = "Devuelve la calificación registrada para el ticket. Accesible para el cliente titular y administradores.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Encuesta encontrada"),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Sin permiso para ver la encuesta de este ticket",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Ticket o encuesta no encontrada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/tickets/{ticketId}/encuesta")
    public ResponseEntity<EncuestaTicketDto> obtenerPorTicket(
            @Parameter(description = "Id del ticket", example = "1") @PathVariable("ticketId") int ticketId) {
        return ResponseEntity.ok(encuestaBusinessLayer.obtenerPorTicketId(ticketId));
    }

    @Operation(
            summary = "Promedios de satisfacción por categoría (Punto 6.14)",
            description = "Solo para administradores. Devuelve el promedio de estrellas y total de encuestas agrupado por categoría de falla.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Promedios por categoría obtenidos exitosamente"),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Acceso restringido a administradores",
                content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/encuestas/promedios/categorias")
    public ResponseEntity<List<PromedioEncuestaDto>> obtenerPromediosPorCategoria() {
        return ResponseEntity.ok(encuestaBusinessLayer.obtenerPromediosPorCategoria());
    }

    @Operation(
            summary = "Promedios de satisfacción por administrador (Punto 6.14)",
            description = "Solo para administradores. Devuelve el promedio de estrellas y total de encuestas agrupado por administrador asignado.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Promedios por administrador obtenidos exitosamente"),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Acceso restringido a administradores",
                content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/encuestas/promedios/administradores")
    public ResponseEntity<List<PromedioEncuestaDto>> obtenerPromediosPorAdministrador() {
        return ResponseEntity.ok(encuestaBusinessLayer.obtenerPromediosPorAdministrador());
    }

    @Operation(
            summary = "Resumen general de encuestas de satisfacción (Punto 6.14)",
            description = "Solo para administradores. Devuelve promedio general, total de encuestas, promedios por categoría y por administrador.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Resumen de calidad obtenido exitosamente"),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Acceso restringido a administradores",
                content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/encuestas/resumen")
    public ResponseEntity<ResumenEncuestasDto> obtenerResumen() {
        return ResponseEntity.ok(encuestaBusinessLayer.obtenerResumenPromedios());
    }
}
