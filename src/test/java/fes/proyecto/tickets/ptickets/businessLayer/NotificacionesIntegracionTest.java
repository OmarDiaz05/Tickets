package fes.proyecto.tickets.ptickets.businessLayer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.Notificacion;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.INotificacionRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

/**
 * Campana de notificaciones: cada evento crea el aviso correcto para el destinatario correcto,
 * y los endpoints trabajan siempre sobre el usuario de la sesión. Seguridad, capa de negocio
 * y H2 reales; cada prueba se revierte al terminar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NotificacionesIntegracionTest {

    private static final String API = "/api/v1/notificaciones";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IUsuarioRepository usuarioRepository;

    @Autowired
    private ITicketRepository ticketRepository;

    @Autowired
    private INotificacionRepository notificacionRepository;

    @Autowired
    private IEstadoTicketRepository estadoRepository;

    @Autowired
    private ICategoriaFallaRepository categoriaRepository;

    @Autowired
    private IPrioridadRepository prioridadRepository;

    private Usuario cliente;
    private Usuario admin;
    private int consecutivo;

    @BeforeEach
    void prepararEscenario() {
        // Un único administrador activo para que la asignación al azar sea predecible
        List<Usuario> adminsPrevios = usuarioRepository.findByRolAndActivoTrue("ADMIN");
        adminsPrevios.forEach(a -> a.setActivo(false));
        usuarioRepository.saveAll(adminsPrevios);

        cliente = guardarUsuario("Cliente Campana", "cliente.campana@aragon.unam.mx", "CLIENTE", null);
        admin = guardarUsuario("Admin Campana", "admin.campana@aragon.unam.mx", "ADMIN", "100000071");
    }

    // ---------- Eventos ----------

    @Test
    void crearTicket_NotificaAlAdminAsignado() throws Exception {
        String json = """
                {"categoriaId": %d, "prioridadId": %d, "descripcion": "Sin enlace en el laboratorio",
                 "desdeCuando": "%s", "areaAfectada": "Laboratorio L3", "servicioImpactado": "Internet",
                 "guid": "%s"}
                """.formatted(categoriaRepository.findByNombreIgnoreCase("DNS").orElseThrow().getId(),
                prioridadRepository.findByNombreIgnoreCase("Media").orElseThrow().getId(),
                LocalDateTime.now().minusMinutes(30).withNano(0), UUID.randomUUID());

        mockMvc.perform(post("/api/v1/tickets").with(csrf()).with(sesion(cliente))
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated());

        Ticket creado = ticketRepository.findByUsuarioIdAndActivoTrueOrderByFechaRegistroDesc(cliente.getId()).get(0);
        List<Notificacion> delAdmin = notificacionesDe(admin);
        assertEquals(1, delAdmin.size());
        assertEquals("Ticket asignado: " + creado.getFolio(), delAdmin.get(0).getTitulo());
        assertTrue(delAdmin.get(0).getMensaje().contains("Nuevo ticket registrado"));
        assertEquals(creado.getId(), delAdmin.get(0).getTicket().getId());
        assertFalse(delAdmin.get(0).isLeida());
        assertEquals(0, notificacionesDe(cliente).size());
    }

    @Test
    void asignacionAutomaticaYBajaDeAdmin_NotificanAlAdminQueRecibe() throws Exception {
        Ticket pendiente = guardarTicket("Abierto", null);
        String json = """
                {"nombre":"Admin Campana Dos","email":"admin.campana2@aragon.unam.mx","password":"ClaveSegura1",
                 "rol":"ADMIN","numeroEmpleado":"100000003","guid":"guid-admin-campana-2"}
                """;
        mockMvc.perform(post("/api/v1/usuarios").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated());
        Usuario segundo = usuarioRepository.findByEmail("admin.campana2@aragon.unam.mx").orElseThrow();

        // El ticket pendiente quedó con alguno de los dos administradores activos, que recibe el aviso
        Ticket asignado = ticketRepository.findById(pendiente.getId()).orElseThrow();
        Usuario receptor = asignado.getAdministradorAsignado();
        List<Notificacion> delReceptor = notificacionesDelTicket(receptor, pendiente);
        assertEquals(1, delReceptor.size());
        assertTrue(delReceptor.get(0).getMensaje().contains("Asignación automática"));

        // Al dar de baja a quien lo recibió, el otro administrador recibe el aviso de reasignación
        Usuario otro = receptor.getId() == admin.getId() ? segundo : admin;
        mockMvc.perform(delete("/api/v1/usuarios/{id}", receptor.getId()).with(csrf()).with(sesion(otro)))
                .andExpect(status().isOk());
        List<Notificacion> delOtro = notificacionesDelTicket(otro, pendiente);
        assertEquals(1, delOtro.size());
        assertEquals("Ticket asignado: " + pendiente.getFolio(), delOtro.get(0).getTitulo());
        assertTrue(delOtro.get(0).getMensaje().contains("Reasignación por baja del administrador"));
    }

    @Test
    void cambioDeEstado_NotificaAlClienteDueno() throws Exception {
        Ticket ticket = guardarTicket("Abierto", admin);

        mockMvc.perform(patch("/api/v1/tickets/{id}/estado", ticket.getId()).with(csrf()).with(sesion(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nuevoEstado\":\"Registrado\"}"))
                .andExpect(status().isOk());

        List<Notificacion> delCliente = notificacionesDe(cliente);
        assertEquals(1, delCliente.size());
        assertEquals("Tu ticket " + ticket.getFolio() + " está Registrado", delCliente.get(0).getTitulo());
        assertEquals("Cambió de 'Abierto' a 'Registrado'.", delCliente.get(0).getMensaje());
        assertEquals(0, notificacionesDe(admin).size());
    }

    @Test
    void comentario_NotificaALaOtraParte() throws Exception {
        Ticket ticket = guardarTicket("En proceso", admin);

        mockMvc.perform(post("/api/v1/tickets/{id}/comentarios", ticket.getId()).with(csrf()).with(sesion(cliente))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"texto\":\"Sigue sin conexión\"}"))
                .andExpect(status().isCreated());
        List<Notificacion> delAdmin = notificacionesDe(admin);
        assertEquals(1, delAdmin.size());
        assertEquals("Nuevo comentario en " + ticket.getFolio(), delAdmin.get(0).getTitulo());
        assertEquals("Cliente Campana: Sigue sin conexión", delAdmin.get(0).getMensaje());
        assertEquals(0, notificacionesDe(cliente).size());

        mockMvc.perform(post("/api/v1/tickets/{id}/comentarios", ticket.getId()).with(csrf()).with(sesion(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"texto\":\"Revisando el switch\"}"))
                .andExpect(status().isCreated());
        List<Notificacion> delCliente = notificacionesDe(cliente);
        assertEquals(1, delCliente.size());
        assertEquals("Admin Campana: Revisando el switch", delCliente.get(0).getMensaje());
        assertEquals(1, notificacionesDe(admin).size());
    }

    @Test
    void solucionAceptadaYRechazada_NotificanAlAdminAsignado() throws Exception {
        Ticket rechazado = guardarTicket("Resuelto", admin);
        mockMvc.perform(post("/api/v1/tickets/{id}/rechazar-solucion", rechazado.getId()).with(csrf()).with(sesion(cliente))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Persiste la falla\"}"))
                .andExpect(status().isOk());

        Ticket aceptado = guardarTicket("Resuelto", admin);
        mockMvc.perform(post("/api/v1/tickets/{id}/aceptar-solucion", aceptado.getId()).with(csrf()).with(sesion(cliente))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"leccionesAprendidas\":\"Revisar cableado\"}"))
                .andExpect(status().isOk());

        List<Notificacion> delAdmin = notificacionesDe(admin);
        assertEquals(2, delAdmin.size());
        assertEquals("Solución aceptada: " + aceptado.getFolio(), delAdmin.get(0).getTitulo());
        assertEquals("Solución rechazada: " + rechazado.getFolio(), delAdmin.get(1).getTitulo());
        assertTrue(delAdmin.get(1).getMensaje().endsWith("Motivo: Persiste la falla"));
        assertEquals(0, notificacionesDe(cliente).size());
    }

    // ---------- Endpoints de la campana ----------

    @Test
    void listarYContar_SoloDelUsuarioDeLaSesionYMasRecientesPrimero() throws Exception {
        guardarNotificacion(cliente, "Primera", LocalDateTime.now().minusHours(3), false);
        guardarNotificacion(cliente, "Segunda", LocalDateTime.now().minusMinutes(5), false);
        guardarNotificacion(cliente, "Leída", LocalDateTime.now().minusDays(2), true);
        guardarNotificacion(admin, "Del admin", LocalDateTime.now(), false);

        mockMvc.perform(get(API + "/no-leidas/conteo").with(sesion(cliente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cantidad").value(2));

        mockMvc.perform(get(API).param("page", "0").param("size", "10").with(sesion(cliente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElementos").value(3))
                .andExpect(jsonPath("$.contenido.length()").value(3))
                .andExpect(jsonPath("$.contenido[0].titulo").value("Segunda"))
                .andExpect(jsonPath("$.contenido[0].fechaRelativa").value("hace 5 min"))
                .andExpect(jsonPath("$.contenido[1].titulo").value("Primera"))
                .andExpect(jsonPath("$.contenido[1].fechaRelativa").value("hace 3 h"))
                .andExpect(jsonPath("$.contenido[2].titulo").value("Leída"))
                .andExpect(jsonPath("$.contenido[2].leida").value(true));

        mockMvc.perform(get(API).param("page", "-1").with(sesion(cliente)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void marcarUnaYTodas_ActualizaElConteo() throws Exception {
        Notificacion una = guardarNotificacion(cliente, "Una", LocalDateTime.now().minusMinutes(3), false);
        guardarNotificacion(cliente, "Dos", LocalDateTime.now().minusMinutes(2), false);
        guardarNotificacion(cliente, "Tres", LocalDateTime.now().minusMinutes(1), false);

        mockMvc.perform(patch(API + "/{id}/leer", una.getId()).with(csrf()).with(sesion(cliente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(una.getId()))
                .andExpect(jsonPath("$.leida").value(true));
        mockMvc.perform(get(API + "/no-leidas/conteo").with(sesion(cliente)))
                .andExpect(jsonPath("$.cantidad").value(2));

        mockMvc.perform(patch(API + "/leer-todas").with(csrf()).with(sesion(cliente)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cantidad").value(2));
        mockMvc.perform(get(API + "/no-leidas/conteo").with(sesion(cliente)))
                .andExpect(jsonPath("$.cantidad").value(0));
    }

    @Test
    void notificacionAjena_Retorna403EInexistente404() throws Exception {
        Notificacion delAdmin = guardarNotificacion(admin, "Privada", LocalDateTime.now(), false);

        mockMvc.perform(patch(API + "/{id}/leer", delAdmin.getId()).with(csrf()).with(sesion(cliente)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para modificar notificaciones de otro usuario"));
        assertFalse(notificacionRepository.findById(delAdmin.getId()).orElseThrow().isLeida());

        mockMvc.perform(patch(API + "/{id}/leer", 999999).with(csrf()).with(sesion(cliente)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void sinSesion_Retorna401() throws Exception {
        mockMvc.perform(get(API)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get(API + "/no-leidas/conteo")).andExpect(status().isUnauthorized());
        mockMvc.perform(patch(API + "/1/leer").with(csrf())).andExpect(status().isUnauthorized());
        mockMvc.perform(patch(API + "/leer-todas").with(csrf())).andExpect(status().isUnauthorized());
    }

    @Test
    void patchSinTokenCsrf_EsRechazado() throws Exception {
        Notificacion propia = guardarNotificacion(cliente, "Propia", LocalDateTime.now(), false);
        mockMvc.perform(patch(API + "/{id}/leer", propia.getId()).with(sesion(cliente)))
                .andExpect(status().isForbidden());
        assertFalse(notificacionRepository.findById(propia.getId()).orElseThrow().isLeida());
    }

    // ---------- Interfaz ----------

    @Test
    void campana_ApareceEnLaBarraDeClienteYAdmin() throws Exception {
        mockMvc.perform(get("/tickets/mis-tickets").with(sesion(cliente)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"btnCampanaNotificaciones\"")))
                .andExpect(content().string(containsString("Marcar todas como leídas")))
                .andExpect(content().string(containsString("/js/notificaciones.js")));

        mockMvc.perform(get("/tickets/admin").with(sesion(admin)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"btnCampanaNotificaciones\"")));

        mockMvc.perform(get("/js/notificaciones.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/api/v1/notificaciones")))
                .andExpect(content().string(containsString("X-XSRF-TOKEN")));
    }

    // ---------- Utilidades ----------

    private List<Notificacion> notificacionesDe(Usuario u) {
        return notificacionRepository.findByUsuarioId(u.getId(),
                PageRequest.of(0, 50, Sort.by(Sort.Direction.DESC, "fecha").and(Sort.by(Sort.Direction.DESC, "id"))))
                .getContent();
    }

    // La base del contexto puede tener otros tickets pendientes (de otras clases de prueba)
    private List<Notificacion> notificacionesDelTicket(Usuario u, Ticket ticket) {
        return notificacionesDe(u).stream()
                .filter(n -> n.getTicket() != null && n.getTicket().getId() == ticket.getId())
                .toList();
    }

    private Notificacion guardarNotificacion(Usuario u, String titulo, LocalDateTime fecha, boolean leida) {
        Notificacion n = new Notificacion();
        n.setUsuario(u);
        n.setTitulo(titulo);
        n.setMensaje("Mensaje de " + titulo);
        n.setFecha(fecha);
        n.setLeida(leida);
        return notificacionRepository.save(n);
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

    private Ticket guardarTicket(String estado, Usuario adminAsignado) {
        EstadoTicket estadoEntity = estadoRepository.findByNombreIgnoreCase(estado).orElseThrow();
        consecutivo++;
        Ticket t = new Ticket();
        t.setFolio("FESA-2098-N" + consecutivo);
        t.setGuid("guid-ticket-campana-" + consecutivo);
        t.setUsuario(cliente);
        t.setAdministradorAsignado(adminAsignado);
        t.setCategoria(categoriaRepository.findByNombreIgnoreCase("Conectividad").orElseThrow());
        t.setPrioridad(prioridadRepository.findByNombreIgnoreCase("Alta").orElseThrow());
        t.setEstado(estadoEntity);
        t.setDescripcion("Falla de prueba de notificaciones " + consecutivo);
        t.setDesdeCuando(LocalDateTime.now().minusHours(3));
        t.setAreaAfectada("Laboratorio L4");
        t.setServicioImpactado("Red académica");
        t.setFechaRegistro(LocalDateTime.now().minusHours(2).plusMinutes(consecutivo));
        t.setActivo(true);
        return ticketRepository.save(t);
    }

    private static RequestPostProcessor sesion(Usuario u) {
        return user(new UsuarioAutenticado(u.getId(), u.getEmail(), u.getPassword(), u.getRol(), true));
    }
}
