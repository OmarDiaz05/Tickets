package fes.proyecto.tickets.ptickets.businessLayer;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDto;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.PromedioEncuestaDto;
import fes.proyecto.tickets.ptickets.dtos.ResumenEncuestasDto;
import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.EncuestaTicket;
import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.repositories.IEncuestaTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

@ExtendWith(MockitoExtension.class)
class EncuestaBusinessLayerTest {

    @Mock
    private IEncuestaTicketRepository encuestaRepository;

    @Mock
    private ITicketRepository ticketRepository;

    private EncuestaBusinessLayer encuestaBusinessLayer;

    @BeforeEach
    void setUp() {
        encuestaBusinessLayer = new EncuestaBusinessLayer(encuestaRepository, ticketRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void autenticar(int id, String email, String rol) {
        UsuarioAutenticado principal = new UsuarioAutenticado(id, email, "hash", rol, true);
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private Ticket ticket(int id, int clienteId, String estadoNombre, boolean encuestaHabilitada) {
        Usuario cliente = new Usuario();
        cliente.setId(clienteId);
        cliente.setNombre("Cliente Titular");
        cliente.setEmail("cliente@aragon.unam.mx");
        cliente.setRol("CLIENTE");

        Usuario admin = new Usuario();
        admin.setId(99);
        admin.setNombre("Ing. Carlos Ruiz");
        admin.setRol("ADMIN");

        Ticket t = new Ticket();
        t.setId(id);
        t.setFolio("FESA-2026-001");
        t.setUsuario(cliente);
        t.setAdministradorAsignado(admin);
        t.setCategoria(new CategoriaFalla(1, "Enrutamiento"));
        t.setEstado(new EstadoTicket(6, estadoNombre, 6));
        t.setEncuestaHabilitada(encuestaHabilitada);
        t.setActivo(true);
        return t;
    }

    @Test
    @DisplayName("6.13 — Cliente titular registra encuesta de 5 estrellas con comentario en ticket cerrado")
    void registrarEncuesta_TicketCerradoYClienteTitular_GuardaYRetornaDto() {
        autenticar(10, "cliente@aragon.unam.mx", "CLIENTE");
        Ticket t = ticket(1, 10, "Cerrado", true);

        when(ticketRepository.findById(1)).thenReturn(Optional.of(t));
        when(encuestaRepository.existsByTicketId(1)).thenReturn(false);
        when(encuestaRepository.save(any(EncuestaTicket.class))).thenAnswer(inv -> {
            EncuestaTicket e = inv.getArgument(0);
            e.setId(15);
            return e;
        });

        EncuestaTicketDto dto = encuestaBusinessLayer.registrarEncuesta(
                1, new EncuestaTicketDtoIn(5, "  Excelente soporte técnico  "));

        assertEquals(15, dto.getId());
        assertEquals(1, dto.getTicketId());
        assertEquals("FESA-2026-001", dto.getTicketFolio());
        assertEquals(5, dto.getEstrellas());
        assertEquals("Excelente soporte técnico", dto.getComentario());
        assertNotNull(dto.getFecha());
        verify(encuestaRepository).save(any(EncuestaTicket.class));
    }

    @Test
    @DisplayName("6.13 — Comentario es opcional al registrar encuesta")
    void registrarEncuesta_SinComentario_PermiteComentarioNulo() {
        autenticar(10, "cliente@aragon.unam.mx", "CLIENTE");
        Ticket t = ticket(1, 10, "Cerrado", true);

        when(ticketRepository.findById(1)).thenReturn(Optional.of(t));
        when(encuestaRepository.existsByTicketId(1)).thenReturn(false);
        when(encuestaRepository.save(any(EncuestaTicket.class))).thenAnswer(inv -> inv.getArgument(0));

        EncuestaTicketDto dto = encuestaBusinessLayer.registrarEncuesta(1, new EncuestaTicketDtoIn(4, "   "));

        assertEquals(4, dto.getEstrellas());
        assertNull(dto.getComentario());
    }

    @Test
    @DisplayName("6.13 — Rechaza calificación fuera de rango (0 o 6 estrellas)")
    void registrarEncuesta_EstrellasFueraDeRango_LanzaSolicitudInvalida() {
        assertThrows(SolicitudInvalidaException.class,
                () -> encuestaBusinessLayer.registrarEncuesta(1, new EncuestaTicketDtoIn(0, null)));
        assertThrows(SolicitudInvalidaException.class,
                () -> encuestaBusinessLayer.registrarEncuesta(1, new EncuestaTicketDtoIn(6, null)));
        assertThrows(SolicitudInvalidaException.class,
                () -> encuestaBusinessLayer.registrarEncuesta(1, new EncuestaTicketDtoIn(null, "Sin nota")));
        verifyNoInteractions(encuestaRepository);
    }

    @Test
    @DisplayName("6.13 — Rechaza encuesta si el ticket no está en estado Cerrado")
    void registrarEncuesta_TicketNoCerrado_LanzaReglaNegocio() {
        autenticar(10, "cliente@aragon.unam.mx", "CLIENTE");
        Ticket t = ticket(1, 10, "Resuelto", false);
        when(ticketRepository.findById(1)).thenReturn(Optional.of(t));

        assertThrows(ReglaNegocioException.class,
                () -> encuestaBusinessLayer.registrarEncuesta(1, new EncuestaTicketDtoIn(5, "Rápido")));
        verify(encuestaRepository, never()).save(any());
    }

    @Test
    @DisplayName("6.13 — Solo permite una encuesta por ticket (rechaza duplicado con 409)")
    void registrarEncuesta_EncuestaYaExistente_LanzaReglaNegocio() {
        autenticar(10, "cliente@aragon.unam.mx", "CLIENTE");
        Ticket t = ticket(1, 10, "Cerrado", true);
        when(ticketRepository.findById(1)).thenReturn(Optional.of(t));
        when(encuestaRepository.existsByTicketId(1)).thenReturn(true);

        assertThrows(ReglaNegocioException.class,
                () -> encuestaBusinessLayer.registrarEncuesta(1, new EncuestaTicketDtoIn(3, "Segundo intento")));
        verify(encuestaRepository, never()).save(any());
    }

    @Test
    @DisplayName("6.13 — Rechaza cliente distinto al titular (protección IDOR)")
    void registrarEncuesta_OtroCliente_LanzaAccesoDenegado() {
        autenticar(20, "otro@aragon.unam.mx", "CLIENTE");
        Ticket t = ticket(1, 10, "Cerrado", true);
        when(ticketRepository.findById(1)).thenReturn(Optional.of(t));

        assertThrows(AccesoDenegadoException.class,
                () -> encuestaBusinessLayer.registrarEncuesta(1, new EncuestaTicketDtoIn(1, "Ajeno")));
        verify(encuestaRepository, never()).save(any());
    }

    @Test
    @DisplayName("6.13 — Rechaza que un administrador califique la encuesta")
    void registrarEncuesta_RolAdmin_LanzaAccesoDenegado() {
        autenticar(99, "admin@aragon.unam.mx", "ADMIN");
        Ticket t = ticket(1, 10, "Cerrado", true);
        when(ticketRepository.findById(1)).thenReturn(Optional.of(t));

        assertThrows(AccesoDenegadoException.class,
                () -> encuestaBusinessLayer.registrarEncuesta(1, new EncuestaTicketDtoIn(5, "Autocalificación")));
        verify(encuestaRepository, never()).save(any());
    }

    @Test
    @DisplayName("6.13 — Consulta de encuesta permitida a titular y admin, rechazada a terceros")
    void obtenerPorTicketId_PermisosYNoEncontrada() {
        Ticket t = ticket(1, 10, "Cerrado", true);
        EncuestaTicket encuesta = new EncuestaTicket(7, t, 5, "Muy bien", LocalDateTime.now());
        when(ticketRepository.findById(1)).thenReturn(Optional.of(t));
        when(encuestaRepository.findByTicketId(1)).thenReturn(Optional.of(encuesta));

        autenticar(10, "cliente@aragon.unam.mx", "CLIENTE");
        assertEquals(5, encuestaBusinessLayer.obtenerPorTicketId(1).getEstrellas());

        autenticar(99, "admin@aragon.unam.mx", "ADMIN");
        assertEquals(5, encuestaBusinessLayer.obtenerPorTicketId(1).getEstrellas());

        autenticar(20, "otro@aragon.unam.mx", "CLIENTE");
        assertThrows(AccesoDenegadoException.class, () -> encuestaBusinessLayer.obtenerPorTicketId(1));

        autenticar(10, "cliente@aragon.unam.mx", "CLIENTE");
        when(encuestaRepository.findByTicketId(1)).thenReturn(Optional.empty());
        assertThrows(RecursoNoEncontradoException.class, () -> encuestaBusinessLayer.obtenerPorTicketId(1));
    }

    @Test
    @DisplayName("6.14 — Promedios por categoría, por administrador y resumen solo accesibles para ADMIN")
    void promedios_SoloAdminYCalculoRedondeado() {
        autenticar(10, "cliente@aragon.unam.mx", "CLIENTE");
        assertThrows(AccesoDenegadoException.class, () -> encuestaBusinessLayer.obtenerPromediosPorCategoria());
        assertThrows(AccesoDenegadoException.class, () -> encuestaBusinessLayer.obtenerPromediosPorAdministrador());
        assertThrows(AccesoDenegadoException.class, () -> encuestaBusinessLayer.obtenerResumenPromedios());

        autenticar(99, "admin@aragon.unam.mx", "ADMIN");
        when(encuestaRepository.obtenerPromediosPorCategoria())
                .thenReturn(List.<Object[]>of(new Object[]{2, "Enrutamiento", 4.6666, 3L}));
        when(encuestaRepository.obtenerPromediosPorAdministrador())
                .thenReturn(List.<Object[]>of(new Object[]{99, "Ing. Carlos Ruiz", 4.5, 2L}));
        when(encuestaRepository.obtenerResumenGeneral())
                .thenReturn(List.<Object[]>of(new Object[]{4.6666, 3L}));

        List<PromedioEncuestaDto> porCat = encuestaBusinessLayer.obtenerPromediosPorCategoria();
        assertEquals(1, porCat.size());
        assertEquals("Enrutamiento", porCat.get(0).getNombre());
        assertEquals(4.67, porCat.get(0).getPromedioEstrellas());
        assertEquals(3L, porCat.get(0).getTotalEncuestas());

        List<PromedioEncuestaDto> porAdmin = encuestaBusinessLayer.obtenerPromediosPorAdministrador();
        assertEquals(1, porAdmin.size());
        assertEquals("Ing. Carlos Ruiz", porAdmin.get(0).getNombre());
        assertEquals(4.5, porAdmin.get(0).getPromedioEstrellas());

        ResumenEncuestasDto resumen = encuestaBusinessLayer.obtenerResumenPromedios();
        assertEquals(4.67, resumen.getPromedioGeneral());
        assertEquals(3L, resumen.getTotalEncuestas());
        assertEquals(1, resumen.getPorCategoria().size());
        assertEquals(1, resumen.getPorAdministrador().size());
    }
}
