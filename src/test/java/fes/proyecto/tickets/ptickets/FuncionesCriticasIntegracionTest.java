package fes.proyecto.tickets.ptickets;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.CodigoVerificacion;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.ICodigoVerificacionRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/**
 * Apartado 7.5 — Pruebas integrales de las 7 funciones críticas del sistema:
 * 1. Inicio de sesión y autenticación (web y API)
 * 2. Registro de administradores con número de empleado autorizado
 * 3. Verificación de correo electrónico y bloqueo de creación de tickets sin verificar
 * 4. Reglas y restricciones de transición de estados (rechazo de solución y bloqueo en Cerrado)
 * 5. Asignación automática y aleatoria respetando únicamente administradores activos
 * 6. Permisos según roles (CLIENTE/ADMIN) y protección contra IDOR
 * 7. Subida, almacenamiento físico, previsualización y descarga de adjuntos
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class FuncionesCriticasIntegracionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private IUsuarioRepository usuarioRepository;

    @Autowired
    private ICodigoVerificacionRepository codigoVerificacionRepository;

    @Autowired
    private ICategoriaFallaRepository categoriaRepository;

    @Autowired
    private IPrioridadRepository prioridadRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private MockHttpSession loginApi(String email, String password) throws Exception {
        MvcResult res = mockMvc.perform(post("/login")
                        .param("username", email)
                        .param("password", password)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) res.getRequest().getSession(false);
    }

    /** Sesión autenticada de un usuario sin pasar por el login (su contraseña puede ser desconocida). */
    private static MockHttpSession sesionDe(Usuario u) {
        fes.proyecto.tickets.ptickets.security.UsuarioAutenticado principal =
                new fes.proyecto.tickets.ptickets.security.UsuarioAutenticado(
                        u.getId(), u.getEmail(), u.getPassword(), u.getRol(), true);
        org.springframework.security.core.context.SecurityContext contexto =
                org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(new org.springframework.security.authentication.UsernamePasswordAuthenticationToken(
                principal, null, principal.getAuthorities()));
        MockHttpSession sesion = new MockHttpSession();
        sesion.setAttribute(
                org.springframework.security.web.context.HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
                contexto);
        return sesion;
    }

    private int crearTicketComo(MockHttpSession sesion, String descripcion) throws Exception {
        CategoriaFalla cat = categoriaRepository.findByNombreIgnoreCase("Conectividad").orElseThrow();
        Prioridad prio = prioridadRepository.findByNombreIgnoreCase("Alta").orElseThrow();
        String json = """
                {
                  "categoriaId": %d,
                  "prioridadId": %d,
                  "descripcion": "%s",
                  "desdeCuando": "%s",
                  "areaAfectada": "Laboratorio L2",
                  "servicioImpactado": "Navegación web",
                  "medioTransmision": "Cableado Ethernet UTP Cat 6",
                  "guid": "%s"
                }
                """.formatted(cat.getId(), prio.getId(), descripcion,
                LocalDateTime.now().minusMinutes(20).withNano(0), UUID.randomUUID());

        MvcResult res = mockMvc.perform(post("/api/v1/tickets")
                        .session(sesion)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isCreated())
                .andReturn();
        return objectMapper.readTree(res.getResponse().getContentAsString()).get("id").asInt();
    }

    @Test
    @DisplayName("7.5.1 — Login HTML redirige según rol, rechaza credenciales inválidas y protege vistas sin sesión")
    void loginHtmlYProteccionDeVistas() throws Exception {
        // Sin sesión en vista HTML -> redirige a /login
        mockMvc.perform(get("/tickets/admin").header("Accept", "text/html"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login"));

        // Login HTML cliente -> /tickets/mis-tickets
        mockMvc.perform(post("/login")
                        .header("Accept", "text/html")
                        .param("username", "cliente.fijo@aragon.unam.mx")
                        .param("password", "Password123")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/mis-tickets"));

        // Login HTML admin -> /tickets/admin
        mockMvc.perform(post("/login")
                        .header("Accept", "text/html")
                        .param("username", "admin.fijo@aragon.unam.mx")
                        .param("password", "AdminPass123")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/admin"));

        // Credenciales incorrectas HTML -> /login?error=true
        mockMvc.perform(post("/login")
                        .header("Accept", "text/html")
                        .param("username", "cliente.fijo@aragon.unam.mx")
                        .param("password", "Incorrecta999")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/login?error=true"));
    }

    @Test
    @DisplayName("7.5.2 — Registro de administrador exige número autorizado de un solo uso (201, 409, 403, 400)")
    void registroAdministradorConNumeroEmpleado() throws Exception {
        // Número autorizado disponible (100000001) -> 201 Created
        String adminValido = """
                {"nombre":"Ing. Carlos Prueba","email":"carlos.test75@aragon.unam.mx","password":"Password123",
                 "rol":"ADMIN","numeroEmpleado":"100000001","guid":"guid-adm-75-1"}
                """;
        mockMvc.perform(post("/api/v1/usuarios")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adminValido))
                .andExpect(status().isCreated());

        // Reutilizar el mismo número 100000001 -> 409 Conflict
        String adminRepetido = """
                {"nombre":"Otro Admin","email":"otro.admin75@aragon.unam.mx","password":"Password123",
                 "rol":"ADMIN","numeroEmpleado":"100000001","guid":"guid-adm-75-2"}
                """;
        mockMvc.perform(post("/api/v1/usuarios")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adminRepetido))
                .andExpect(status().isConflict());

        // Número inactivo (100000007) -> 403 Forbidden
        String adminInactivo = """
                {"nombre":"Admin Inactivo","email":"inactivo.admin75@aragon.unam.mx","password":"Password123",
                 "rol":"ADMIN","numeroEmpleado":"100000007","guid":"guid-adm-75-3"}
                """;
        mockMvc.perform(post("/api/v1/usuarios")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adminInactivo))
                .andExpect(status().isForbidden());

        // Número inexistente -> 403 Forbidden
        String adminInventado = """
                {"nombre":"Admin Inventado","email":"inventado75@aragon.unam.mx","password":"Password123",
                 "rol":"ADMIN","numeroEmpleado":"999999999","guid":"guid-adm-75-4"}
                """;
        mockMvc.perform(post("/api/v1/usuarios")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adminInventado))
                .andExpect(status().isForbidden());

        // Formato inválido (menos de 9 dígitos) -> 400 Bad Request
        String adminFormatoMalo = """
                {"nombre":"Admin Formato","email":"formato75@aragon.unam.mx","password":"Password123",
                 "rol":"ADMIN","numeroEmpleado":"12345","guid":"guid-adm-75-5"}
                """;
        mockMvc.perform(post("/api/v1/usuarios")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adminFormatoMalo))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("7.5.3 — Cliente sin verificar no puede crear tickets (403); tras verificar código puede crear (201)")
    void verificacionCorreoHabilitaCreacionDeTickets() throws Exception {
        String emailNuevo = "nuevo.verif75@aragon.unam.mx";
        String registroJson = """
                {"nombre":"Cliente Nuevo 75","email":"%s","password":"Password123",
                 "rol":"CLIENTE","guid":"guid-cli-verif-75"}
                """.formatted(emailNuevo);

        mockMvc.perform(post("/api/v1/usuarios")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registroJson))
                .andExpect(status().isCreated());

        MockHttpSession sesionNuevo = loginApi(emailNuevo, "Password123");
        CategoriaFalla cat = categoriaRepository.findByNombreIgnoreCase("DNS").orElseThrow();
        Prioridad prio = prioridadRepository.findByNombreIgnoreCase("Media").orElseThrow();

        String ticketJson = """
                {"categoriaId":%d,"prioridadId":%d,"descripcion":"Falla DNS prueba 7.5",
                 "desdeCuando":"%s","areaAfectada":"Biblioteca","servicioImpactado":"DNS",
                 "guid":"guid-t-verif-75"}
                """.formatted(cat.getId(), prio.getId(), LocalDateTime.now().minusMinutes(10).withNano(0));

        // Sin verificar correo -> 403 Forbidden
        mockMvc.perform(post("/api/v1/tickets")
                        .session(sesionNuevo)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketJson))
                .andExpect(status().isForbidden());

        // Verificar con código incorrecto -> 409 Conflict
        mockMvc.perform(post("/api/v1/usuarios/verificar-correo")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + emailNuevo + "\",\"codigo\":\"000000\"}"))
                .andExpect(status().isConflict());

        // Obtener el código real generado en BD y verificar -> 200 OK
        Usuario creado = usuarioRepository.findByEmail(emailNuevo).orElseThrow();
        CodigoVerificacion codigoReal = codigoVerificacionRepository
                .findTopByUsuarioIdAndUsadoFalseOrderByIdDesc(creado.getId())
                .orElseThrow();

        mockMvc.perform(post("/api/v1/usuarios/verificar-correo")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + emailNuevo + "\",\"codigo\":\"" + codigoReal.getCodigo() + "\"}"))
                .andExpect(status().isOk());

        // Ahora sí puede crear el ticket -> 201 Created
        mockMvc.perform(post("/api/v1/tickets")
                        .session(sesionNuevo)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(ticketJson))
                .andExpect(status().isCreated());
    }

    @Test
    @DisplayName("7.5.4 — Rechazo de solución regresa a En proceso con motivo obligatorio y Cerrado bloquea cambios")
    void reglasEstadoRechazoSolucionYCerradoFinal() throws Exception {
        MockHttpSession sesionCliente = loginApi("cliente.fijo@aragon.unam.mx", "Password123");

        int ticketId = crearTicketComo(sesionCliente, "Falla intermitente para prueba de rechazo 7.5");

        // Solo el administrador asignado (al azar entre los activos) puede cambiar el estado
        MvcResult detalle = mockMvc.perform(get("/api/v1/tickets/" + ticketId).session(sesionCliente))
                .andExpect(status().isOk()).andReturn();
        int idAdminAsignado = com.jayway.jsonpath.JsonPath.read(
                detalle.getResponse().getContentAsString(), "$.administradorAsignadoId");
        MockHttpSession sesionAdmin = sesionDe(usuarioRepository.findById(idAdminAsignado).orElseThrow());

        // Llevar a Resuelto: Abierto -> Registrado -> En proceso -> Resuelto
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado").session(sesionAdmin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nuevoEstado\":\"Registrado\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado").session(sesionAdmin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nuevoEstado\":\"En proceso\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado").session(sesionAdmin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nuevoEstado\":\"Resuelto\",\"causaRaiz\":\"Cable dañado\",\"accionesCorrectivas\":\"Reemplazo\",\"pruebasPosteriores\":\"Ping OK\"}"))
                .andExpect(status().isOk());

        // Rechazar sin motivo -> 400 / 409
        mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/rechazar-solucion").session(sesionCliente).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"\"}"))
                .andExpect(status().isBadRequest());

        // Admin intenta rechazar -> 403 Forbidden
        mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/rechazar-solucion").session(sesionAdmin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Intento admin\"}"))
                .andExpect(status().isForbidden());

        // Cliente titular rechaza con motivo -> regresa a En proceso
        mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/rechazar-solucion").session(sesionCliente).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"motivo\":\"Persiste pérdida de paquetes\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoNombre").value("En proceso"));

        // Resolver y cerrar definitivamente
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado").session(sesionAdmin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nuevoEstado\":\"Resuelto\",\"causaRaiz\":\"Puerto dañado\",\"accionesCorrectivas\":\"Cambio de puerto\",\"pruebasPosteriores\":\"Ping estable\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/aceptar-solucion").session(sesionCliente).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"leccionesAprendidas\":\"Validar puertos del switch\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoNombre").value("Cerrado"));

        // Desde Cerrado no permite ninguna transición -> 409 Conflict
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado").session(sesionAdmin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nuevoEstado\":\"En proceso\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    @DisplayName("7.5.5 — Asignación aleatoria solo elige administradores activos, nunca inactivos, y tolera cero activos")
    void asignacionAleatoriaRespetaAdministradoresActivos() throws Exception {
        // Agregar un segundo admin activo y un admin inactivo
        Usuario adminActivo2 = new Usuario();
        adminActivo2.setNombre("Admin Activo Extra");
        adminActivo2.setEmail("admin.activo2@aragon.unam.mx");
        adminActivo2.setPassword(passwordEncoder.encode("AdminPass123"));
        adminActivo2.setRol("ADMIN");
        adminActivo2.setNumeroEmpleado("100000081");
        adminActivo2.setVerificado(true);
        adminActivo2.setActivo(true);
        adminActivo2.setFechaRegistro(LocalDateTime.now());
        adminActivo2.setGuid("guid-adm-act-2");
        usuarioRepository.save(adminActivo2);

        Usuario adminInactivo = new Usuario();
        adminInactivo.setNombre("Admin Inactivo Nunca");
        adminInactivo.setEmail("admin.inactivo@aragon.unam.mx");
        adminInactivo.setPassword(passwordEncoder.encode("AdminPass123"));
        adminInactivo.setRol("ADMIN");
        adminInactivo.setNumeroEmpleado("100000082");
        adminInactivo.setVerificado(true);
        adminInactivo.setActivo(false);
        adminInactivo.setFechaRegistro(LocalDateTime.now());
        adminInactivo.setGuid("guid-adm-inact-1");
        usuarioRepository.save(adminInactivo);

        MockHttpSession sesionCliente = loginApi("cliente.fijo@aragon.unam.mx", "Password123");
        Set<Integer> adminsAsignados = new HashSet<>();

        for (int i = 0; i < 16; i++) {
            int id = crearTicketComo(sesionCliente, "Prueba asignación aleatoria #" + i);
            MvcResult detalle = mockMvc.perform(get("/api/v1/tickets/" + id).session(sesionCliente))
                    .andExpect(status().isOk())
                    .andReturn();
            JsonNode nodo = objectMapper.readTree(detalle.getResponse().getContentAsString());
            int adminId = nodo.get("administradorAsignadoId").asInt();
            assertNotEquals(adminInactivo.getId(), adminId, "Nunca debe asignarse un administrador inactivo");
            adminsAsignados.add(adminId);
        }

        assertTrue(adminsAsignados.size() >= 2,
                "Con múltiples administradores activos y 16 tickets debe distribuirse aleatoriamente entre más de uno");

        // Caso sin administradores activos: el ticket se crea sin asignar (null)
        List<Usuario> adminsActivos = usuarioRepository.findByRolAndActivoTrue("ADMIN");
        adminsActivos.forEach(a -> a.setActivo(false));
        usuarioRepository.saveAll(adminsActivos);
        try {
            int idSinAdmin = crearTicketComo(sesionCliente, "Ticket cuando no hay admins activos");
            mockMvc.perform(get("/api/v1/tickets/" + idSinAdmin).session(sesionCliente))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.administradorAsignadoNombre").doesNotExist());
        } finally {
            // Restaurar admins activos para pruebas posteriores
            adminsActivos.forEach(a -> a.setActivo(true));
            usuarioRepository.saveAll(adminsActivos);
        }
    }

    @Test
    @DisplayName("7.5.6 y 7.5.7 — Permisos por rol, protección IDOR y subida/consulta/descarga real de adjuntos")
    void permisosPorRolIdorYAdjuntosCompletos() throws Exception {
        // Crear un segundo cliente verificado para probar IDOR
        Usuario clienteB = new Usuario();
        clienteB.setNombre("Cliente B Ajeno");
        clienteB.setEmail("clienteb.75@aragon.unam.mx");
        clienteB.setPassword(passwordEncoder.encode("Password123"));
        clienteB.setRol("CLIENTE");
        clienteB.setVerificado(true);
        clienteB.setActivo(true);
        clienteB.setFechaRegistro(LocalDateTime.now());
        clienteB.setGuid("guid-clib-75");
        usuarioRepository.save(clienteB);

        MockHttpSession sesionClienteA = loginApi("cliente.fijo@aragon.unam.mx", "Password123");
        MockHttpSession sesionClienteB = loginApi("clienteb.75@aragon.unam.mx", "Password123");
        MockHttpSession sesionAdmin = loginApi("admin.fijo@aragon.unam.mx", "AdminPass123");

        int ticketA = crearTicketComo(sesionClienteA, "Ticket privado del cliente A");

        // Sin sesión -> 401
        mockMvc.perform(get("/api/v1/tickets/" + ticketA)).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/tickets/" + ticketA + "/adjuntos")).andExpect(status().isUnauthorized());

        // Permisos por rol: CLIENTE bloqueado en rutas de ADMIN (403)
        mockMvc.perform(get("/api/v1/tickets/metricas/estados").session(sesionClienteA)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/encuestas/resumen").session(sesionClienteA)).andExpect(status().isForbidden());
        mockMvc.perform(get("/tickets/admin").session(sesionClienteA)).andExpect(status().isForbidden());

        // Permisos por rol: ADMIN bloqueado en POST /api/v1/tickets (403)
        mockMvc.perform(post("/api/v1/tickets").session(sesionAdmin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());

        // Subida válida de archivo adjunto por Cliente A -> 201 Created
        byte[] bytesArchivo = "ping 192.168.1.1 -> 0% packet loss".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile archivoTxt = new MockMultipartFile("archivo", "evidencia_75.txt", "text/plain", bytesArchivo);

        MvcResult subida = mockMvc.perform(multipart("/api/v1/tickets/" + ticketA + "/adjuntos")
                        .file(archivoTxt)
                        .session(sesionClienteA)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.nombre").value("evidencia_75.txt"))
                .andReturn();

        int adjuntoId = objectMapper.readTree(subida.getResponse().getContentAsString()).get("id").asInt();

        // Tipo de archivo prohibido (.exe) -> 400 Bad Request
        MockMultipartFile archivoProhibido = new MockMultipartFile("archivo", "malware.exe", "application/octet-stream", "MZ".getBytes());
        mockMvc.perform(multipart("/api/v1/tickets/" + ticketA + "/adjuntos")
                        .file(archivoProhibido)
                        .session(sesionClienteA)
                        .with(csrf()))
                .andExpect(status().isBadRequest());

        // Descarga y previsualización por Cliente A y por Admin devuelven bytes exactos
        mockMvc.perform(get("/api/v1/adjuntos/" + adjuntoId + "/ver").session(sesionClienteA))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("inline")))
                .andExpect(content().bytes(bytesArchivo));

        mockMvc.perform(get("/api/v1/adjuntos/" + adjuntoId + "/descargar").session(sesionAdmin))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment")))
                .andExpect(content().bytes(bytesArchivo));

        // Protección IDOR: Cliente B NO puede ver ticket, reporte, comentarios ni adjuntos de Cliente A (403)
        mockMvc.perform(get("/api/v1/tickets/" + ticketA).session(sesionClienteB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tickets/" + ticketA + "/historial").session(sesionClienteB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tickets/" + ticketA + "/reporte").session(sesionClienteB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tickets/" + ticketA + "/adjuntos").session(sesionClienteB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/tickets/" + ticketA + "/comentarios").session(sesionClienteB)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/adjuntos/" + adjuntoId + "/descargar").session(sesionClienteB)).andExpect(status().isForbidden());

        // Adjunto inexistente -> 404 Not Found
        mockMvc.perform(get("/api/v1/adjuntos/999999/descargar").session(sesionAdmin))
                .andExpect(status().isNotFound());
    }
}
