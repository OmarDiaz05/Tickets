package fes.proyecto.tickets.ptickets.businessLayer;

import java.time.LocalDateTime;
import java.time.Year;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.dtos.AceptarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.CambioEstadoDtoIn;
import fes.proyecto.tickets.ptickets.dtos.HistorialEstadoDto;
import fes.proyecto.tickets.ptickets.dtos.RechazarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDtoIn;
import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.HistorialEstado;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.helpers.Mappers;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IHistorialEstadoRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

/**
 * Capa de negocio para la gestión de tickets de atención a fallas.
 * Implementa el ciclo de vida y las reglas de transición del Apartado 5.4 al 5.11.
 */
@Service
public class TicketBusinessLayer {

    // Nombres oficiales de los estados del ciclo de vida (Apartado 5.4)
    public static final String ESTADO_ABIERTO = "Abierto";
    public static final String ESTADO_REGISTRADO = "Registrado";
    public static final String ESTADO_EN_PROCESO = "En proceso";
    public static final String ESTADO_EN_PAUSA = "En pausa";
    public static final String ESTADO_RESUELTO = "Resuelto";
    public static final String ESTADO_CERRADO = "Cerrado";

    /**
     * Apartado 5.4 — Tabla inmutable de transiciones permitidas.
     */
    public static final Map<String, Set<String>> TRANSICIONES_PERMITIDAS = Map.of(
            ESTADO_ABIERTO, Set.of(ESTADO_REGISTRADO),
            ESTADO_REGISTRADO, Set.of(ESTADO_EN_PROCESO),
            ESTADO_EN_PROCESO, Set.of(ESTADO_EN_PAUSA, ESTADO_RESUELTO),
            ESTADO_EN_PAUSA, Set.of(ESTADO_EN_PROCESO),
            ESTADO_RESUELTO, Set.of(ESTADO_CERRADO, ESTADO_EN_PROCESO),
            ESTADO_CERRADO, Collections.emptySet()
    );

    private final ITicketRepository ticketRepository;
    private final IEstadoTicketRepository estadoTicketRepository;
    private final IHistorialEstadoRepository historialEstadoRepository;
    private final IUsuarioRepository usuarioRepository;
    private final ICategoriaFallaRepository categoriaFallaRepository;
    private final IPrioridadRepository prioridadRepository;
    private final Random random = new Random();

    public TicketBusinessLayer(
            ITicketRepository ticketRepository,
            IEstadoTicketRepository estadoTicketRepository,
            IHistorialEstadoRepository historialEstadoRepository,
            IUsuarioRepository usuarioRepository,
            ICategoriaFallaRepository categoriaFallaRepository,
            IPrioridadRepository prioridadRepository) {
        this.ticketRepository = ticketRepository;
        this.estadoTicketRepository = estadoTicketRepository;
        this.historialEstadoRepository = historialEstadoRepository;
        this.usuarioRepository = usuarioRepository;
        this.categoriaFallaRepository = categoriaFallaRepository;
        this.prioridadRepository = prioridadRepository;
    }

    // =========================================================================
    // Apartado 5.4 — Matriz de transiciones
    // =========================================================================

    public boolean esTransicionPermitida(String estadoActual, String nuevoEstado) {
        if (estadoActual == null || nuevoEstado == null) {
            return false;
        }
        String actualNormalizado = normalizarNombreEstado(estadoActual);
        String nuevoNormalizado = normalizarNombreEstado(nuevoEstado);

        if (actualNormalizado.equalsIgnoreCase(nuevoNormalizado)) {
            return false;
        }

        Set<String> destinosValidos = TRANSICIONES_PERMITIDAS.get(actualNormalizado);
        if (destinosValidos == null || destinosValidos.isEmpty()) {
            return false;
        }

        return destinosValidos.stream().anyMatch(d -> d.equalsIgnoreCase(nuevoNormalizado));
    }

    public void validarTransicion(String estadoActual, String nuevoEstado) {
        if (estadoActual == null || estadoActual.trim().isEmpty()) {
            throw new SolicitudInvalidaException("El estado actual del ticket es obligatorio.");
        }
        if (nuevoEstado == null || nuevoEstado.trim().isEmpty()) {
            throw new SolicitudInvalidaException("El nuevo estado del ticket es obligatorio.");
        }

        String actual = normalizarNombreEstado(estadoActual);
        String nuevo = normalizarNombreEstado(nuevoEstado);

        if (!TRANSICIONES_PERMITIDAS.containsKey(actual)) {
            throw new SolicitudInvalidaException("El estado actual '" + estadoActual + "' no es reconocido en el sistema.");
        }

        if (actual.equalsIgnoreCase(nuevo)) {
            throw new ReglaNegocioException("El ticket ya se encuentra en el estado '" + actual + "'.");
        }

        if (!esTransicionPermitida(actual, nuevo)) {
            Set<String> permitidos = obtenerTransicionesPermitidas(actual);
            String permitidosTexto = permitidos.isEmpty()
                    ? "Ninguno (estado terminal)"
                    : String.join(", ", permitidos);

            throw new ReglaNegocioException(String.format(
                    "Salto de estado rechazado: no se permite la transición de '%s' a '%s'. Estados permitidos desde '%s': [%s].",
                    actual, nuevo, actual, permitidosTexto));
        }
    }

    public Set<String> obtenerTransicionesPermitidas(String estadoActual) {
        if (estadoActual == null) {
            return Collections.emptySet();
        }
        String normalizado = normalizarNombreEstado(estadoActual);
        return TRANSICIONES_PERMITIDAS.getOrDefault(normalizado, Collections.emptySet());
    }

    public static String normalizarNombreEstado(String estado) {
        if (estado == null) {
            return "";
        }
        String trim = estado.trim();
        for (String oficial : TRANSICIONES_PERMITIDAS.keySet()) {
            if (oficial.equalsIgnoreCase(trim)) {
                return oficial;
            }
        }
        return trim;
    }

    // =========================================================================
    // Apartado 5.5 — Endpoint para cambiar el estado, rechazar saltos y exigir motivo
    // =========================================================================

    /**
     * Apartado 5.5 — Cambia el estado de un ticket aplicando validación de transiciones,
     * obligatoriedad de motivo en 'En pausa' y restricciones de rol.
     *
     * Reglas:
     * - Administradores pueden cambiar estados, excepto 'Resuelto -> Cerrado' (reservado a clientes).
     * - Motivo obligatorio al transitar a 'En pausa'.
     * - Saltos no permitidos son rechazados con {@link ReglaNegocioException}.
     */
    @Transactional
    public TicketDto cambiarEstado(int ticketId, CambioEstadoDtoIn dtoIn) {
        if (dtoIn == null || dtoIn.getNuevoEstado() == null || dtoIn.getNuevoEstado().trim().isEmpty()) {
            throw new SolicitudInvalidaException("El nuevo estado es obligatorio.");
        }

        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id: " + ticketId));

        if (!ticket.isActivo()) {
            throw new ReglaNegocioException("No se puede cambiar el estado de un ticket inactivo o cancelado.");
        }

        String estadoActual = ticket.getEstado().getNombre();
        String nuevoEstado = normalizarNombreEstado(dtoIn.getNuevoEstado());

        // 1. Validar salto de estado contra la matriz de transiciones (5.4)
        validarTransicion(estadoActual, nuevoEstado);

        // 2. Exigir motivo obligatorio al pasar a 'En pausa' (5.5)
        if (ESTADO_EN_PAUSA.equalsIgnoreCase(nuevoEstado)) {
            if (dtoIn.getMotivo() == null || dtoIn.getMotivo().trim().isEmpty()) {
                throw new ReglaNegocioException("El motivo es obligatorio para cambiar el estado a 'En pausa'.");
            }
        }

        // 2.1 Apartado 5.7 — Solicitar causa raíz, acciones correctivas y pruebas posteriores al resolver
        if (ESTADO_RESUELTO.equalsIgnoreCase(nuevoEstado)) {
            if (dtoIn.getCausaRaiz() == null || dtoIn.getCausaRaiz().trim().isEmpty()
                    || dtoIn.getAccionesCorrectivas() == null || dtoIn.getAccionesCorrectivas().trim().isEmpty()
                    || dtoIn.getPruebasPosteriores() == null || dtoIn.getPruebasPosteriores().trim().isEmpty()) {
                throw new ReglaNegocioException("Para resolver el ticket es obligatorio registrar la causa raíz, las acciones correctivas y las pruebas posteriores.");
            }
        }

        // 2.2 Apartado 5.7 — Solicitar lecciones aprendidas al cerrar
        if (ESTADO_CERRADO.equalsIgnoreCase(nuevoEstado)) {
            if (dtoIn.getLeccionesAprendidas() == null || dtoIn.getLeccionesAprendidas().trim().isEmpty()) {
                throw new ReglaNegocioException("Para cerrar el ticket es obligatorio registrar las lecciones aprendidas.");
            }
        }

        // 3. Validación de permisos por rol (5.5)
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Usuario usuarioOperador = resolverUsuarioOperador(auth, ticket);

        boolean esAdmin = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        boolean esCliente = auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CLIENTE".equals(a.getAuthority()));

        if (esAdmin) {
            // "Los administradores pueden cambiar estados, excepto el paso de Resuelto a Cerrado, que corresponde al cliente."
            if (ESTADO_RESUELTO.equalsIgnoreCase(estadoActual) && ESTADO_CERRADO.equalsIgnoreCase(nuevoEstado)) {
                throw new AccesoDenegadoException("Solo el cliente que reportó la falla puede confirmar la solución y cerrar el ticket.");
            }
        } else if (esCliente) {
            // El cliente solo puede actuar sobre sus propios tickets y exclusivamente para Aceptar (Cerrar) o Rechazar solución
            if (ticket.getUsuario() != null && ticket.getUsuario().getId() != usuarioOperador.getId()) {
                throw new AccesoDenegadoException("No tienes autorización para modificar tickets de otros usuarios.");
            }
            if (!ESTADO_RESUELTO.equalsIgnoreCase(estadoActual)) {
                throw new AccesoDenegadoException("El cliente solo puede participar en la aceptación o rechazo de la solución cuando el ticket está en estado 'Resuelto'.");
            }
        }

        // 4. Buscar entidad de nuevo estado
        EstadoTicket nuevoEstadoEntity = estadoTicketRepository.findByNombreIgnoreCase(nuevoEstado)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró en catálogo el estado: " + nuevoEstado));

        // 5. Registrar transición en historial_estados (Apartado 5.6)
        HistorialEstado historial = new HistorialEstado();
        historial.setTicket(ticket);
        historial.setEstadoAnterior(ticket.getEstado());
        historial.setEstadoNuevo(nuevoEstadoEntity);
        historial.setFechaHora(LocalDateTime.now());
        historial.setUsuario(usuarioOperador);
        historial.setMotivo(dtoIn.getMotivo() != null && !dtoIn.getMotivo().trim().isEmpty() ? dtoIn.getMotivo().trim() : null);
        historialEstadoRepository.save(historial);

        // 6. Actualizar campos del ticket según el nuevo estado (Apartado 5.7 y 5.8)
        ticket.setEstado(nuevoEstadoEntity);
        if (ESTADO_RESUELTO.equalsIgnoreCase(nuevoEstado)) {
            if (dtoIn.getCausaRaiz() != null && !dtoIn.getCausaRaiz().trim().isEmpty()) {
                ticket.setCausaRaiz(dtoIn.getCausaRaiz().trim());
            }
            if (dtoIn.getAccionesCorrectivas() != null && !dtoIn.getAccionesCorrectivas().trim().isEmpty()) {
                ticket.setAccionesCorrectivas(dtoIn.getAccionesCorrectivas().trim());
            }
            if (dtoIn.getPruebasPosteriores() != null && !dtoIn.getPruebasPosteriores().trim().isEmpty()) {
                ticket.setPruebasPosteriores(dtoIn.getPruebasPosteriores().trim());
            }

            // Apartado 5.8 — Calcular duración de interrupción y atención utilizando el historial
            List<HistorialEstado> historialCompleto = historialEstadoRepository.findByTicketIdOrderByFechaHoraAsc(ticket.getId());
            calcularDuraciones(ticket, historialCompleto, historial.getFechaHora());
        }
        if (ESTADO_CERRADO.equalsIgnoreCase(nuevoEstado)) {
            ticket.setFechaCierre(LocalDateTime.now());
            if (dtoIn.getLeccionesAprendidas() != null && !dtoIn.getLeccionesAprendidas().trim().isEmpty()) {
                ticket.setLeccionesAprendidas(dtoIn.getLeccionesAprendidas().trim());
            }
            ticket.setEncuestaHabilitada(true);
        }

        Ticket guardado = ticketRepository.save(ticket);
        return Mappers.toDto(guardado, obtenerTransicionesPermitidas(guardado.getEstado().getNombre()));
    }

    // =========================================================================
    // Apartado 5.11 — Endpoints para que el cliente acepte o rechace la solución
    // =========================================================================

    /**
     * Apartado 5.11 — Aceptar solución: Resuelto -> Cerrado.
     * Al aceptar se habilita la encuesta correspondiente a la siguiente fase.
     */
    @Transactional
    public TicketDto aceptarSolucion(int ticketId, AceptarSolucionDtoIn dtoIn) {
        if (dtoIn == null || dtoIn.getLeccionesAprendidas() == null || dtoIn.getLeccionesAprendidas().trim().isEmpty()) {
            throw new ReglaNegocioException("Para cerrar el ticket es obligatorio registrar las lecciones aprendidas.");
        }

        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id: " + ticketId));

        if (!ticket.isActivo()) {
            throw new ReglaNegocioException("No se puede gestionar un ticket inactivo o cancelado.");
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Usuario cliente = resolverUsuarioOperador(auth, ticket);

        // Validar rol de cliente y titularidad del ticket (5.11)
        validarTitularidadCliente(auth, ticket, "aceptar la solución y cerrar el ticket");

        String estadoActual = ticket.getEstado().getNombre();
        if (!ESTADO_RESUELTO.equalsIgnoreCase(estadoActual)) {
            throw new ReglaNegocioException(String.format(
                    "Solo se puede aceptar la solución cuando el ticket se encuentra en estado 'Resuelto'. Estado actual: '%s'.",
                    estadoActual));
        }

        EstadoTicket estadoCerrado = estadoTicketRepository.findByNombreIgnoreCase(ESTADO_CERRADO)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el estado 'Cerrado' en el catálogo."));

        // Registrar en historial_estados (Apartado 5.6)
        HistorialEstado historial = new HistorialEstado();
        historial.setTicket(ticket);
        historial.setEstadoAnterior(ticket.getEstado());
        historial.setEstadoNuevo(estadoCerrado);
        historial.setFechaHora(LocalDateTime.now());
        historial.setUsuario(cliente);
        historial.setMotivo("Solución aceptada y confirmada por el cliente.");
        historialEstadoRepository.save(historial);

        // Actualizar ticket (5.7 y 5.11)
        ticket.setEstado(estadoCerrado);
        ticket.setFechaCierre(LocalDateTime.now());
        ticket.setLeccionesAprendidas(dtoIn.getLeccionesAprendidas().trim());
        ticket.setEncuestaHabilitada(true);

        Ticket guardado = ticketRepository.save(ticket);
        return Mappers.toDto(guardado, Collections.emptySet());
    }

    /**
     * Apartado 5.11 — Rechazar solución: Resuelto -> En proceso, solicitando un motivo obligatorio.
     */
    @Transactional
    public TicketDto rechazarSolucion(int ticketId, RechazarSolucionDtoIn dtoIn) {
        if (dtoIn == null || dtoIn.getMotivo() == null || dtoIn.getMotivo().trim().isEmpty()) {
            throw new ReglaNegocioException("El motivo del rechazo es obligatorio para regresar el ticket a 'En proceso'.");
        }

        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id: " + ticketId));

        if (!ticket.isActivo()) {
            throw new ReglaNegocioException("No se puede gestionar un ticket inactivo o cancelado.");
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Usuario cliente = resolverUsuarioOperador(auth, ticket);

        // Validar rol de cliente y titularidad del ticket (5.11)
        validarTitularidadCliente(auth, ticket, "rechazar la solución");

        String estadoActual = ticket.getEstado().getNombre();
        if (!ESTADO_RESUELTO.equalsIgnoreCase(estadoActual)) {
            throw new ReglaNegocioException(String.format(
                    "Solo se puede rechazar la solución cuando el ticket se encuentra en estado 'Resuelto'. Estado actual: '%s'.",
                    estadoActual));
        }

        EstadoTicket estadoEnProceso = estadoTicketRepository.findByNombreIgnoreCase(ESTADO_EN_PROCESO)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el estado 'En proceso' en el catálogo."));

        // Registrar en historial_estados (Apartado 5.6)
        HistorialEstado historial = new HistorialEstado();
        historial.setTicket(ticket);
        historial.setEstadoAnterior(ticket.getEstado());
        historial.setEstadoNuevo(estadoEnProceso);
        historial.setFechaHora(LocalDateTime.now());
        historial.setUsuario(cliente);
        historial.setMotivo("Solución rechazada por el cliente: " + dtoIn.getMotivo().trim());
        historialEstadoRepository.save(historial);

        // Actualizar ticket
        ticket.setEstado(estadoEnProceso);
        ticket.setEncuestaHabilitada(false);

        Ticket guardado = ticketRepository.save(ticket);
        return Mappers.toDto(guardado, obtenerTransicionesPermitidas(ESTADO_EN_PROCESO));
    }

    private void validarTitularidadCliente(Authentication auth, Ticket ticket, String accion) {
        if (auth != null) {
            boolean esAdmin = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
            if (esAdmin) {
                throw new AccesoDenegadoException("Solo el cliente que reportó la falla tiene la facultad de " + accion + ".");
            }
            if (auth.getPrincipal() instanceof UsuarioAutenticado usuarioLogueado) {
                if (ticket.getUsuario() != null && ticket.getUsuario().getId() != usuarioLogueado.getId()) {
                    throw new AccesoDenegadoException("No tienes permiso para modificar la solución de un ticket de otro usuario.");
                }
            }
        }
    }

    /**
     * Valida permisos para consultar la información o historial de un ticket.
     * - Rechaza la consulta si no existe autenticación en SecurityContextHolder.
     * - Rechaza la consulta si el principal no corresponde a UsuarioAutenticado.
     * - Administradores pueden consultar cualquier ticket (incluso sin propietario).
     * - Clientes únicamente pueden consultar tickets propios que tengan propietario asignado.
     */
    private void validarAccesoConsulta(Ticket ticket) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccesoDenegadoException("Se requiere una sesión autenticada para consultar información de tickets.");
        }

        if (!(auth.getPrincipal() instanceof UsuarioAutenticado usuarioLogueado)) {
            throw new AccesoDenegadoException("El usuario autenticado no es válido para consultar información de tickets.");
        }

        boolean esAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));

        if (esAdmin) {
            return; // Los administradores conservan acceso total
        }

        // Si es cliente: rechazar si el ticket no tiene dueño o si el dueño es otro usuario
        if (ticket.getUsuario() == null || ticket.getUsuario().getId() != usuarioLogueado.getId()) {
            throw new AccesoDenegadoException("No tienes permiso para consultar información de tickets de otros usuarios.");
        }
    }

    // =========================================================================
    // Creación y consultas generales de tickets
    // =========================================================================

    @Transactional
    public TicketDto crear(TicketDtoIn dtoIn) {
        if (dtoIn == null) {
            throw new SolicitudInvalidaException("Los datos del ticket son obligatorios.");
        }
        if (dtoIn.getCategoriaId() == null) {
            throw new SolicitudInvalidaException("La categoría de la falla es obligatoria.");
        }
        if (dtoIn.getPrioridadId() == null) {
            throw new SolicitudInvalidaException("La prioridad de la falla es obligatoria.");
        }
        if (dtoIn.getDescripcion() == null || dtoIn.getDescripcion().trim().isEmpty()) {
            throw new SolicitudInvalidaException("La descripción de la falla es obligatoria.");
        }

        CategoriaFalla categoria = categoriaFallaRepository.findById(dtoIn.getCategoriaId())
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la categoría con id: " + dtoIn.getCategoriaId()));

        Prioridad prioridad = prioridadRepository.findById(dtoIn.getPrioridadId())
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró la prioridad con id: " + dtoIn.getPrioridadId()));

        EstadoTicket estadoAbierto = estadoTicketRepository.findByNombreIgnoreCase(ESTADO_ABIERTO)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el estado inicial 'Abierto'."));

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Usuario cliente = resolverUsuarioOperador(auth, null);

        // Asignación aleatoria de administrador disponible (Requisito de la Fase 5)
        Usuario adminAsignado = seleccionarAdministradorAleatorio();

        String guid = (dtoIn.getGuid() != null && !dtoIn.getGuid().trim().isEmpty())
                ? dtoIn.getGuid().trim()
                : UUID.randomUUID().toString();

        String folio = generarFolio();

        Ticket ticket = new Ticket();
        ticket.setFolio(folio);
        ticket.setUsuario(cliente);
        ticket.setAdministradorAsignado(adminAsignado);
        ticket.setCategoria(categoria);
        ticket.setPrioridad(prioridad);
        ticket.setEstado(estadoAbierto);
        ticket.setDescripcion(dtoIn.getDescripcion().trim());
        ticket.setDesdeCuando(dtoIn.getDesdeCuando() != null ? dtoIn.getDesdeCuando().trim() : null);
        ticket.setAreaAfectada(dtoIn.getAreaAfectada() != null ? dtoIn.getAreaAfectada().trim() : null);
        ticket.setServicioImpactado(dtoIn.getServicioImpactado() != null ? dtoIn.getServicioImpactado().trim() : null);
        ticket.setMedioTransmision(dtoIn.getMedioTransmision() != null ? dtoIn.getMedioTransmision().trim() : null);
        ticket.setFechaRegistro(LocalDateTime.now());
        ticket.setActivo(true);
        ticket.setEncuestaHabilitada(false);
        ticket.setGuid(guid);

        Ticket guardado = ticketRepository.save(ticket);

        // Registro de estado inicial en historial_estados (Apartado 5.6)
        HistorialEstado historial = new HistorialEstado();
        historial.setTicket(guardado);
        historial.setEstadoAnterior(null);
        historial.setEstadoNuevo(estadoAbierto);
        historial.setFechaHora(LocalDateTime.now());
        historial.setUsuario(cliente);
        historial.setMotivo("Apertura inicial del ticket por el usuario");
        historialEstadoRepository.save(historial);

        return Mappers.toDto(guardado, obtenerTransicionesPermitidas(ESTADO_ABIERTO));
    }

    public TicketDto obtenerPorId(int id) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id: " + id));
        validarAccesoConsulta(ticket);
        return Mappers.toDto(ticket, obtenerTransicionesPermitidas(ticket.getEstado().getNombre()));
    }

    /**
     * Apartado 5.6 — Consulta el historial cronológico completo de estados de un ticket.
     *
     * Reglas de acceso:
     * - Administradores pueden consultar el historial de cualquier ticket.
     * - Clientes solo pueden consultar el historial de sus propios tickets.
     */
    public List<HistorialEstadoDto> obtenerHistorialPorTicketId(int ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id: " + ticketId));

        validarAccesoConsulta(ticket);

        List<HistorialEstado> historial = historialEstadoRepository.findByTicketIdOrderByFechaHoraAsc(ticketId);
        return historial.stream().map(Mappers::toDto).toList();
    }

    public List<TicketDto> obtenerTodos() {
        return ticketRepository.findByActivoTrueOrderByFechaRegistroDesc().stream()
                .map(t -> Mappers.toDto(t, obtenerTransicionesPermitidas(t.getEstado().getNombre())))
                .toList();
    }

    public List<TicketDto> obtenerMisTickets() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Usuario usuario = resolverUsuarioOperador(auth, null);
        return ticketRepository.findByUsuarioIdAndActivoTrueOrderByFechaRegistroDesc(usuario.getId()).stream()
                .map(t -> Mappers.toDto(t, obtenerTransicionesPermitidas(t.getEstado().getNombre())))
                .toList();
    }

    // =========================================================================
    // Métodos auxiliares
    // =========================================================================

    /**
     * Apartado 5.8 — Calcula la duración de la atención y de la interrupción en minutos
     * a partir de las marcas temporales registradas en el historial del ticket.
     *
     * @param ticket Ticket que se está resolviendo
     * @param historial Lista completa y ordenada cronológicamente de transiciones
     * @param fechaResolucion Fecha y hora en que se resuelve el ticket
     */
    public void calcularDuraciones(Ticket ticket, List<HistorialEstado> historial, LocalDateTime fechaResolucion) {
        if (ticket == null || fechaResolucion == null) {
            return;
        }

        LocalDateTime fechaInicio = ticket.getFechaRegistro() != null ? ticket.getFechaRegistro() : fechaResolucion;
        LocalDateTime fechaInicioAtencion = null;

        long minutosEnPausa = 0;
        LocalDateTime inicioPausaActual = null;

        if (historial != null) {
            for (HistorialEstado h : historial) {
                String nuevo = h.getEstadoNuevo() != null ? h.getEstadoNuevo().getNombre() : "";
                String anterior = h.getEstadoAnterior() != null ? h.getEstadoAnterior().getNombre() : "";

                // Primer momento en que entra en atención técnica (Registrado o En proceso)
                if (fechaInicioAtencion == null && (ESTADO_REGISTRADO.equalsIgnoreCase(nuevo) || ESTADO_EN_PROCESO.equalsIgnoreCase(nuevo))) {
                    fechaInicioAtencion = h.getFechaHora();
                }

                // Detección de entrada a estado En pausa
                if (ESTADO_EN_PAUSA.equalsIgnoreCase(nuevo)) {
                    inicioPausaActual = h.getFechaHora();
                }

                // Detección de reanudación desde En pausa
                if (ESTADO_EN_PAUSA.equalsIgnoreCase(anterior) && inicioPausaActual != null) {
                    long pausaParcial = java.time.Duration.between(inicioPausaActual, h.getFechaHora()).toMinutes();
                    if (pausaParcial > 0) {
                        minutosEnPausa += pausaParcial;
                    }
                    inicioPausaActual = null;
                }
            }
        }

        // Si no hubo registro previo de atención en historial, se asume el inicio desde la apertura
        if (fechaInicioAtencion == null) {
            fechaInicioAtencion = fechaInicio;
        }

        // 1. Duración de la atención: tiempo desde inicio de atención hasta la resolución
        long duracionAtencion = Math.max(0, java.time.Duration.between(fechaInicioAtencion, fechaResolucion).toMinutes());

        // 2. Duración de la interrupción: tiempo total desde la apertura hasta resolución deduciendo pausas
        long tiempoBrutoInterrupcion = Math.max(0, java.time.Duration.between(fechaInicio, fechaResolucion).toMinutes());
        long duracionInterrupcion = Math.max(0, tiempoBrutoInterrupcion - minutosEnPausa);

        ticket.setDuracionAtencionMinutos(duracionAtencion);
        ticket.setDuracionInterrupcionMinutos(duracionInterrupcion);
    }

    private Usuario seleccionarAdministradorAleatorio() {
        List<Usuario> admins = usuarioRepository.findByRolAndActivoTrueAndVerificadoTrue("ADMIN");
        if (admins == null || admins.isEmpty()) {
            return null; // Si aún no hay administradores, puede quedar sin asignar hasta el registro
        }
        int index = random.nextInt(admins.size());
        return admins.get(index);
    }

    private synchronized String generarFolio() {
        int anioActual = Year.now().getValue();
        LocalDateTime inicioAnio = LocalDateTime.of(anioActual, 1, 1, 0, 0, 0);
        LocalDateTime finAnio = LocalDateTime.of(anioActual, 12, 31, 23, 59, 59);
        long correlativo = ticketRepository.countByFechaRegistroBetween(inicioAnio, finAnio) + 1;
        return String.format("TICK-%d-%04d", anioActual, correlativo);
    }

    private Usuario resolverUsuarioOperador(Authentication auth, Ticket ticketReferencia) {
        if (auth != null && auth.getPrincipal() instanceof UsuarioAutenticado usuarioLogueado) {
            return usuarioRepository.findById(usuarioLogueado.getId())
                    .orElse(null);
        }
        if (ticketReferencia != null && ticketReferencia.getUsuario() != null) {
            return ticketReferencia.getUsuario();
        }
        // Fallback para pruebas unitarias donde no haya SecurityContext
        Usuario fallback = new Usuario();
        fallback.setId(1);
        fallback.setNombre("Usuario Sistema");
        fallback.setEmail("sistema@aragon.unam.mx");
        fallback.setRol("ADMIN");
        return fallback;
    }
}
