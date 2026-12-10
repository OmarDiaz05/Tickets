package fes.proyecto.tickets.ptickets.controllers;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import fes.proyecto.tickets.ptickets.businessLayer.RecuperacionContrasenaBusinessLayer;
import fes.proyecto.tickets.ptickets.dtos.ErrorDto;
import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.dtos.RestablecerContrasenaDtoIn;
import fes.proyecto.tickets.ptickets.dtos.SolicitarRecuperacionDtoIn;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/v1/usuarios")
@Tag(name = "Recuperación de contraseña", description = "Código por correo para restablecer la contraseña de clientes y administradores")
public class RecuperacionContrasenaController {

    private final RecuperacionContrasenaBusinessLayer recuperacionBusinessLayer;

    public RecuperacionContrasenaController(RecuperacionContrasenaBusinessLayer recuperacionBusinessLayer) {
        this.recuperacionBusinessLayer = recuperacionBusinessLayer;
    }

    @Operation(summary = "Solicitar código de recuperación",
        description = "Envía un código de 6 dígitos (vigente 10 minutos) al correo si pertenece a una cuenta activa. "
                + "La respuesta es la misma exista o no la cuenta. Entre solicitudes hay 60 segundos de espera "
                + "y como máximo 5 códigos por hora. Requiere la cabecera X-XSRF-TOKEN.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Solicitud recibida (mensaje genérico)",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "400", description = "Correo vacío o con formato inválido",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PostMapping("/recuperar-contrasena")
    public ResponseEntity<IdDto> solicitarCodigo(@Valid @RequestBody SolicitarRecuperacionDtoIn dtoIn) {
        return ResponseEntity.ok(recuperacionBusinessLayer.solicitarCodigo(dtoIn.getEmail()));
    }

    @Operation(summary = "Restablecer contraseña con el código",
        description = "Valida el código recibido por correo y guarda la nueva contraseña (mínimo 6 caracteres). "
                + "Cada código admite 5 intentos. Requiere la cabecera X-XSRF-TOKEN.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Contraseña actualizada",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "400", description = "Código o contraseña con formato inválido",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "409", description = "Código incorrecto, vencido, ya usado o sin intentos",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PostMapping("/restablecer-contrasena")
    public ResponseEntity<IdDto> restablecer(@Valid @RequestBody RestablecerContrasenaDtoIn dtoIn) {
        return ResponseEntity.ok(recuperacionBusinessLayer.restablecer(
                dtoIn.getEmail(), dtoIn.getCodigo(), dtoIn.getNuevaPassword()));
    }
}
