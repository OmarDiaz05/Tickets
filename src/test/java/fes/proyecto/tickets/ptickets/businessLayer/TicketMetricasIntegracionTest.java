package fes.proyecto.tickets.ptickets.businessLayer;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.TestPropertySource;

import fes.proyecto.tickets.ptickets.dtos.ConteoEstadoDto;
import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

@DataJpaTest
@Import(TicketBusinessLayer.class)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class TicketMetricasIntegracionTest {

    @Autowired
    private TicketBusinessLayer ticketBusinessLayer;

    @Autowired
    private IUsuarioRepository usuarioRepository;

    @Autowired
    private ICategoriaFallaRepository categoriaRepository;

    @Autowired
    private IPrioridadRepository prioridadRepository;

    @Autowired
    private IEstadoTicketRepository estadoRepository;

    @Autowired
    private ITicketRepository ticketRepository;

    private Usuario cliente;
    private Usuario admin;
    private CategoriaFalla categoria;
    private Prioridad prioridad;
    private EstadoTicket abierto;
    private EstadoTicket enProceso;
    private EstadoTicket enPausa;
    private EstadoTicket cerrado;

    @BeforeEach
    void setUp() {
        cliente = guardarUsuario("Cliente Metricas", "cli.met@aragon.unam.mx", "CLIENTE", null, "guid-cli-met");
        admin = guardarUsuario("Admin Metricas", "adm.met@aragon.unam.mx", "ADMIN", "100000099", "guid-adm-met");

        categoria = categoriaRepository.save(new CategoriaFalla(0, "Conectividad"));
        prioridad = prioridadRepository.save(new Prioridad(0, "Alta", 3));
        abierto = estadoRepository.save(new EstadoTicket(0, "Abierto", 1));
        estadoRepository.save(new EstadoTicket(0, "Registrado", 2));
        enProceso = estadoRepository.save(new EstadoTicket(0, "En proceso", 3));
        enPausa = estadoRepository.save(new EstadoTicket(0, "En pausa", 4));
        estadoRepository.save(new EstadoTicket(0, "Resuelto", 5));
        cerrado = estadoRepository.save(new EstadoTicket(0, "Cerrado", 6));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private Usuario guardarUsuario(String nombre, String email, String rol, String numEmp, String guid) {
        Usuario u = new Usuario();
        u.setNombre(nombre);
        u.setEmail(email);
        u.setPassword("hash");
        u.setRol(rol);
        u.setNumeroEmpleado(numEmp);
        u.setVerificado(true);
        u.setActivo(true);
        u.setFechaRegistro(LocalDateTime.now());
        u.setGuid(guid);
        return usuarioRepository.save(u);
    }

    private void guardarTicket(String folio, String guid, EstadoTicket estado, boolean activo) {
        Ticket t = new Ticket();
        t.setFolio(folio);
        t.setGuid(guid);
        t.setUsuario(cliente);
        t.setAdministradorAsignado(admin);
        t.setCategoria(categoria);
        t.setPrioridad(prioridad);
        t.setEstado(estado);
        t.setDescripcion("Incidencia " + folio);
        t.setDesdeCuando(LocalDateTime.now().minusHours(2));
        t.setAreaAfectada("Laboratorio L1");
        t.setServicioImpactado("Red");
        t.setFechaRegistro(LocalDateTime.now());
        t.setActivo(activo);
        ticketRepository.save(t);
    }

    private void autenticar(Usuario u) {
        UsuarioAutenticado principal = new UsuarioAutenticado(
                u.getId(), u.getEmail(), u.getPassword(), u.getRol(), u.isActivo());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Test
    @DisplayName("7.2 — Conteo real por estado devuelve los 6 estados en orden y excluye tickets inactivos")
    void obtenerConteoPorEstado_ConDatosReales_SoloAdmin() {
        guardarTicket("FESA-2026-M01", "guid-m1", abierto, true);
        guardarTicket("FESA-2026-M02", "guid-m2", abierto, true);
        guardarTicket("FESA-2026-M03", "guid-m3", enProceso, true);
        guardarTicket("FESA-2026-M04", "guid-m4", enPausa, true);
        guardarTicket("FESA-2026-M05", "guid-m5", cerrado, true);
        guardarTicket("FESA-2026-M06", "guid-m6", abierto, false); // inactivo: no debe contarse

        autenticar(cliente);
        assertThrows(AccesoDenegadoException.class, () -> ticketBusinessLayer.obtenerConteoPorEstado());

        autenticar(admin);
        List<ConteoEstadoDto> resultado = ticketBusinessLayer.obtenerConteoPorEstado();
        assertEquals(6, resultado.size());

        Map<String, Long> porEstado = resultado.stream()
                .collect(Collectors.toMap(ConteoEstadoDto::getEstado, ConteoEstadoDto::getTotal));
        assertEquals(2L, porEstado.get("Abierto"));
        assertEquals(0L, porEstado.get("Registrado"));
        assertEquals(1L, porEstado.get("En proceso"));
        assertEquals(1L, porEstado.get("En pausa"));
        assertEquals(0L, porEstado.get("Resuelto"));
        assertEquals(1L, porEstado.get("Cerrado"));
    }
}
