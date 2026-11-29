package fes.proyecto.tickets.ptickets.controllers;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fes.proyecto.tickets.ptickets.businessLayer.TicketBusinessLayer;
import fes.proyecto.tickets.ptickets.dtos.AceptarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.CambioEstadoDtoIn;
import fes.proyecto.tickets.ptickets.dtos.ErrorDto;
import fes.proyecto.tickets.ptickets.dtos.HistorialEstadoDto;
import fes.proyecto.tickets.ptickets.dtos.RechazarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDtoIn;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

/**
 * Controlador REST para el ciclo de vida y gestión de tickets (Apartados 5.4 al 5.11).
 */
@RestController
@RequestMapping("/api/v1")
@Tag(name = "Tickets", description = "Operaciones del ciclo de vida y gestión de tickets de redes")
public class TicketController {

    private final TicketBusinessLayer ticketBusinessLayer;

    public TicketController(TicketBusinessLayer ticketBusinessLayer) {
        this.ticketBusinessLayer = ticketBusinessLayer;
    }

    @Operation(summary = "Crear nuevo ticket", description = "Registra una nueva falla de red. Se asigna folio único correlativo y administrador disponible.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Ticket creado exitosamente"),
        @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PostMapping("/tickets")
    public ResponseEntity<TicketDto> crear(@Valid @RequestBody TicketDtoIn dtoIn) {
        TicketDto creado = ticketBusinessLayer.crear(dtoIn);
        return ResponseEntity.status(HttpStatus.CREATED).body(creado);
    }

    @Operation(summary = "Obtener ticket por id", description = "Devuelve los datos del ticket y las transiciones de estado permitidas.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Ticket encontrado"),
        @ApiResponse(responseCode = "403", description = "Acceso denegado: el usuario no tiene permiso para consultar tickets de otros usuarios",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Ticket no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/tickets/{id}")
    public ResponseEntity<TicketDto> obtenerPorId(
            @Parameter(description = "Id del ticket", example = "1") @PathVariable("id") int id) {
        return ResponseEntity.ok(ticketBusinessLayer.obtenerPorId(id));
    }

    @Operation(summary = "Listar todos los tickets", description = "Devuelve todos los tickets activos registrados en el sistema (vista administrador).")
    @ApiResponse(responseCode = "200", description = "Lista de tickets")
    @GetMapping("/tickets")
    public ResponseEntity<List<TicketDto>> obtenerTodos() {
        return ResponseEntity.ok(ticketBusinessLayer.obtenerTodos());
    }

    @Operation(summary = "Listar mis tickets", description = "Devuelve los tickets reportados por el usuario autenticado (vista cliente).")
    @ApiResponse(responseCode = "200", description = "Lista de tickets del usuario")
    @GetMapping("/tickets/mis-tickets")
    public ResponseEntity<List<TicketDto>> obtenerMisTickets() {
        return ResponseEntity.ok(ticketBusinessLayer.obtenerMisTickets());
    }

    @Operation(
        summary = "Apartado 5.5 — Cambiar estado del ticket",
        description = "Cambia el estado del ticket según la tabla de transiciones permitidas. Exige motivo obligatorio al pasar a 'En pausa'. Rechaza saltos inválidos y valida permisos por rol."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Estado cambiado exitosamente"),
        @ApiResponse(responseCode = "400", description = "Solicitud inválida o estado no reconocido",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Permiso denegado para la transición o rol no autorizado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Ticket o estado no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "409", description = "Salto de estado rechazado o motivo ausente al pausar",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PatchMapping("/tickets/{id}/estado")
    public ResponseEntity<TicketDto> cambiarEstado(
            @Parameter(description = "Id del ticket", example = "1") @PathVariable("id") int id,
            @Valid @RequestBody CambioEstadoDtoIn dtoIn) {
        TicketDto actualizado = ticketBusinessLayer.cambiarEstado(id, dtoIn);
        return ResponseEntity.ok(actualizado);
    }

    @Operation(
        summary = "Apartado 5.6 — Consultar historial de estados del ticket",
        description = "Devuelve el registro cronológico de todas las transiciones de estado del ticket, incluyendo estado anterior, estado nuevo, fecha y hora, usuario responsable y motivo."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Historial obtenido exitosamente"),
        @ApiResponse(responseCode = "403", description = "No autorizado para consultar el historial de este ticket",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Ticket no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/tickets/{id}/historial")
    public ResponseEntity<List<HistorialEstadoDto>> obtenerHistorial(
            @Parameter(description = "Id del ticket", example = "1") @PathVariable("id") int id) {
        return ResponseEntity.ok(ticketBusinessLayer.obtenerHistorialPorTicketId(id));
    }

    @Operation(
        summary = "Apartado 5.11 — Aceptar solución del ticket (Cliente)",
        description = "Permite al cliente titular confirmar la solución recibida, pasando el ticket de 'Resuelto' a 'Cerrado', registrando lecciones aprendidas y habilitando la encuesta de satisfacción para la siguiente fase."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Solución aceptada y ticket cerrado exitosamente"),
        @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Acceso denegado: solo el cliente titular puede aceptar la solución",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Ticket no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "409", description = "El ticket no está en estado Resuelto o faltan lecciones aprendidas",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PostMapping("/tickets/{id}/aceptar-solucion")
    public ResponseEntity<TicketDto> aceptarSolucion(
            @Parameter(description = "Id del ticket", example = "1") @PathVariable("id") int id,
            @Valid @RequestBody AceptarSolucionDtoIn dtoIn) {
        TicketDto cerrado = ticketBusinessLayer.aceptarSolucion(id, dtoIn);
        return ResponseEntity.ok(cerrado);
    }

    @Operation(
        summary = "Apartado 5.11 — Rechazar solución del ticket (Cliente)",
        description = "Permite al cliente titular rechazar la solución de una falla no resuelta, regresando el ticket de 'Resuelto' a 'En proceso' con un motivo obligatorio."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Solución rechazada y ticket regresado a 'En proceso'"),
        @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Acceso denegado: solo el cliente titular puede rechazar la solución",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Ticket no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "409", description = "El ticket no está en estado Resuelto o falta el motivo obligatorio",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PostMapping("/tickets/{id}/rechazar-solucion")
    public ResponseEntity<TicketDto> rechazarSolucion(
            @Parameter(description = "Id del ticket", example = "1") @PathVariable("id") int id,
            @Valid @RequestBody RechazarSolucionDtoIn dtoIn) {
        TicketDto reabierto = ticketBusinessLayer.rechazarSolucion(id, dtoIn);
        return ResponseEntity.ok(reabierto);
    }
}
