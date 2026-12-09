package fes.proyecto.tickets.ptickets.controllers;

import java.util.List;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.lang.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import fes.proyecto.tickets.ptickets.businessLayer.AdjuntoBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.ComentarioBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.EncuestaBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.TicketBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.TicketBusinessLayer.ResultadoRegistro;
import fes.proyecto.tickets.ptickets.dtos.AceptarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.AdjuntoTicketDto;
import fes.proyecto.tickets.ptickets.dtos.CambioEstadoDtoIn;
import fes.proyecto.tickets.ptickets.dtos.ComentarioTicketDto;
import fes.proyecto.tickets.ptickets.dtos.ConteoEstadoDto;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDto;
import fes.proyecto.tickets.ptickets.dtos.ErrorDto;
import fes.proyecto.tickets.ptickets.dtos.HistorialEstadoDto;
import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.dtos.PaginaDto;
import fes.proyecto.tickets.ptickets.dtos.RechazarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.ReporteTicketDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketFiltroDto;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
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
@Tag(name = "Tickets", description = "Operaciones del ciclo de vida y gestión de tickets de redes")
public class TicketController {

    private final TicketBusinessLayer ticketBusinessLayer;
    private final ComentarioBusinessLayer comentarioBusinessLayer;
    private final AdjuntoBusinessLayer adjuntoBusinessLayer;
    private final EncuestaBusinessLayer encuestaBusinessLayer;

    @Autowired
    public TicketController(
            TicketBusinessLayer ticketBusinessLayer,
            @Nullable ComentarioBusinessLayer comentarioBusinessLayer,
            @Nullable AdjuntoBusinessLayer adjuntoBusinessLayer,
            @Nullable EncuestaBusinessLayer encuestaBusinessLayer) {
        this.ticketBusinessLayer = ticketBusinessLayer;
        this.comentarioBusinessLayer = comentarioBusinessLayer;
        this.adjuntoBusinessLayer = adjuntoBusinessLayer;
        this.encuestaBusinessLayer = encuestaBusinessLayer;
    }

    public TicketController(TicketBusinessLayer ticketBusinessLayer) {
        this(ticketBusinessLayer, null, null, null);
    }

    @Operation(summary = "Crear ticket",
        description = "Solo para usuarios con rol CLIENTE, sesión iniciada y correo verificado. El cliente se toma de la sesión; "
            + "el folio, el estado inicial (Abierto), la fecha de registro y el administrador asignado "
            + "(uno activo elegido al azar, si existe) los pone el sistema. "
            + "Si el mismo cliente repite el guid, responde 208 con el ticket existente.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Ticket creado",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "208", description = "Ticket registrado previamente con el mismo guid",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "400", description = "Datos inválidos, o categoría o prioridad inexistente",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "El usuario no tiene rol CLIENTE, su correo no está verificado o falta el token CSRF",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "409", description = "El guid ya fue usado en un ticket de otro cliente",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PostMapping("/tickets")
    public ResponseEntity<IdDto> agregar(
            @Valid @RequestBody TicketDtoIn dtoIn,
            @Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado usuario) {
        int usuarioId = usuario != null ? usuario.getId() : 1;
        ResultadoRegistro resultado = ticketBusinessLayer.agregar(dtoIn, usuarioId);
        HttpStatus status = resultado.registroPrevio() ? HttpStatus.ALREADY_REPORTED : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(resultado.idDto());
    }

    @Operation(summary = "Listar tickets",
        description = "Para CLIENTE y ADMIN con sesión iniciada. Un CLIENTE solo ve sus propios tickets "
            + "(se ignoran administradorId y soloMios). Un ADMIN ve todos y puede combinar los filtros. "
            + "Orden: fecha de registro descendente. Un id de filtro inexistente devuelve una lista vacía. "
            + "size máximo 50: un valor mayor se limita a 50.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de tickets"),
        @ApiResponse(responseCode = "400",
            description = "fechaDesde posterior a fechaHasta, page negativo, size menor a 1 o parámetro con formato inválido",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/tickets")
    public ResponseEntity<PaginaDto<TicketDto>> obtenerTodos(
            @ParameterObject TicketFiltroDto filtro,
            @Parameter(description = "Número de página, empieza en 0", example = "0")
            @RequestParam(name = "page", defaultValue = "0") int page,
            @Parameter(description = "Tickets por página (máximo 50)", example = "10")
            @RequestParam(name = "size", defaultValue = "10") int size,
            @Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado usuario) {
        return ResponseEntity.ok(ticketBusinessLayer.obtenerTodos(filtro, page, size, usuario));
    }

    @Operation(summary = "Obtener ticket por id",
        description = "Un CLIENTE solo puede ver sus propios tickets; un ADMIN puede ver cualquiera.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Ticket encontrado"),
        @ApiResponse(responseCode = "400", description = "Id no numérico",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "El ticket pertenece a otro cliente",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Ticket no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/tickets/{id}")
    public ResponseEntity<TicketDto> obtenerPorId(
            @Parameter(description = "Id del ticket", example = "1") @PathVariable("id") int id,
            @Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado usuario) {
        if (usuario != null) {
            return ResponseEntity.ok(ticketBusinessLayer.obtenerPorId(id, usuario));
        }
        return ResponseEntity.ok(ticketBusinessLayer.obtenerPorId(id));
    }

    @Operation(summary = "Listar mis tickets", description = "Devuelve los tickets reportados por el usuario autenticado (vista cliente).")
    @ApiResponse(responseCode = "200", description = "Lista de tickets del usuario")
    @GetMapping("/tickets/mis-tickets")
    public ResponseEntity<List<TicketDto>> obtenerMisTickets() {
        return ResponseEntity.ok(ticketBusinessLayer.obtenerMisTickets());
    }

    @Operation(summary = "Conteo de tickets por estado (Punto 7.2)",
        description = "Solo para administradores. Devuelve la cantidad real de tickets activos agrupados por estado para las gráficas del panel.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Conteo por estado obtenido exitosamente"),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Acceso restringido a administradores",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/tickets/metricas/estados")
    public ResponseEntity<List<ConteoEstadoDto>> obtenerConteoPorEstado() {
        return ResponseEntity.ok(ticketBusinessLayer.obtenerConteoPorEstado());
    }

    @Operation(
        summary = "Cambiar estado del ticket",
        description = "Cambia el estado del ticket según la tabla de transiciones permitidas. Exige motivo obligatorio al pasar a 'En pausa'. Rechaza saltos inválidos y valida permisos por rol."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Estado cambiado exitosamente"),
        @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Acceso denegado: rol sin permiso o cliente actuando sobre ticket ajeno",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Ticket o nuevo estado no encontrado",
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
        summary = "Consultar historial de estados del ticket",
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
        summary = "Obtener reporte técnico consolidado del ticket (Punto 7.4)",
        description = "Genera el reporte técnico completo equivalente al formato FESA-2026-001: datos generales, diagnóstico, tiempos, bitácora por etapa, comentarios, adjuntos y encuesta."
    )
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Reporte técnico generado exitosamente"),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "No autorizado para consultar el reporte de este ticket",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Ticket no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/tickets/{id}/reporte")
    public ResponseEntity<ReporteTicketDto> obtenerReporte(
            @Parameter(description = "Id del ticket", example = "1") @PathVariable("id") int id,
            @Parameter(hidden = true) @AuthenticationPrincipal UsuarioAutenticado usuario) {
        TicketDto ticket = usuario != null
                ? ticketBusinessLayer.obtenerPorId(id, usuario)
                : ticketBusinessLayer.obtenerPorId(id);
        List<HistorialEstadoDto> bitacora = ticketBusinessLayer.obtenerHistorialPorTicketId(id);
        List<ComentarioTicketDto> comentarios = comentarioBusinessLayer != null
                ? comentarioBusinessLayer.listarPorTicket(id)
                : List.of();
        List<AdjuntoTicketDto> adjuntos = adjuntoBusinessLayer != null
                ? adjuntoBusinessLayer.listarPorTicket(id)
                : List.of();
        EncuestaTicketDto encuesta = encuestaBusinessLayer != null
                ? encuestaBusinessLayer.obtenerOpcionalPorTicketId(id).orElse(null)
                : null;
        return ResponseEntity.ok(new ReporteTicketDto(ticket, bitacora, comentarios, adjuntos, encuesta));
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