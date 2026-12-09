package fes.proyecto.tickets.ptickets.webControllers;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import fes.proyecto.tickets.ptickets.businessLayer.AdjuntoBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.EncuestaBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.TicketBusinessLayer;
import fes.proyecto.tickets.ptickets.config.PasswordConfig;
import fes.proyecto.tickets.ptickets.config.SecurityConfig;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDto;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.AccesoDenegadoHandler;
import fes.proyecto.tickets.ptickets.security.NoAutenticadoEntryPoint;
import fes.proyecto.tickets.ptickets.security.RespuestaJson;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
import fes.proyecto.tickets.ptickets.security.UsuarioDetailsService;

@WebMvcTest(TicketWebController.class)
@Import({
        SecurityConfig.class,
        PasswordConfig.class,
        UsuarioDetailsService.class,
        NoAutenticadoEntryPoint.class,
        AccesoDenegadoHandler.class,
        RespuestaJson.class
})
class TicketDetalleYEncuestaWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketBusinessLayer ticketBusinessLayer;

    @MockitoBean
    private ICategoriaFallaRepository categoriaFallaRepository;

    @MockitoBean
    private IPrioridadRepository prioridadRepository;

    @MockitoBean
    private AdjuntoBusinessLayer adjuntoBusinessLayer;

    @MockitoBean
    private EncuestaBusinessLayer encuestaBusinessLayer;

    @MockitoBean
    private IUsuarioRepository usuarioRepository;

    private UsuarioAutenticado sesion(int id, String email, String rol) {
        return new UsuarioAutenticado(id, email, "hash", rol, true);
    }

    private TicketDto ticketDto(int id, String estadoNombre, boolean encuestaHabilitada) {
        TicketDto dto = new TicketDto();
        dto.setId(id);
        dto.setFolio("FESA-2026-001");
        dto.setUsuarioId(1);
        dto.setUsuarioNombre("Cliente Prueba");
        dto.setUsuarioEmail("cliente@aragon.unam.mx");
        dto.setAdministradorAsignadoId(2);
        dto.setAdministradorAsignadoNombre("Ing. Carlos Ruiz");
        dto.setCategoriaNombre("Enrutamiento");
        dto.setPrioridadNombre("Alta");
        dto.setEstadoNombre(estadoNombre);
        dto.setEstado(estadoNombre);
        dto.setDescripcion("Falla en ruta estática 192.168.1.0");
        dto.setAreaAfectada("Laboratorio L4");
        dto.setServicioImpactado("Red académica");
        dto.setFechaRegistro(LocalDateTime.of(2026, 12, 8, 10, 0));
        dto.setDesdeCuando(LocalDateTime.of(2026, 12, 8, 9, 30));
        dto.setEncuestaHabilitada(encuestaHabilitada);
        dto.setTransicionesPermitidas(Set.of());
        return dto;
    }

    @Test
    @DisplayName("6.15 y 6.16 — Detalle de ticket cerrado sin encuesta muestra formulario de estrellas y avisos")
    void detalleTicketCerradoSinEncuesta_MuestraFormularioEncuestaYChat() throws Exception {
        when(ticketBusinessLayer.obtenerPorId(1)).thenReturn(ticketDto(1, "Cerrado", true));
        when(ticketBusinessLayer.obtenerHistorialPorTicketId(1)).thenReturn(List.of());
        when(adjuntoBusinessLayer.listarPorTicket(1)).thenReturn(List.of());
        when(encuestaBusinessLayer.obtenerOpcionalPorTicketId(1)).thenReturn(Optional.empty());

        mockMvc.perform(get("/tickets/1")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(view().name("tickets/detalle"))
                .andExpect(content().string(containsString("id=\"contenedorToasts\"")))
                .andExpect(content().string(containsString("id=\"contenedorComentarios\"")))
                .andExpect(content().string(containsString("id=\"galeriaAdjuntos\"")))
                .andExpect(content().string(containsString("id=\"formEncuestaInline\"")))
                .andExpect(content().string(containsString("id=\"selectorEstrellasInline\"")));
    }

    @Test
    @DisplayName("6.16 — Detalle de ticket cerrado con encuesta existente muestra resultado y oculta formulario")
    void detalleTicketCerradoConEncuesta_MuestraResultadoYOcultaFormulario() throws Exception {
        EncuestaTicketDto encuesta = new EncuestaTicketDto(
                5, 1, "FESA-2026-001", "Enrutamiento", "Ing. Carlos Ruiz",
                5, "Atención impecable", LocalDateTime.of(2026, 12, 8, 14, 0));
        when(ticketBusinessLayer.obtenerPorId(1)).thenReturn(ticketDto(1, "Cerrado", true));
        when(ticketBusinessLayer.obtenerHistorialPorTicketId(1)).thenReturn(List.of());
        when(adjuntoBusinessLayer.listarPorTicket(1)).thenReturn(List.of());
        when(encuestaBusinessLayer.obtenerOpcionalPorTicketId(1)).thenReturn(Optional.of(encuesta));

        mockMvc.perform(get("/tickets/1")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(view().name("tickets/detalle"))
                .andExpect(content().string(containsString("id=\"resultadoEncuestaServidor\"")))
                .andExpect(content().string(containsString("Atención impecable")))
                .andExpect(content().string(not(containsString("id=\"formEncuestaInline\""))));
    }

    @Test
    @DisplayName("6.15 — Detalle de ticket en proceso habilita subida de adjuntos con vista previa local y chat")
    void detalleTicketEnProceso_MuestraAdjuntosFetchYChatSinEncuesta() throws Exception {
        when(ticketBusinessLayer.obtenerPorId(2)).thenReturn(ticketDto(2, "En proceso", false));
        when(ticketBusinessLayer.obtenerHistorialPorTicketId(2)).thenReturn(List.of());
        when(adjuntoBusinessLayer.listarPorTicket(2)).thenReturn(List.of());
        when(encuestaBusinessLayer.obtenerOpcionalPorTicketId(2)).thenReturn(Optional.empty());

        mockMvc.perform(get("/tickets/2")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"formSubirAdjunto\"")))
                .andExpect(content().string(containsString("id=\"vistaPreviaLocalAdjunto\"")))
                .andExpect(content().string(containsString("id=\"formComentarioChat\"")))
                .andExpect(content().string(not(containsString("id=\"bloqueEncuesta\""))));
    }

    @Test
    @DisplayName("6.16 — Pantalla dedicada GET /tickets/{id}/encuesta renderiza vista de encuesta")
    void vistaEncuestaDedicada_TicketCerrado_RenderizaFormulario() throws Exception {
        when(ticketBusinessLayer.obtenerPorId(1)).thenReturn(ticketDto(1, "Cerrado", true));
        when(encuestaBusinessLayer.obtenerOpcionalPorTicketId(1)).thenReturn(Optional.empty());

        mockMvc.perform(get("/tickets/1/encuesta")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(view().name("tickets/encuesta"))
                .andExpect(content().string(containsString("id=\"formEncuestaDedicada\"")));
    }

    @Test
    @DisplayName("6.16 — POST /tickets/{id}/encuesta guarda encuesta y redirige al detalle con mensaje")
    void registrarEncuestaWeb_Valida_RedirigeConMensaje() throws Exception {
        EncuestaTicketDto guardada = new EncuestaTicketDto(
                8, 1, "FESA-2026-001", "Enrutamiento", "Ing. Carlos Ruiz",
                4, "Buen servicio", LocalDateTime.now());
        when(encuestaBusinessLayer.registrarEncuesta(eq(1), any(EncuestaTicketDtoIn.class)))
                .thenReturn(guardada);

        mockMvc.perform(post("/tickets/1/encuesta")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE")))
                        .with(csrf())
                        .param("estrellas", "4")
                        .param("comentario", "Buen servicio"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/1"))
                .andExpect(flash().attributeExists("mensaje"));
    }

    @Test
    @DisplayName("6.16 — POST /tickets/{id}/encuesta duplicada redirige con flash de error")
    void registrarEncuestaWeb_Duplicada_RedirigeConError() throws Exception {
        when(encuestaBusinessLayer.registrarEncuesta(eq(1), any(EncuestaTicketDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Este ticket ya cuenta con una encuesta de satisfacción registrada."));

        mockMvc.perform(post("/tickets/1/encuesta")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE")))
                        .with(csrf())
                        .param("estrellas", "5"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/1"))
                .andExpect(flash().attributeExists("error"));
    }
}
