package fes.proyecto.tickets.ptickets.businessLayer;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.core.services.EmailService;
import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.HistorialEstado;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IHistorialEstadoRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

/**
 * Asignación de tickets a administradores (registro, reactivación y baja de un ADMIN)
 * y restricción del cambio de estado al administrador asignado, con la seguridad,
 * la capa de negocio y la base H2 reales. Cada prueba se revierte al terminar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AsignacionTicketsIntegracionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IUsuarioRepository usuarioRepository;

    @Autowired
    private ITicketRepository ticketRepository;

    @Autowired
    private IHistorialEstadoRepository historialRepository;

    @Autowired
    private IEstadoTicketRepository estadoRepository;

    @Autowired
    private ICategoriaFallaRepository categoriaRepository;

    @Autowired
    private IPrioridadRepository prioridadRepository;

    @MockitoBean
    private EmailService emailService;

    private Usuario cliente;
    private int consecutivo;

    @BeforeEach
    void prepararEscenario() {
        // Cada prueba arma sus propios administradores: se desactivan los que ya existen (admin fijo de prueba)
        List<Usuario> adminsPrevios = usuarioRepository.findByRolAndActivoTrue("ADMIN");
        adminsPrevios.forEach(a -> a.setActivo(false));
        usuarioRepository.saveAll(adminsPrevios);

        cliente = guardarUsuario("Cliente Asignacion", "cliente.asignacion@aragon.unam.mx", "CLIENTE", null);
    }

    // ---------- Punto 1: asignación de tickets pendientes ----------

    @Test
    void registroDeAdmin_AsignaLosTicketsPendientesYNoLosCerrados() throws Exception {
        Ticket abierto = guardarTicket("Abierto", null);
        Ticket enProceso = guardarTicket("En proceso", null);
        Ticket cerrado = guardarTicket("Cerrado", null);

        String json = """
                {"nombre":"Admin Nuevo","email":"admin.nuevo@aragon.unam.mx","password":"ClaveSegura1",
                 "rol":"ADMIN","numeroEmpleado":"100000001","guid":"guid-admin-nuevo-asignacion"}
                """;
        mockMvc.perform(post("/api/v1/usuarios").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated());

        Usuario nuevo = usuarioRepository.findByEmail("admin.nuevo@aragon.unam.mx").orElseThrow();
        assertAsignadoSinCambiarEstado(abierto.getId(), nuevo, "Abierto", AsignacionTicketBusinessLayer.MOTIVO_ASIGNACION_AUTOMATICA);
        assertAsignadoSinCambiarEstado(enProceso.getId(), nuevo, "En proceso", AsignacionTicketBusinessLayer.MOTIVO_ASIGNACION_AUTOMATICA);
        assertNull(ticketRepository.findById(cerrado.getId()).orElseThrow().getAdministradorAsignado());
        assertEquals(0, historialRepository.findByTicketIdOrderByFechaHoraAsc(cerrado.getId()).size());

        // Un correo por cada ticket asignado
        verify(emailService).enviarNotificacionAsignacion(eq(nuevo.getEmail()), eq(nuevo.getNombre()),
                eq(abierto.getFolio()), eq("Abierto"), eq(AsignacionTicketBusinessLayer.MOTIVO_ASIGNACION_AUTOMATICA));
        verify(emailService).enviarNotificacionAsignacion(eq(nuevo.getEmail()), eq(nuevo.getNombre()),
                eq(enProceso.getFolio()), eq("En proceso"), eq(AsignacionTicketBusinessLayer.MOTIVO_ASIGNACION_AUTOMATICA));
    }

    @Test
    void reactivacionDeAdmin_AsignaLosTicketsPendientes() throws Exception {
        Usuario admin = guardarUsuario("Admin Reactivado", "admin.reactivado@aragon.unam.mx", "ADMIN", "100000091");
        admin.setActivo(false);
        usuarioRepository.save(admin);
        Ticket pendiente = guardarTicket("Registrado", null);

        mockMvc.perform(patch("/api/v1/usuarios/{id}/activar", admin.getId()).with(csrf()).with(sesion(admin)))
                .andExpect(status().isOk());

        assertAsignadoSinCambiarEstado(pendiente.getId(), admin, "Registrado", AsignacionTicketBusinessLayer.MOTIVO_ASIGNACION_AUTOMATICA);
        verify(emailService).enviarNotificacionAsignacion(eq(admin.getEmail()), anyString(),
                eq(pendiente.getFolio()), eq("Registrado"), eq(AsignacionTicketBusinessLayer.MOTIVO_ASIGNACION_AUTOMATICA));
    }

    // ---------- Punto 2: solo el administrador asignado cambia el estado ----------

    @Test
    void adminAsignado_CambiaEstado_Retorna200() throws Exception {
        Usuario asignado = guardarUsuario("Admin Asignado", "admin.asignado@aragon.unam.mx", "ADMIN", "100000092");
        Ticket ticket = guardarTicket("Abierto", asignado);

        mockMvc.perform(patch("/api/v1/tickets/{id}/estado", ticket.getId()).with(csrf()).with(sesion(asignado))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nuevoEstado\":\"Registrado\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoNombre").value("Registrado"));
    }

    @Test
    void otroAdmin_CambiaEstado_Retorna403ConErrorDtoYNoCambiaNada() throws Exception {
        Usuario asignado = guardarUsuario("Admin Asignado", "admin.asignado@aragon.unam.mx", "ADMIN", "100000092");
        Usuario otro = guardarUsuario("Admin Ajeno", "admin.ajeno@aragon.unam.mx", "ADMIN", "100000093");
        Ticket ticket = guardarTicket("Abierto", asignado);

        mockMvc.perform(patch("/api/v1/tickets/{id}/estado", ticket.getId()).with(csrf()).with(sesion(otro))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nuevoEstado\":\"Registrado\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.mensaje")
                        .value("Solo el administrador asignado (Admin Asignado) puede cambiar el estado de este ticket."))
                .andExpect(jsonPath("$.fechaHora").exists());

        assertEquals("Abierto", ticketRepository.findById(ticket.getId()).orElseThrow().getEstado().getNombre());
    }

    @Test
    void otroAdmin_PuedeVerElTicketPeroSinAccionesDeEstado() throws Exception {
        Usuario asignado = guardarUsuario("Admin Asignado", "admin.asignado@aragon.unam.mx", "ADMIN", "100000092");
        Usuario otro = guardarUsuario("Admin Ajeno", "admin.ajeno@aragon.unam.mx", "ADMIN", "100000093");
        Ticket ticket = guardarTicket("En proceso", asignado);

        mockMvc.perform(get("/api/v1/tickets/{id}", ticket.getId()).with(sesion(otro)))
                .andExpect(status().isOk());

        mockMvc.perform(get("/tickets/{id}", ticket.getId()).with(sesion(otro)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Asignado a <strong>Admin Asignado</strong>")))
                .andExpect(content().string(not(containsString("prepararCambioEstado(this"))))
                .andExpect(content().string(not(containsString("id=\"modalCambioEstado\""))));

        mockMvc.perform(get("/tickets/{id}", ticket.getId()).with(sesion(asignado)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("prepararCambioEstado(this")))
                .andExpect(content().string(containsString("id=\"modalCambioEstado\"")))
                .andExpect(content().string(not(containsString("Asignado a <strong>"))));
    }

    // ---------- Punto 3: baja de un administrador ----------

    @Test
    void desactivarAdmin_ReasignaSusTicketsAbiertosYNoTocaLosCerrados() throws Exception {
        Usuario saliente = guardarUsuario("Admin Saliente", "admin.saliente@aragon.unam.mx", "ADMIN", "100000094");
        Usuario restante = guardarUsuario("Admin Restante", "admin.restante@aragon.unam.mx", "ADMIN", "100000095");
        Ticket abierto = guardarTicket("Abierto", saliente);
        Ticket enPausa = guardarTicket("En pausa", saliente);
        Ticket resuelto = guardarTicket("Resuelto", saliente);
        Ticket cerrado = guardarTicket("Cerrado", saliente);

        mockMvc.perform(delete("/api/v1/usuarios/{id}", saliente.getId()).with(csrf()).with(sesion(restante)))
                .andExpect(status().isOk());

        String motivo = AsignacionTicketBusinessLayer.MOTIVO_REASIGNACION_BAJA;
        assertAsignadoSinCambiarEstado(abierto.getId(), restante, "Abierto", motivo);
        assertAsignadoSinCambiarEstado(enPausa.getId(), restante, "En pausa", motivo);
        assertAsignadoSinCambiarEstado(resuelto.getId(), restante, "Resuelto", motivo);

        Ticket cerradoActual = ticketRepository.findById(cerrado.getId()).orElseThrow();
        assertEquals(saliente.getId(), cerradoActual.getAdministradorAsignado().getId());
        assertEquals(0, historialRepository.findByTicketIdOrderByFechaHoraAsc(cerrado.getId()).size());
        verify(emailService, times(3)).enviarNotificacionAsignacion(eq(restante.getEmail()), anyString(),
                anyString(), anyString(), eq(motivo));
    }

    @Test
    void desactivarAlUnicoAdmin_DejaSusTicketsSinAsignarYLoRegistra() throws Exception {
        Usuario unico = guardarUsuario("Admin Unico", "admin.unico@aragon.unam.mx", "ADMIN", "100000096");
        Ticket ticket = guardarTicket("En proceso", unico);

        mockMvc.perform(delete("/api/v1/usuarios/{id}", unico.getId()).with(csrf()).with(sesion(unico)))
                .andExpect(status().isOk());

        Ticket actual = ticketRepository.findById(ticket.getId()).orElseThrow();
        assertNull(actual.getAdministradorAsignado());
        assertEquals("En proceso", actual.getEstado().getNombre());

        List<HistorialEstado> historial = historialRepository.findByTicketIdOrderByFechaHoraAsc(ticket.getId());
        assertEquals(1, historial.size());
        assertEquals(AsignacionTicketBusinessLayer.MOTIVO_REASIGNACION_BAJA, historial.get(0).getMotivo());
        assertEquals(unico.getId(), historial.get(0).getUsuario().getId());
        verify(emailService, never()).enviarNotificacionAsignacion(anyString(), anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void ticketSinAsignarTrasLaBaja_SeAsignaAlRegistrarseUnNuevoAdmin() throws Exception {
        Usuario unico = guardarUsuario("Admin Unico", "admin.unico@aragon.unam.mx", "ADMIN", "100000096");
        Ticket ticket = guardarTicket("En proceso", unico);
        mockMvc.perform(delete("/api/v1/usuarios/{id}", unico.getId()).with(csrf()).with(sesion(unico)))
                .andExpect(status().isOk());

        String json = """
                {"nombre":"Admin Relevo","email":"admin.relevo@aragon.unam.mx","password":"ClaveSegura1",
                 "rol":"ADMIN","numeroEmpleado":"100000002","guid":"guid-admin-relevo-asignacion"}
                """;
        mockMvc.perform(post("/api/v1/usuarios").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated());

        Usuario relevo = usuarioRepository.findByEmail("admin.relevo@aragon.unam.mx").orElseThrow();
        assertEquals(relevo.getId(), ticketRepository.findById(ticket.getId()).orElseThrow().getAdministradorAsignado().getId());

        // Historial: baja (sin administrador) y luego asignación automática, ambos sin cambio de estado
        List<String> motivos = historialRepository.findByTicketIdOrderByFechaHoraAsc(ticket.getId()).stream()
                .map(HistorialEstado::getMotivo).toList();
        assertEquals(List.of(AsignacionTicketBusinessLayer.MOTIVO_REASIGNACION_BAJA,
                AsignacionTicketBusinessLayer.MOTIVO_ASIGNACION_AUTOMATICA), motivos);
    }

    // ---------- Utilidades ----------

    private void assertAsignadoSinCambiarEstado(int ticketId, Usuario admin, String estado, String motivo) {
        Ticket actual = ticketRepository.findById(ticketId).orElseThrow();
        assertEquals(admin.getId(), actual.getAdministradorAsignado().getId());
        assertEquals(estado, actual.getEstado().getNombre());

        List<HistorialEstado> historial = historialRepository.findByTicketIdOrderByFechaHoraAsc(ticketId);
        assertEquals(1, historial.size());
        HistorialEstado h = historial.get(0);
        assertEquals(motivo, h.getMotivo());
        assertEquals(estado, h.getEstadoAnteriorNombre());
        assertEquals(estado, h.getEstadoNuevoNombre());
        assertEquals(admin.getId(), h.getUsuario().getId());
        assertTrue(h.getFechaHora() != null);
    }

    private Usuario guardarUsuario(String nombre, String email, String rol, String numeroEmpleado) {
        Usuario u = new Usuario();
        u.setNombre(nombre);
        u.setEmail(email);
        u.setPassword("hash-no-usado");
        u.setRol(rol);
        u.setNumeroEmpleado(numeroEmpleado);
        u.setVerificado(true);
        u.setActivo(true);
        u.setFechaRegistro(LocalDateTime.now());
        u.setGuid("guid-" + email);
        return usuarioRepository.save(u);
    }

    private Ticket guardarTicket(String estado, Usuario admin) {
        EstadoTicket estadoEntity = estadoRepository.findByNombreIgnoreCase(estado).orElseThrow();
        consecutivo++;
        Ticket t = new Ticket();
        t.setFolio("FESA-2099-T" + consecutivo);
        t.setGuid("guid-ticket-asignacion-" + consecutivo);
        t.setUsuario(cliente);
        t.setAdministradorAsignado(admin);
        t.setCategoria(categoriaRepository.findByNombreIgnoreCase("Conectividad").orElseThrow());
        t.setPrioridad(prioridadRepository.findByNombreIgnoreCase("Alta").orElseThrow());
        t.setEstado(estadoEntity);
        t.setDescripcion("Falla de prueba de asignación " + consecutivo);
        t.setDesdeCuando(LocalDateTime.now().minusHours(3));
        t.setAreaAfectada("Laboratorio L4");
        t.setServicioImpactado("Red académica");
        t.setFechaRegistro(LocalDateTime.now().minusHours(2).plusMinutes(consecutivo));
        t.setActivo(true);
        return ticketRepository.save(t);
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor sesion(Usuario u) {
        return user(new UsuarioAutenticado(u.getId(), u.getEmail(), u.getPassword(), u.getRol(), true));
    }
}
