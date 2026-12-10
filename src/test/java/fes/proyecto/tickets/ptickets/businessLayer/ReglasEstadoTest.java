package fes.proyecto.tickets.ptickets.businessLayer;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.mockito.ArgumentMatchers.any;
import org.mockito.Mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import fes.proyecto.tickets.ptickets.dtos.CambioEstadoDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.HistorialEstado;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IHistorialEstadoRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

/**
 * Apartado 5.9 — Pruebas unitarias de las reglas de estados:
 * 1. Transición permitida (todas las combinaciones válidas del ciclo de vida).
 * 2. Salto de estado rechazado (combinaciones inválidas que violan el flujo).
 * 3. Pausa sin motivo rechazada (validación estricta de motivo obligatorio).
 */
@ExtendWith(MockitoExtension.class)
class ReglasEstadoTest {

    @Mock
    private ITicketRepository ticketRepository;

    @Mock
    private IEstadoTicketRepository estadoTicketRepository;

    @Mock
    private IHistorialEstadoRepository historialEstadoRepository;

    @Mock
    private IUsuarioRepository usuarioRepository;

    @Mock
    private ICategoriaFallaRepository categoriaFallaRepository;

    @Mock
    private IPrioridadRepository prioridadRepository;

    private TicketBusinessLayer ticketBusinessLayer;

    private Usuario admin;
    private Usuario cliente;
    private EstadoTicket estadoEnProceso;
    private EstadoTicket estadoEnPausa;

    @BeforeEach
    void setUp() {
        ticketBusinessLayer = new TicketBusinessLayer(
                ticketRepository,
                estadoTicketRepository,
                historialEstadoRepository,
                usuarioRepository,
                categoriaFallaRepository,
                prioridadRepository
        );

        admin = new Usuario();
        admin.setId(1);
        admin.setNombre("Administrador");
        admin.setEmail("admin@aragon.unam.mx");
        admin.setRol("ADMIN");
        admin.setActivo(true);

        cliente = new Usuario();
        cliente.setId(2);
        cliente.setNombre("Cliente");
        cliente.setEmail("cliente@aragon.unam.mx");
        cliente.setRol("CLIENTE");
        cliente.setActivo(true);

        estadoEnProceso = new EstadoTicket(3, "En proceso", 3);
        estadoEnPausa = new EstadoTicket(4, "En pausa", 4);
    }

    private void autenticarComoAdmin() {
        UsuarioAutenticado authUser = new UsuarioAutenticado(
                admin.getId(), admin.getEmail(), "hash", "ADMIN", true);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(authUser, null, authUser.getAuthorities()));
    }

    // =========================================================================
    // 1. REGLA: Transición permitida
    // =========================================================================

    @ParameterizedTest(name = "5.9 — Transición permitida válida: {0} -> {1}")
    @CsvSource({
            "Abierto, Registrado",
            "Registrado, En proceso",
            "En proceso, En pausa",
            "En proceso, Resuelto",
            "En pausa, En proceso",
            "Resuelto, Cerrado",
            "Resuelto, En proceso"
    })
    void regla1_transicionPermitida(String estadoOrigen, String estadoDestino) {
        assertTrue(ticketBusinessLayer.esTransicionPermitida(estadoOrigen, estadoDestino),
                () -> String.format("La transición de '%s' a '%s' debe ser permitida", estadoOrigen, estadoDestino));

        assertDoesNotThrow(() -> ticketBusinessLayer.validarTransicion(estadoOrigen, estadoDestino),
                () -> String.format("validarTransicion no debe lanzar excepción para '%s' -> '%s'", estadoOrigen, estadoDestino));
    }

    // =========================================================================
    // 2. REGLA: Salto de estado rechazado
    // =========================================================================

    @ParameterizedTest(name = "5.9 — Salto de estado rechazado: {0} -> {1}")
    @CsvSource({
            "Abierto, En proceso",
            "Abierto, En pausa",
            "Abierto, Resuelto",
            "Abierto, Cerrado",
            "Registrado, Abierto",
            "Registrado, En pausa",
            "Registrado, Resuelto",
            "Registrado, Cerrado",
            "En proceso, Abierto",
            "En proceso, Registrado",
            "En proceso, Cerrado",
            "En pausa, Abierto",
            "En pausa, Registrado",
            "En pausa, Resuelto",
            "En pausa, Cerrado",
            "Resuelto, Abierto",
            "Resuelto, Registrado",
            "Resuelto, En pausa",
            "Cerrado, Abierto",
            "Cerrado, Registrado",
            "Cerrado, En proceso",
            "Cerrado, En pausa",
            "Cerrado, Resuelto",
            "Abierto, Abierto",
            "En proceso, En proceso",
            "Cerrado, Cerrado"
    })
    void regla2_saltoDeEstadoRechazado(String estadoOrigen, String estadoDestino) {
        assertFalse(ticketBusinessLayer.esTransicionPermitida(estadoOrigen, estadoDestino),
                () -> String.format("La transición de '%s' a '%s' debe ser rechazada", estadoOrigen, estadoDestino));

        ReglaNegocioException ex = assertThrows(ReglaNegocioException.class,
                () -> ticketBusinessLayer.validarTransicion(estadoOrigen, estadoDestino),
                () -> String.format("Debe lanzar ReglaNegocioException para '%s' -> '%s'", estadoOrigen, estadoDestino));

        assertTrue(ex.getMessage().contains("Salto de estado rechazado")
                        || ex.getMessage().contains("ya se encuentra en el estado"),
                "El mensaje debe indicar la infracción de la regla de negocio");
    }

    // =========================================================================
    // 3. REGLA: Pausa sin motivo rechazada
    // =========================================================================

    @ParameterizedTest(name = "5.9 — Pausa sin motivo rechazada con valor: ''{0}''")
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t", "\n"})
    void regla3_pausaSinMotivoRechazada(String motivoInvalido) {
        autenticarComoAdmin();
        try {
            Ticket ticket = new Ticket();
            ticket.setId(1);
            ticket.setFolio("TICK-2026-0001");
            ticket.setEstado(estadoEnProceso);
            ticket.setUsuario(cliente);
            ticket.setAdministradorAsignado(admin); // solo el admin asignado cambia el estado
            ticket.setActivo(true);

            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("En pausa");
            dtoIn.setMotivo(motivoInvalido);

            ReglaNegocioException ex = assertThrows(ReglaNegocioException.class,
                    () -> ticketBusinessLayer.cambiarEstado(1, dtoIn));

            assertEquals("El motivo es obligatorio para cambiar el estado a 'En pausa'.", ex.getMessage());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("5.9 — Pausa con motivo válido es aceptada")
    void regla3_pausaConMotivoValido_Aceptada() {
        autenticarComoAdmin();
        try {
            Ticket ticket = new Ticket();
            ticket.setId(1);
            ticket.setFolio("TICK-2026-0001");
            ticket.setEstado(estadoEnProceso);
            ticket.setUsuario(cliente);
            ticket.setAdministradorAsignado(admin); // solo el admin asignado cambia el estado
            ticket.setActivo(true);

            when(ticketRepository.findById(1)).thenReturn(Optional.of(ticket));
            when(estadoTicketRepository.findByNombreIgnoreCase("En pausa")).thenReturn(Optional.of(estadoEnPausa));
            when(ticketRepository.save(any(Ticket.class))).thenAnswer(inv -> inv.getArgument(0));

            CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
            dtoIn.setNuevoEstado("En pausa");
            dtoIn.setMotivo("Esperando reemplazo de transceptor SFP por parte del proveedor");

            TicketDto resultado = ticketBusinessLayer.cambiarEstado(1, dtoIn);

            assertEquals("En pausa", resultado.getEstadoNombre());
            verify(historialEstadoRepository).save(any(HistorialEstado.class));
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    @Test
    @DisplayName("Duraciones — una reasignación de administrador durante la pausa no corta el conteo de la pausa")
    void calcularDuraciones_IgnoraRegistrosDeAsignacionSinCambioDeEstado() {
        LocalDateTime t0 = LocalDateTime.of(2026, 1, 10, 8, 0);
        EstadoTicket abierto = new EstadoTicket(1, "Abierto", 1);
        EstadoTicket registrado = new EstadoTicket(2, "Registrado", 2);

        Ticket ticket = new Ticket();
        ticket.setFechaRegistro(t0);

        List<HistorialEstado> historial = List.of(
                historial(abierto, registrado, t0.plusMinutes(10), null),
                historial(registrado, estadoEnProceso, t0.plusMinutes(20), null),
                historial(estadoEnProceso, estadoEnPausa, t0.plusMinutes(30), "Esperando refacción"),
                historial(estadoEnPausa, estadoEnPausa, t0.plusMinutes(40), "Reasignación por baja del administrador"),
                historial(estadoEnPausa, estadoEnProceso, t0.plusMinutes(60), null));

        ticketBusinessLayer.calcularDuraciones(ticket, historial, t0.plusMinutes(100));

        // Pausa completa de 30 minutos (30 a 60) descontada de la interrupción; atención desde Registrado
        assertEquals(70L, ticket.getDuracionInterrupcionMinutos());
        assertEquals(90L, ticket.getDuracionAtencionMinutos());
    }

    private static HistorialEstado historial(EstadoTicket anterior, EstadoTicket nuevo, LocalDateTime fecha, String motivo) {
        HistorialEstado h = new HistorialEstado();
        h.setEstadoAnterior(anterior);
        h.setEstadoNuevo(nuevo);
        h.setFechaHora(fecha);
        h.setMotivo(motivo);
        return h;
    }
}
