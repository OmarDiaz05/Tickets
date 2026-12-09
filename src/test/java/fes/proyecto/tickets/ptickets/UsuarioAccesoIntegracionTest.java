package fes.proyecto.tickets.ptickets;

import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.hamcrest.Matchers.hasItem;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Acceso a la información de usuarios (IDOR) y longitud de nombre/correo, con
 * la seguridad, la capa de negocio y la base H2 reales.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class UsuarioAccesoIntegracionTest {

    private static final String EMAIL_CLIENTE = "cliente.fijo@aragon.unam.mx";
    private static final String EMAIL_ADMIN = "admin.fijo@aragon.unam.mx";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IUsuarioRepository usuarioRepository;

    // Valores definidos solo para pruebas en src/test/resources/application.properties
    @Value("${app.seed.cliente-password}")
    private String passwordCliente;

    @Value("${app.seed.admin-password}")
    private String passwordAdmin;

    private int idCliente;
    private int idAdmin;

    @BeforeEach
    void obtenerIds() {
        idCliente = usuarioRepository.findByEmail(EMAIL_CLIENTE).orElseThrow().getId();
        idAdmin = usuarioRepository.findByEmail(EMAIL_ADMIN).orElseThrow().getId();
    }

    private MockHttpSession login(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/login")
                        .param("username", email)
                        .param("password", password)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    // ---------- GET /api/v1/usuarios ----------

    @Test
    void clienteListaUsuarios_Retorna403ConErrorDto() throws Exception {
        MockHttpSession sesion = login(EMAIL_CLIENTE, passwordCliente);

        mockMvc.perform(get("/api/v1/usuarios").session(sesion))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para acceder a este recurso"))
                .andExpect(jsonPath("$.fechaHora").exists());
    }

    @Test
    void adminListaUsuarios_Retorna200() throws Exception {
        MockHttpSession sesion = login(EMAIL_ADMIN, passwordAdmin);

        mockMvc.perform(get("/api/v1/usuarios").session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].email", hasItem(EMAIL_CLIENTE)))
                .andExpect(jsonPath("$[*].password").doesNotExist());
    }

    // ---------- GET /api/v1/usuarios/{id} ----------

    @Test
    void clienteConsultaSuPropioId_Retorna200() throws Exception {
        MockHttpSession sesion = login(EMAIL_CLIENTE, passwordCliente);

        mockMvc.perform(get("/api/v1/usuarios/{id}", idCliente).session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(idCliente))
                .andExpect(jsonPath("$.email").value(EMAIL_CLIENTE))
                .andExpect(jsonPath("$.password").doesNotExist());
    }

    @Test
    void clienteConsultaOtroId_Retorna403ConErrorDto() throws Exception {
        MockHttpSession sesion = login(EMAIL_CLIENTE, passwordCliente);

        mockMvc.perform(get("/api/v1/usuarios/{id}", idAdmin).session(sesion))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.mensaje")
                        .value("No tienes permiso para consultar la información de otro usuario"));
    }

    @Test
    void adminConsultaCualquierId_Retorna200() throws Exception {
        MockHttpSession sesion = login(EMAIL_ADMIN, passwordAdmin);

        mockMvc.perform(get("/api/v1/usuarios/{id}", idCliente).session(sesion))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(EMAIL_CLIENTE));
    }

    @Test
    void sinSesion_ListarYConsultar_Retornan401() throws Exception {
        mockMvc.perform(get("/api/v1/usuarios"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
        mockMvc.perform(get("/api/v1/usuarios/{id}", idCliente))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    // ---------- Longitud de nombre y correo ----------

    @Test
    void registroConCorreoDe101Caracteres_Retorna400ConErrorDto() throws Exception {
        // 60 + "@" + 36 + ".com" = 101 caracteres; formato válido, solo excede la longitud
        String correo = "a".repeat(60) + "@" + "b".repeat(36) + ".com";
        String json = """
                {"nombre":"Correo Largo","email":"%s","password":"ClaveSegura1",
                 "rol":"CLIENTE","guid":"guid-correo-largo-101"}
                """.formatted(correo);

        mockMvc.perform(post("/api/v1/usuarios")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.mensaje").value("Datos de solicitud inválidos"))
                .andExpect(jsonPath("$.detalles", hasItem("email: El correo no debe exceder 100 caracteres")));
    }

    @Test
    void registroConNombreDe101Caracteres_Retorna400ConErrorDto() throws Exception {
        String json = """
                {"nombre":"%s","email":"nombre.largo@aragon.unam.mx","password":"ClaveSegura1",
                 "rol":"CLIENTE","guid":"guid-nombre-largo-101"}
                """.formatted("N".repeat(101));

        mockMvc.perform(post("/api/v1/usuarios")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detalles", hasItem("nombre: El nombre no debe exceder 100 caracteres")));
    }

    @Test
    void registroConCorreoDe100Caracteres_SeAceptaYCabeEnLaColumna() throws Exception {
        String correo = "c".repeat(59) + "@" + "d".repeat(36) + ".com"; // 100 caracteres
        String json = """
                {"nombre":"%s","email":"%s","password":"ClaveSegura1",
                 "rol":"CLIENTE","guid":"guid-correo-100"}
                """.formatted("M".repeat(100), correo);

        mockMvc.perform(post("/api/v1/usuarios")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated());
    }
}
