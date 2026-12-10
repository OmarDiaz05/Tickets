package fes.proyecto.tickets.ptickets.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import fes.proyecto.tickets.ptickets.businessLayer.NotificacionBusinessLayer;
import fes.proyecto.tickets.ptickets.dtos.ConteoNotificacionesDto;
import fes.proyecto.tickets.ptickets.dtos.ErrorDto;
import fes.proyecto.tickets.ptickets.dtos.NotificacionDto;
import fes.proyecto.tickets.ptickets.dtos.PaginaDto;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;

@RestController
@RequestMapping("/api/v1/notificaciones")
@Tag(name = "Notificaciones", description = "Campana de avisos del usuario de la sesión (asignaciones, cambios de estado, comentarios y soluciones)")
public class NotificacionController {

    private final NotificacionBusinessLayer notificacionBusinessLayer;

    public NotificacionController(NotificacionBusinessLayer notificacionBusinessLayer) {
        this.notificacionBusinessLayer = notificacionBusinessLayer;
    }

    @Operation(
            summary = "Listar mis notificaciones",
            description = "Devuelve las notificaciones del usuario de la sesión, paginadas y de la más reciente a la más antigua. "
                    + "El tamaño máximo de página es 50.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Página de notificaciones"),
        @ApiResponse(responseCode = "400", description = "Parámetros de paginación inválidos",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping
    public ResponseEntity<PaginaDto<NotificacionDto>> listar(
            @Parameter(description = "Número de página (empieza en 0)", example = "0") @RequestParam(name = "page", defaultValue = "0") int page,
            @Parameter(description = "Tamaño de página (máximo 50)", example = "10") @RequestParam(name = "size", defaultValue = "10") int size,
            @AuthenticationPrincipal UsuarioAutenticado sesion) {
        return ResponseEntity.ok(notificacionBusinessLayer.listar(page, size, sesion));
    }

    @Operation(
            summary = "Contar mis notificaciones sin leer",
            description = "Cantidad de notificaciones no leídas del usuario de la sesión (contador de la campana).")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Conteo de no leídas"),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/no-leidas/conteo")
    public ResponseEntity<ConteoNotificacionesDto> contarNoLeidas(@AuthenticationPrincipal UsuarioAutenticado sesion) {
        return ResponseEntity.ok(notificacionBusinessLayer.contarNoLeidas(sesion));
    }

    @Operation(
            summary = "Marcar una notificación como leída",
            description = "Solo el destinatario puede marcarla. Requiere la cabecera X-XSRF-TOKEN.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Notificación marcada como leída"),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "La notificación pertenece a otro usuario",
                content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Notificación no encontrada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PatchMapping("/{id}/leer")
    public ResponseEntity<NotificacionDto> marcarComoLeida(
            @Parameter(description = "Id de la notificación", example = "1") @PathVariable("id") int id,
            @AuthenticationPrincipal UsuarioAutenticado sesion) {
        return ResponseEntity.ok(notificacionBusinessLayer.marcarComoLeida(id, sesion));
    }

    @Operation(
            summary = "Marcar todas mis notificaciones como leídas",
            description = "Devuelve cuántas notificaciones cambiaron. Requiere la cabecera X-XSRF-TOKEN.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Notificaciones marcadas como leídas"),
        @ApiResponse(responseCode = "401", description = "Sin sesión iniciada",
                content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PatchMapping("/leer-todas")
    public ResponseEntity<ConteoNotificacionesDto> marcarTodasComoLeidas(@AuthenticationPrincipal UsuarioAutenticado sesion) {
        return ResponseEntity.ok(notificacionBusinessLayer.marcarTodasComoLeidas(sesion));
    }
}
