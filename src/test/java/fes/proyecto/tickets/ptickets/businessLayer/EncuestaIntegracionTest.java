package fes.proyecto.tickets.ptickets.businessLayer;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;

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

import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDto;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.PromedioEncuestaDto;
import fes.proyecto.tickets.ptickets.dtos.ResumenEncuestasDto;
import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

@DataJpaTest
@Import(EncuestaBusinessLayer.class)
@TestPropertySource(properties = {
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class EncuestaIntegracionTest {

    @Autowired
    private EncuestaBusinessLayer encuestaBusinessLayer;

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

    private Usuario cliente1;
    private Usuario cliente2;
    private Usuario admin1;
    private Usuario admin2;
    private CategoriaFalla catConectividad;
    private CategoriaFalla catEnrutamiento;
    private Prioridad prioridadAlta;
    private EstadoTicket estadoCerrado;
    private EstadoTicket estadoResuelto;

    @BeforeEach
    void setUp() {
        cliente1 = guardarUsuario("Cliente Uno", "c1@aragon.unam.mx", "CLIENTE", null, "guid-c1");
        cliente2 = guardarUsuario("Cliente Dos", "c2@aragon.unam.mx", "CLIENTE", null, "guid-c2");
        admin1 = guardarUsuario("Admin Alpha", "a1@aragon.unam.mx", "ADMIN", "100000011", "guid-a1");
        admin2 = guardarUsuario("Admin Beta", "a2@aragon.unam.mx", "ADMIN", "100000012", "guid-a2");

        catConectividad = categoriaRepository.save(new CategoriaFalla(0, "Conectividad"));
        catEnrutamiento = categoriaRepository.save(new CategoriaFalla(0, "Enrutamiento"));
        prioridadAlta = prioridadRepository.save(new Prioridad(0, "Alta", 3));
        estadoCerrado = estadoRepository.save(new EstadoTicket(0, "Cerrado", 6));
        estadoResuelto = estadoRepository.save(new EstadoTicket(0, "Resuelto", 5));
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

    private Ticket guardarTicket(String folio, String guid, Usuario cliente, Usuario admin,
                                 CategoriaFalla categoria, EstadoTicket estado, boolean encuestaHabilitada) {
        Ticket t = new Ticket();
        t.setFolio(folio);
        t.setGuid(guid);
        t.setUsuario(cliente);
        t.setAdministradorAsignado(admin);
        t.setCategoria(categoria);
        t.setPrioridad(prioridadAlta);
        t.setEstado(estado);
        t.setDescripcion("Falla de prueba " + folio);
        t.setDesdeCuando(LocalDateTime.now().minusHours(2));
        t.setAreaAfectada("Laboratorio L4");
        t.setServicioImpactado("Red académica");
        t.setFechaRegistro(LocalDateTime.now().minusHours(1));
        t.setEncuestaHabilitada(encuestaHabilitada);
        t.setActivo(true);
        return ticketRepository.save(t);
    }

    private void autenticar(Usuario usuario) {
        UsuarioAutenticado principal = new UsuarioAutenticado(
                usuario.getId(), usuario.getEmail(), usuario.getPassword(), usuario.getRol(), usuario.isActivo());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }

    @Test
    @DisplayName("6.13 y 6.14 — Persiste encuestas reales en BD y calcula promedios exactos por categoría y administrador")
    void promediosConDatosRealesDeEncuestas() {
        Ticket t1 = guardarTicket("FESA-2026-001", "guid-t1", cliente1, admin1, catEnrutamiento, estadoCerrado, true);
        Ticket t2 = guardarTicket("FESA-2026-002", "guid-t2", cliente1, admin1, catEnrutamiento, estadoCerrado, true);
        Ticket t3 = guardarTicket("FESA-2026-003", "guid-t3", cliente2, admin2, catConectividad, estadoCerrado, true);
        Ticket tAbierto = guardarTicket("FESA-2026-004", "guid-t4", cliente2, admin2, catConectividad, estadoResuelto, false);

        // Cliente 1 califica t1 (5 estrellas) y t2 (4 estrellas) -> Enrutamiento = 4.5, Admin Alpha = 4.5
        autenticar(cliente1);
        EncuestaTicketDto e1 = encuestaBusinessLayer.registrarEncuesta(t1.getId(), new EncuestaTicketDtoIn(5, "Excelente"));
        EncuestaTicketDto e2 = encuestaBusinessLayer.registrarEncuesta(t2.getId(), new EncuestaTicketDtoIn(4, null));
        assertNotNull(e1.getId());
        assertEquals(4, e2.getEstrellas());

        // No permite segunda respuesta para el mismo ticket
        assertThrows(ReglaNegocioException.class,
                () -> encuestaBusinessLayer.registrarEncuesta(t1.getId(), new EncuestaTicketDtoIn(1, "Duplicada")));

        // Cliente 2 califica t3 (3 estrellas) -> Conectividad = 3.0, Admin Beta = 3.0
        autenticar(cliente2);
        encuestaBusinessLayer.registrarEncuesta(t3.getId(), new EncuestaTicketDtoIn(3, "Tardó un poco"));

        // No permite calificar ticket en Resuelto
        assertThrows(ReglaNegocioException.class,
                () -> encuestaBusinessLayer.registrarEncuesta(tAbierto.getId(), new EncuestaTicketDtoIn(5, "Aún no cerrado")));

        // Admin consulta promedios reales
        autenticar(admin1);
        List<PromedioEncuestaDto> porCategoria = encuestaBusinessLayer.obtenerPromediosPorCategoria();
        assertEquals(2, porCategoria.size());
        assertEquals("Enrutamiento", porCategoria.get(0).getNombre());
        assertEquals(4.5, porCategoria.get(0).getPromedioEstrellas());
        assertEquals(2L, porCategoria.get(0).getTotalEncuestas());
        assertEquals("Conectividad", porCategoria.get(1).getNombre());
        assertEquals(3.0, porCategoria.get(1).getPromedioEstrellas());
        assertEquals(1L, porCategoria.get(1).getTotalEncuestas());

        List<PromedioEncuestaDto> porAdmin = encuestaBusinessLayer.obtenerPromediosPorAdministrador();
        assertEquals(2, porAdmin.size());
        assertEquals("Admin Alpha", porAdmin.get(0).getNombre());
        assertEquals(4.5, porAdmin.get(0).getPromedioEstrellas());
        assertEquals(2L, porAdmin.get(0).getTotalEncuestas());
        assertEquals("Admin Beta", porAdmin.get(1).getNombre());
        assertEquals(3.0, porAdmin.get(1).getPromedioEstrellas());
        assertEquals(1L, porAdmin.get(1).getTotalEncuestas());

        ResumenEncuestasDto resumen = encuestaBusinessLayer.obtenerResumenPromedios();
        assertEquals(4.0, resumen.getPromedioGeneral()); // (5 + 4 + 3) / 3 = 4.0
        assertEquals(3L, resumen.getTotalEncuestas());
    }
}
