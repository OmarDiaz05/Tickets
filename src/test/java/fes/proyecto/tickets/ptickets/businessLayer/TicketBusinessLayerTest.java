package fes.proyecto.tickets.ptickets.businessLayer;

import fes.proyecto.tickets.ptickets.businessLayer.TicketBusinessLayer.ResultadoRegistro;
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
import fes.proyecto.tickets.ptickets.exceptions.RecursoDuplicadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IHistorialEstadoRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.PlatformTransactionManager;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketBusinessLayerTest {

    private static final int ID_CLIENTE = 10;
    private static final String GUID = "guid-ticket-001";
    private static final int ANIO = LocalDateTime.now().getYear();

    @Mock private ITicketRepository ticketRepository;
    @Mock private IUsuarioRepository usuarioRepository;
    @Mock private ICategoriaFallaRepository categoriaRepository;
    @Mock private IPrioridadRepository prioridadRepository;
    @Mock private IEstadoTicketRepository estadoRepository;
    @Mock private IHistorialEstadoRepository historialEstadoRepository;
    @Mock private PlatformTransactionManager transactionManager;

    private ICategoriaFallaRepository categoriaFallaRepository;
    private IEstadoTicketRepository estadoTicketRepository;

    private TicketBusinessLayer ticketBusinessLayer;
    private TicketBusinessLayer businessLayer;

    private TicketDtoIn dtoIn;
    private final EstadoTicket abierto = new EstadoTicket(1, "Abierto", 1);

    private EstadoTicket estadoAbierto;
    private EstadoTicket estadoRegistrado;
    private EstadoTicket estadoEnProceso;
    private EstadoTicket estadoEnPausa;
    private EstadoTicket estadoResuelto;
    private EstadoTicket estadoCerrado;

    private Usuario cliente;
    private Usuario admin;

    @BeforeEach
    void setUp() {
        categoriaFallaRepository = categoriaRepository;
        estadoTicketRepository = estadoRepository;

        ticketBusinessLayer = new TicketBusinessLayer(
                ticketRepository,
                usuarioRepository,
                categoriaRepository,
                prioridadRepository,
                estadoRepository,
                historialEstadoRepository,
                transactionManager
        );
        businessLayer = ticketBusinessLayer;

        dtoIn = new TicketDtoIn(1, 2, "  Sin internet en el edificio A  ",
                LocalDateTime.now().minusHours(3), " Edificio A ", " Internet ", "   ", "  " + GUID + "  ");

        estadoAbierto = new EstadoTicket(1, "Abierto", 1);
        estadoRegistrado = new EstadoTicket(2, "Registrado", 2);
        estadoEnProceso = new EstadoTicket(3, "En proceso", 3);
        estadoEnPausa = new EstadoTicket(4, "En pausa", 4);
        estadoResuelto = new EstadoTicket(5, "Resuelto", 5);
        estadoCerrado = new EstadoTicket(6, "Cerrado", 6);

        cliente = usuario(ID_CLIENTE, "Ana Lopez", "CLIENTE");

        admin = new Usuario();
        admin.setId(20);
        admin.setNombre("Admin Laura");
        admin.setEmail("laura@aragon.unam.mx");
        admin.setRol("ADMIN");
        admin.setNumeroEmpleado("EMP-001");
        admin.setVerificado(true);
        admin.setActivo(true);
    }

    private Ticket crearTicketPrueba(EstadoTicket estado, Usuario usuarioCliente) {
        Ticket t = new Ticket();
        t.setId(1);
        t.setFolio("TICK-2026-0001");
        t.setEstado(estado);
        t.setUsuario(usuarioCliente);
        t.setAdministradorAsignado(admin); // solo el admin asignado puede cambiar el estado
        t.setActivo(true);
        t.setFechaRegistro(LocalDateTime.now().minusHours(2));
        t.setDesdeCuando(LocalDateTime.now().minusHours(3));
        t.setAreaAfectada("Edificio A");
        t.setServicioImpactado("Internet");
        t.setDescripcion("Problema");
        t.setGuid("guid-test-001");
        return t;
    }

    private void autenticarComo(Usuario u, String role) {
        UsuarioAutenticado authUser = new UsuarioAutenticado(
                u.getId(), u.getEmail(), "hash", role, true);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(authUser, null, authUser.getAuthorities()));
    }

    private static Usuario usuario(int id, String nombre, String rol) {
        Usuario u = new Usuario();
        u.setId(id);
        u.setNombre(nombre);
        u.setEmail(nombre.toLowerCase().replace(' ', '.') + "@example.com");
        u.setRol(rol);
        u.setActivo(true);
        return u;
    }

    /** Catálogos, cliente y guardado listos para un registro exitoso. */
    private void prepararRegistro(List<Usuario> adminsActivos) {
        when(ticketRepository.findByGuid(GUID)).thenReturn(Optional.empty());
        when(categoriaRepository.findById(1)).thenReturn(Optional.of(new CategoriaFalla(1, "Conectividad")));
        when(prioridadRepository.findById(2)).thenReturn(Optional.of(new Prioridad(2, "Media", 2)));
        when(estadoRepository.findByNombreIgnoreCase("Abierto")).thenReturn(Optional.of(abierto));
        when(usuarioRepository.findById(ID_CLIENTE)).thenReturn(Optional.of(cliente));
        when(usuarioRepository.findByRolAndActivoTrue("ADMIN")).thenReturn(adminsActivos);
        when(ticketRepository.obtenerConsecutivoMaximo(ANIO)).thenReturn(0);
        // lenient: las pruebas de colisión reemplazan este comportamiento
        lenient().when(ticketRepository.saveAndFlush(any(Ticket.class))).thenAnswer(invocation -> {
            Ticket t = invocation.getArgument(0);
            t.setId(50);
            return t;
        });
    }

    private Ticket ticketGuardado() {
        ArgumentCaptor<Ticket> captor = ArgumentCaptor.forClass(Ticket.class);
        verify(ticketRepository, atLeastOnce()).saveAndFlush(captor.capture());
        return captor.getValue();
    }

    // ---------- creación exitosa ----------

    @Test
    void agregar_DatosValidos_CreaTicketAbiertoConFolioYUsuarioDeLaSesion() {
        prepararRegistro(List.of(usuario(20, "Carlos Admin", "ADMIN")));

        ResultadoRegistro resultado = businessLayer.agregar(dtoIn, ID_CLIENTE);

        String folioEsperado = "FESA-" + ANIO + "-001";
        assertFalse(resultado.registroPrevio());
        assertEquals(50, resultado.idDto().getId());
        assertEquals("Ticket " + folioEsperado + " creado", resultado.idDto().getMensaje());

        Ticket t = ticketGuardado();
        assertEquals(folioEsperado, t.getFolio());
        assertTrue(t.getFolio().matches("FESA-\\d{4}-[0-9A-Z]{3,}"));
        assertSame(abierto, t.getEstado());
        assertSame(cliente, t.getUsuario());
        assertEquals("Conectividad", t.getCategoria().getNombre());
        assertEquals("Media", t.getPrioridad().getNombre());
        assertNotNull(t.getFechaRegistro());
        assertTrue(ChronoUnit.SECONDS.between(t.getFechaRegistro(), LocalDateTime.now()) < 5);
        // Textos recortados y medio de transmisión vacío guardado como null
        assertEquals("Sin internet en el edificio A", t.getDescripcion());
        assertEquals("Edificio A", t.getAreaAfectada());
        assertEquals("Internet", t.getServicioImpactado());
        assertNull(t.getMedioTransmision());
        assertEquals(GUID, t.getGuid());
        assertNull(t.getFechaCierre());
    }

    @Test
    void agregar_ConsecutivoPrevio_GeneraElSiguienteFolio() {
        prepararRegistro(List.of());
        when(ticketRepository.obtenerConsecutivoMaximo(ANIO)).thenReturn(396);

        ResultadoRegistro resultado = businessLayer.agregar(dtoIn, ID_CLIENTE);

        assertEquals("FESA-" + ANIO + "-0B1", ticketGuardado().getFolio());
        assertEquals("Ticket FESA-" + ANIO + "-0B1 creado", resultado.idDto().getMensaje());
    }

    // ---------- asignación de administrador ----------

    @Test
    void agregar_UnAdminActivo_LoAsigna() {
        Usuario admin = usuario(20, "Carlos Admin", "ADMIN");
        prepararRegistro(List.of(admin));

        businessLayer.agregar(dtoIn, ID_CLIENTE);

        assertSame(admin, ticketGuardado().getAdministradorAsignado());
    }

    @Test
    void agregar_VariosAdminsActivos_AsignaUnoAlAzar() {
        List<Usuario> admins = List.of(
                usuario(20, "Carlos Admin", "ADMIN"),
                usuario(21, "Laura Admin", "ADMIN"),
                usuario(22, "Fernando Admin", "ADMIN"));
        prepararRegistro(admins);

        Set<Integer> asignados = new HashSet<>();
        for (int i = 0; i < 100; i++) {
            businessLayer.agregar(dtoIn, ID_CLIENTE);
            Usuario asignado = ticketGuardado().getAdministradorAsignado();
            assertTrue(admins.contains(asignado), "Debe asignarse uno de los admins activos");
            asignados.add(asignado.getId());
        }
        // Con 100 tickets y 3 admins, la probabilidad de no ver a alguno es despreciable
        assertEquals(Set.of(20, 21, 22), asignados);
    }

    @Test
    void agregar_SinAdminsActivos_QuedaSinAsignar() {
        prepararRegistro(List.of());

        ResultadoRegistro resultado = businessLayer.agregar(dtoIn, ID_CLIENTE);

        assertFalse(resultado.registroPrevio());
        assertNull(ticketGuardado().getAdministradorAsignado());
    }

    // ---------- idempotencia ----------

    @Test
    void agregar_GuidRepetidoDelMismoCliente_DevuelveExistenteSinCrear() {
        Ticket existente = new Ticket();
        existente.setId(7);
        existente.setFolio("FESA-" + ANIO + "-005");
        existente.setUsuario(cliente);
        when(ticketRepository.findByGuid(GUID)).thenReturn(Optional.of(existente));

        ResultadoRegistro resultado = businessLayer.agregar(dtoIn, ID_CLIENTE);

        assertTrue(resultado.registroPrevio());
        assertEquals(7, resultado.idDto().getId());
        assertEquals("Ticket FESA-" + ANIO + "-005 registrado previamente (GUID duplicado)",
                resultado.idDto().getMensaje());
        verify(ticketRepository, never()).saveAndFlush(any());
        verifyNoInteractions(categoriaRepository, prioridadRepository, estadoRepository, usuarioRepository);
    }

    @Test
    void agregar_GuidUsadoPorOtroCliente_LanzaRecursoDuplicado() {
        Ticket deOtro = new Ticket();
        deOtro.setId(8);
        deOtro.setUsuario(usuario(99, "Otro Cliente", "CLIENTE"));
        when(ticketRepository.findByGuid(GUID)).thenReturn(Optional.of(deOtro));

        assertThrows(RecursoDuplicadoException.class, () -> businessLayer.agregar(dtoIn, ID_CLIENTE));
        verify(ticketRepository, never()).saveAndFlush(any());
    }

    // ---------- catálogos inexistentes ----------

    @Test
    void agregar_CategoriaInexistente_LanzaSolicitudInvalida() {
        dtoIn.setCategoriaId(99);
        when(ticketRepository.findByGuid(GUID)).thenReturn(Optional.empty());
        when(categoriaRepository.findById(99)).thenReturn(Optional.empty());

        SolicitudInvalidaException ex =
                assertThrows(SolicitudInvalidaException.class, () -> businessLayer.agregar(dtoIn, ID_CLIENTE));
        assertEquals("La categoría con id 99 no existe", ex.getMessage());
        verify(ticketRepository, never()).saveAndFlush(any());
    }

    @Test
    void agregar_PrioridadInexistente_LanzaSolicitudInvalida() {
        dtoIn.setPrioridadId(99);
        when(ticketRepository.findByGuid(GUID)).thenReturn(Optional.empty());
        when(categoriaRepository.findById(1)).thenReturn(Optional.of(new CategoriaFalla(1, "Conectividad")));
        when(prioridadRepository.findById(99)).thenReturn(Optional.empty());

        SolicitudInvalidaException ex =
                assertThrows(SolicitudInvalidaException.class, () -> businessLayer.agregar(dtoIn, ID_CLIENTE));
        assertEquals("La prioridad con id 99 no existe", ex.getMessage());
        verify(ticketRepository, never()).saveAndFlush(any());
    }

    @Test
    void agregar_SinEstadoAbiertoEnCatalogo_LanzaIllegalState() {
        when(ticketRepository.findByGuid(GUID)).thenReturn(Optional.empty());
        when(categoriaRepository.findById(1)).thenReturn(Optional.of(new CategoriaFalla(1, "Conectividad")));
        when(prioridadRepository.findById(2)).thenReturn(Optional.of(new Prioridad(2, "Media", 2)));
        when(estadoRepository.findByNombreIgnoreCase("Abierto")).thenReturn(Optional.empty());

        assertThrows(IllegalStateException.class, () -> businessLayer.agregar(dtoIn, ID_CLIENTE));
        verify(ticketRepository, never()).saveAndFlush(any());
    }

    // ---------- colisión de folio ----------

    @Test
    void agregar_ColisionDeFolio_ReintentaUnaVezConElSiguienteFolio() {
        prepararRegistro(List.of());
        // Otro ticket tomó el 001 entre el cálculo y el INSERT
        when(ticketRepository.obtenerConsecutivoMaximo(ANIO)).thenReturn(0, 1);
        doThrow(new DataIntegrityViolationException("duplicate key folio"))
                .doAnswer(invocation -> {
                    Ticket t = invocation.getArgument(0);
                    t.setId(51);
                    return t;
                })
                .when(ticketRepository).saveAndFlush(any(Ticket.class));

        ResultadoRegistro resultado = businessLayer.agregar(dtoIn, ID_CLIENTE);

        assertEquals(51, resultado.idDto().getId());
        assertEquals("Ticket FESA-" + ANIO + "-002 creado", resultado.idDto().getMensaje());
        verify(ticketRepository, times(2)).saveAndFlush(any(Ticket.class));
        // Cada intento corre en su propia transacción: el primero se revierte
        verify(transactionManager, times(2)).getTransaction(any());
        verify(transactionManager, times(1)).rollback(any());
    }

    @Test
    void agregar_ColisionEnAmbosIntentos_PropagaLaExcepcion() {
        prepararRegistro(List.of());
        doThrow(new DataIntegrityViolationException("duplicate key folio"))
                .when(ticketRepository).saveAndFlush(any(Ticket.class));

        assertThrows(DataIntegrityViolationException.class, () -> businessLayer.agregar(dtoIn, ID_CLIENTE));
        verify(ticketRepository, times(2)).saveAndFlush(any(Ticket.class));
    }
    // =========================================================================
    // Apartado 5.4 — Transiciones Permitidas y Saltos Rechazados
    // =========================================================================

    @Test
    @DisplayName("5.4 — Transición permitida: Abierto -> Registrado")
    void transicionPermitida_AbiertoARegistrado() {
        assertTrue(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_ABIERTO, TicketBusinessLayer.ESTADO_REGISTRADO));
        ticketBusinessLayer.validarTransicion(
                TicketBusinessLayer.ESTADO_ABIERTO, TicketBusinessLayer.ESTADO_REGISTRADO);
    }

    @Test
    @DisplayName("5.4 — Transición permitida: Registrado -> En proceso")
    void transicionPermitida_RegistradoAEnProceso() {
        assertTrue(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_REGISTRADO, TicketBusinessLayer.ESTADO_EN_PROCESO));
        ticketBusinessLayer.validarTransicion(
                TicketBusinessLayer.ESTADO_REGISTRADO, TicketBusinessLayer.ESTADO_EN_PROCESO);
    }

    @Test
    @DisplayName("5.4 — Transiciones permitidas desde En proceso: En pausa y Resuelto")
    void transicionPermitida_DesdeEnProceso() {
        assertTrue(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_EN_PROCESO, TicketBusinessLayer.ESTADO_EN_PAUSA));
        assertTrue(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_EN_PROCESO, TicketBusinessLayer.ESTADO_RESUELTO));

        ticketBusinessLayer.validarTransicion(
                TicketBusinessLayer.ESTADO_EN_PROCESO, TicketBusinessLayer.ESTADO_EN_PAUSA);
        ticketBusinessLayer.validarTransicion(
                TicketBusinessLayer.ESTADO_EN_PROCESO, TicketBusinessLayer.ESTADO_RESUELTO);
    }

    @Test
    @DisplayName("5.4 — Transición permitida: En pausa -> En proceso")
    void transicionPermitida_EnPausaAEnProceso() {
        assertTrue(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_EN_PAUSA, TicketBusinessLayer.ESTADO_EN_PROCESO));
        ticketBusinessLayer.validarTransicion(
                TicketBusinessLayer.ESTADO_EN_PAUSA, TicketBusinessLayer.ESTADO_EN_PROCESO);
    }

    @Test
    @DisplayName("5.4 — Transiciones permitidas desde Resuelto: Cerrado y En proceso")
    void transicionPermitida_DesdeResuelto() {
        assertTrue(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_RESUELTO, TicketBusinessLayer.ESTADO_CERRADO));
        assertTrue(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_RESUELTO, TicketBusinessLayer.ESTADO_EN_PROCESO));

        ticketBusinessLayer.validarTransicion(
                TicketBusinessLayer.ESTADO_RESUELTO, TicketBusinessLayer.ESTADO_CERRADO);
        ticketBusinessLayer.validarTransicion(
                TicketBusinessLayer.ESTADO_RESUELTO, TicketBusinessLayer.ESTADO_EN_PROCESO);
    }

    @Test
    @DisplayName("5.4 — Salto inválido rechazado: Abierto -> En proceso (no puede saltarse Registrado)")
    void saltoInvalido_AbiertoAEnProceso_Rechazado() {
        assertFalse(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_ABIERTO, TicketBusinessLayer.ESTADO_EN_PROCESO));

        ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                ticketBusinessLayer.validarTransicion(
                        TicketBusinessLayer.ESTADO_ABIERTO, TicketBusinessLayer.ESTADO_EN_PROCESO));

        assertTrue(ex.getMessage().contains("Salto de estado rechazado"));
    }

    @Test
    @DisplayName("5.4 — Salto inválido rechazado: Abierto -> Resuelto")
    void saltoInvalido_AbiertoAResuelto_Rechazado() {
        assertFalse(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_ABIERTO, TicketBusinessLayer.ESTADO_RESUELTO));

        assertThrows(ReglaNegocioException.class, () ->
                ticketBusinessLayer.validarTransicion(
                        TicketBusinessLayer.ESTADO_ABIERTO, TicketBusinessLayer.ESTADO_RESUELTO));
    }

    @Test
    @DisplayName("5.4 — Salto inválido rechazado: Abierto -> Cerrado")
    void saltoInvalido_AbiertoACerrado_Rechazado() {
        assertFalse(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_ABIERTO, TicketBusinessLayer.ESTADO_CERRADO));

        assertThrows(ReglaNegocioException.class, () ->
                ticketBusinessLayer.validarTransicion(
                        TicketBusinessLayer.ESTADO_ABIERTO, TicketBusinessLayer.ESTADO_CERRADO));
    }

    @Test
    @DisplayName("5.4 — Salto inválido rechazado: Registrado -> Resuelto")
    void saltoInvalido_RegistradoAResuelto_Rechazado() {
        assertFalse(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_REGISTRADO, TicketBusinessLayer.ESTADO_RESUELTO));

        assertThrows(ReglaNegocioException.class, () ->
                ticketBusinessLayer.validarTransicion(
                        TicketBusinessLayer.ESTADO_REGISTRADO, TicketBusinessLayer.ESTADO_RESUELTO));
    }

    @Test
    @DisplayName("5.4 — Salto inválido rechazado: En pausa -> Cerrado")
    void saltoInvalido_EnPausaACerrado_Rechazado() {
        assertFalse(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_EN_PAUSA, TicketBusinessLayer.ESTADO_CERRADO));

        assertThrows(ReglaNegocioException.class, () ->
                ticketBusinessLayer.validarTransicion(
                        TicketBusinessLayer.ESTADO_EN_PAUSA, TicketBusinessLayer.ESTADO_CERRADO));
    }

    @Test
    @DisplayName("5.4 — Estado Cerrado es terminal: no permite transiciones salientes")
    void estadoCerradoTerminal_NoPermiteTransiciones() {
        assertFalse(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_CERRADO, TicketBusinessLayer.ESTADO_ABIERTO));
        assertFalse(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_CERRADO, TicketBusinessLayer.ESTADO_EN_PROCESO));

        ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                ticketBusinessLayer.validarTransicion(
                        TicketBusinessLayer.ESTADO_CERRADO, TicketBusinessLayer.ESTADO_EN_PROCESO));

        assertTrue(ex.getMessage().contains("Ninguno (estado terminal)"));
    }

    @Test
    @DisplayName("5.4 — Transición al mismo estado es rechazada")
    void transicionAMismoEstado_Rechazada() {
        assertFalse(ticketBusinessLayer.esTransicionPermitida(
                TicketBusinessLayer.ESTADO_EN_PROCESO, TicketBusinessLayer.ESTADO_EN_PROCESO));

        ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                ticketBusinessLayer.validarTransicion(
                        TicketBusinessLayer.ESTADO_EN_PROCESO, TicketBusinessLayer.ESTADO_EN_PROCESO));

        assertTrue(ex.getMessage().contains("ya se encuentra en el estado"));
    }

    @Test
    @DisplayName("5.4 — Estados nulos o vacíos lanzan SolicitudInvalidaException")
    void estadosNulosOVacios_LanzanSolicitudInvalidaException() {
        assertThrows(SolicitudInvalidaException.class, () ->
                ticketBusinessLayer.validarTransicion(null, TicketBusinessLayer.ESTADO_REGISTRADO));

        assertThrows(SolicitudInvalidaException.class, () ->
                ticketBusinessLayer.validarTransicion("", TicketBusinessLayer.ESTADO_REGISTRADO));

        assertThrows(SolicitudInvalidaException.class, () ->
                ticketBusinessLayer.validarTransicion(TicketBusinessLayer.ESTADO_ABIERTO, null));

        assertThrows(SolicitudInvalidaException.class, () ->
                ticketBusinessLayer.validarTransicion(TicketBusinessLayer.ESTADO_ABIERTO, "   "));
    }

    @Test
    @DisplayName("5.4 — Estado de origen desconocido lanza SolicitudInvalidaException")
    void estadoDesconocido_LanzaSolicitudInvalidaException() {
        assertThrows(SolicitudInvalidaException.class, () ->
                ticketBusinessLayer.validarTransicion("EstadoInexistente", TicketBusinessLayer.ESTADO_REGISTRADO));
    }

    @Test
    @DisplayName("5.4 — Obtener transiciones permitidas devuelve el conjunto exacto")
    void obtenerTransicionesPermitidas_RetornaConjuntoCorrecto() {
        assertEquals(Set.of(TicketBusinessLayer.ESTADO_REGISTRADO),
                ticketBusinessLayer.obtenerTransicionesPermitidas(TicketBusinessLayer.ESTADO_ABIERTO));

        assertEquals(Set.of(TicketBusinessLayer.ESTADO_EN_PAUSA, TicketBusinessLayer.ESTADO_RESUELTO),
                ticketBusinessLayer.obtenerTransicionesPermitidas(TicketBusinessLayer.ESTADO_EN_PROCESO));

        assertEquals(Set.of(),
                ticketBusinessLayer.obtenerTransicionesPermitidas(TicketBusinessLayer.ESTADO_CERRADO));
    }

    @Test
    @DisplayName("5.4 — Insensibilidad a mayúsculas/minúsculas y espacios")
    void normalizacionCaseInsensitive() {
        assertTrue(ticketBusinessLayer.esTransicionPermitida("abierto", "REGISTRADO"));
        ticketBusinessLayer.validarTransicion("  Abierto  ", "registrado");
    }

    // =========================================================================
    // Apartado 5.5 — Cambiar Estado, Exigir Motivo en Pausa, Rechazar Saltos y Roles
    // =========================================================================

    @Test
    @DisplayName("5.5 — Cambio de estado exitoso: Registrado -> En proceso por Administrador")
    void cambiarEstado_RegistradoAEnProceso_Admin_Exitoso() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoRegistrado, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(estadoTicketRepository.findByNombreIgnoreCase("En proceso")).thenReturn(Optional.of(estadoEnProceso));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("En proceso");
            dtoIn.setMotivo("Atendiendo la falla técnica");

            TicketDto resultado = ticketBusinessLayer.cambiarEstado(1, dtoIn);

            assertNotNull(resultado);
            assertEquals("En proceso", resultado.getEstadoNombre());
            verify(historialEstadoRepository).save(any(HistorialEstado.class));
            verify(ticketRepository).save(ticket);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.5 — Salto inválido en cambiarEstado lanza ReglaNegocioException")
    void cambiarEstado_SaltoInvalido_LanzaReglaNegocioException() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoAbierto, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("En proceso"); // Salto inválido desde Abierto

            ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                    ticketBusinessLayer.cambiarEstado(1, dtoIn));

            assertTrue(ex.getMessage().contains("Salto de estado rechazado"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.5 — Pasar a 'En pausa' sin motivo es rechazado con ReglaNegocioException")
    void cambiarEstado_EnPausaSinMotivo_LanzaReglaNegocioException() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            CambioEstadoDtoIn dtoInSinMotivo = new CambioEstadoDtoIn();
            dtoInSinMotivo.setNuevoEstado("En pausa");
            dtoInSinMotivo.setMotivo(null); // Sin motivo

            ReglaNegocioException ex1 = assertThrows(ReglaNegocioException.class, () ->
                    ticketBusinessLayer.cambiarEstado(1, dtoInSinMotivo));
            assertTrue(ex1.getMessage().contains("El motivo es obligatorio para cambiar el estado a 'En pausa'"));

            dtoInSinMotivo.setMotivo("   "); // Espacios en blanco
            ReglaNegocioException ex2 = assertThrows(ReglaNegocioException.class, () ->
                    ticketBusinessLayer.cambiarEstado(1, dtoInSinMotivo));
            assertTrue(ex2.getMessage().contains("El motivo es obligatorio para cambiar el estado a 'En pausa'"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.5 — Pasar a 'En pausa' con motivo obligatorio es exitoso")
    void cambiarEstado_EnPausaConMotivo_Exitoso() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(estadoTicketRepository.findByNombreIgnoreCase("En pausa")).thenReturn(Optional.of(estadoEnPausa));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("En pausa");
            dtoIn.setMotivo("Esperando refacción de switch troncal");

            TicketDto resultado = ticketBusinessLayer.cambiarEstado(1, dtoIn);

            assertEquals("En pausa", resultado.getEstadoNombre());
            verify(historialEstadoRepository).save(any(HistorialEstado.class));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.5 — Administrador intentando cerrar (Resuelto -> Cerrado) es denegado (corresponde al cliente)")
    void cambiarEstado_AdminIntentandoCerrarResuelto_LanzaAccesoDenegado() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoResuelto, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("Cerrado");
            dtoIn.setLeccionesAprendidas("Lecciones aprendidas");

            AccesoDenegadoException ex = assertThrows(AccesoDenegadoException.class, () ->
                    ticketBusinessLayer.cambiarEstado(1, dtoIn));

            assertTrue(ex.getMessage().contains("Solo el cliente que reportó la falla puede confirmar la solución y cerrar el ticket"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.5 — Cliente puede confirmar la solución y cerrar su ticket (Resuelto -> Cerrado)")
    void cambiarEstado_ClienteCierraSuTicketResuelto_Exitoso() {
        autenticarComo(cliente, "CLIENTE");
        try {
            Ticket ticket = crearTicketPrueba(estadoResuelto, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(estadoTicketRepository.findByNombreIgnoreCase("Cerrado")).thenReturn(Optional.of(estadoCerrado));
            when(usuarioRepository.findById(10)).thenReturn(Optional.of(cliente));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("Cerrado");
            dtoIn.setLeccionesAprendidas("Monitorear el puerto secundario regularmente.");

            TicketDto resultado = ticketBusinessLayer.cambiarEstado(1, dtoIn);

            assertEquals("Cerrado", resultado.getEstadoNombre());
            assertTrue(resultado.isEncuestaHabilitada());
            assertNotNull(resultado.getFechaCierre());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.5 — Cliente intentando cambiar estados operativos (ej. En proceso -> En pausa) es denegado")
    void cambiarEstado_ClienteIntentandoPausar_LanzaAccesoDenegado() {
        autenticarComo(cliente, "CLIENTE");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(usuarioRepository.findById(10)).thenReturn(Optional.of(cliente));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("En pausa");
            dtoIn.setMotivo("Quiero pausar el ticket");

            AccesoDenegadoException ex = assertThrows(AccesoDenegadoException.class, () ->
                    ticketBusinessLayer.cambiarEstado(1, dtoIn));

            assertTrue(ex.getMessage().contains("El cliente solo puede participar"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.5 — Ticket no encontrado lanza RecursoNoEncontradoException (404)")
    void cambiarEstado_TicketNoEncontrado_LanzaRecursoNoEncontradoException() {
        when(ticketRepository.findById(999)).thenReturn(Optional.empty());

        CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
        dtoIn.setNuevoEstado("Registrado");

        assertThrows(RecursoNoEncontradoException.class, () ->
                ticketBusinessLayer.cambiarEstado(999, dtoIn));
    }

    @Test
    @DisplayName("5.5 — Ticket inactivo lanza ReglaNegocioException (409)")
    void cambiarEstado_TicketInactivo_LanzaReglaNegocioException() {
        Ticket ticketInactivo = crearTicketPrueba(estadoAbierto, cliente);
        ticketInactivo.setActivo(false);

        when(ticketRepository.findById(1)).thenReturn(Optional.of(ticketInactivo));

        CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
        dtoIn.setNuevoEstado("Registrado");

        ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                ticketBusinessLayer.cambiarEstado(1, dtoIn));

        assertTrue(ex.getMessage().contains("inactivo o cancelado"));
    }

    // =========================================================================
    // Apartado 5.6 — Historial de Estados (historial_estados)
    // =========================================================================

    @Test
    @DisplayName("5.6 — Consultar historial de estados devuelve cronología ordenada y completa")
    void obtenerHistorial_TicketExiste_DevuelveHistorialOrdenado() {
        autenticarComo(cliente, "CLIENTE");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            HistorialEstado h1 = new HistorialEstado(1, ticket, null, estadoAbierto, LocalDateTime.now().minusMinutes(60), cliente, "Apertura");
            HistorialEstado h2 = new HistorialEstado(2, ticket, estadoAbierto, estadoRegistrado, LocalDateTime.now().minusMinutes(40), admin, "Asignación");
            HistorialEstado h3 = new HistorialEstado(3, ticket, estadoRegistrado, estadoEnProceso, LocalDateTime.now().minusMinutes(20), admin, "Iniciando atención");

            when(historialEstadoRepository.findByTicketIdOrderByFechaHoraAsc(1)).thenReturn(List.of(h1, h2, h3));

            List<HistorialEstadoDto> historial = ticketBusinessLayer.obtenerHistorialPorTicketId(1);

            assertNotNull(historial);
            assertEquals(3, historial.size());
            assertEquals("Abierto", historial.get(0).getEstadoNuevo());
            assertEquals("Registrado", historial.get(1).getEstadoNuevo());
            assertEquals("En proceso", historial.get(2).getEstadoNuevo());
            assertEquals("Iniciando atención", historial.get(2).getMotivo());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.6 — Cliente intentando consultar historial de ticket ajeno lanza AccesoDenegadoException")
    void obtenerHistorial_ClienteViendoTicketAjeno_LanzaAccesoDenegado() {
        Usuario otroCliente = new Usuario();
        otroCliente.setId(99);
        otroCliente.setEmail("otro@aragon.unam.mx");

        autenticarComo(cliente, "CLIENTE"); // id=10
        try {
            Ticket ticketAjeno = crearTicketPrueba(estadoEnProceso, otroCliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticketAjeno));

            assertThrows(AccesoDenegadoException.class, () ->
                    ticketBusinessLayer.obtenerHistorialPorTicketId(1));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.6 — Administrador puede consultar historial de cualquier ticket")
    void obtenerHistorial_AdminViendoCualquierTicket_Exitoso() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(historialEstadoRepository.findByTicketIdOrderByFechaHoraAsc(1)).thenReturn(List.of(
                    new HistorialEstado(1, ticket, null, estadoAbierto, LocalDateTime.now(), cliente, "Apertura")
            ));

            List<HistorialEstadoDto> historial = ticketBusinessLayer.obtenerHistorialPorTicketId(1);

            assertEquals(1, historial.size());
            assertEquals("Abierto", historial.get(0).getEstadoNuevo());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.6 — Consultar historial de ticket inexistente lanza RecursoNoEncontradoException")
    void obtenerHistorial_TicketNoExiste_LanzaRecursoNoEncontrado() {
        when(ticketRepository.findById(999)).thenReturn(Optional.empty());

        assertThrows(RecursoNoEncontradoException.class, () ->
                ticketBusinessLayer.obtenerHistorialPorTicketId(999));
    }

    // =========================================================================
    // Apartado 5.7 — Diagnóstico al Resolver y Lecciones Aprendidas al Cerrar
    // =========================================================================

    @Test
    @DisplayName("5.7 — Pasar a Resuelto sin causa raíz es rechazado con ReglaNegocioException")
    void cambiarEstado_AResuelto_SinCausaRaiz_LanzaReglaNegocioException() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("Resuelto");
            dtoIn.setCausaRaiz(null); // Sin causa raíz
            dtoIn.setAccionesCorrectivas("Reemplazo de patch cord");
            dtoIn.setPruebasPosteriores("Ping exitoso");

            ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                    ticketBusinessLayer.cambiarEstado(1, dtoIn));

            assertTrue(ex.getMessage().contains("obligatorio registrar la causa raíz, las acciones correctivas y las pruebas posteriores"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.7 — Pasar a Resuelto sin acciones correctivas es rechazado con ReglaNegocioException")
    void cambiarEstado_AResuelto_SinAccionesCorrectivas_LanzaReglaNegocioException() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("Resuelto");
            dtoIn.setCausaRaiz("Falla en conector RJ45");
            dtoIn.setAccionesCorrectivas("   "); // Vacío
            dtoIn.setPruebasPosteriores("Ping exitoso");

            ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                    ticketBusinessLayer.cambiarEstado(1, dtoIn));

            assertTrue(ex.getMessage().contains("obligatorio registrar la causa raíz, las acciones correctivas y las pruebas posteriores"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.7 — Pasar a Resuelto sin pruebas posteriores es rechazado con ReglaNegocioException")
    void cambiarEstado_AResuelto_SinPruebasPosteriores_LanzaReglaNegocioException() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("Resuelto");
            dtoIn.setCausaRaiz("Falla en conector RJ45");
            dtoIn.setAccionesCorrectivas("Reemplazo de conector");
            dtoIn.setPruebasPosteriores(""); // Vacío

            ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                    ticketBusinessLayer.cambiarEstado(1, dtoIn));

            assertTrue(ex.getMessage().contains("obligatorio registrar la causa raíz, las acciones correctivas y las pruebas posteriores"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.7 — Pasar a Resuelto con causa raíz, acciones correctivas y pruebas es exitoso")
    void cambiarEstado_AResuelto_ConCamposCompletos_Exitoso() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(estadoTicketRepository.findByNombreIgnoreCase("Resuelto")).thenReturn(Optional.of(estadoResuelto));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("Resuelto");
            dtoIn.setCausaRaiz("Desconfiguración de VLAN en puerto de acceso");
            dtoIn.setAccionesCorrectivas("Reasignación de VLAN 100 y guardado en memoria flash");
            dtoIn.setPruebasPosteriores("Comprobación de DHCP y conectividad ICMP con gateway");

            TicketDto resultado = ticketBusinessLayer.cambiarEstado(1, dtoIn);

            assertEquals("Resuelto", resultado.getEstadoNombre());
            assertEquals("Desconfiguración de VLAN en puerto de acceso", resultado.getCausaRaiz());
            assertEquals("Reasignación de VLAN 100 y guardado en memoria flash", resultado.getAccionesCorrectivas());
            assertEquals("Comprobación de DHCP y conectividad ICMP con gateway", resultado.getPruebasPosteriores());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.7 — Pasar a Cerrado sin lecciones aprendidas es rechazado con ReglaNegocioException")
    void cambiarEstado_ACerrado_SinLeccionesAprendidas_LanzaReglaNegocioException() {
        autenticarComo(cliente, "CLIENTE");
        try {
            Ticket ticket = crearTicketPrueba(estadoResuelto, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("Cerrado");
            dtoIn.setLeccionesAprendidas(null); // Sin lecciones aprendidas

            ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                    ticketBusinessLayer.cambiarEstado(1, dtoIn));

            assertTrue(ex.getMessage().contains("obligatorio registrar las lecciones aprendidas"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.7 — Pasar a Cerrado con lecciones aprendidas es exitoso")
    void cambiarEstado_ACerrado_ConLeccionesAprendidas_Exitoso() {
        autenticarComo(cliente, "CLIENTE");
        try {
            Ticket ticket = crearTicketPrueba(estadoResuelto, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(estadoTicketRepository.findByNombreIgnoreCase("Cerrado")).thenReturn(Optional.of(estadoCerrado));
            when(usuarioRepository.findById(10)).thenReturn(Optional.of(cliente));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("Cerrado");
            dtoIn.setLeccionesAprendidas("Documentar cambios de topología en el inventario antes de aplicarlos.");

            TicketDto resultado = ticketBusinessLayer.cambiarEstado(1, dtoIn);

            assertEquals("Cerrado", resultado.getEstadoNombre());
            assertEquals("Documentar cambios de topología en el inventario antes de aplicarlos.", resultado.getLeccionesAprendidas());
            assertTrue(resultado.isEncuestaHabilitada());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    // =========================================================================
    // Apartado 5.8 — Cálculo de Duraciones (Interrupción y Atención)
    // =========================================================================

    @Test
    @DisplayName("5.8 — Cálculo de duraciones sin pausas")
    void calcularDuraciones_SinPausas_CalculaCorrectamente() {
        LocalDateTime t0 = LocalDateTime.of(2026, 11, 29, 10, 0, 0); // Apertura
        LocalDateTime t1 = LocalDateTime.of(2026, 11, 29, 10, 5, 0); // Registrado
        LocalDateTime t2 = LocalDateTime.of(2026, 11, 29, 10, 15, 0); // En proceso
        LocalDateTime tResuelto = LocalDateTime.of(2026, 11, 29, 11, 5, 0); // Resuelto (+65 min desde t0, +60 min desde t1)

        Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
        ticket.setFechaRegistro(t0);

        List<HistorialEstado> historial = List.of(
                new HistorialEstado(1, ticket, null, estadoAbierto, t0, cliente, "Apertura"),
                new HistorialEstado(2, ticket, estadoAbierto, estadoRegistrado, t1, admin, "Asignado"),
                new HistorialEstado(3, ticket, estadoRegistrado, estadoEnProceso, t2, admin, "En atención")
        );

        ticketBusinessLayer.calcularDuraciones(ticket, historial, tResuelto);

        assertEquals(60L, ticket.getDuracionAtencionMinutos());
        assertEquals(65L, ticket.getDuracionInterrupcionMinutos());
    }

    @Test
    @DisplayName("5.8 — Cálculo de duraciones deduciendo períodos 'En pausa'")
    void calcularDuraciones_ConPausa_DescuentaMinutosPausados() {
        LocalDateTime t0 = LocalDateTime.of(2026, 11, 29, 10, 0, 0); // Apertura
        LocalDateTime t1 = LocalDateTime.of(2026, 11, 29, 10, 10, 0); // En proceso
        LocalDateTime tPausa = LocalDateTime.of(2026, 11, 29, 10, 30, 0); // Entrada a En pausa
        LocalDateTime tReanudacion = LocalDateTime.of(2026, 11, 29, 11, 0, 0); // Reanudado a En proceso (30 min pausa)
        LocalDateTime tResuelto = LocalDateTime.of(2026, 11, 29, 11, 30, 0); // Resuelto (90 min total bruto)

        Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
        ticket.setFechaRegistro(t0);

        List<HistorialEstado> historial = List.of(
                new HistorialEstado(1, ticket, null, estadoAbierto, t0, cliente, "Apertura"),
                new HistorialEstado(2, ticket, estadoAbierto, estadoEnProceso, t1, admin, "Inicio atención"),
                new HistorialEstado(3, ticket, estadoEnProceso, estadoEnPausa, tPausa, admin, "Falta refacción"),
                new HistorialEstado(4, ticket, estadoEnPausa, estadoEnProceso, tReanudacion, admin, "Refacción instalada")
        );

        ticketBusinessLayer.calcularDuraciones(ticket, historial, tResuelto);

        // Duración atención: 10:10 a 11:30 = 80 min
        assertEquals(80L, ticket.getDuracionAtencionMinutos());
        // Duración interrupción: (10:00 a 11:30 = 90 min) - 30 min pausa = 60 min
        assertEquals(60L, ticket.getDuracionInterrupcionMinutos());
    }

    @Test
    @DisplayName("5.8 — Al resolver ticket mediante cambiarEstado se persisten duraciones calculadas")
    void cambiarEstado_AResuelto_CalculaYPersisteDuraciones() {
        LocalDateTime t0 = LocalDateTime.now().minusMinutes(90);
        LocalDateTime t1 = LocalDateTime.now().minusMinutes(75);

        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            ticket.setFechaRegistro(t0);

            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(estadoTicketRepository.findByNombreIgnoreCase("Resuelto")).thenReturn(Optional.of(estadoResuelto));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(invocation -> invocation.getArgument(0));

            HistorialEstado h1 = new HistorialEstado(1, ticket, null, estadoAbierto, t0, cliente, "Apertura");
            HistorialEstado h2 = new HistorialEstado(2, ticket, estadoAbierto, estadoEnProceso, t1, admin, "Atención");
            when(historialEstadoRepository.findByTicketIdOrderByFechaHoraAsc(1)).thenReturn(List.of(h1, h2));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("Resuelto");
            dtoIn.setCausaRaiz("Caída de enlace MPLS por corte de fibra");
            dtoIn.setAccionesCorrectivas("Activación de enlace redundante por microondas");
            dtoIn.setPruebasPosteriores("Tráfico restablecido y verificado mediante ping y traceroute");

            TicketDto resultado = ticketBusinessLayer.cambiarEstado(1, dtoIn);

            assertEquals("Resuelto", resultado.getEstadoNombre());
            assertNotNull(resultado.getDuracionAtencionMinutos());
            assertNotNull(resultado.getDuracionInterrupcionMinutos());
            assertTrue(resultado.getDuracionAtencionMinutos() >= 74L);
            assertTrue(resultado.getDuracionInterrupcionMinutos() >= 89L);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    // =========================================================================
    // Apartado 5.11 — Aceptar o Rechazar Solución por el Cliente
    // =========================================================================

    @Test
    @DisplayName("5.11 — Cliente titular acepta solución: Resuelto -> Cerrado y habilita encuesta")
    void aceptarSolucion_ClienteTitular_PasaACerradoYHabilitaEncuesta() {
        autenticarComo(cliente, "CLIENTE");
        try {
            Ticket ticket = crearTicketPrueba(estadoResuelto, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(estadoTicketRepository.findByNombreIgnoreCase("Cerrado")).thenReturn(Optional.of(estadoCerrado));
            when(usuarioRepository.findById(10)).thenReturn(Optional.of(cliente));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            AceptarSolucionDtoIn dtoIn = new AceptarSolucionDtoIn("Servicio verificado correctamente.");

            TicketDto resultado = ticketBusinessLayer.aceptarSolucion(1, dtoIn);

            assertEquals("Cerrado", resultado.getEstadoNombre());
            assertTrue(resultado.isEncuestaHabilitada());
            assertNotNull(resultado.getFechaCierre());
            assertEquals("Servicio verificado correctamente.", resultado.getLeccionesAprendidas());
            verify(historialEstadoRepository).save(any(HistorialEstado.class));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.11 — Aceptar solución cuando el ticket no está en Resuelto lanza ReglaNegocioException")
    void aceptarSolucion_TicketNoEnResuelto_LanzaReglaNegocioException() {
        autenticarComo(cliente, "CLIENTE");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnProceso, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(usuarioRepository.findById(10)).thenReturn(Optional.of(cliente));

            AceptarSolucionDtoIn dtoIn = new AceptarSolucionDtoIn("Todo bien");

            ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                    ticketBusinessLayer.aceptarSolucion(1, dtoIn));

            assertTrue(ex.getMessage().contains("Solo se puede aceptar la solución cuando el ticket se encuentra en estado 'Resuelto'"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.11 — Administrador intentando aceptar solución lanza AccesoDenegadoException")
    void aceptarSolucion_AdminIntentandoAceptar_LanzaAccesoDenegado() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoResuelto, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            AceptarSolucionDtoIn dtoIn = new AceptarSolucionDtoIn("Lecciones aprendidas");

            AccesoDenegadoException ex = assertThrows(AccesoDenegadoException.class, () ->
                    ticketBusinessLayer.aceptarSolucion(1, dtoIn));

            assertTrue(ex.getMessage().contains("Solo el cliente que reportó la falla"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.11 — Cliente ajeno intentando aceptar solución lanza AccesoDenegadoException")
    void aceptarSolucion_ClienteAjeno_LanzaAccesoDenegado() {
        Usuario otroCliente = new Usuario();
        otroCliente.setId(99);
        otroCliente.setEmail("otro@aragon.unam.mx");

        autenticarComo(cliente, "CLIENTE"); // id=10
        try {
            Ticket ticketAjeno = crearTicketPrueba(estadoResuelto, otroCliente); // dueño=99
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticketAjeno));
            when(usuarioRepository.findById(10)).thenReturn(Optional.of(cliente));

            AceptarSolucionDtoIn dtoIn = new AceptarSolucionDtoIn("Lecciones aprendidas");

            assertThrows(AccesoDenegadoException.class, () ->
                    ticketBusinessLayer.aceptarSolucion(1, dtoIn));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.11 — Aceptar solución sin lecciones aprendidas lanza ReglaNegocioException")
    void aceptarSolucion_SinLecciones_LanzaReglaNegocioException() {
        AceptarSolucionDtoIn dtoIn = new AceptarSolucionDtoIn("   ");

        assertThrows(ReglaNegocioException.class, () ->
                ticketBusinessLayer.aceptarSolucion(1, dtoIn));
    }

    @Test
    @DisplayName("5.11 — Cliente titular rechaza solución: Resuelto -> En proceso con motivo obligatorio")
    void rechazarSolucion_ClienteTitular_PasaAEnProcesoConMotivo() {
        autenticarComo(cliente, "CLIENTE");
        try {
            Ticket ticket = crearTicketPrueba(estadoResuelto, cliente);
            ticket.setEncuestaHabilitada(true);

            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(estadoTicketRepository.findByNombreIgnoreCase("En proceso")).thenReturn(Optional.of(estadoEnProceso));
            when(usuarioRepository.findById(10)).thenReturn(Optional.of(cliente));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            RechazarSolucionDtoIn dtoIn = new RechazarSolucionDtoIn("El servicio web continúa inaccesible desde el rack de pruebas.");

            TicketDto resultado = ticketBusinessLayer.rechazarSolucion(1, dtoIn);

            assertEquals("En proceso", resultado.getEstadoNombre());
            assertFalse(resultado.isEncuestaHabilitada());
            verify(historialEstadoRepository).save(any(HistorialEstado.class));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.11 — Rechazar solución sin motivo es rechazado con ReglaNegocioException")
    void rechazarSolucion_SinMotivo_LanzaReglaNegocioException() {
        RechazarSolucionDtoIn dtoIn = new RechazarSolucionDtoIn("   ");

        ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                ticketBusinessLayer.rechazarSolucion(1, dtoIn));

        assertTrue(ex.getMessage().contains("El motivo del rechazo es obligatorio para regresar el ticket a 'En proceso'"));
    }

    @Test
    @DisplayName("5.11 — Rechazar solución cuando el ticket no está en Resuelto lanza ReglaNegocioException")
    void rechazarSolucion_TicketNoEnResuelto_LanzaReglaNegocioException() {
        autenticarComo(cliente, "CLIENTE");
        try {
            Ticket ticket = crearTicketPrueba(estadoEnPausa, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(usuarioRepository.findById(10)).thenReturn(Optional.of(cliente));

            RechazarSolucionDtoIn dtoIn = new RechazarSolucionDtoIn("No funciona");

            ReglaNegocioException ex = assertThrows(ReglaNegocioException.class, () ->
                    ticketBusinessLayer.rechazarSolucion(1, dtoIn));

            assertTrue(ex.getMessage().contains("Solo se puede rechazar la solución cuando el ticket se encuentra en estado 'Resuelto'"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.11 — Administrador intentando rechazar solución lanza AccesoDenegadoException")
    void rechazarSolucion_AdminIntentandoRechazar_LanzaAccesoDenegado() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticket = crearTicketPrueba(estadoResuelto, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            RechazarSolucionDtoIn dtoIn = new RechazarSolucionDtoIn("Motivo");

            AccesoDenegadoException ex = assertThrows(AccesoDenegadoException.class, () ->
                    ticketBusinessLayer.rechazarSolucion(1, dtoIn));

            assertTrue(ex.getMessage().contains("Solo el cliente que reportó la falla"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.11 — Cliente ajeno intentando rechazar solución lanza AccesoDenegadoException")
    void rechazarSolucion_ClienteAjeno_LanzaAccesoDenegado() {
        Usuario otroCliente = new Usuario();
        otroCliente.setId(99);
        otroCliente.setEmail("otro@aragon.unam.mx");

        autenticarComo(cliente, "CLIENTE"); // id=10
        try {
            Ticket ticketAjeno = crearTicketPrueba(estadoResuelto, otroCliente); // dueño=99
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticketAjeno));
            when(usuarioRepository.findById(10)).thenReturn(Optional.of(cliente));

            RechazarSolucionDtoIn dtoIn = new RechazarSolucionDtoIn("Motivo de rechazo");

            assertThrows(AccesoDenegadoException.class, () ->
                    ticketBusinessLayer.rechazarSolucion(1, dtoIn));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    // =========================================================================
    // Control de acceso y prevención de IDOR en obtenerPorId
    // =========================================================================

    @Test
    @DisplayName("IDOR — Cliente consultando su propio ticket obtiene el DTO exitosamente (HTTP 200)")
    void obtenerPorId_ClienteConsultandoSuPropioTicket_Exitoso() {
        autenticarComo(cliente, "CLIENTE"); // id=10
        try {
            Ticket ticketPropio = crearTicketPrueba(estadoRegistrado, cliente); // usuario id=10
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticketPropio));

            TicketDto resultado = ticketBusinessLayer.obtenerPorId(1);

            assertNotNull(resultado);
            assertEquals(1, resultado.getId());
            assertEquals("TICK-2026-0001", resultado.getFolio());
            assertEquals("Registrado", resultado.getEstadoNombre());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("IDOR — Cliente consultando ticket ajeno lanza AccesoDenegadoException (HTTP 403)")
    void obtenerPorId_ClienteConsultandoTicketAjeno_LanzaAccesoDenegado() {
        Usuario otroCliente = new Usuario();
        otroCliente.setId(99);
        otroCliente.setNombre("Otro Cliente");
        otroCliente.setEmail("otro@aragon.unam.mx");

        autenticarComo(cliente, "CLIENTE"); // id=10
        try {
            Ticket ticketAjeno = crearTicketPrueba(estadoRegistrado, otroCliente); // usuario id=99
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticketAjeno));

            AccesoDenegadoException ex = assertThrows(AccesoDenegadoException.class, () ->
                    ticketBusinessLayer.obtenerPorId(1));

            assertTrue(ex.getMessage().contains("No tienes permiso para consultar información de tickets de otros usuarios"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("IDOR — Administrador consultando cualquier ticket obtiene el DTO exitosamente (HTTP 200)")
    void obtenerPorId_AdminConsultandoCualquierTicket_Exitoso() {
        autenticarComo(admin, "ADMIN"); // id=20
        try {
            Ticket ticketDeCliente = crearTicketPrueba(estadoRegistrado, cliente); // usuario id=10
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticketDeCliente));

            TicketDto resultado = ticketBusinessLayer.obtenerPorId(1);

            assertNotNull(resultado);
            assertEquals(1, resultado.getId());
            assertEquals("TICK-2026-0001", resultado.getFolio());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("IDOR — Consulta de ticket inexistente lanza RecursoNoEncontradoException (HTTP 404)")
    void obtenerPorId_TicketInexistente_LanzaRecursoNoEncontrado() {
        when(ticketRepository.findById(999)).thenReturn(Optional.empty());

        RecursoNoEncontradoException ex = assertThrows(RecursoNoEncontradoException.class, () ->
                ticketBusinessLayer.obtenerPorId(999));

        assertTrue(ex.getMessage().contains("No se encontró el ticket con id: 999"));
    }

    @Test
    @DisplayName("IDOR — Consulta sin Authentication lanza AccesoDenegadoException")
    void obtenerPorId_SinAuthentication_LanzaAccesoDenegado() {
        SecurityContextHolder.clearContext();
        Ticket ticket = crearTicketPrueba(estadoRegistrado, cliente);
        when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

        AccesoDenegadoException ex = assertThrows(AccesoDenegadoException.class, () ->
                ticketBusinessLayer.obtenerPorId(1));

        assertTrue(ex.getMessage().contains("Se requiere una sesión autenticada para consultar información de tickets"));
    }

    @Test
    @DisplayName("IDOR — Principal que no es UsuarioAutenticado lanza AccesoDenegadoException")
    void obtenerPorId_PrincipalNoUsuarioAutenticado_LanzaAccesoDenegado() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("usuarioInvalidoString", null,
                        List.of(new SimpleGrantedAuthority("ROLE_CLIENTE"))));
        try {
            Ticket ticket = crearTicketPrueba(estadoRegistrado, cliente);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            AccesoDenegadoException ex = assertThrows(AccesoDenegadoException.class, () ->
                    ticketBusinessLayer.obtenerPorId(1));

            assertTrue(ex.getMessage().contains("El usuario autenticado no es válido para consultar información de tickets"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("IDOR — Ticket sin propietario consultado por cliente lanza AccesoDenegadoException")
    void obtenerPorId_TicketSinPropietario_Cliente_LanzaAccesoDenegado() {
        autenticarComo(cliente, "CLIENTE");
        try {
            Ticket ticketSinPropietario = crearTicketPrueba(estadoRegistrado, null);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticketSinPropietario));

            AccesoDenegadoException ex = assertThrows(AccesoDenegadoException.class, () ->
                    ticketBusinessLayer.obtenerPorId(1));

            assertTrue(ex.getMessage().contains("No tienes permiso para consultar información de tickets de otros usuarios"));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("IDOR — Ticket sin propietario consultado por administrador es permitido (HTTP 200)")
    void obtenerPorId_TicketSinPropietario_Admin_Exitoso() {
        autenticarComo(admin, "ADMIN");
        try {
            Ticket ticketSinPropietario = crearTicketPrueba(estadoRegistrado, null);
            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticketSinPropietario));

            TicketDto resultado = ticketBusinessLayer.obtenerPorId(1);

            assertNotNull(resultado);
            assertEquals(1, resultado.getId());
            assertEquals("TICK-2026-0001", resultado.getFolio());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
