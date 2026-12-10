package fes.proyecto.tickets.ptickets.businessLayer;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import fes.proyecto.tickets.ptickets.dtos.AceptarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.CambioEstadoDtoIn;
import fes.proyecto.tickets.ptickets.dtos.ConteoEstadoDto;
import fes.proyecto.tickets.ptickets.dtos.HistorialEstadoDto;
import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.dtos.PaginaDto;
import fes.proyecto.tickets.ptickets.dtos.RechazarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketFiltroDto;
import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.FolioConsecutivo;
import fes.proyecto.tickets.ptickets.entities.HistorialEstado;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.NoAutenticadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoDuplicadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.helpers.FolioGenerator;
import fes.proyecto.tickets.ptickets.helpers.Mappers;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IFolioConsecutivoRepository;
import fes.proyecto.tickets.ptickets.repositories.IHistorialEstadoRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.repositories.TicketFiltro;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

/**
 * Capa de negocio para la gestión de tickets de atención a fallas.
 * Implementa la creación (5.1-5.2), consulta y filtros (5.3), el ciclo de vida
 * y control de estados (5.4-5.11), y las notificaciones por correo (6.11).
 */
@Service
public class TicketBusinessLayer {

    public record ResultadoRegistro(IdDto idDto, boolean registroPrevio) {
    }

    public static final String ESTADO_ABIERTO = "Abierto";
    public static final String ESTADO_REGISTRADO = "Registrado";
    public static final String ESTADO_EN_PROCESO = "En proceso";
    public static final String ESTADO_EN_PAUSA = "En pausa";
    public static final String ESTADO_RESUELTO = "Resuelto";
    public static final String ESTADO_CERRADO = "Cerrado";
    public static final String ROL_ADMIN = "ADMIN";
    public static final int TAMANIO_MAXIMO_PAGINA = 50;
    /** Intentos para registrar un ticket cuando otro tomó el mismo folio al mismo tiempo. */
    public static final int MAX_INTENTOS_FOLIO = 10;

    public static final Map<String, Set<String>> TRANSICIONES_PERMITIDAS = Map.of(
            ESTADO_ABIERTO, Set.of(ESTADO_REGISTRADO),
            ESTADO_REGISTRADO, Set.of(ESTADO_EN_PROCESO),
            ESTADO_EN_PROCESO, Set.of(ESTADO_EN_PAUSA, ESTADO_RESUELTO),
            ESTADO_EN_PAUSA, Set.of(ESTADO_EN_PROCESO),
            ESTADO_RESUELTO, Set.of(ESTADO_CERRADO, ESTADO_EN_PROCESO),
            ESTADO_CERRADO, Collections.emptySet()
    );

    private static final Logger log = LoggerFactory.getLogger(TicketBusinessLayer.class);

    private final ITicketRepository ticketRepository;
    private final IUsuarioRepository usuarioRepository;
    private final ICategoriaFallaRepository categoriaRepository;
    private final IPrioridadRepository prioridadRepository;
    private final IEstadoTicketRepository estadoRepository;
    private final IHistorialEstadoRepository historialRepository;
    private final TransactionTemplate transactionTemplate;
    private final NotificacionBusinessLayer notificacionBusinessLayer;
    // Reserva del consecutivo de folio con bloqueo de fila; null en pruebas unitarias (usa el máximo de tickets)
    private final IFolioConsecutivoRepository folioConsecutivoRepository;

    // Constructor principal utilizado por Spring Boot
    @Autowired
    public TicketBusinessLayer(
            ITicketRepository ticketRepository,
            IUsuarioRepository usuarioRepository,
            ICategoriaFallaRepository categoriaRepository,
            IPrioridadRepository prioridadRepository,
            IEstadoTicketRepository estadoRepository,
            IHistorialEstadoRepository historialRepository,
            PlatformTransactionManager transactionManager,
            @Nullable NotificacionBusinessLayer notificacionBusinessLayer,
            @Nullable IFolioConsecutivoRepository folioConsecutivoRepository) {
        this.folioConsecutivoRepository = folioConsecutivoRepository;
        this.ticketRepository = ticketRepository;
        this.usuarioRepository = usuarioRepository;
        this.categoriaRepository = categoriaRepository;
        this.prioridadRepository = prioridadRepository;
        this.estadoRepository = estadoRepository;
        this.historialRepository = historialRepository;
        this.transactionTemplate = transactionManager != null ? new TransactionTemplate(transactionManager) : null;
        this.notificacionBusinessLayer = notificacionBusinessLayer;
    }

    // Constructor de 8 parámetros sin reserva de folio con bloqueo (pruebas unitarias)
    public TicketBusinessLayer(
            ITicketRepository ticketRepository,
            IUsuarioRepository usuarioRepository,
            ICategoriaFallaRepository categoriaRepository,
            IPrioridadRepository prioridadRepository,
            IEstadoTicketRepository estadoRepository,
            IHistorialEstadoRepository historialRepository,
            PlatformTransactionManager transactionManager,
            @Nullable NotificacionBusinessLayer notificacionBusinessLayer) {
        this(ticketRepository, usuarioRepository, categoriaRepository, prioridadRepository,
                estadoRepository, historialRepository, transactionManager, notificacionBusinessLayer, null);
    }

    // Constructor de 7 parámetros sin notificaciones (para TicketBusinessLayerTest)
    public TicketBusinessLayer(
            ITicketRepository ticketRepository,
            IUsuarioRepository usuarioRepository,
            ICategoriaFallaRepository categoriaRepository,
            IPrioridadRepository prioridadRepository,
            IEstadoTicketRepository estadoRepository,
            IHistorialEstadoRepository historialRepository,
            PlatformTransactionManager transactionManager) {
        this(ticketRepository, usuarioRepository, categoriaRepository, prioridadRepository,
                estadoRepository, historialRepository, transactionManager, null);
    }

    // Constructores para compatibilidad con pruebas remotas
    public TicketBusinessLayer(
            ITicketRepository ticketRepository,
            IUsuarioRepository usuarioRepository,
            ICategoriaFallaRepository categoriaRepository,
            IPrioridadRepository prioridadRepository,
            IEstadoTicketRepository estadoRepository,
            PlatformTransactionManager transactionManager) {
        this(ticketRepository, usuarioRepository, categoriaRepository, prioridadRepository,
                estadoRepository, null, transactionManager, null);
    }

    public TicketBusinessLayer(
            ITicketRepository ticketRepository,
            IUsuarioRepository usuarioRepository,
            ICategoriaFallaRepository categoriaRepository,
            IPrioridadRepository prioridadRepository,
            IEstadoTicketRepository estadoRepository,
            PlatformTransactionManager transactionManager,
            @Nullable NotificacionBusinessLayer notificacionBusinessLayer) {
        this(ticketRepository, usuarioRepository, categoriaRepository, prioridadRepository,
                estadoRepository, null, transactionManager, notificacionBusinessLayer);
    }

    // Constructores para compatibilidad con pruebas unitarias locales
    public TicketBusinessLayer(
            ITicketRepository ticketRepository,
            IEstadoTicketRepository estadoRepository,
            IHistorialEstadoRepository historialRepository,
            IUsuarioRepository usuarioRepository,
            ICategoriaFallaRepository categoriaRepository,
            IPrioridadRepository prioridadRepository) {
        this(ticketRepository, usuarioRepository, categoriaRepository, prioridadRepository,
                estadoRepository, historialRepository, null, null);
    }

    public TicketBusinessLayer(
            ITicketRepository ticketRepository,
            IEstadoTicketRepository estadoRepository,
            IHistorialEstadoRepository historialRepository,
            IUsuarioRepository usuarioRepository,
            ICategoriaFallaRepository categoriaRepository,
            IPrioridadRepository prioridadRepository,
            NotificacionBusinessLayer notificacionBusinessLayer) {
        this(ticketRepository, usuarioRepository, categoriaRepository, prioridadRepository,
                estadoRepository, historialRepository, null, notificacionBusinessLayer);
    }

    // Creación de ticket con asignación al azar e idempotencia

    /**
     * Registra el ticket. El folio es el consecutivo máximo del año + 1: si dos tickets se crean a la vez,
     * ambos calculan el mismo folio y uno viola la clave única. En ese caso se reintenta en una transacción
     * nueva (que recalcula el folio), hasta MAX_INTENTOS_FOLIO veces, con una espera aleatoria creciente
     * para que las peticiones que chocaron no vuelvan a coincidir. Un guid repetido también llega aquí:
     * el reintento lo detecta como registro previo.
     */
    public ResultadoRegistro agregar(TicketDtoIn dtoIn, int idUsuarioSesion) {
        if (transactionTemplate == null) {
            return registrar(dtoIn, idUsuarioSesion, 1);
        }
        DataIntegrityViolationException ultimaColision = null;
        for (int intento = 1; intento <= MAX_INTENTOS_FOLIO; intento++) {
            try {
                int numeroIntento = intento;
                return transactionTemplate.execute(status -> registrar(dtoIn, idUsuarioSesion, numeroIntento));
            } catch (DataIntegrityViolationException ex) {
                ultimaColision = ex;
                log.warn("Colisión de folio o guid para el cliente {} (intento {} de {}).",
                        idUsuarioSesion, intento, MAX_INTENTOS_FOLIO);
                if (intento < MAX_INTENTOS_FOLIO) {
                    esperarAntesDeReintentar(intento);
                }
            }
        }
        throw ultimaColision;
    }

    private static void esperarAntesDeReintentar(int intento) {
        try {
            Thread.sleep(ThreadLocalRandom.current().nextLong(5, 15L * intento + 10));
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private ResultadoRegistro registrar(TicketDtoIn dtoIn, int idUsuarioSesion, int intento) {
        if (dtoIn == null) {
            throw new SolicitudInvalidaException("Los datos del ticket son obligatorios");
        }
        if (dtoIn.getCategoriaId() == null) {
            throw new SolicitudInvalidaException("La categoría es obligatoria");
        }
        if (dtoIn.getPrioridadId() == null) {
            throw new SolicitudInvalidaException("La prioridad es obligatoria");
        }
        if (dtoIn.getDescripcion() == null || dtoIn.getDescripcion().trim().isEmpty()) {
            throw new SolicitudInvalidaException("La descripción es obligatoria");
        }

        String guid = dtoIn.getGuid() != null ? dtoIn.getGuid().trim() : "";
        Optional<Ticket> previo = ticketRepository.findByGuid(guid);
        if (previo.isPresent()) {
            Ticket t = previo.get();
            if (t.getUsuario() != null && t.getUsuario().getId() == idUsuarioSesion) {
                return new ResultadoRegistro(new IdDto(t.getId(), "Ticket " + t.getFolio() + " registrado previamente (GUID duplicado)"), true);
            }
            throw new RecursoDuplicadoException("El guid '" + guid + "' ya fue utilizado en otro ticket");
        }

        CategoriaFalla categoria = categoriaRepository.findById(dtoIn.getCategoriaId())
                .orElseThrow(() -> new SolicitudInvalidaException("La categoría con id " + dtoIn.getCategoriaId() + " no existe"));

        Prioridad prioridad = prioridadRepository.findById(dtoIn.getPrioridadId())
                .orElseThrow(() -> new SolicitudInvalidaException("La prioridad con id " + dtoIn.getPrioridadId() + " no existe"));

        EstadoTicket estadoInicial = estadoRepository.findByNombreIgnoreCase(ESTADO_ABIERTO)
                .orElseThrow(() -> new IllegalStateException("No existe el estado '" + ESTADO_ABIERTO + "' en el catálogo estados_ticket"));

        Usuario cliente = usuarioRepository.findById(idUsuarioSesion)
                .orElseThrow(() -> new NoAutenticadoException("La sesión no corresponde a un usuario registrado"));

        if ("CLIENTE".equalsIgnoreCase(cliente.getRol()) && !cliente.isVerificado()) {
            throw new AccesoDenegadoException(
                    "Debes verificar tu correo electrónico antes de levantar un ticket.");
        }

        LocalDateTime ahora = LocalDateTime.now();
        int anio = ahora.getYear();

        Ticket ticket = Mappers.toEntity(dtoIn);
        ticket.setUsuario(cliente);
        ticket.setAdministradorAsignado(elegirAdministradorAlAzar());
        ticket.setCategoria(categoria);
        ticket.setPrioridad(prioridad);
        ticket.setEstado(estadoInicial);
        ticket.setFechaRegistro(ahora);
        ticket.setActivo(true);

        // El folio se reserva al final, justo antes de insertar, para que el bloqueo del consecutivo dure poco
        String folio = FolioGenerator.siguiente(anio, reservarConsecutivo(anio, intento > 1));
        ticket.setFolio(folio);

        Ticket guardado = ticketRepository.saveAndFlush(ticket);

        if (historialRepository != null) {
            HistorialEstado h = new HistorialEstado();
            h.setTicket(guardado);
            h.setEstadoAnterior(null);
            h.setEstadoNuevo(estadoInicial);
            h.setFechaHora(ahora);
            h.setUsuario(cliente);
            h.setMotivo("Registro inicial del ticket");
            historialRepository.save(h);
        }

        // Aviso (campana y correo) al administrador al que se asignó el ticket nuevo
        if (notificacionBusinessLayer != null && guardado.getAdministradorAsignado() != null) {
            notificacionBusinessLayer.notificarTicketAsignado(
                    guardado, guardado.getAdministradorAsignado(), "Nuevo ticket registrado");
        }

        return new ResultadoRegistro(new IdDto(guardado.getId(), "Ticket " + folio + " creado"), false);
    }

    @Transactional
    public TicketDto crear(TicketDtoIn dtoIn) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Usuario operador = resolverUsuarioOperador(auth, null);
        ResultadoRegistro res = agregar(dtoIn, operador.getId());
        return obtenerPorId(res.idDto().getId());
    }

    // Punto 5.3 consultas y filtros

    @Transactional(readOnly = true)
    public PaginaDto<TicketDto> obtenerTodos(TicketFiltroDto filtroDto, int page, int size, UsuarioAutenticado sesion) {
        TicketFiltroDto f = filtroDto != null ? filtroDto : new TicketFiltroDto();

        if (page < 0) {
            throw new SolicitudInvalidaException("El parámetro page no puede ser negativo");
        }
        if (size < 1) {
            throw new SolicitudInvalidaException("El parámetro size debe ser mayor o igual a 1");
        }
        LocalDate desde = f.getFechaDesde();
        LocalDate hasta = f.getFechaHasta();
        if (desde != null && hasta != null && desde.isAfter(hasta)) {
            throw new SolicitudInvalidaException("La fechaDesde (" + desde + ") no puede ser posterior a la fechaHasta (" + hasta + ")");
        }

        boolean esAdmin = esAdmin(sesion);
        TicketFiltro filtro = new TicketFiltro(
                esAdmin ? null : sesion.getId(),
                esAdmin ? f.getAdministradorId() : null,
                esAdmin && Boolean.TRUE.equals(f.getSoloMios()) ? sesion.getId() : null,
                f.getEstadoId(),
                f.getPrioridadId(),
                f.getCategoriaId(),
                Boolean.TRUE.equals(f.getSinAsignar()),
                desde != null ? desde.atStartOfDay() : null,
                hasta != null ? hasta.plusDays(1).atStartOfDay() : null);

        Pageable pageable = PageRequest.of(page, Math.min(size, TAMANIO_MAXIMO_PAGINA),
                Sort.by(Sort.Direction.DESC, "fechaRegistro").and(Sort.by(Sort.Direction.DESC, "id")));

        return Mappers.toPaginaDto(ticketRepository.buscar(filtro, pageable));
    }

    @Transactional(readOnly = true)
    public TicketDto obtenerPorId(int id, UsuarioAutenticado sesion) {
        Ticket ticket = ticketRepository.buscarDetallePorId(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Ticket no encontrado con id " + id));

        boolean esDueno = ticket.getUsuario() != null && ticket.getUsuario().getId() == sesion.getId();
        if (!esAdmin(sesion) && !esDueno) {
            throw new AccesoDenegadoException("No tienes permiso para ver este ticket");
        }
        String nombreEstado = ticket.getEstado() != null ? ticket.getEstado().getNombre() : "";
        return Mappers.toDto(ticket, obtenerTransicionesPermitidas(nombreEstado));
    }

    @Transactional(readOnly = true)
    public TicketDto obtenerPorId(int id) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id: " + id));
        validarAccesoConsulta(ticket);
        String nombreEstado = ticket.getEstado() != null ? ticket.getEstado().getNombre() : "";
        return Mappers.toDto(ticket, obtenerTransicionesPermitidas(nombreEstado));
    }

    @Transactional(readOnly = true)
    public List<TicketDto> obtenerTodos() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccesoDenegadoException("Se requiere una sesión autenticada para consultar información de tickets.");
        }
        boolean esAdmin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (!esAdmin) {
            throw new AccesoDenegadoException("Acceso restringido a administradores.");
        }
        return ticketRepository.findByActivoTrueOrderByFechaRegistroDesc().stream()
                .map(t -> Mappers.toDto(t, obtenerTransicionesPermitidas(t.getEstado().getNombre())))
                .toList();
    }

    /**
     * Conteo real de tickets activos por estado para las gráficas del panel administrador (Punto 7.2).
     */
    @Transactional(readOnly = true)
    public List<ConteoEstadoDto> obtenerConteoPorEstado() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccesoDenegadoException("Se requiere una sesión autenticada para consultar métricas de tickets.");
        }
        boolean esAdmin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (!esAdmin) {
            throw new AccesoDenegadoException("Acceso restringido a administradores.");
        }

        java.util.LinkedHashMap<String, Long> conteos = new java.util.LinkedHashMap<>();
        conteos.put(ESTADO_ABIERTO, 0L);
        conteos.put(ESTADO_REGISTRADO, 0L);
        conteos.put(ESTADO_EN_PROCESO, 0L);
        conteos.put(ESTADO_EN_PAUSA, 0L);
        conteos.put(ESTADO_RESUELTO, 0L);
        conteos.put(ESTADO_CERRADO, 0L);

        List<Object[]> filas = ticketRepository.contarTicketsPorEstado();
        if (filas != null) {
            for (Object[] fila : filas) {
                if (fila != null && fila.length >= 2 && fila[0] != null && fila[1] instanceof Number num) {
                    conteos.put(fila[0].toString(), num.longValue());
                }
            }
        }

        return conteos.entrySet().stream()
                .map(e -> new ConteoEstadoDto(e.getKey(), e.getValue()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TicketDto> obtenerMisTickets() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccesoDenegadoException("Se requiere una sesión autenticada para consultar información de tickets.");
        }
        if (!(auth.getPrincipal() instanceof UsuarioAutenticado usuarioLogueado)) {
            throw new AccesoDenegadoException("El usuario autenticado no es válido.");
        }
        return ticketRepository.findByUsuarioIdAndActivoTrueOrderByFechaRegistroDesc(usuarioLogueado.getId()).stream()
                .map(t -> Mappers.toDto(t, obtenerTransicionesPermitidas(t.getEstado().getNombre())))
                .toList();
    }

    // Punto 5.4 al 5.11 Ciclo de vida, transiciones e historial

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

        // Todos los administradores pueden ver el ticket, pero solo el asignado cambia su estado
        validarAdministradorAsignado(SecurityContextHolder.getContext().getAuthentication(), ticket);

        String estadoActual = ticket.getEstado().getNombre();
        String nuevoEstado = normalizarNombreEstado(dtoIn.getNuevoEstado());

        validarTransicion(estadoActual, nuevoEstado);

        if (ESTADO_EN_PAUSA.equalsIgnoreCase(nuevoEstado)) {
            if (dtoIn.getMotivo() == null || dtoIn.getMotivo().trim().isEmpty()) {
                throw new ReglaNegocioException("El motivo es obligatorio para cambiar el estado a 'En pausa'.");
            }
        }

        if (ESTADO_RESUELTO.equalsIgnoreCase(nuevoEstado)) {
            if (dtoIn.getCausaRaiz() == null || dtoIn.getCausaRaiz().trim().isEmpty()
                    || dtoIn.getAccionesCorrectivas() == null || dtoIn.getAccionesCorrectivas().trim().isEmpty()
                    || dtoIn.getPruebasPosteriores() == null || dtoIn.getPruebasPosteriores().trim().isEmpty()) {
                throw new ReglaNegocioException("Para resolver el ticket es obligatorio registrar la causa raíz, las acciones correctivas y las pruebas posteriores.");
            }
        }

        if (ESTADO_CERRADO.equalsIgnoreCase(nuevoEstado)) {
            if (dtoIn.getLeccionesAprendidas() == null || dtoIn.getLeccionesAprendidas().trim().isEmpty()) {
                throw new ReglaNegocioException("Para cerrar el ticket es obligatorio registrar las lecciones aprendidas.");
            }
        }

        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        Usuario usuarioOperador = resolverUsuarioOperador(auth, ticket);

        boolean esAdmin = auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        boolean esCliente = auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_CLIENTE".equals(a.getAuthority()));

        if (esAdmin) {
            if (ESTADO_RESUELTO.equalsIgnoreCase(estadoActual) && ESTADO_CERRADO.equalsIgnoreCase(nuevoEstado)) {
                throw new AccesoDenegadoException(
                        "Solo el cliente que reportó la falla puede confirmar la solución y cerrar el ticket.");
            }
            if (ESTADO_RESUELTO.equalsIgnoreCase(estadoActual) && ESTADO_EN_PROCESO.equalsIgnoreCase(nuevoEstado)) {
                throw new AccesoDenegadoException(
                        "Solo el cliente que reportó la falla puede rechazar la solución y regresar el ticket a En proceso.");
            }
        } else if (esCliente) {
            if (ticket.getUsuario() != null && ticket.getUsuario().getId() != usuarioOperador.getId()) {
                throw new AccesoDenegadoException("No tienes autorización para modificar tickets de otros usuarios.");
            }
            if (!ESTADO_RESUELTO.equalsIgnoreCase(estadoActual)) {
                throw new AccesoDenegadoException("El cliente solo puede participar en la aceptación o rechazo de la solución cuando el ticket está en estado 'Resuelto'.");
            }
        }

        EstadoTicket nuevoEstadoEntity = estadoRepository.findByNombreIgnoreCase(nuevoEstado)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró en catálogo el estado: " + nuevoEstado));

        if (historialRepository != null) {
            HistorialEstado historial = new HistorialEstado();
            historial.setTicket(ticket);
            historial.setEstadoAnterior(ticket.getEstado());
            historial.setEstadoNuevo(nuevoEstadoEntity);
            historial.setFechaHora(LocalDateTime.now());
            historial.setUsuario(usuarioOperador);
            historial.setMotivo(dtoIn.getMotivo() != null && !dtoIn.getMotivo().trim().isEmpty() ? dtoIn.getMotivo().trim() : null);
            historialRepository.save(historial);
        }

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

            if (historialRepository != null) {
                List<HistorialEstado> historialCompleto = historialRepository.findByTicketIdOrderByFechaHoraAsc(ticket.getId());
                calcularDuraciones(ticket, historialCompleto, LocalDateTime.now());
            }
        }
        if (ESTADO_CERRADO.equalsIgnoreCase(nuevoEstado)) {
            ticket.setFechaCierre(LocalDateTime.now());
            if (dtoIn.getLeccionesAprendidas() != null && !dtoIn.getLeccionesAprendidas().trim().isEmpty()) {
                ticket.setLeccionesAprendidas(dtoIn.getLeccionesAprendidas().trim());
            }
            ticket.setEncuestaHabilitada(true);
        }

        Ticket guardado = ticketRepository.save(ticket);

        // Avisos (campana y correo): si cambia el soporte, al cliente dueño; si el cliente acepta o
        // rechaza la solución por esta vía, al administrador asignado
        if (notificacionBusinessLayer != null) {
            if (esCliente && ESTADO_CERRADO.equalsIgnoreCase(nuevoEstado)) {
                notificacionBusinessLayer.notificarSolucionAceptada(guardado);
            } else if (esCliente && ESTADO_EN_PROCESO.equalsIgnoreCase(nuevoEstado)) {
                notificacionBusinessLayer.notificarSolucionRechazada(guardado, dtoIn.getMotivo());
            } else {
                notificacionBusinessLayer.notificarCambioEstado(guardado, estadoActual, nuevoEstado, dtoIn.getMotivo());
            }
        }

        return Mappers.toDto(guardado, obtenerTransicionesPermitidas(guardado.getEstado().getNombre()));
    }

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
        validarTitularidadCliente(auth, ticket, "aceptar la solución y cerrar el ticket");

        String estadoActual = ticket.getEstado().getNombre();
        if (!ESTADO_RESUELTO.equalsIgnoreCase(estadoActual)) {
            throw new ReglaNegocioException(String.format(
                    "Solo se puede aceptar la solución cuando el ticket se encuentra en estado 'Resuelto'. Estado actual: '%s'.",
                    estadoActual));
        }

        EstadoTicket estadoCerrado = estadoRepository.findByNombreIgnoreCase(ESTADO_CERRADO)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el estado 'Cerrado' en el catálogo."));

        if (historialRepository != null) {
            HistorialEstado historial = new HistorialEstado();
            historial.setTicket(ticket);
            historial.setEstadoAnterior(ticket.getEstado());
            historial.setEstadoNuevo(estadoCerrado);
            historial.setFechaHora(LocalDateTime.now());
            historial.setUsuario(cliente);
            historial.setMotivo("Solución aceptada y confirmada por el cliente.");
            historialRepository.save(historial);
        }

        ticket.setEstado(estadoCerrado);
        ticket.setFechaCierre(LocalDateTime.now());
        ticket.setLeccionesAprendidas(dtoIn.getLeccionesAprendidas().trim());
        ticket.setEncuestaHabilitada(true);

        Ticket guardado = ticketRepository.save(ticket);

        // Aviso (campana y correo) al administrador asignado
        if (notificacionBusinessLayer != null) {
            notificacionBusinessLayer.notificarSolucionAceptada(guardado);
        }

        return Mappers.toDto(guardado, Collections.emptySet());
    }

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
        validarTitularidadCliente(auth, ticket, "rechazar la solución");

        String estadoActual = ticket.getEstado().getNombre();
        if (!ESTADO_RESUELTO.equalsIgnoreCase(estadoActual)) {
            throw new ReglaNegocioException(String.format(
                    "Solo se puede rechazar la solución cuando el ticket se encuentra en estado 'Resuelto'. Estado actual: '%s'.",
                    estadoActual));
        }

        EstadoTicket estadoEnProceso = estadoRepository.findByNombreIgnoreCase(ESTADO_EN_PROCESO)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el estado 'En proceso' en el catálogo."));

        if (historialRepository != null) {
            HistorialEstado historial = new HistorialEstado();
            historial.setTicket(ticket);
            historial.setEstadoAnterior(ticket.getEstado());
            historial.setEstadoNuevo(estadoEnProceso);
            historial.setFechaHora(LocalDateTime.now());
            historial.setUsuario(cliente);
            historial.setMotivo("Solución rechazada por el cliente: " + dtoIn.getMotivo().trim());
            historialRepository.save(historial);
        }

        ticket.setEstado(estadoEnProceso);
        ticket.setEncuestaHabilitada(false);

        Ticket guardado = ticketRepository.save(ticket);

        // Aviso (campana y correo) al administrador asignado
        if (notificacionBusinessLayer != null) {
            notificacionBusinessLayer.notificarSolucionRechazada(guardado, dtoIn.getMotivo());
        }

        return Mappers.toDto(guardado, obtenerTransicionesPermitidas(ESTADO_EN_PROCESO));
    }

    @Transactional(readOnly = true)
    public List<HistorialEstadoDto> obtenerHistorialPorTicketId(int ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id: " + ticketId));

        validarAccesoConsulta(ticket);

        if (historialRepository == null) {
            return Collections.emptyList();
        }

        return historialRepository.findByTicketIdOrderByFechaHoraAsc(ticketId).stream()
                .map(Mappers::toDto)
                .toList();
    }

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

                // Asignaciones y reasignaciones de administrador: no son cambios de estado
                if (anterior.equalsIgnoreCase(nuevo)) {
                    continue;
                }

                if (fechaInicioAtencion == null && (ESTADO_REGISTRADO.equalsIgnoreCase(nuevo) || ESTADO_EN_PROCESO.equalsIgnoreCase(nuevo))) {
                    fechaInicioAtencion = h.getFechaHora();
                }

                if (ESTADO_EN_PAUSA.equalsIgnoreCase(nuevo)) {
                    inicioPausaActual = h.getFechaHora();
                }

                if (ESTADO_EN_PAUSA.equalsIgnoreCase(anterior) && inicioPausaActual != null) {
                    long pausaParcial = java.time.Duration.between(inicioPausaActual, h.getFechaHora()).toMinutes();
                    if (pausaParcial > 0) {
                        minutosEnPausa += pausaParcial;
                    }
                    inicioPausaActual = null;
                }
            }
        }

        if (fechaInicioAtencion == null) {
            fechaInicioAtencion = fechaInicio;
        }

        long duracionAtencion = Math.max(0, java.time.Duration.between(fechaInicioAtencion, fechaResolucion).toMinutes());
        long tiempoBrutoInterrupcion = Math.max(0, java.time.Duration.between(fechaInicio, fechaResolucion).toMinutes());
        long duracionInterrupcion = Math.max(0, tiempoBrutoInterrupcion - minutosEnPausa);

        ticket.setDuracionAtencionMinutos(duracionAtencion);
        ticket.setDuracionInterrupcionMinutos(duracionInterrupcion);
    }

    /**
     * Un ADMIN solo puede cambiar el estado de los tickets que tiene asignados.
     * Las reglas del cliente (aceptar o rechazar en Resuelto) se validan aparte.
     */
    private void validarAdministradorAsignado(Authentication auth, Ticket ticket) {
        if (auth == null || auth.getAuthorities().stream().noneMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
            return;
        }
        Usuario asignado = ticket.getAdministradorAsignado();
        if (asignado == null) {
            throw new AccesoDenegadoException(
                    "Este ticket aún no tiene administrador asignado; solo el administrador asignado puede cambiar su estado.");
        }
        boolean esElAsignado = auth.getPrincipal() instanceof UsuarioAutenticado sesion
                && sesion.getId() == asignado.getId();
        if (!esElAsignado) {
            throw new AccesoDenegadoException(
                    "Solo el administrador asignado (" + asignado.getNombre() + ") puede cambiar el estado de este ticket.");
        }
    }

    private void validarTitularidadCliente(Authentication auth, Ticket ticket, String accion) {
        if (auth != null) {
            boolean esAdmin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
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

    private void validarAccesoConsulta(Ticket ticket) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccesoDenegadoException("Se requiere una sesión autenticada para consultar información de tickets.");
        }

        if (!(auth.getPrincipal() instanceof UsuarioAutenticado usuarioLogueado)) {
            throw new AccesoDenegadoException("El usuario autenticado no es válido para consultar información de tickets.");
        }

        boolean esAdmin = auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (esAdmin) {
            return;
        }

        if (ticket.getUsuario() == null || ticket.getUsuario().getId() != usuarioLogueado.getId()) {
            throw new AccesoDenegadoException("No tienes permiso para consultar información de tickets de otros usuarios.");
        }
    }

    private Usuario resolverUsuarioOperador(Authentication auth, Ticket ticketReferencia) {
        if (auth != null && auth.getPrincipal() instanceof UsuarioAutenticado usuarioLogueado) {
            return usuarioRepository.findById(usuarioLogueado.getId()).orElse(null);
        }
        if (ticketReferencia != null && ticketReferencia.getUsuario() != null) {
            return ticketReferencia.getUsuario();
        }
        Usuario fallback = new Usuario();
        fallback.setId(1);
        fallback.setNombre("Usuario Sistema");
        fallback.setEmail("sistema@aragon.unam.mx");
        fallback.setRol("ADMIN");
        return fallback;
    }

    private static boolean esAdmin(UsuarioAutenticado sesion) {
        if (sesion == null) {
            return false;
        }
        return sesion.getAuthorities().stream()
                .anyMatch(a -> ("ROLE_" + ROL_ADMIN).equals(a.getAuthority()));
    }

    /**
     * Devuelve el consecutivo anterior al folio nuevo y deja reservado el siguiente. Con el repositorio
     * de consecutivos, bloquea la fila del año hasta que termine la transacción, así las creaciones
     * simultáneas esperan su turno en lugar de calcular el mismo folio.
     * El folio más alto de tickets (una consulta que recorre los folios del año) solo se lee al crear la
     * fila del año o en un reintento tras una colisión ({@code revisarTickets}), por si algún ticket se
     * registró por otra vía. Si dos creaciones crean la fila del año a la vez, la clave primaria choca y
     * agregar() reintenta.
     */
    private int reservarConsecutivo(int anio, boolean revisarTickets) {
        if (folioConsecutivoRepository == null) {
            return ticketRepository.obtenerConsecutivoMaximo(anio);
        }
        Optional<FolioConsecutivo> bloqueada = folioConsecutivoRepository.bloquearPorAnio(anio);
        FolioConsecutivo fila;
        int anterior;
        if (bloqueada.isEmpty()) {
            anterior = ticketRepository.obtenerConsecutivoMaximo(anio);
            fila = new FolioConsecutivo(anio, anterior);
        } else {
            fila = bloqueada.get();
            anterior = revisarTickets
                    ? Math.max(fila.getUltimo(), ticketRepository.obtenerConsecutivoMaximo(anio)) // se lee con la fila bloqueada
                    : fila.getUltimo();
        }
        fila.setUltimo(anterior + 1);
        folioConsecutivoRepository.saveAndFlush(fila);
        return anterior;
    }

    private Usuario elegirAdministradorAlAzar() {
        List<Usuario> admins = usuarioRepository.findByRolAndActivoTrue(ROL_ADMIN);
        if (admins.isEmpty()) {
            return null;
        }
        return admins.get(ThreadLocalRandom.current().nextInt(admins.size()));
    }
}