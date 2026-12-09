package fes.proyecto.tickets.ptickets.controllers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import fes.proyecto.tickets.ptickets.businessLayer.EncuestaBusinessLayer;
import fes.proyecto.tickets.ptickets.config.PasswordConfig;
import fes.proyecto.tickets.ptickets.config.SecurityConfig;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDto;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.PromedioEncuestaDto;
import fes.proyecto.tickets.ptickets.dtos.ResumenEncuestasDto;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.GlobalExceptionHandler;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.AccesoDenegadoHandler;
import fes.proyecto.tickets.ptickets.security.NoAutenticadoEntryPoint;
import fes.proyecto.tickets.ptickets.security.RespuestaJson;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
import fes.proyecto.tickets.ptickets.security.UsuarioDetailsService;

@WebMvcTest(EncuestaController.class)
@Import({
        SecurityConfig.class,
        PasswordConfig.class,
        UsuarioDetailsService.class,
        NoAutenticadoEntryPoint.class,
        AccesoDenegadoHandler.class,
        RespuestaJson.class,
        GlobalExceptionHandler.class
})
class EncuestaControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private EncuestaBusinessLayer encuestaBusinessLayer;

    @MockitoBean
    private IUsuarioRepository usuarioRepository;

    private UsuarioAutenticado sesion(int id, String email, String rol) {
        return new UsuarioAutenticado(id, email, "hash", rol, true);
    }

    @Test
    @DisplayName("6.13 — POST encuesta sin sesión responde 401")
    void registrarEncuesta_SinSesion_Retorna401() throws Exception {
        mockMvc.perform(post("/api/v1/tickets/1/encuesta")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estrellas\":5,\"comentario\":\"Excelente\"}"))
                .andExpect(status().isUnauthorized());

        verifyNoInteractions(encuestaBusinessLayer);
    }

    @Test
    @DisplayName("6.13 — POST encuesta con rol ADMIN responde 403")
    void registrarEncuesta_ConRolAdmin_Retorna403() throws Exception {
        mockMvc.perform(post("/api/v1/tickets/1/encuesta")
                        .with(user(sesion(2, "admin@aragon.unam.mx", "ADMIN")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estrellas\":5,\"comentario\":\"No permitido\"}"))
                .andExpect(status().isForbidden());

        verifyNoInteractions(encuestaBusinessLayer);
    }

    @Test
    @DisplayName("6.13 — POST encuesta con estrellas fuera de rango responde 400")
    void registrarEncuesta_EstrellasInvalidas_Retorna400() throws Exception {
        mockMvc.perform(post("/api/v1/tickets/1/encuesta")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estrellas\":6,\"comentario\":\"Demasiadas\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(encuestaBusinessLayer);
    }

    @Test
    @DisplayName("6.13 — POST encuesta válida como CLIENTE responde 201 Created")
    void registrarEncuesta_ClienteValido_Retorna201() throws Exception {
        EncuestaTicketDto dto = new EncuestaTicketDto(
                10, 1, "FESA-2026-001", "Enrutamiento", "Ing. Carlos Ruiz",
                5, "Solución rápida", LocalDateTime.of(2026, 12, 8, 18, 0));
        when(encuestaBusinessLayer.registrarEncuesta(eq(1), any(EncuestaTicketDtoIn.class)))
                .thenReturn(dto);

        mockMvc.perform(post("/api/v1/tickets/1/encuesta")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estrellas\":5,\"comentario\":\"Solución rápida\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(10))
                .andExpect(jsonPath("$.estrellas").value(5))
                .andExpect(jsonPath("$.ticketFolio").value("FESA-2026-001"));
    }

    @Test
    @DisplayName("6.13 — POST encuesta duplicada o ticket no cerrado responde 409 Conflict")
    void registrarEncuesta_Duplicada_Retorna409() throws Exception {
        when(encuestaBusinessLayer.registrarEncuesta(eq(1), any(EncuestaTicketDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Este ticket ya cuenta con una encuesta de satisfacción registrada."));

        mockMvc.perform(post("/api/v1/tickets/1/encuesta")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE")))
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"estrellas\":4}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    @DisplayName("6.13 — GET encuesta de un ticket responde 200 para cliente o admin")
    void obtenerEncuesta_Autenticado_Retorna200() throws Exception {
        EncuestaTicketDto dto = new EncuestaTicketDto(
                10, 1, "FESA-2026-001", "Enrutamiento", "Ing. Carlos Ruiz",
                4, "Buen servicio", LocalDateTime.of(2026, 12, 8, 18, 0));
        when(encuestaBusinessLayer.obtenerPorTicketId(1)).thenReturn(dto);

        mockMvc.perform(get("/api/v1/tickets/1/encuesta")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estrellas").value(4));
    }

    @Test
    @DisplayName("6.14 — Endpoints de promedios rechazan CLIENTE con 403 y responden 200 para ADMIN")
    void promedios_PermisosPorRol() throws Exception {
        mockMvc.perform(get("/api/v1/encuestas/promedios/categorias")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/encuestas/promedios/administradores")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/v1/encuestas/resumen")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isForbidden());

        when(encuestaBusinessLayer.obtenerPromediosPorCategoria())
                .thenReturn(List.of(new PromedioEncuestaDto(1, "Enrutamiento", 4.75, 4)));
        when(encuestaBusinessLayer.obtenerPromediosPorAdministrador())
                .thenReturn(List.of(new PromedioEncuestaDto(2, "Ing. Carlos Ruiz", 4.8, 5)));
        when(encuestaBusinessLayer.obtenerResumenPromedios())
                .thenReturn(new ResumenEncuestasDto(
                        4.75, 4,
                        List.of(new PromedioEncuestaDto(1, "Enrutamiento", 4.75, 4)),
                        List.of(new PromedioEncuestaDto(2, "Ing. Carlos Ruiz", 4.8, 5))));

        mockMvc.perform(get("/api/v1/encuestas/promedios/categorias")
                        .with(user(sesion(2, "admin@aragon.unam.mx", "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombre").value("Enrutamiento"))
                .andExpect(jsonPath("$[0].promedioEstrellas").value(4.75));

        mockMvc.perform(get("/api/v1/encuestas/promedios/administradores")
                        .with(user(sesion(2, "admin@aragon.unam.mx", "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].nombre").value("Ing. Carlos Ruiz"))
                .andExpect(jsonPath("$[0].promedioEstrellas").value(4.8));

        mockMvc.perform(get("/api/v1/encuestas/resumen")
                        .with(user(sesion(2, "admin@aragon.unam.mx", "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.promedioGeneral").value(4.75))
                .andExpect(jsonPath("$.totalEncuestas").value(4));
    }
}
