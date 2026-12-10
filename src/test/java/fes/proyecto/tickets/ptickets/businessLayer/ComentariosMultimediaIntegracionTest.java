package fes.proyecto.tickets.ptickets.businessLayer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.core.services.EmailService;
import fes.proyecto.tickets.ptickets.entities.Notificacion;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.IAdjuntoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IComentarioTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.INotificacionRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

/**
 * Chat de comentarios con emojis y fotos: el texto con emojis llega intacto a la base, a la API,
 * a la campana y al correo; una foto JPEG se acepta con el comentario; y los límites de tipo,
 * tamaño y largo siguen aplicando (el largo se cuenta por caracteres, no por unidades UTF-16).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ComentariosMultimediaIntegracionTest {

    /** Emoji con tono de piel, secuencia con ZWJ, selector de variación y bandera. */
    private static final String TEXTO_CON_EMOJIS =
            "Ya quedó 👍🏽 gracias 🙏 — revisé con la familia 👨‍👩‍👧 ✅ ⚠️ 🇲🇽\nSegunda línea 😊";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IUsuarioRepository usuarioRepository;

    @Autowired
    private ITicketRepository ticketRepository;

    @Autowired
    private IComentarioTicketRepository comentarioRepository;

    @Autowired
    private IAdjuntoTicketRepository adjuntoRepository;

    @Autowired
    private INotificacionRepository notificacionRepository;

    @Autowired
    private IEstadoTicketRepository estadoRepository;

    @Autowired
    private ICategoriaFallaRepository categoriaRepository;

    @Autowired
    private IPrioridadRepository prioridadRepository;

    @MockitoBean
    private EmailService emailService;

    private Usuario cliente;
    private Usuario admin;
    private Ticket ticket;

    @BeforeEach
    void prepararEscenario() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        cliente = guardarUsuario("Cliente Emoji", "cliente.emoji." + sufijo + "@aragon.unam.mx", "CLIENTE");
        admin = guardarUsuario("Admin Emoji", "admin.emoji." + sufijo + "@aragon.unam.mx", "ADMIN");
        ticket = guardarTicket(sufijo, "En proceso");
    }

    // ---------- Emojis ----------

    @Test
    void comentarioConEmojis_SeGuardaYSeDevuelveIgual() throws Exception {
        String json = "{\"texto\":\"" + TEXTO_CON_EMOJIS.replace("\n", "\\n") + "\"}";

        mockMvc.perform(post("/api/v1/tickets/{id}/comentarios", ticket.getId()).with(csrf()).with(sesion(cliente))
                        .contentType(MediaType.APPLICATION_JSON).characterEncoding(StandardCharsets.UTF_8).content(json))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.texto").value(TEXTO_CON_EMOJIS));

        assertThat(comentarioRepository.findByTicketIdOrderByFechaAsc(ticket.getId()).get(0).getTexto())
                .isEqualTo(TEXTO_CON_EMOJIS);

        mockMvc.perform(get("/api/v1/tickets/{id}/comentarios", ticket.getId()).with(sesion(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].texto").value(TEXTO_CON_EMOJIS));

        // Campana y correo del admin asignado con el texto completo
        List<Notificacion> delAdmin = notificacionesDe(admin);
        assertThat(delAdmin).hasSize(1);
        assertThat(delAdmin.get(0).getMensaje()).isEqualTo("Cliente Emoji: " + TEXTO_CON_EMOJIS);
        verify(emailService).enviarNotificacionNuevoComentario(eq(admin.getEmail()), anyString(),
                eq(ticket.getFolio()), eq("Cliente Emoji"), eq(TEXTO_CON_EMOJIS));
    }

    @Test
    void comentarioConEmojisPorFormulario_SeGuardaIgual() throws Exception {
        mockMvc.perform(multipart("/api/v1/tickets/{id}/comentarios", ticket.getId())
                        .param("texto", TEXTO_CON_EMOJIS)
                        .characterEncoding(StandardCharsets.UTF_8)
                        .with(csrf()).with(sesion(admin)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.texto").value(TEXTO_CON_EMOJIS));

        assertThat(notificacionesDe(cliente).get(0).getMensaje()).isEqualTo("Admin Emoji: " + TEXTO_CON_EMOJIS);
    }

    @Test
    void largoDelComentario_SeCuentaPorCaracteresYNoPorUnidadesUtf16() throws Exception {
        // 2000 emojis = 4000 unidades UTF-16: se acepta porque son 2000 caracteres
        String dosMil = "👍".repeat(2000);
        mockMvc.perform(post("/api/v1/tickets/{id}/comentarios", ticket.getId()).with(csrf()).with(sesion(cliente))
                        .contentType(MediaType.APPLICATION_JSON).characterEncoding(StandardCharsets.UTF_8)
                        .content("{\"texto\":\"" + dosMil + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.texto").value(dosMil));

        mockMvc.perform(post("/api/v1/tickets/{id}/comentarios", ticket.getId()).with(csrf()).with(sesion(cliente))
                        .contentType(MediaType.APPLICATION_JSON).characterEncoding(StandardCharsets.UTF_8)
                        .content("{\"texto\":\"" + "a".repeat(1999) + "😀😀" + "\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.mensaje").value("El comentario no debe exceder 2000 caracteres."));
    }

    @Test
    void campanaRecortaComentarioLargoSinPartirEmojis() throws Exception {
        String largo = "😀".repeat(600); // 1200 unidades UTF-16; la columna mensaje admite 500
        mockMvc.perform(post("/api/v1/tickets/{id}/comentarios", ticket.getId()).with(csrf()).with(sesion(cliente))
                        .contentType(MediaType.APPLICATION_JSON).characterEncoding(StandardCharsets.UTF_8)
                        .content("{\"texto\":\"" + largo + "\"}"))
                .andExpect(status().isCreated());

        String mensaje = notificacionesDe(admin).get(0).getMensaje();
        assertThat(mensaje.length()).isLessThanOrEqualTo(Notificacion.LONGITUD_MENSAJE);
        assertThat(mensaje).startsWith("Cliente Emoji: 😀").endsWith("😀…");
        assertThat(mensaje.codePoints().noneMatch(cp -> Character.isSurrogate((char) cp) && cp <= 0xFFFF)).isTrue();
        // El comentario completo queda intacto
        assertThat(comentarioRepository.findByTicketIdOrderByFechaAsc(ticket.getId()).get(0).getTexto()).isEqualTo(largo);
    }

    @Test
    void recortar_NuncaDejaMitadesDeEmojiNiUnidoresSueltos() {
        assertThat(NotificacionBusinessLayer.recortar("ab😀cd", 4)).isEqualTo("ab…");          // no parte el par sustituto
        assertThat(NotificacionBusinessLayer.recortar("ab😀cd", 5)).isEqualTo("ab😀…");
        assertThat(NotificacionBusinessLayer.recortar("a👨‍👩‍👧", 5)).isEqualTo("a👨…");       // no deja el ZWJ colgando
        assertThat(NotificacionBusinessLayer.recortar("corto 👍", 50)).isEqualTo("corto 👍");
    }

    // ---------- Fotos ----------

    @Test
    void fotoJpegConElComentario_SeAcepta() throws Exception {
        MockMultipartFile foto = new MockMultipartFile("archivo", "foto-20261210-153000.jpg", "image/jpeg", jpeg(320, 240));

        mockMvc.perform(multipart("/api/v1/tickets/{id}/comentarios", ticket.getId())
                        .file(foto).param("texto", "Así se ve el switch 📷")
                        .characterEncoding(StandardCharsets.UTF_8)
                        .with(csrf()).with(sesion(cliente)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.texto").value("Así se ve el switch 📷"))
                .andExpect(jsonPath("$.adjunto.nombre").value("foto-20261210-153000.jpg"))
                .andExpect(jsonPath("$.adjunto.tipo").value("image/jpeg"))
                .andExpect(jsonPath("$.adjunto.esImagen").value(true));

        assertThat(adjuntoRepository.findByTicketIdOrderByFechaDesc(ticket.getId())).hasSize(1);
    }

    @Test
    void limitesDeTipoYTamano_SiguenAplicando() throws Exception {
        byte[] excedido = new byte[5 * 1024 * 1024 + 1];
        MockMultipartFile grande = new MockMultipartFile("archivo", "foto.jpg", "image/jpeg", excedido);
        mockMvc.perform(multipart("/api/v1/tickets/{id}/comentarios", ticket.getId())
                        .file(grande).param("texto", "Foto muy pesada").with(csrf()).with(sesion(cliente)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("El archivo excede el tamaño máximo permitido de 5 MB."));

        MockMultipartFile heic = new MockMultipartFile("archivo", "IMG_0001.heic", "image/heic", new byte[] {1, 2, 3});
        mockMvc.perform(multipart("/api/v1/tickets/{id}/comentarios", ticket.getId())
                        .file(heic).param("texto", "Foto HEIC").with(csrf()).with(sesion(cliente)))
                .andExpect(status().isBadRequest());

        MockMultipartFile disfrazado = new MockMultipartFile("archivo", "foto.jpg", "application/x-msdownload", new byte[] {'M', 'Z'});
        mockMvc.perform(multipart("/api/v1/tickets/{id}/comentarios", ticket.getId())
                        .file(disfrazado).param("texto", "Ejecutable").with(csrf()).with(sesion(cliente)))
                .andExpect(status().isBadRequest());
        // Que el comentario rechazado no quede guardado lo prueba AdjuntosAlmacenamientoIntegracionTest,
        // sin la transacción envolvente de esta clase (aquí cada petición se une a la de la prueba)
    }

    @Test
    void fotoEnTicketAjeno_Retorna403() throws Exception {
        Usuario otro = guardarUsuario("Otro Cliente", "otro.emoji." + UUID.randomUUID().toString().substring(0, 8) + "@aragon.unam.mx", "CLIENTE");
        MockMultipartFile foto = new MockMultipartFile("archivo", "foto.jpg", "image/jpeg", jpeg(64, 48));

        mockMvc.perform(multipart("/api/v1/tickets/{id}/comentarios", ticket.getId())
                        .file(foto).param("texto", "No es mi ticket 😅").with(csrf()).with(sesion(otro)))
                .andExpect(status().isForbidden());
    }

    // ---------- Pantalla ----------

    @Test
    void detalle_MuestraEmojisYCamaraSoloSiElTicketAdmiteComentarios() throws Exception {
        mockMvc.perform(get("/tickets/{id}", ticket.getId()).with(sesion(cliente)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"btnEmojis\"")))
                .andExpect(content().string(containsString("id=\"btnTomarFoto\"")))
                .andExpect(content().string(containsString("capture=\"environment\"")))
                .andExpect(content().string(containsString("id=\"modalCamara\"")))
                .andExpect(content().string(containsString("id=\"contadorComentario\"")))
                .andExpect(content().string(containsString("/js/comentarios-multimedia.js")));

        mockMvc.perform(get("/js/comentarios-multimedia.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("getUserMedia")))
                .andExpect(content().string(containsString("const LADO_MAXIMO = 1600;")))
                .andExpect(content().string(containsString("const CALIDAD_JPEG = 0.8;")));

        Ticket cerrado = guardarTicket(UUID.randomUUID().toString().substring(0, 8), "Cerrado");
        mockMvc.perform(get("/tickets/{id}", cerrado.getId()).with(sesion(cliente)))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"modalCamara\""))))
                .andExpect(content().string(not(containsString("id=\"btnTomarFoto\""))));
    }

    // ---------- Utilidades ----------

    private static byte[] jpeg(int ancho, int alto) throws Exception {
        BufferedImage imagen = new BufferedImage(ancho, alto, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < ancho; x++) {
            for (int y = 0; y < alto; y++) {
                imagen.setRGB(x, y, (x * 255 / ancho) << 16 | (y * 255 / alto) << 8 | 120);
            }
        }
        ByteArrayOutputStream salida = new ByteArrayOutputStream();
        ImageIO.write(imagen, "jpg", salida);
        return salida.toByteArray();
    }

    private List<Notificacion> notificacionesDe(Usuario u) {
        return notificacionRepository.findByUsuarioId(u.getId(), PageRequest.of(0, 50)).getContent();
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

    private Ticket guardarTicket(String sufijo, String estado) {
        Ticket t = new Ticket();
        t.setFolio("FESA-2096-" + sufijo);
        t.setGuid("guid-ticket-emoji-" + sufijo);
        t.setUsuario(cliente);
        t.setAdministradorAsignado(admin);
        t.setCategoria(categoriaRepository.findByNombreIgnoreCase("Conectividad").orElseThrow());
        t.setPrioridad(prioridadRepository.findByNombreIgnoreCase("Alta").orElseThrow());
        t.setEstado(estadoRepository.findByNombreIgnoreCase(estado).orElseThrow());
        t.setDescripcion("Falla de prueba de chat multimedia");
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
