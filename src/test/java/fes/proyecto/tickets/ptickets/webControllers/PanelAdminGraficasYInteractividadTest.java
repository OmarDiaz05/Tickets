package fes.proyecto.tickets.ptickets.webControllers;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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
import fes.proyecto.tickets.ptickets.controllers.TicketController;
import fes.proyecto.tickets.ptickets.dtos.ConteoEstadoDto;
import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.GlobalExceptionHandler;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.AccesoDenegadoHandler;
import fes.proyecto.tickets.ptickets.security.NoAutenticadoEntryPoint;
import fes.proyecto.tickets.ptickets.security.RespuestaJson;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
import fes.proyecto.tickets.ptickets.security.UsuarioDetailsService;

@WebMvcTest({TicketController.class, TicketWebController.class})
@Import({
        SecurityConfig.class,
        PasswordConfig.class,
        UsuarioDetailsService.class,
        NoAutenticadoEntryPoint.class,
        AccesoDenegadoHandler.class,
        RespuestaJson.class,
        GlobalExceptionHandler.class
})
class PanelAdminGraficasYInteractividadTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketBusinessLayer ticketBusinessLayer;

    @MockitoBean
    private ICategoriaFallaRepository categoriaFallaRepository;

    @MockitoBean
    private IPrioridadRepository prioridadRepository;

    @MockitoBean
    private IEstadoTicketRepository estadoTicketRepository;

    @MockitoBean
    private AdjuntoBusinessLayer adjuntoBusinessLayer;

    @MockitoBean
    private EncuestaBusinessLayer encuestaBusinessLayer;

    @MockitoBean
    private IUsuarioRepository usuarioRepository;

    private UsuarioAutenticado sesion(int id, String email, String rol) {
        return new UsuarioAutenticado(id, email, "hash", rol, true);
    }

    @Test
    @DisplayName("7.2 — GET /api/v1/tickets/metricas/estados protege con 401 sin sesión y 403 para CLIENTE")
    void metricasEstados_SeguridadPorRol() throws Exception {
        mockMvc.perform(get("/api/v1/tickets/metricas/estados"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/v1/tickets/metricas/estados")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isForbidden());

        verifyNoInteractions(ticketBusinessLayer);

        when(ticketBusinessLayer.obtenerConteoPorEstado()).thenReturn(List.of(
                new ConteoEstadoDto("Abierto", 3),
                new ConteoEstadoDto("En proceso", 2),
                new ConteoEstadoDto("Cerrado", 4)
        ));

        mockMvc.perform(get("/api/v1/tickets/metricas/estados")
                        .with(user(sesion(2, "admin@aragon.unam.mx", "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].estado").value("Abierto"))
                .andExpect(jsonPath("$[0].total").value(3))
                .andExpect(jsonPath("$[2].estado").value("Cerrado"))
                .andExpect(jsonPath("$[2].total").value(4));
    }

    @Test
    @DisplayName("7.2 y 7.3 — Panel admin renderiza gráficas Chart.js, filtros completos fetch, carga y toasts")
    void panelAdmin_RenderizaChartJsYFiltrosInteractivos() throws Exception {
        Usuario admin = new Usuario();
        admin.setId(2);
        admin.setNombre("Ing. Carlos Ruiz");

        when(ticketBusinessLayer.obtenerTodos()).thenReturn(List.of());
        when(categoriaFallaRepository.findAll()).thenReturn(List.of(new CategoriaFalla(1, "Enrutamiento")));
        when(prioridadRepository.findAll()).thenReturn(List.of(new Prioridad(1, "Alta", 3)));
        when(estadoTicketRepository.findAll()).thenReturn(List.of(new EstadoTicket(1, "Abierto", 1)));
        when(usuarioRepository.findByRolAndActivoTrue("ADMIN")).thenReturn(List.of(admin));

        mockMvc.perform(get("/tickets/admin")
                        .with(user(sesion(2, "admin@aragon.unam.mx", "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("chart.umd.min.js")))
                .andExpect(content().string(containsString("id=\"graficaTicketsEstado\"")))
                .andExpect(content().string(containsString("id=\"graficaPromedioEncuestas\"")))
                .andExpect(content().string(containsString("id=\"filtroAdministrador\"")))
                .andExpect(content().string(containsString("id=\"filtroFechaDesde\"")))
                .andExpect(content().string(containsString("id=\"filtroFechaHasta\"")))
                .andExpect(content().string(containsString("id=\"indicadorCargaTabla\"")))
                .andExpect(content().string(containsString("id=\"contenedorToastsAdmin\"")))
                .andExpect(content().string(containsString("/api/v1/tickets/metricas/estados")))
                .andExpect(content().string(containsString("/api/v1/encuestas/resumen")));
    }

    @Test
    @DisplayName("7.3 — Vista mis-tickets incluye filtro por estado, recarga fetch y contenedor de toasts")
    void misTickets_RenderizaInteractividadYToasts() throws Exception {
        when(ticketBusinessLayer.obtenerMisTickets()).thenReturn(List.of());

        mockMvc.perform(get("/tickets/mis-tickets")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"filtroEstadoCliente\"")))
                .andExpect(content().string(containsString("id=\"btnRefrescarMisTickets\"")))
                .andExpect(content().string(containsString("id=\"contenedorToastsCliente\"")));
    }
}
