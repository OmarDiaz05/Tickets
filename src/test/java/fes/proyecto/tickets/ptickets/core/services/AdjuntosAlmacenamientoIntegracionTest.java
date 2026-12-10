package fes.proyecto.tickets.ptickets.core.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import com.jayway.jsonpath.JsonPath;

import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.IAdjuntoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IComentarioTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

/**
 * Adjuntos con el almacenamiento local real: acceso a la descarga, nombre de descarga saneado y
 * limpieza del archivo subido cuando falla el guardado en la base. Sin @Transactional en la clase,
 * para que las transacciones de la aplicación se confirmen o reviertan de verdad.
 */
@SpringBootTest
@AutoConfigureMockMvc
class AdjuntosAlmacenamientoIntegracionTest {

    private static final byte[] PDF = "%PDF-1.4 prueba".getBytes();
    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 1, 2, 3};

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IUsuarioRepository usuarioRepository;

    @Autowired
    private ITicketRepository ticketRepository;

    @Autowired
    private IAdjuntoTicketRepository adjuntoRepository;

    @Autowired
    private IComentarioTicketRepository comentarioRepository;

    @Autowired
    private IEstadoTicketRepository estadoRepository;

    @Autowired
    private ICategoriaFallaRepository categoriaRepository;

    @Autowired
    private IPrioridadRepository prioridadRepository;

    @Value("${app.storage.upload-dir}")
    private String uploadDir;

    private Usuario dueno;
    private Usuario ajeno;
    private Usuario admin;
    private Ticket ticket;

    @BeforeEach
    void prepararEscenario() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        dueno = guardarUsuario("Cliente Dueño", "dueno." + sufijo + "@aragon.unam.mx", "CLIENTE");
        ajeno = guardarUsuario("Cliente Ajeno", "ajeno." + sufijo + "@aragon.unam.mx", "CLIENTE");
        admin = guardarUsuario("Admin Adjuntos", "admin.adj." + sufijo + "@aragon.unam.mx", "ADMIN");
        ticket = guardarTicket(sufijo);
    }

    @Test
    void descargaDeAdjuntoAjeno_Retorna403YElDuenoYAdminSiDescargan() throws Exception {
        MockMultipartFile pdf = new MockMultipartFile("archivo", "reporte \"final\";v2.pdf", "application/pdf", PDF);
        MvcResult subida = mockMvc.perform(multipart("/api/v1/tickets/{id}/adjuntos", ticket.getId())
                        .file(pdf).with(csrf()).with(sesion(dueno)))
                .andExpect(status().isCreated())
                .andReturn();
        int adjuntoId = JsonPath.read(subida.getResponse().getContentAsString(), "$.id");

        // La clave la arma el servidor; el nombre original solo queda en la base
        String ruta = adjuntoRepository.findById(adjuntoId).orElseThrow().getRuta();
        assertThat(ruta).matches("^ticket-" + ticket.getId() + "/[0-9a-f-]{36}\\.pdf$");

        mockMvc.perform(get("/api/v1/adjuntos/{id}/descargar", adjuntoId).with(sesion(ajeno)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para acceder a los archivos de este ticket."));
        mockMvc.perform(get("/api/v1/adjuntos/{id}/ver", adjuntoId).with(sesion(ajeno)))
                .andExpect(status().isForbidden());

        MvcResult descarga = mockMvc.perform(get("/api/v1/adjuntos/{id}/descargar", adjuntoId).with(sesion(dueno)))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF))
                .andReturn();
        String disposicion = descarga.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION);
        assertThat(disposicion).startsWith("attachment").contains("finalv2.pdf").doesNotContain("\"final\"").doesNotContain(";v2");

        mockMvc.perform(get("/api/v1/adjuntos/{id}/descargar", adjuntoId).with(sesion(admin)))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PDF));
    }

    @Test
    void falloAlGuardarAdjuntoEnLaBase_EliminaElArchivoSubido() throws Exception {
        // Nombre válido para el almacenamiento pero más largo que la columna (200): falla el INSERT
        MockMultipartFile largo = new MockMultipartFile("archivo", "a".repeat(250) + ".png", "image/png", PNG);
        long adjuntosAntes = adjuntoRepository.findByTicketIdOrderByFechaDesc(ticket.getId()).size();
        long archivosAntes = archivosDelTicket();

        MvcResult res = mockMvc.perform(multipart("/api/v1/tickets/{id}/adjuntos", ticket.getId())
                        .file(largo).with(csrf()).with(sesion(dueno)))
                .andReturn();

        assertThat(res.getResponse().getStatus()).isGreaterThanOrEqualTo(400);
        assertThat(adjuntoRepository.findByTicketIdOrderByFechaDesc(ticket.getId())).hasSize((int) adjuntosAntes);
        assertThat(archivosDelTicket()).isEqualTo(archivosAntes);
    }

    @Test
    void falloAlGuardarArchivoDeComentario_EliminaElArchivoYElComentario() throws Exception {
        MockMultipartFile largo = new MockMultipartFile("archivo", "b".repeat(250) + ".png", "image/png", PNG);
        long archivosAntes = archivosDelTicket();

        MvcResult res = mockMvc.perform(multipart("/api/v1/tickets/{id}/comentarios", ticket.getId())
                        .file(largo).param("texto", "Adjunto la captura del error")
                        .with(csrf()).with(sesion(dueno)))
                .andReturn();

        assertThat(res.getResponse().getStatus()).isGreaterThanOrEqualTo(400);
        assertThat(comentarioRepository.findByTicketIdOrderByFechaAsc(ticket.getId())).isEmpty();
        assertThat(archivosDelTicket()).isEqualTo(archivosAntes);
    }

    @Test
    void comentarioConArchivo_UsaElMismoAlmacenamiento() throws Exception {
        MockMultipartFile captura = new MockMultipartFile("archivo", "captura.png", "image/png", PNG);
        long archivosAntes = archivosDelTicket();

        mockMvc.perform(multipart("/api/v1/tickets/{id}/comentarios", ticket.getId())
                        .file(captura).param("texto", "Así se ve el error")
                        .with(csrf()).with(sesion(dueno)))
                .andExpect(status().isCreated());

        assertThat(archivosDelTicket()).isEqualTo(archivosAntes + 1);
        String ruta = adjuntoRepository.findByTicketIdOrderByFechaDesc(ticket.getId()).get(0).getRuta();
        assertThat(Paths.get(uploadDir).toAbsolutePath().normalize().resolve(ruta)).exists();
        assertThat(ruta)
                .matches("^ticket-" + ticket.getId() + "/[0-9a-f-]{36}\\.png$");
    }

    // ---------- Utilidades ----------

    // La carpeta de pruebas conserva archivos de ejecuciones anteriores (los ids de ticket se repiten
    // porque la base H2 es nueva en cada corrida), por eso se compara la cantidad antes y después
    private long archivosDelTicket() throws IOException {
        Path carpeta = Paths.get(uploadDir).toAbsolutePath().normalize().resolve("ticket-" + ticket.getId());
        if (!Files.exists(carpeta)) {
            return 0;
        }
        try (Stream<Path> archivos = Files.list(carpeta)) {
            return archivos.count();
        }
    }

    private Usuario guardarUsuario(String nombre, String email, String rol) {
        Usuario u = new Usuario();
        u.setNombre(nombre);
        u.setEmail(email);
        u.setPassword("hash-no-usado");
        u.setRol(rol);
        u.setVerificado(true);
        u.setActivo(true);
        u.setFechaRegistro(LocalDateTime.now());
        u.setGuid("guid-" + email);
        return usuarioRepository.save(u);
    }

    private Ticket guardarTicket(String sufijo) {
        Ticket t = new Ticket();
        t.setFolio("FESA-2097-" + sufijo);
        t.setGuid("guid-ticket-adjuntos-" + sufijo);
        t.setUsuario(dueno);
        t.setAdministradorAsignado(admin);
        t.setCategoria(categoriaRepository.findByNombreIgnoreCase("Conectividad").orElseThrow());
        t.setPrioridad(prioridadRepository.findByNombreIgnoreCase("Alta").orElseThrow());
        t.setEstado(estadoRepository.findByNombreIgnoreCase("En proceso").orElseThrow());
        t.setDescripcion("Falla de prueba de adjuntos");
        t.setDesdeCuando(LocalDateTime.now().minusHours(3));
        t.setAreaAfectada("Laboratorio L4");
        t.setServicioImpactado("Red académica");
        t.setFechaRegistro(LocalDateTime.now().minusHours(2));
        t.setActivo(true);
        return ticketRepository.save(t);
    }

    private static RequestPostProcessor sesion(Usuario u) {
        return user(new UsuarioAutenticado(u.getId(), u.getEmail(), u.getPassword(), u.getRol(), true));
    }
}
