package fes.proyecto.tickets.ptickets.webControllers;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import fes.proyecto.tickets.ptickets.businessLayer.UsuarioBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.VerificacionCorreoBusinessLayer;
import fes.proyecto.tickets.ptickets.config.PasswordConfig;
import fes.proyecto.tickets.ptickets.config.SecurityConfig;
import fes.proyecto.tickets.ptickets.controllers.AuthWebController;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.AccesoDenegadoHandler;
import fes.proyecto.tickets.ptickets.security.NoAutenticadoEntryPoint;
import fes.proyecto.tickets.ptickets.security.RespuestaJson;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
import fes.proyecto.tickets.ptickets.security.UsuarioDetailsService;

@WebMvcTest({AuthWebController.class, TicketWebController.class})
@Import({
        SecurityConfig.class,
        PasswordConfig.class,
        UsuarioDetailsService.class,
        NoAutenticadoEntryPoint.class,
        AccesoDenegadoHandler.class,
        RespuestaJson.class
})
class DisenoUnificadoWebTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UsuarioBusinessLayer usuarioBusinessLayer;

    @MockitoBean
    private VerificacionCorreoBusinessLayer verificacionCorreoBusinessLayer;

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

    private TicketDto ticketEjemplo() {
        TicketDto dto = new TicketDto();
        dto.setId(1);
        dto.setFolio("FESA-2026-001");
        dto.setUsuarioId(1);
        dto.setUsuarioNombre("Cliente FESA");
        dto.setUsuarioEmail("cliente@aragon.unam.mx");
        dto.setAdministradorAsignadoNombre("Ing. Carlos Ruiz");
        dto.setCategoriaNombre("Enrutamiento");
        dto.setPrioridadNombre("Crítica");
        dto.setEstadoNombre("En proceso");
        dto.setDescripcion("Pérdida de conectividad en segmento 192.168.1.0");
        dto.setAreaAfectada("Laboratorio L4");
        dto.setServicioImpactado("Red académica");
        dto.setFechaRegistro(LocalDateTime.of(2026, 12, 8, 11, 0));
        dto.setDesdeCuando(LocalDateTime.of(2026, 12, 8, 10, 30));
        dto.setTransicionesPermitidas(Set.of("En pausa", "Resuelto"));
        return dto;
    }

    @Test
    @DisplayName("7.1 — Pantallas de autenticación y verificación cargan estilos.css y navbar FES Aragón")
    void vistasAutenticacion_UsanDisenoUnificado() throws Exception {
        for (String ruta : List.of("/login", "/registro/cliente", "/registro/admin", "/verificar-correo")) {
            mockMvc.perform(get(ruta))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("/css/estilos.css")))
                    .andExpect(content().string(containsString("navbar-fesa")))
                    .andExpect(content().string(containsString("btn-primario")));
        }
    }

    @Test
    @DisplayName("7.1 — Vista de cliente usa estilos unificados, insignias coherentes y navbar sin opciones de admin")
    void vistasCliente_NavbarPorRolEInsigniasUnificadas() throws Exception {
        when(ticketBusinessLayer.obtenerMisTickets()).thenReturn(List.of(ticketEjemplo()));
        when(categoriaFallaRepository.findAll()).thenReturn(List.of(new CategoriaFalla(1, "Enrutamiento")));
        when(prioridadRepository.findAll()).thenReturn(List.of(new Prioridad(1, "Crítica", 4)));

        mockMvc.perform(get("/tickets/mis-tickets")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/estilos.css")))
                .andExpect(content().string(containsString("navbar-fesa")))
                .andExpect(content().string(containsString("badge-estado-proceso")))
                .andExpect(content().string(containsString("badge-prioridad-critica")))
                .andExpect(content().string(containsString("/tickets/crear")))
                .andExpect(content().string(not(containsString("Panel Administrador"))));

        mockMvc.perform(get("/tickets/crear")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/estilos.css")))
                .andExpect(content().string(containsString("card-header-fesa")))
                .andExpect(content().string(not(containsString("Panel Administrador"))));
    }

    @Test
    @DisplayName("7.1 — Panel de administrador usa estilos unificados, insignias coherentes y navbar de admin")
    void vistaAdmin_NavbarPorRolEInsigniasUnificadas() throws Exception {
        when(ticketBusinessLayer.obtenerTodos()).thenReturn(List.of(ticketEjemplo()));
        when(categoriaFallaRepository.findAll()).thenReturn(List.of(new CategoriaFalla(1, "Enrutamiento")));
        when(prioridadRepository.findAll()).thenReturn(List.of(new Prioridad(1, "Crítica", 4)));

        mockMvc.perform(get("/tickets/admin")
                        .with(user(sesion(2, "admin@aragon.unam.mx", "ADMIN"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/estilos.css")))
                .andExpect(content().string(containsString("navbar-fesa")))
                .andExpect(content().string(containsString("badge-estado-proceso")))
                .andExpect(content().string(containsString("badge-prioridad-critica")))
                .andExpect(content().string(containsString("Panel Administrador")))
                .andExpect(content().string(not(containsString("Reportar Falla"))));
    }

    @Test
    @DisplayName("7.1 — Detalle y encuesta renderizan con estilos.css y badges unificados sin CSS duplicado")
    void detalleYEncuesta_UsanDisenoUnificado() throws Exception {
        TicketDto cerrado = ticketEjemplo();
        cerrado.setEstadoNombre("Cerrado");
        cerrado.setEncuestaHabilitada(true);

        when(ticketBusinessLayer.obtenerPorId(1)).thenReturn(cerrado);
        when(ticketBusinessLayer.obtenerHistorialPorTicketId(1)).thenReturn(List.of());
        when(adjuntoBusinessLayer.listarPorTicket(1)).thenReturn(List.of());
        when(encuestaBusinessLayer.obtenerOpcionalPorTicketId(1)).thenReturn(Optional.empty());

        mockMvc.perform(get("/tickets/1")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/estilos.css")))
                .andExpect(content().string(containsString("badge-estado-cerrado")))
                .andExpect(content().string(containsString("badge-prioridad-critica")))
                .andExpect(content().string(containsString("sidebar-acciones-sticky")));

        mockMvc.perform(get("/tickets/1/encuesta")
                        .with(user(sesion(1, "cliente@aragon.unam.mx", "CLIENTE"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/estilos.css")))
                .andExpect(content().string(containsString("card-header-fesa")));
    }
}
