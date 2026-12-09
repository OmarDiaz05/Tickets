package fes.proyecto.tickets.ptickets.controllers;

import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import fes.proyecto.tickets.ptickets.businessLayer.UsuarioBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.UsuarioBusinessLayer.ResultadoRegistro;
import fes.proyecto.tickets.ptickets.businessLayer.VerificacionCorreoBusinessLayer;
import fes.proyecto.tickets.ptickets.dtos.ErrorDto;
import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.dtos.UsuarioDto;
import fes.proyecto.tickets.ptickets.dtos.UsuarioDtoIn;
import fes.proyecto.tickets.ptickets.dtos.VerificarCorreoDtoIn;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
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
@Tag(name = "Usuarios", description = "Operaciones CRUD de usuarios y verificación de correo")
public class UsuarioController {

    private final UsuarioBusinessLayer usuarioBusinessLayer;
    private final VerificacionCorreoBusinessLayer verificacionCorreoBusinessLayer;

    @Autowired
    public UsuarioController(
            UsuarioBusinessLayer businessLayer,
            @Nullable VerificacionCorreoBusinessLayer verificacionCorreoBusinessLayer) {
        this.usuarioBusinessLayer = businessLayer;
        this.verificacionCorreoBusinessLayer = verificacionCorreoBusinessLayer;
    }

    // Constructor de compatibilidad para pruebas unitarias existentes
    public UsuarioController(UsuarioBusinessLayer businessLayer) {
        this(businessLayer, null);
    }

    @Operation(summary = "Listar usuarios", description = "Devuelve todos los usuarios activos.")
    @ApiResponse(responseCode = "200", description = "Lista de usuarios activos")
    @GetMapping("/usuarios")
    public ResponseEntity<List<UsuarioDto>> obtenerTodos() {
        return ResponseEntity.ok(usuarioBusinessLayer.obtenerTodos());
    }

    @Operation(summary = "Obtener usuario por id")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Usuario encontrado"),
        @ApiResponse(responseCode = "404", description = "Usuario no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @GetMapping("/usuarios/{id}")
    public ResponseEntity<UsuarioDto> obtenerPorId(
            @Parameter(description = "Id del usuario", example = "1") @PathVariable("id") int id) {
        return ResponseEntity.ok(usuarioBusinessLayer.obtenerPorId(id));
    }

    @Operation(summary = "Crear usuario",
        description = "Registra un nuevo usuario. Si el guid ya fue usado, responde 208 con el id existente.")
    @ApiResponses({
        @ApiResponse(responseCode = "201", description = "Usuario creado exitosamente",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "208", description = "Usuario registrado previamente con el mismo guid",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "400", description = "Datos de entrada o rol inválidos",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "403", description = "Número de empleado no autorizado o inactivo",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "409", description = "Correo ya registrado o número de empleado ya utilizado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PostMapping("/usuarios")
    public ResponseEntity<IdDto> agregar(@Valid @RequestBody UsuarioDtoIn dtoIn) {
        ResultadoRegistro resultado = usuarioBusinessLayer.agregar(dtoIn);
        HttpStatus status = resultado.registroPrevio() ? HttpStatus.ALREADY_REPORTED : HttpStatus.CREATED;
        return ResponseEntity.status(status).body(resultado.idDto());
    }

    @Operation(summary = "Verificar correo electrónico (Apartado 6.3)",
        description = "Valida el código de 6 dígitos enviado al correo del usuario. Bloquea temporalmente tras 5 intentos fallidos.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Correo verificado exitosamente",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "400", description = "Formato de correo o código inválido",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Usuario no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "409", description = "Código incorrecto, expirado o límite de intentos excedido",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PostMapping("/usuarios/verificar-correo")
    public ResponseEntity<IdDto> verificarCorreo(@Valid @RequestBody VerificarCorreoDtoIn dtoIn) {
        if (verificacionCorreoBusinessLayer == null) {
            throw new ReglaNegocioException("El servicio de verificación de correo no está disponible.");
        }
        return ResponseEntity.ok(verificacionCorreoBusinessLayer.verificarCodigo(dtoIn.getEmail(), dtoIn.getCodigo()));
    }

    @Operation(summary = "Reenviar código de verificación (Apartado 6.4)",
        description = "Genera y envía un nuevo código de 6 dígitos respetando el tiempo mínimo de espera entre envíos.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Código reenviado exitosamente",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "400", description = "Correo inválido",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Usuario no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "409", description = "Tiempo de espera no cumplido o correo ya verificado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PostMapping("/usuarios/reenviar-codigo")
    public ResponseEntity<IdDto> reenviarCodigo(
            @Parameter(description = "Correo registrado del usuario", example = "cliente@aragon.unam.mx")
            @RequestParam("email") String email) {
        if (verificacionCorreoBusinessLayer == null) {
            throw new ReglaNegocioException("El servicio de verificación de correo no está disponible.");
        }
        return ResponseEntity.ok(verificacionCorreoBusinessLayer.reenviarCodigo(email));
    }

    @Operation(summary = "Actualizar usuario", description = "Actualiza nombre, email y contraseña del usuario.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Usuario actualizado exitosamente",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "400", description = "Datos de entrada inválidos",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "404", description = "Usuario no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class))),
        @ApiResponse(responseCode = "409", description = "Correo registrado por otro usuario",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PutMapping("/usuarios/{id}")
    public ResponseEntity<IdDto> actualizar(
            @Parameter(description = "Id del usuario", example = "1") @PathVariable("id") int id,
            @Valid @RequestBody UsuarioDtoIn dtoIn) {
        return ResponseEntity.ok(usuarioBusinessLayer.actualizar(id, dtoIn));
    }

    @Operation(summary = "Deshabilitar usuario", description = "Borrado lógico: marca el usuario como inactivo.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Usuario deshabilitado exitosamente",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "404", description = "Usuario no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @DeleteMapping("/usuarios/{id}")
    public ResponseEntity<IdDto> borrar(
            @Parameter(description = "Id del usuario", example = "1") @PathVariable("id") int id) {
        return ResponseEntity.ok(usuarioBusinessLayer.borrar(id));
    }

    @Operation(summary = "Reactivar usuario", description = "Vuelve a marcar como activo un usuario deshabilitado.")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Usuario reactivado exitosamente",
            content = @Content(schema = @Schema(implementation = IdDto.class))),
        @ApiResponse(responseCode = "404", description = "Usuario no encontrado",
            content = @Content(schema = @Schema(implementation = ErrorDto.class)))
    })
    @PatchMapping("/usuarios/{id}/activar")
    public ResponseEntity<IdDto> activar(
            @Parameter(description = "Id del usuario", example = "1") @PathVariable("id") int id) {
        return ResponseEntity.ok(usuarioBusinessLayer.activar(id));
    }
}