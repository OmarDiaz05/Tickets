package fes.proyecto.tickets.ptickets.webControllers;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.flash;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import fes.proyecto.tickets.ptickets.businessLayer.TicketBusinessLayer;
import fes.proyecto.tickets.ptickets.dtos.AceptarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.CambioEstadoDtoIn;
import fes.proyecto.tickets.ptickets.dtos.RechazarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDtoIn;
import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;

@ExtendWith(MockitoExtension.class)
class TicketWebControllerTest {

    private MockMvc mockMvc;

    @Mock
    private TicketBusinessLayer ticketBusinessLayer;

    @Mock
    private ICategoriaFallaRepository categoriaFallaRepository;

    @Mock
    private IPrioridadRepository prioridadRepository;

    @InjectMocks
    private TicketWebController ticketWebController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(ticketWebController).build();
    }

    @Test
    @DisplayName("5.10 — GET /tickets/crear devuelve vista tickets/crear con categorías y prioridades")
    void vistaCrear_DevuelveVistaCrear() throws Exception {
        when(categoriaFallaRepository.findAll()).thenReturn(List.of(new CategoriaFalla(1, "Conectividad")));
        when(prioridadRepository.findAll()).thenReturn(List.of(new Prioridad(1, "Alta", 3)));

        mockMvc.perform(get("/tickets/crear"))
                .andExpect(status().isOk())
                .andExpect(view().name("tickets/crear"))
                .andExpect(model().attributeExists("ticketDtoIn"))
                .andExpect(model().attributeExists("categorias"))
                .andExpect(model().attributeExists("prioridades"));
    }

    @Test
    @DisplayName("5.10 — GET /tickets/mis-tickets devuelve vista tickets/mis-tickets")
    void vistaMisTickets_DevuelveVista() throws Exception {
        TicketDto dto = new TicketDto();
        dto.setId(1);
        dto.setFolio("TICK-2026-0001");
        when(ticketBusinessLayer.obtenerMisTickets()).thenReturn(List.of(dto));

        mockMvc.perform(get("/tickets/mis-tickets"))
                .andExpect(status().isOk())
                .andExpect(view().name("tickets/mis-tickets"))
                .andExpect(model().attributeExists("tickets"));
    }

    @Test
    @DisplayName("5.10 — GET /tickets/admin devuelve vista tickets/admin")
    void vistaAdmin_DevuelveVistaAdmin() throws Exception {
        when(ticketBusinessLayer.obtenerTodos()).thenReturn(List.of());
        when(categoriaFallaRepository.findAll()).thenReturn(List.of());
        when(prioridadRepository.findAll()).thenReturn(List.of());

        mockMvc.perform(get("/tickets/admin"))
                .andExpect(status().isOk())
                .andExpect(view().name("tickets/admin"))
                .andExpect(model().attributeExists("tickets"))
                .andExpect(model().attributeExists("categorias"))
                .andExpect(model().attributeExists("prioridades"));
    }

    @Test
    @DisplayName("5.10 — GET /tickets/{id} devuelve vista detalle con ticket e historial")
    void vistaDetalle_DevuelveVistaDetalle() throws Exception {
        TicketDto dto = new TicketDto();
        dto.setId(1);
        dto.setFolio("TICK-2026-0001");
        when(ticketBusinessLayer.obtenerPorId(1)).thenReturn(dto);
        when(ticketBusinessLayer.obtenerHistorialPorTicketId(1)).thenReturn(List.of());

        mockMvc.perform(get("/tickets/1"))
                .andExpect(status().isOk())
                .andExpect(view().name("tickets/detalle"))
                .andExpect(model().attributeExists("ticket"))
                .andExpect(model().attributeExists("historial"));
    }

    @Test
    @DisplayName("5.10 — POST /tickets/crear guarda ticket y redirige al detalle")
    void guardarTicket_Exitoso_RedirigeADetalle() throws Exception {
        TicketDto creado = new TicketDto();
        creado.setId(10);
        creado.setFolio("TICK-2026-0010");
        when(ticketBusinessLayer.crear(any(TicketDtoIn.class))).thenReturn(creado);

        mockMvc.perform(post("/tickets/crear")
                .param("categoriaId", "1")
                .param("prioridadId", "2")
                .param("descripcion", "Falla de switch"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/10"))
                .andExpect(flash().attributeExists("mensaje"));
    }

    @Test
    @DisplayName("5.10 — POST /tickets/{id}/cambiar-estado exitoso redirige con mensaje flash")
    void cambiarEstado_Exitoso_Redirige() throws Exception {
        TicketDto actualizado = new TicketDto();
        actualizado.setId(1);
        actualizado.setEstadoNombre("En proceso");
        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class))).thenReturn(actualizado);

        mockMvc.perform(post("/tickets/1/cambiar-estado")
                .param("nuevoEstado", "En proceso")
                .param("motivoGeneral", "Inicio de atención"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/1"))
                .andExpect(flash().attributeExists("mensaje"));
    }

    @Test
    @DisplayName("5.10 — POST /tickets/{id}/cambiar-estado con error redirige con mensaje flash de error")
    void cambiarEstado_Error_RedirigeConError() throws Exception {
        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Salto de estado no permitido"));

        mockMvc.perform(post("/tickets/1/cambiar-estado")
                .param("nuevoEstado", "Cerrado"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/1"))
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    @DisplayName("5.11 — POST /tickets/{id}/aceptar-solucion redirige con mensaje de éxito")
    void aceptarSolucion_Exitoso_Redirige() throws Exception {
        TicketDto cerrado = new TicketDto();
        cerrado.setId(1);
        cerrado.setEstadoNombre("Cerrado");
        when(ticketBusinessLayer.aceptarSolucion(eq(1), any(AceptarSolucionDtoIn.class))).thenReturn(cerrado);

        mockMvc.perform(post("/tickets/1/aceptar-solucion")
                .param("leccionesAprendidas", "Revisión técnica satisfactoria"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/1"))
                .andExpect(flash().attributeExists("mensaje"));
    }

    @Test
    @DisplayName("5.11 — POST /tickets/{id}/rechazar-solucion redirige con mensaje de reanudación")
    void rechazarSolucion_Exitoso_Redirige() throws Exception {
        TicketDto reabierto = new TicketDto();
        reabierto.setId(1);
        reabierto.setEstadoNombre("En proceso");
        when(ticketBusinessLayer.rechazarSolucion(eq(1), any(RechazarSolucionDtoIn.class))).thenReturn(reabierto);

        mockMvc.perform(post("/tickets/1/rechazar-solucion")
                .param("motivo", "La red sigue sin responder"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/tickets/1"))
                .andExpect(flash().attributeExists("mensaje"));
    }
}
