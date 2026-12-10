package fes.proyecto.tickets.ptickets.businessLayer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.core.services.EmailService;
import fes.proyecto.tickets.ptickets.entities.CodigoRecuperacion;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.ICodigoRecuperacionRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/**
 * Recuperación de contraseña con código por correo, para clientes y administradores, por la API
 * y por las pantallas. Seguridad, capa de negocio y H2 reales; cada prueba se revierte al terminar.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RecuperacionContrasenaIntegracionTest {

    private static final String API_SOLICITAR = "/api/v1/usuarios/recuperar-contrasena";
    private static final String API_RESTABLECER = "/api/v1/usuarios/restablecer-contrasena";
    private static final String PASSWORD_ANTERIOR = "ClaveAnterior1";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IUsuarioRepository usuarioRepository;

    @Autowired
    private ICodigoRecuperacionRepository codigoRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockitoBean
    private EmailService emailService;

    private Usuario cliente;
    private Usuario admin;

    @BeforeEach
    void prepararEscenario() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        cliente = guardarUsuario("Cliente Olvidadizo", "cliente.recupera." + sufijo + "@aragon.unam.mx", "CLIENTE", true);
        admin = guardarUsuario("Admin Olvidadizo", "admin.recupera." + sufijo + "@aragon.unam.mx", "ADMIN", true);
    }

    // ---------- Solicitar código ----------

    @Test
    void solicitar_EnviaCodigoDe6DigitosYLoGuardaConHash() throws Exception {
        solicitar(cliente.getEmail())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(0))
                .andExpect(jsonPath("$.mensaje").value(RecuperacionContrasenaBusinessLayer.MENSAJE_SOLICITUD));

        String codigo = codigoEnviadoA(cliente);
        assertThat(codigo).matches("\\d{6}");

        CodigoRecuperacion guardado = codigoRepository.findTopByUsuarioIdAndUsadoFalseOrderByIdDesc(cliente.getId()).orElseThrow();
        assertThat(guardado.getCodigoHash()).isNotEqualTo(codigo).startsWith("$2");
        assertThat(passwordEncoder.matches(codigo, guardado.getCodigoHash())).isTrue();
        assertThat(guardado.getVencimiento()).isBetween(LocalDateTime.now().plusMinutes(9), LocalDateTime.now().plusMinutes(11));
    }

    @Test
    void solicitar_CorreoInexistenteOInactivo_MismaRespuestaYSinCorreo() throws Exception {
        solicitar("nadie." + UUID.randomUUID() + "@aragon.unam.mx")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje").value(RecuperacionContrasenaBusinessLayer.MENSAJE_SOLICITUD));

        Usuario inactivo = guardarUsuario("Inactivo", "inactivo." + UUID.randomUUID().toString().substring(0, 8) + "@aragon.unam.mx", "CLIENTE", false);
        solicitar(inactivo.getEmail())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje").value(RecuperacionContrasenaBusinessLayer.MENSAJE_SOLICITUD));

        verify(emailService, never()).enviarCodigoRecuperacion(anyString(), anyString(), anyString());
    }

    @Test
    void solicitar_DosVecesSeguidas_SoloEnviaUnCodigo() throws Exception {
        solicitar(cliente.getEmail()).andExpect(status().isOk());
        solicitar(cliente.getEmail())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje").value(RecuperacionContrasenaBusinessLayer.MENSAJE_SOLICITUD));

        verify(emailService, times(1)).enviarCodigoRecuperacion(eq(cliente.getEmail()), anyString(), anyString());
    }

    @Test
    void solicitar_MasDe5CodigosEnUnaHora_NoEnviaMas() throws Exception {
        for (int i = 0; i < RecuperacionContrasenaBusinessLayer.MAX_CODIGOS_POR_HORA; i++) {
            guardarCodigo(cliente, "000000", LocalDateTime.now().minusMinutes(50 - i * 5), true);
        }
        solicitar(cliente.getEmail()).andExpect(status().isOk());
        verify(emailService, never()).enviarCodigoRecuperacion(anyString(), anyString(), anyString());
    }

    @Test
    void solicitar_CodigoNuevoInvalidaElAnterior() throws Exception {
        CodigoRecuperacion anterior = guardarCodigo(cliente, "111111", LocalDateTime.now().minusMinutes(2), false);
        solicitar(cliente.getEmail()).andExpect(status().isOk());

        assertThat(codigoRepository.findById(anterior.getId()).orElseThrow().isUsado()).isTrue();
        restablecer(cliente.getEmail(), "111111", "NuevaClave9").andExpect(status().isConflict());
    }

    // ---------- Restablecer ----------

    @Test
    void restablecer_ConCodigoCorrecto_CambiaLaContrasenaYAvisa() throws Exception {
        solicitar(cliente.getEmail());
        String codigo = codigoEnviadoA(cliente);

        restablecer(cliente.getEmail(), codigo, "NuevaClave9")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mensaje").value(RecuperacionContrasenaBusinessLayer.MENSAJE_EXITO));

        Usuario actualizado = usuarioRepository.findById(cliente.getId()).orElseThrow();
        assertThat(passwordEncoder.matches("NuevaClave9", actualizado.getPassword())).isTrue();
        assertThat(passwordEncoder.matches(PASSWORD_ANTERIOR, actualizado.getPassword())).isFalse();
        verify(emailService).enviarAvisoCambioContrasena(cliente.getEmail(), cliente.getNombre());

        // Inicia sesión con la nueva contraseña y ya no con la anterior
        mockMvc.perform(post("/login").param("username", cliente.getEmail()).param("password", "NuevaClave9").with(csrf()))
                .andExpect(status().isOk());
        mockMvc.perform(post("/login").param("username", cliente.getEmail()).param("password", PASSWORD_ANTERIOR).with(csrf()))
                .andExpect(status().isUnauthorized());

        // El código ya no se puede volver a usar
        restablecer(cliente.getEmail(), codigo, "OtraClave77")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(RecuperacionContrasenaBusinessLayer.MENSAJE_CODIGO_INVALIDO));
    }

    @Test
    void restablecer_AdministradorTambienPuedeRecuperarSuCuenta() throws Exception {
        solicitar(admin.getEmail());
        restablecer(admin.getEmail(), codigoEnviadoA(admin), "AdminNueva9").andExpect(status().isOk());

        assertThat(passwordEncoder.matches("AdminNueva9",
                usuarioRepository.findById(admin.getId()).orElseThrow().getPassword())).isTrue();
    }

    @Test
    void restablecer_CincoIntentosFallidos_InvalidanElCodigo() throws Exception {
        solicitar(cliente.getEmail());
        String codigo = codigoEnviadoA(cliente);
        String incorrecto = codigo.equals("123456") ? "654321" : "123456";

        for (int i = 0; i < RecuperacionContrasenaBusinessLayer.MAX_INTENTOS; i++) {
            restablecer(cliente.getEmail(), incorrecto, "NuevaClave9")
                    .andExpect(status().isConflict())
                    .andExpect(jsonPath("$.status").value(409))
                    .andExpect(jsonPath("$.mensaje").value(RecuperacionContrasenaBusinessLayer.MENSAJE_CODIGO_INVALIDO));
        }
        // Ni el código correcto sirve después de 5 fallos
        restablecer(cliente.getEmail(), codigo, "NuevaClave9").andExpect(status().isConflict());
        assertThat(passwordEncoder.matches(PASSWORD_ANTERIOR,
                usuarioRepository.findById(cliente.getId()).orElseThrow().getPassword())).isTrue();
    }

    @Test
    void restablecer_CodigoVencido_SeRechaza() throws Exception {
        CodigoRecuperacion vencido = guardarCodigo(cliente, "246810", LocalDateTime.now().minusMinutes(11), false);
        vencido.setVencimiento(LocalDateTime.now().minusMinutes(1));
        codigoRepository.save(vencido);

        restablecer(cliente.getEmail(), "246810", "NuevaClave9").andExpect(status().isConflict());
        assertThat(codigoRepository.findById(vencido.getId()).orElseThrow().isUsado()).isTrue();
    }

    @Test
    void restablecer_CorreoInexistente_MismoMensajeQueCodigoIncorrecto() throws Exception {
        restablecer("nadie." + UUID.randomUUID() + "@aragon.unam.mx", "123456", "NuevaClave9")
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value(RecuperacionContrasenaBusinessLayer.MENSAJE_CODIGO_INVALIDO));
    }

    @Test
    void restablecer_DatosInvalidos_Retornan400() throws Exception {
        restablecer(cliente.getEmail(), "12ab56", "NuevaClave9").andExpect(status().isBadRequest());
        restablecer(cliente.getEmail(), "123456", "corta").andExpect(status().isBadRequest());
        restablecer(cliente.getEmail(), "123456", "ñ".repeat(37)).andExpect(status().isBadRequest()) // 74 bytes
                .andExpect(jsonPath("$.mensaje").value("La contraseña no puede exceder 72 bytes."));
        solicitar("no-es-correo").andExpect(status().isBadRequest());
    }

    @Test
    void api_EsPublicaPeroExigeCsrf() throws Exception {
        mockMvc.perform(post(API_SOLICITAR).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + cliente.getEmail() + "\"}"))
                .andExpect(status().isForbidden());
        verify(emailService, never()).enviarCodigoRecuperacion(anyString(), anyString(), anyString());
    }

    // ---------- Pantallas ----------

    @Test
    void pantallas_FlujoCompletoDesdeElLogin() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("¿Olvidaste tu contraseña?")))
                .andExpect(content().string(containsString("href=\"/recuperar-contrasena\"")));

        mockMvc.perform(get("/recuperar-contrasena"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Enviar código")));

        mockMvc.perform(post("/recuperar-contrasena").param("email", cliente.getEmail().toUpperCase()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/recuperar-contrasena/restablecer?email=" + cliente.getEmail().replace("@", "%40")))
                .andExpect(flash().attribute("mensajeExito", RecuperacionContrasenaBusinessLayer.MENSAJE_SOLICITUD));
        String codigo = codigoEnviadoA(cliente);

        mockMvc.perform(post("/recuperar-contrasena/restablecer").with(csrf())
                        .param("email", cliente.getEmail()).param("codigo", codigo)
                        .param("nuevaPassword", "NuevaClave9").param("confirmarPassword", "OtraDistinta9"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Las contraseñas no coinciden.")));

        mockMvc.perform(post("/recuperar-contrasena/restablecer").with(csrf())
                        .param("email", cliente.getEmail()).param("codigo", codigo)
                        .param("nuevaPassword", "NuevaClave9").param("confirmarPassword", "NuevaClave9"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?restablecida"));

        mockMvc.perform(get("/login").param("restablecida", ""))
                .andExpect(content().string(containsString("Tu contraseña se actualizó correctamente.")));
        assertThat(passwordEncoder.matches("NuevaClave9",
                usuarioRepository.findById(cliente.getId()).orElseThrow().getPassword())).isTrue();
    }

    @Test
    void pantallas_CodigoIncorrectoMuestraElError() throws Exception {
        mockMvc.perform(post("/recuperar-contrasena/restablecer").with(csrf())
                        .param("email", cliente.getEmail()).param("codigo", "000000")
                        .param("nuevaPassword", "NuevaClave9").param("confirmarPassword", "NuevaClave9"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("El código es incorrecto o ya venció.")));
    }

    // ---------- Utilidades ----------

    private ResultActions solicitar(String email) throws Exception {
        return mockMvc.perform(post(API_SOLICITAR).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\"}"));
    }

    private ResultActions restablecer(String email, String codigo, String nuevaPassword) throws Exception {
        return mockMvc.perform(post(API_RESTABLECER).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"" + email + "\",\"codigo\":\"" + codigo + "\",\"nuevaPassword\":\"" + nuevaPassword + "\"}"));
    }

    private String codigoEnviadoA(Usuario u) {
        ArgumentCaptor<String> codigo = ArgumentCaptor.forClass(String.class);
        verify(emailService, times(1)).enviarCodigoRecuperacion(eq(u.getEmail()), anyString(), codigo.capture());
        List<String> valores = codigo.getAllValues();
        return valores.get(valores.size() - 1);
    }

    private CodigoRecuperacion guardarCodigo(Usuario u, String codigo, LocalDateTime creado, boolean usado) {
        CodigoRecuperacion c = new CodigoRecuperacion();
        c.setUsuario(u);
        c.setCodigoHash(passwordEncoder.encode(codigo));
        c.setFechaCreacion(creado);
        c.setVencimiento(creado.plusMinutes(10));
        c.setIntentos(0);
        c.setUsado(usado);
        return codigoRepository.save(c);
    }

    private Usuario guardarUsuario(String nombre, String email, String rol, boolean activo) {
        Usuario u = new Usuario();
        u.setNombre(nombre);
        u.setEmail(email);
        u.setPassword(passwordEncoder.encode(PASSWORD_ANTERIOR));
        u.setRol(rol);
        u.setNumeroEmpleado("ADMIN".equals(rol) ? String.valueOf(100000200 + (int) (Math.random() * 99999)) : null);
        u.setVerificado(true);
        u.setActivo(activo);
        u.setFechaRegistro(LocalDateTime.now());
        u.setGuid("guid-" + email);
        return usuarioRepository.save(u);
    }
}
