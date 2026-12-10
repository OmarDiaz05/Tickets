package fes.proyecto.tickets.ptickets.businessLayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.dtos.UsuarioDto;
import fes.proyecto.tickets.ptickets.dtos.UsuarioDtoIn;
import fes.proyecto.tickets.ptickets.entities.NumeroEmpleado;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoDuplicadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.helpers.Mappers;
import fes.proyecto.tickets.ptickets.repositories.INumeroEmpleadoRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

@Service
public class UsuarioBusinessLayer {

    /**
     * Resultado de un registro. {@code registroPrevio} es true cuando ya existía
     * un usuario con el mismo guid (idempotencia): no se crea nada nuevo y se
     * devuelve el id existente.
     */
    public record ResultadoRegistro(IdDto idDto, boolean registroPrevio) {
    }

    private final IUsuarioRepository repository;
    private final INumeroEmpleadoRepository numeroEmpleadoRepository;
    private final PasswordEncoder passwordEncoder;
    private final VerificacionCorreoBusinessLayer verificacionCorreoBusinessLayer;
    private final AsignacionTicketBusinessLayer asignacionTicketBusinessLayer;

    @Autowired
    public UsuarioBusinessLayer(
            IUsuarioRepository repository,
            INumeroEmpleadoRepository numeroEmpleadoRepository,
            PasswordEncoder passwordEncoder,
            VerificacionCorreoBusinessLayer verificacionCorreoBusinessLayer,
            AsignacionTicketBusinessLayer asignacionTicketBusinessLayer) {
        this.repository = repository;
        this.numeroEmpleadoRepository = numeroEmpleadoRepository;
        this.passwordEncoder = passwordEncoder;
        this.verificacionCorreoBusinessLayer = verificacionCorreoBusinessLayer;
        this.asignacionTicketBusinessLayer = asignacionTicketBusinessLayer;
    }

    // Constructor de compatibilidad sin asignación automática de tickets
    public UsuarioBusinessLayer(
            IUsuarioRepository repository,
            INumeroEmpleadoRepository numeroEmpleadoRepository,
            PasswordEncoder passwordEncoder,
            VerificacionCorreoBusinessLayer verificacionCorreoBusinessLayer) {
        this(repository, numeroEmpleadoRepository, passwordEncoder, verificacionCorreoBusinessLayer, null);
    }

    // Constructor de compatibilidad para pruebas unitarias existentes
    public UsuarioBusinessLayer(
            IUsuarioRepository repository,
            INumeroEmpleadoRepository numeroEmpleadoRepository,
            PasswordEncoder passwordEncoder) {
        this(repository, numeroEmpleadoRepository, passwordEncoder, null, null);
    }

    public List<UsuarioDto> obtenerTodos() {
        List<UsuarioDto> usuarios = new ArrayList<>();
        List<Usuario> entities = repository.findByActivoTrue();
        for (Usuario entity : entities) {
            usuarios.add(Mappers.toDto(entity));
        }
        return usuarios;
    }

    @Transactional
    public ResultadoRegistro agregar(UsuarioDtoIn dtoIn) {
        // Idempotencia por GUID: misma solicitud repetida devuelve el usuario existente
        Optional<Usuario> porGuid = repository.findByGuid(dtoIn.getGuid().trim());
        if (porGuid.isPresent()) {
            return new ResultadoRegistro(
                    new IdDto(porGuid.get().getId(), "Usuario registrado previamente (GUID duplicado)"),
                    true);
        }

        String email = dtoIn.getEmail().trim().toLowerCase();
        if (repository.existsByEmail(email)) {
            throw new RecursoDuplicadoException("El correo ya se encuentra registrado");
        }

        String rol = dtoIn.getRol().trim().toUpperCase();
        if (!rol.equals("CLIENTE") && !rol.equals("ADMIN")) {
            throw new SolicitudInvalidaException("Rol inválido. Debe ser CLIENTE o ADMIN");
        }

        NumeroEmpleado numEmpleadoAutorizado = null;

        if (rol.equals("ADMIN")) {
            if (dtoIn.getNumeroEmpleado() == null || dtoIn.getNumeroEmpleado().isBlank()) {
                throw new SolicitudInvalidaException("El número de empleado es obligatorio para administradores");
            }

            String clave = dtoIn.getNumeroEmpleado().trim();
            if (!clave.matches("\\d{9}")) {
                throw new SolicitudInvalidaException("El número de empleado debe tener 9 dígitos");
            }

            numEmpleadoAutorizado = numeroEmpleadoRepository.findByNumeroEmpleadoAndActivoTrue(clave)
                    .orElseThrow(() -> new AccesoDenegadoException("Número de empleado no autorizado o inactivo"));

            if (numEmpleadoAutorizado.isUsado()) {
                throw new ReglaNegocioException("Este número de empleado ya fue utilizado previamente");
            }
        }

        Usuario entity = Mappers.toEntity(dtoIn, codificarPassword(dtoIn.getPassword()));
        Usuario guardado = repository.save(entity);

        // Marcar el número de empleado como usado (un solo uso)
        if (numEmpleadoAutorizado != null) {
            numEmpleadoAutorizado.setUsado(true);
            numeroEmpleadoRepository.save(numEmpleadoAutorizado);
        }

        // Generar y enviar código de verificación de 6 dígitos al cliente (Apartado 6.2)
        if ("CLIENTE".equals(rol) && verificacionCorreoBusinessLayer != null) {
            verificacionCorreoBusinessLayer.generarYEnviarCodigo(guardado);
        }

        // Un administrador nuevo recibe, junto con los demás activos, los tickets que esperaban asignación
        if ("ADMIN".equals(rol) && guardado.isActivo() && asignacionTicketBusinessLayer != null) {
            asignacionTicketBusinessLayer.asignarTicketsPendientes();
        }

        return new ResultadoRegistro(new IdDto(guardado.getId(), "Usuario registrado con éxito"), false);
    }

    public UsuarioDto obtenerPorId(int id) {
        // Restricción de seguridad: un CLIENTE solo puede consultar su propia información; un ADMIN puede ver a cualquiera
        validarAccesoAlUsuario(id, "No tienes permiso para consultar la información de otro usuario");
        return Mappers.toDto(buscarPorId(id));
    }

    public IdDto actualizar(int id, UsuarioDtoIn dtoIn) {
        // Restricción de seguridad: un CLIENTE solo puede modificar su propia información; un ADMIN puede modificar a cualquiera
        validarAccesoAlUsuario(id, "No tienes permiso para modificar la información de otro usuario");

        Usuario entity = buscarPorId(id);

        String email = dtoIn.getEmail().trim().toLowerCase();
        if (repository.existsByEmailAndIdNot(email, id)) {
            throw new RecursoDuplicadoException("El correo ya se encuentra registrado por otro usuario");
        }

        entity.setNombre(dtoIn.getNombre().trim());
        entity.setEmail(email);
        entity.setTelefono(dtoIn.getTelefono() != null && !dtoIn.getTelefono().isBlank()
                ? dtoIn.getTelefono().trim()
                : null);
        entity.setPassword(codificarPassword(dtoIn.getPassword()));
        repository.save(entity);

        return new IdDto(entity.getId(), "Usuario actualizado correctamente");
    }

    /**
     * Con el usuario de la sesión: un ADMIN puede operar sobre cualquier id; un
     * CLIENTE (o cualquier otro rol) solo sobre el suyo.
     */
    private void validarAccesoAlUsuario(int id, String mensajeDenegado) {
        org.springframework.security.core.Authentication auth =
                org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof fes.proyecto.tickets.ptickets.security.UsuarioAutenticado usuarioLogueado) {
            boolean esAdmin = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
            if (!esAdmin && usuarioLogueado.getId() != id) {
                throw new AccesoDenegadoException(mensajeDenegado);
            }
        }
    }

    @Transactional
    public IdDto borrar(int id) {
        Usuario entity = buscarPorId(id);
        entity.setActivo(false);
        repository.save(entity);

        // Los tickets no cerrados del administrador dado de baja pasan a otro administrador activo
        if (esAdministrador(entity) && asignacionTicketBusinessLayer != null) {
            asignacionTicketBusinessLayer.reasignarTicketsDeAdministrador(entity);
        }

        return new IdDto(entity.getId(), "Usuario deshabilitado correctamente");
    }

    @Transactional
    public IdDto activar(int id) {
        Usuario entity = buscarPorId(id);
        entity.setActivo(true);
        repository.save(entity);

        // Un administrador reactivado participa en la asignación de los tickets pendientes
        if (esAdministrador(entity) && asignacionTicketBusinessLayer != null) {
            asignacionTicketBusinessLayer.asignarTicketsPendientes();
        }

        return new IdDto(entity.getId(), "Usuario reactivado correctamente");
    }

    private static boolean esAdministrador(Usuario usuario) {
        return usuario.getRol() != null && "ADMIN".equalsIgnoreCase(usuario.getRol().trim());
    }

    /**
     * Devuelve el hash BCrypt de la contraseña. BCrypt solo admite hasta 72 bytes
     * y en ese caso el encoder lanza IllegalArgumentException; se responde 400.
     */
    private String codificarPassword(String password) {
        try {
            return passwordEncoder.encode(password);
        } catch (IllegalArgumentException ex) {
            throw new SolicitudInvalidaException("La contraseña no puede exceder 72 bytes");
        }
    }

    private Usuario buscarPorId(int id) {
        return repository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Usuario no encontrado con id " + id));
    }
}