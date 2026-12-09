package fes.proyecto.tickets.ptickets;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.Year;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;

/**
 * Apartado 7.4 — Prueba de aceptación completa del caso FESA-2026-001:
 * Falla de ruta estática del segmento 192.168.1.0 llevada de Abierto a Cerrado,
 * validando reglas de estado, roles, evidencias, comentarios, tiempos, encuesta
 * y reporte técnico consolidado equivalente al caso FESA-2026-001.
 */
@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class AceptacionFesa2026001Test {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ICategoriaFallaRepository categoriaRepository;

    @Autowired
    private IPrioridadRepository prioridadRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private MockHttpSession iniciarSesion(String email, String password) throws Exception {
        MvcResult login = mockMvc.perform(post("/login")
                        .param("username", email)
                        .param("password", password)
                        .with(csrf()))
                .andExpect(status().isOk())
                .andReturn();
        MockHttpSession sesion = (MockHttpSession) login.getRequest().getSession(false);
        assertNotNull(sesion, "La sesión HTTP debe crearse al iniciar sesión");
        return sesion;
    }

    @Test
    @DisplayName("7.4 — Flujo completo de aceptación: falla de ruta estática segmento 192.168.1.0 (Abierto -> Cerrado -> Reporte FESA-2026-001)")
    void flujoCompletoFallaRutaEstatica19216810_GeneraReporteEquivalenteFesa2026001() throws Exception {
        // 1. Sesiones reales con los usuarios fijos inicializados por DataInitializer
        MockHttpSession sesionCliente = iniciarSesion("cliente.fijo@aragon.unam.mx", "Password123");
        MockHttpSession sesionAdmin = iniciarSesion("admin.fijo@aragon.unam.mx", "AdminPass123");

        CategoriaFalla catEnrutamiento = categoriaRepository.findByNombreIgnoreCase("Enrutamiento")
                .orElseThrow(() -> new AssertionError("Debe existir la categoría 'Enrutamiento'"));
        Prioridad prioridadAlta = prioridadRepository.findByNombreIgnoreCase("Alta")
                .orElseThrow(() -> new AssertionError("Debe existir la prioridad 'Alta'"));

        String desdeCuando = LocalDateTime.now().minusMinutes(45).withNano(0).toString();
        String folioEsperado = "FESA-" + Year.now().getValue() + "-001";

        // 2. Apertura: Cliente registra la falla de ruta estática del segmento 192.168.1.0
        String crearTicketJson = """
                {
                  "categoriaId": %d,
                  "prioridadId": %d,
                  "descripcion": "Pérdida total de conectividad hacia el segmento 192.168.1.0/24 por falla en la ruta estática del router de distribución.",
                  "desdeCuando": "%s",
                  "areaAfectada": "Laboratorio de Redes - Edificio A2",
                  "servicioImpactado": "Conectividad entre subredes / VLANs",
                  "medioTransmision": "Cableado Ethernet UTP Cat 6",
                  "guid": "guid-aceptacion-fesa-2026-001"
                }
                """.formatted(catEnrutamiento.getId(), prioridadAlta.getId(), desdeCuando);

        MvcResult creacion = mockMvc.perform(post("/api/v1/tickets")
                        .session(sesionCliente)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(crearTicketJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mensaje", containsString(folioEsperado)))
                .andReturn();

        JsonNode bodyCreacion = objectMapper.readTree(creacion.getResponse().getContentAsString());
        int ticketId = bodyCreacion.get("id").asInt();
        assertTrue(ticketId > 0);

        // Verificar estado inicial Abierto y asignación automática de administrador
        mockMvc.perform(get("/api/v1/tickets/" + ticketId).session(sesionCliente))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.folio").value(folioEsperado))
                .andExpect(jsonPath("$.estadoNombre").value("Abierto"))
                .andExpect(jsonPath("$.categoriaNombre").value("Enrutamiento"))
                .andExpect(jsonPath("$.administradorAsignadoNombre").value("Administrador Fijo de Prueba"));

        // 3. Reglas de estado: rechazar salto directo Abierto -> Cerrado (409)
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado")
                        .session(sesionAdmin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nuevoEstado\":\"Cerrado\",\"leccionesAprendidas\":\"Salto inválido\"}"))
                .andExpect(status().isConflict());

        // 4. Despacho: Abierto -> Registrado
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado")
                        .session(sesionAdmin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nuevoEstado\":\"Registrado\",\"motivo\":\"Despacho: incidente validado para diagnóstico del segmento 192.168.1.0/24\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoNombre").value("Registrado"));

        // 5. Diagnóstico: Registrado -> En proceso + comentario con evidencia de ping/ruta
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado")
                        .session(sesionAdmin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nuevoEstado\":\"En proceso\",\"motivo\":\"Inicio de diagnóstico de tabla de enrutamiento hacia 192.168.1.0/24\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoNombre").value("En proceso"));

        MockMultipartFile evidenciaPing = new MockMultipartFile(
                "archivo",
                "diagnostico_192_168_1_0.txt",
                "text/plain",
                "show ip route: falta ruta estatica 192.168.1.0/24 via 10.0.0.2".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/v1/tickets/" + ticketId + "/comentarios")
                        .file(evidenciaPing)
                        .param("texto", "Se verificó con show ip route que no existe ruta estática hacia el segmento 192.168.1.0/24.")
                        .session(sesionAdmin)
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.adjunto.nombre").value("diagnostico_192_168_1_0.txt"));

        // 6. Pausa controlada: sin motivo rechaza (409), con motivo acepta (200) y luego reanuda
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado")
                        .session(sesionAdmin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nuevoEstado\":\"En pausa\"}"))
                .andExpect(status().isConflict());

        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado")
                        .session(sesionAdmin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nuevoEstado\":\"En pausa\",\"motivo\":\"Espera de ventana breve para aplicar cambio de ruta estática en router\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoNombre").value("En pausa"));

        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado")
                        .session(sesionAdmin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nuevoEstado\":\"En proceso\",\"motivo\":\"Ventana autorizada; aplicando ruta estática hacia 192.168.1.0/24\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoNombre").value("En proceso"));

        // 7. Solución técnica: En proceso -> Resuelto (exige causa raíz, acciones correctivas y pruebas)
        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado")
                        .session(sesionAdmin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"nuevoEstado\":\"Resuelto\"}"))
                .andExpect(status().isConflict());

        String resolucionJson = """
                {
                  "nuevoEstado": "Resuelto",
                  "motivo": "Ruta estática restaurada y verificada en el segmento 192.168.1.0/24",
                  "causaRaiz": "Pérdida de la ruta estática hacia el segmento 192.168.1.0/24 en el router de distribución tras reinicio sin respaldo en NVRAM.",
                  "accionesCorrectivas": "Se configuró ip route 192.168.1.0 255.255.255.0 10.0.0.2 y se guardó la configuración persistente en NVRAM.",
                  "pruebasPosteriores": "Pruebas exitosas de ping (0% pérdida) y traceroute hacia el segmento 192.168.1.0 desde el Laboratorio de Redes."
                }
                """;

        mockMvc.perform(patch("/api/v1/tickets/" + ticketId + "/estado")
                        .session(sesionAdmin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resolucionJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoNombre").value("Resuelto"))
                .andExpect(jsonPath("$.causaRaiz", containsString("192.168.1.0/24")))
                .andExpect(jsonPath("$.duracionInterrupcionMinutos").isNumber())
                .andExpect(jsonPath("$.duracionAtencionMinutos").isNumber());

        // 8. Clausura por el cliente: el admin no puede cerrar (403); el cliente acepta y cierra (200)
        mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/aceptar-solucion")
                        .session(sesionAdmin)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"leccionesAprendidas\":\"Intento de cierre por admin\"}"))
                .andExpect(status().isForbidden());

        String cierreJson = """
                {
                  "leccionesAprendidas": "Guardar y respaldar las configuraciones de routers tras cada modificación de rutas estáticas del segmento 192.168.1.0."
                }
                """;

        mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/aceptar-solucion")
                        .session(sesionCliente)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(cierreJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoNombre").value("Cerrado"))
                .andExpect(jsonPath("$.encuestaHabilitada").value(true))
                .andExpect(jsonPath("$.fechaCierre").isNotEmpty());

        // 9. Encuesta de satisfacción al cierre (una sola vez por ticket)
        mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/encuesta")
                        .session(sesionCliente)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estrellas\":5,\"comentario\":\"Conectividad al segmento 192.168.1.0 restablecida completamente.\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.estrellas").value(5));

        mockMvc.perform(post("/api/v1/tickets/" + ticketId + "/encuesta")
                        .session(sesionCliente)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estrellas\":4}"))
                .andExpect(status().isConflict());

        // 10. Reporte técnico consolidado equivalente al FESA-2026-001 (API REST + Vista Web)
        mockMvc.perform(get("/api/v1/tickets/" + ticketId + "/reporte").session(sesionAdmin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ticket.folio").value(folioEsperado))
                .andExpect(jsonPath("$.ticket.estadoNombre").value("Cerrado"))
                .andExpect(jsonPath("$.ticket.descripcion", containsString("192.168.1.0")))
                .andExpect(jsonPath("$.ticket.medioTransmision").value("Cableado Ethernet UTP Cat 6"))
                .andExpect(jsonPath("$.ticket.servicioImpactado").value("Conectividad entre subredes / VLANs"))
                .andExpect(jsonPath("$.ticket.areaAfectada").value("Laboratorio de Redes - Edificio A2"))
                .andExpect(jsonPath("$.ticket.causaRaiz", containsString("192.168.1.0/24")))
                .andExpect(jsonPath("$.ticket.accionesCorrectivas", containsString("ip route 192.168.1.0")))
                .andExpect(jsonPath("$.ticket.pruebasPosteriores", containsString("ping")))
                .andExpect(jsonPath("$.ticket.leccionesAprendidas", containsString("respaldar")))
                .andExpect(jsonPath("$.ticket.fechaRegistro").isNotEmpty())
                .andExpect(jsonPath("$.ticket.fechaCierre").isNotEmpty())
                .andExpect(jsonPath("$.ticket.duracionInterrupcionMinutos").isNumber())
                .andExpect(jsonPath("$.ticket.duracionAtencionMinutos").isNumber())
                .andExpect(jsonPath("$.bitacora", hasSize(7)))
                .andExpect(jsonPath("$.bitacora[0].estadoNuevo").value("Abierto"))
                .andExpect(jsonPath("$.bitacora[1].estadoNuevo").value("Registrado"))
                .andExpect(jsonPath("$.bitacora[2].estadoNuevo").value("En proceso"))
                .andExpect(jsonPath("$.bitacora[3].estadoNuevo").value("En pausa"))
                .andExpect(jsonPath("$.bitacora[4].estadoNuevo").value("En proceso"))
                .andExpect(jsonPath("$.bitacora[5].estadoNuevo").value("Resuelto"))
                .andExpect(jsonPath("$.bitacora[6].estadoNuevo").value("Cerrado"))
                .andExpect(jsonPath("$.comentarios", hasSize(1)))
                .andExpect(jsonPath("$.adjuntos", hasSize(1)))
                .andExpect(jsonPath("$.encuesta.estrellas").value(5));

        // Verificar que la vista web imprimible del reporte también renderiza el caso completo
        mockMvc.perform(get("/tickets/" + ticketId + "/reporte").session(sesionCliente))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(folioEsperado)))
                .andExpect(content().string(containsString("192.168.1.0")))
                .andExpect(content().string(containsString("Reporte Técnico de Falla de Red")))
                .andExpect(content().string(containsString("diagnostico_192_168_1_0.txt")))
                .andExpect(content().string(containsString("5 / 5 estrellas")));
    }
}
