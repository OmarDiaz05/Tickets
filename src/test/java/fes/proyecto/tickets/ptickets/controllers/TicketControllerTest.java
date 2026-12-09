package fes.proyecto.tickets.ptickets.controllers;

import java.time.LocalDateTime;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import com.fasterxml.jackson.databind.ObjectMapper;
import fes.proyecto.tickets.ptickets.dtos.AceptarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.CambioEstadoDtoIn;
import fes.proyecto.tickets.ptickets.dtos.HistorialEstadoDto;
import fes.proyecto.tickets.ptickets.dtos.RechazarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;

import fes.proyecto.tickets.ptickets.businessLayer.TicketBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.TicketBusinessLayer.ResultadoRegistro;
import fes.proyecto.tickets.ptickets.config.PasswordConfig;
import fes.proyecto.tickets.ptickets.config.SecurityConfig;
import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.dtos.PaginaDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketFiltroDto;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.AccesoDenegadoHandler;
import fes.proyecto.tickets.ptickets.security.NoAutenticadoEntryPoint;
import fes.proyecto.tickets.ptickets.security.RespuestaJson;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
import fes.proyecto.tickets.ptickets.security.UsuarioDetailsService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(TicketController.class)
@Import({
        SecurityConfig.class,
        PasswordConfig.class,
        UsuarioDetailsService.class,
        NoAutenticadoEntryPoint.class,
        AccesoDenegadoHandler.class,
        RespuestaJson.class
})
class TicketControllerTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    private TicketDto crearTicketDtoPrueba(int id, String folio, String estado) {
        TicketDto dto = new TicketDto();
        dto.setId(id);
        dto.setFolio(folio);
        dto.setEstadoId(1);
        dto.setEstadoNombre(estado);
        dto.setEstado(estado);
        dto.setCategoriaId(1);
        dto.setCategoriaNombre("Conectividad");
        dto.setCategoria("Conectividad");
        dto.setPrioridadId(1);
        dto.setPrioridadNombre("Alta");
        dto.setPrioridad("Alta");
        dto.setUsuarioId(10);
        dto.setUsuarioNombre("Ana Lopez");
        dto.setNombreCliente("Ana Lopez");
        dto.setUsuarioEmail("ana@example.com");
        dto.setCorreoCliente("ana@example.com");
        dto.setDescripcion("Problema de red");
        dto.setAreaAfectada("Edificio A");
        dto.setServicioImpactado("Internet");
        dto.setFechaRegistro(LocalDateTime.now());
        dto.setActivo(true);
        dto.setTransicionesPermitidas(Set.of("En proceso", "Cancelado"));
        return dto;
    }

    private static final UsuarioAutenticado CLIENTE =
            new UsuarioAutenticado(10, "ana@example.com", "hash", "CLIENTE", true);
    private static final UsuarioAutenticado ADMIN =
            new UsuarioAutenticado(20, "carlos@example.com", "hash", "ADMIN", true);

    private static final String TICKET_JSON = """
            {"categoriaId":1,"prioridadId":2,"descripcion":"Sin internet en el edificio A",
             "desdeCuando":"2026-11-20T09:30:00","areaAfectada":"Edificio A",
             "servicioImpactado":"Internet","medioTransmision":"Fibra óptica","guid":"guid-ticket-001"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketBusinessLayer ticketBusinessLayer;

    @MockitoBean
    private IUsuarioRepository usuarioRepository; // requerido por UsuarioDetailsService

    @Test
    void crear_ClienteConSesion_Retorna201ConIdDelUsuarioDeLaSesion() throws Exception {
        when(ticketBusinessLayer.agregar(any(TicketDtoIn.class), anyInt()))
                .thenReturn(new ResultadoRegistro(new IdDto(50, "Ticket FESA-2026-001 creado"), false));

        mockMvc.perform(post("/api/v1/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TICKET_JSON)
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(50))
                .andExpect(jsonPath("$.mensaje").value("Ticket FESA-2026-001 creado"));

        ArgumentCaptor<TicketDtoIn> captor = ArgumentCaptor.forClass(TicketDtoIn.class);
        verify(ticketBusinessLayer).agregar(captor.capture(), eq(10));
        assertEquals(1, captor.getValue().getCategoriaId());
        assertEquals("guid-ticket-001", captor.getValue().getGuid());
    }

    @Test
    void crear_CuerpoConUsuarioEstadoYFolio_SeIgnoranYSeUsaLaSesion() throws Exception {
        when(ticketBusinessLayer.agregar(any(TicketDtoIn.class), anyInt()))
                .thenReturn(new ResultadoRegistro(new IdDto(50, "Ticket FESA-2026-001 creado"), false));
        String conCamposDelSistema = TICKET_JSON.replace("{\"categoriaId\"",
                "{\"usuarioId\":99,\"estado\":\"Cerrado\",\"folio\":\"FESA-1999-ZZZ\","
                        + "\"administradorAsignado\":\"Otro\",\"categoriaId\"");

        mockMvc.perform(post("/api/v1/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(conCamposDelSistema)
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isCreated());

        verify(ticketBusinessLayer).agregar(any(TicketDtoIn.class), eq(10));
    }

    @Test
    void crear_GuidRepetido_Retorna208ConIdExistente() throws Exception {
        when(ticketBusinessLayer.agregar(any(TicketDtoIn.class), anyInt()))
                .thenReturn(new ResultadoRegistro(
                        new IdDto(7, "Ticket FESA-2026-005 registrado previamente (GUID duplicado)"), true));

        mockMvc.perform(post("/api/v1/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TICKET_JSON)
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isAlreadyReported())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.mensaje").value("Ticket FESA-2026-005 registrado previamente (GUID duplicado)"));
    }

    @Test
    void crear_CategoriaInexistente_Retorna400ConErrorDto() throws Exception {
        when(ticketBusinessLayer.agregar(any(TicketDtoIn.class), anyInt()))
                .thenThrow(new SolicitudInvalidaException("La categoría con id 99 no existe"));

        mockMvc.perform(post("/api/v1/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TICKET_JSON.replace("\"categoriaId\":1", "\"categoriaId\":99"))
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.mensaje").value("La categoría con id 99 no existe"));
    }

    @Test
    void crear_DatosInvalidos_Retorna400SinLlamarALaCapaDeNegocio() throws Exception {
        mockMvc.perform(post("/api/v1/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"descripcion\":\"\",\"desdeCuando\":\"2999-01-01T00:00:00\"}")
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Datos de solicitud inválidos"))
                .andExpect(jsonPath("$.detalles", hasItem("categoriaId: La categoría es obligatoria")))
                .andExpect(jsonPath("$.detalles",
                        hasItem("desdeCuando: La fecha desde cuándo ocurre la falla no puede ser futura")));

        verifyNoInteractions(ticketBusinessLayer);
    }

    @Test
    void crear_Admin_Retorna403ConErrorDto() throws Exception {
        mockMvc.perform(post("/api/v1/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TICKET_JSON)
                        .with(user(ADMIN))
                        .with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para acceder a este recurso"))
                .andExpect(jsonPath("$.fechaHora").exists());

        verifyNoInteractions(ticketBusinessLayer);
    }

    @Test
    void crear_SinSesion_Retorna401ConErrorDto() throws Exception {
        mockMvc.perform(post("/api/v1/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TICKET_JSON)
                        .with(csrf()))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.mensaje").value("Se requiere iniciar sesión para acceder a este recurso"))
                .andExpect(jsonPath("$.fechaHora").exists());

        verifyNoInteractions(ticketBusinessLayer);
    }

    @Test
    void crear_SinTokenCsrf_Retorna403() throws Exception {
        mockMvc.perform(post("/api/v1/tickets")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TICKET_JSON)
                        .with(user(CLIENTE)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));

        verifyNoInteractions(ticketBusinessLayer);
    }

    // ---------- GET /api/v1/tickets (Punto 5.3) ----------

    private static TicketDto ticketDto() {
        TicketDto dto = new TicketDto();
        dto.setId(50);
        dto.setFolio("FESA-2026-001");
        dto.setNombreCliente("Ana Lopez");
        dto.setCorreoCliente("ana@example.com");
        dto.setEstado("Abierto");
        return dto;
    }

    @Test
    void listar_Cliente_Retorna200ConPaginaYPasaFiltrosYSesion() throws Exception {
        when(ticketBusinessLayer.obtenerTodos(any(), anyInt(), anyInt(), any()))
                .thenReturn(new PaginaDto<>(List.of(ticketDto()), 1, 5, 6, 2));

        mockMvc.perform(get("/api/v1/tickets")
                        .param("estadoId", "1")
                        .param("prioridadId", "2")
                        .param("categoriaId", "3")
                        .param("administradorId", "20")
                        .param("sinAsignar", "true")
                        .param("soloMios", "true")
                        .param("fechaDesde", "2026-11-01")
                        .param("fechaHasta", "2026-11-30")
                        .param("page", "1")
                        .param("size", "5")
                        .with(user(CLIENTE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido[0].folio").value("FESA-2026-001"))
                .andExpect(jsonPath("$.contenido[0].correoCliente").value("ana@example.com"))
                .andExpect(jsonPath("$.pagina").value(1))
                .andExpect(jsonPath("$.tamanio").value(5))
                .andExpect(jsonPath("$.totalElementos").value(6))
                .andExpect(jsonPath("$.totalPaginas").value(2));

        ArgumentCaptor<TicketFiltroDto> filtro = ArgumentCaptor.forClass(TicketFiltroDto.class);
        ArgumentCaptor<UsuarioAutenticado> sesion = ArgumentCaptor.forClass(UsuarioAutenticado.class);
        verify(ticketBusinessLayer).obtenerTodos(filtro.capture(), eq(1), eq(5), sesion.capture());
        assertEquals(1, filtro.getValue().getEstadoId());
        assertEquals(2, filtro.getValue().getPrioridadId());
        assertEquals(3, filtro.getValue().getCategoriaId());
        assertEquals(20, filtro.getValue().getAdministradorId());
        assertTrue(filtro.getValue().getSinAsignar());
        assertTrue(filtro.getValue().getSoloMios());
        assertEquals(LocalDate.of(2026, 11, 1), filtro.getValue().getFechaDesde());
        assertEquals(LocalDate.of(2026, 11, 30), filtro.getValue().getFechaHasta());
        assertEquals(10, sesion.getValue().getId());
    }

    @Test
    void listar_SinParametros_UsaPagina0YTamanio10() throws Exception {
        when(ticketBusinessLayer.obtenerTodos(any(), anyInt(), anyInt(), any()))
                .thenReturn(new PaginaDto<>(List.of(), 0, 10, 0, 0));

        mockMvc.perform(get("/api/v1/tickets").with(user(ADMIN)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.contenido").isEmpty());

        verify(ticketBusinessLayer).obtenerTodos(any(), eq(0), eq(10), argThat(s -> s.getId() == 20));
    }

    @Test
    void listar_RangoDeFechasInvalido_Retorna400ConErrorDto() throws Exception {
        when(ticketBusinessLayer.obtenerTodos(any(), anyInt(), anyInt(), any()))
                .thenThrow(new SolicitudInvalidaException(
                        "La fechaDesde (2026-11-20) no puede ser posterior a la fechaHasta (2026-11-01)"));

        mockMvc.perform(get("/api/v1/tickets")
                        .param("fechaDesde", "2026-11-20")
                        .param("fechaHasta", "2026-11-01")
                        .with(user(ADMIN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.mensaje")
                        .value("La fechaDesde (2026-11-20) no puede ser posterior a la fechaHasta (2026-11-01)"));
    }

    @Test
    void listar_FechaConFormatoInvalido_Retorna400() throws Exception {
        mockMvc.perform(get("/api/v1/tickets")
                        .param("fechaDesde", "20-11-2026")
                        .with(user(ADMIN)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        verifyNoInteractions(ticketBusinessLayer);
    }

    @Test
    void listar_SinSesion_Retorna401ConErrorDto() throws Exception {
        mockMvc.perform(get("/api/v1/tickets"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.mensaje").value("Se requiere iniciar sesión para acceder a este recurso"));

        verifyNoInteractions(ticketBusinessLayer);
    }

    // ---------- GET /api/v1/tickets/{id} ----------

    @Test
    void detalle_Existente_Retorna200() throws Exception {
        when(ticketBusinessLayer.obtenerPorId(eq(50), any())).thenReturn(ticketDto());

        mockMvc.perform(get("/api/v1/tickets/{id}", 50).with(user(CLIENTE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.folio").value("FESA-2026-001"))
                .andExpect(jsonPath("$.estado").value("Abierto"));

        verify(ticketBusinessLayer).obtenerPorId(eq(50), argThat(s -> s.getId() == 10));
    }

    @Test
    void detalle_TicketAjenoParaCliente_Retorna403ConErrorDto() throws Exception {
        when(ticketBusinessLayer.obtenerPorId(eq(60), any()))
                .thenThrow(new AccesoDenegadoException("No tienes permiso para ver este ticket"));

        mockMvc.perform(get("/api/v1/tickets/{id}", 60).with(user(CLIENTE)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para ver este ticket"));
    }

    @Test
    void detalle_Inexistente_Retorna404ConErrorDto() throws Exception {
        when(ticketBusinessLayer.obtenerPorId(eq(999), any()))
                .thenThrow(new RecursoNoEncontradoException("Ticket no encontrado con id 999"));

        mockMvc.perform(get("/api/v1/tickets/{id}", 999).with(user(ADMIN)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404))
                .andExpect(jsonPath("$.mensaje").value("Ticket no encontrado con id 999"));
    }

    @Test
    void detalle_SinSesion_Retorna401() throws Exception {
        mockMvc.perform(get("/api/v1/tickets/{id}", 50))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));

        verifyNoInteractions(ticketBusinessLayer);
    }

    // =========================================================================
    // Apartado 5.5 — Cambiar estado del ticket
    // =========================================================================

    @Test
    @DisplayName("5.5 — PATCH /api/v1/tickets/{id}/estado exitoso devuelve 200 OK")
    void cambiarEstado_Exitoso_Devuelve200() throws Exception {
        CambioEstadoDtoIn dto = new CambioEstadoDtoIn("En proceso", null, null, null, null, null);
        TicketDto ticketActualizado = crearTicketDtoPrueba(1, "TICK-2026-0001", "En proceso");

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenReturn(ticketActualizado);

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(ADMIN))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.estadoNombre").value("En proceso"));
    }

    @Test
    @DisplayName("5.5 — PATCH /api/v1/tickets/{id}/estado con salto no permitido devuelve 409 Conflict")
    void cambiarEstado_SaltoInvalido_Devuelve409() throws Exception {
        CambioEstadoDtoIn dto = new CambioEstadoDtoIn("Cerrado", null, null, null, null, null);

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Salto de estado rechazado: no se permite la transición."));

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(ADMIN))
                        .with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Salto de estado rechazado: no se permite la transición."));
    }

    @Test
    @DisplayName("5.5 — PATCH /api/v1/tickets/{id}/estado a 'En pausa' sin motivo devuelve 409 Conflict")
    void cambiarEstado_PausaSinMotivo_Devuelve409() throws Exception {
        CambioEstadoDtoIn dto = new CambioEstadoDtoIn("En pausa", null, null, null, null, null);

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new ReglaNegocioException("El motivo es obligatorio para cambiar el estado a 'En pausa'."));

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(ADMIN))
                        .with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("El motivo es obligatorio para cambiar el estado a 'En pausa'."));
    }

    @Test
    @DisplayName("5.5 — PATCH /api/v1/tickets/{id}/estado Admin cerrando ticket devuelve 403 Forbidden")
    void cambiarEstado_AdminCerrandoTicket_Devuelve403() throws Exception {
        CambioEstadoDtoIn dto = new CambioEstadoDtoIn("Cerrado", null, null, null, null, null);

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new AccesoDenegadoException("Solo el cliente que reportó la falla puede confirmar la solución y cerrar el ticket."));

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(ADMIN))
                        .with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("Solo el cliente que reportó la falla puede confirmar la solución y cerrar el ticket."));
    }

    @Test
    @DisplayName("5.5 — PATCH /api/v1/tickets/{id}/estado con ticket inexistente devuelve 404 Not Found")
    void cambiarEstado_TicketNoExiste_Devuelve404() throws Exception {
        CambioEstadoDtoIn dto = new CambioEstadoDtoIn("En proceso", null, null, null, null, null);

        when(ticketBusinessLayer.cambiarEstado(eq(999), any(CambioEstadoDtoIn.class)))
                .thenThrow(new RecursoNoEncontradoException("No se encontró el ticket con id: 999"));

        mockMvc.perform(patch("/api/v1/tickets/999/estado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(ADMIN))
                        .with(csrf()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("No se encontró el ticket con id: 999"));
    }

    // =========================================================================
    // Apartado 5.6 — Consultar historial de estados
    // =========================================================================

    @Test
    @DisplayName("5.6 — GET /api/v1/tickets/{id}/historial devuelve lista de estados ordenados 200 OK")
    void obtenerHistorial_Existe_Devuelve200() throws Exception {
        HistorialEstadoDto h1 = new HistorialEstadoDto(1, 1, "TICK-2026-0001", "-", "Abierto",
                LocalDateTime.now().minusHours(2), 10, "Ana Lopez", "Creación inicial");
        HistorialEstadoDto h2 = new HistorialEstadoDto(2, 1, "TICK-2026-0001", "Abierto", "Registrado",
                LocalDateTime.now().minusHours(1), 20, "Carlos Ruiz", "Asignado a soporte");

        when(ticketBusinessLayer.obtenerHistorialPorTicketId(1)).thenReturn(List.of(h1, h2));

        mockMvc.perform(get("/api/v1/tickets/1/historial")
                        .with(user(CLIENTE)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].estadoNuevo").value("Abierto"))
                .andExpect(jsonPath("$[1].estadoNuevo").value("Registrado"));
    }

    @Test
    @DisplayName("5.6 — GET /api/v1/tickets/{id}/historial acceso denegado devuelve 403 Forbidden")
    void obtenerHistorial_NoAutorizado_Devuelve403() throws Exception {
        when(ticketBusinessLayer.obtenerHistorialPorTicketId(1))
                .thenThrow(new AccesoDenegadoException("No tienes permiso para consultar información de tickets de otros usuarios."));

        mockMvc.perform(get("/api/v1/tickets/1/historial")
                        .with(user(CLIENTE)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para consultar información de tickets de otros usuarios."));
    }

    // =========================================================================
    // Apartado 5.7 — Validaciones al Resolver y Cerrar
    // =========================================================================

    @Test
    @DisplayName("5.7 — PATCH /api/v1/tickets/{id}/estado a Resuelto sin causa raíz devuelve 409 Conflict")
    void cambiarEstado_AResuelto_SinCausaRaiz_Devuelve409() throws Exception {
        CambioEstadoDtoIn dto = new CambioEstadoDtoIn("Resuelto", null, null, "Acción X", "Prueba Y", null);

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Para resolver el ticket es obligatorio registrar la causa raíz, las acciones correctivas y las pruebas posteriores."));

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(ADMIN))
                        .with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Para resolver el ticket es obligatorio registrar la causa raíz, las acciones correctivas y las pruebas posteriores."));
    }

    @Test
    @DisplayName("5.7 — PATCH /api/v1/tickets/{id}/estado a Cerrado sin lecciones aprendidas devuelve 409 Conflict")
    void cambiarEstado_ACerrado_SinLecciones_Devuelve409() throws Exception {
        CambioEstadoDtoIn dto = new CambioEstadoDtoIn("Cerrado", null, null, null, null, null);

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Para cerrar el ticket es obligatorio registrar las lecciones aprendidas."));

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Para cerrar el ticket es obligatorio registrar las lecciones aprendidas."));
    }

    // =========================================================================
    // Apartado 5.11 — Aceptar y Rechazar Solución
    // =========================================================================

    @Test
    @DisplayName("5.11 — POST /api/v1/tickets/{id}/aceptar-solucion exitoso devuelve 200 OK")
    void aceptarSolucion_Exitoso_Devuelve200() throws Exception {
        AceptarSolucionDtoIn dto = new AceptarSolucionDtoIn("Reemplazar el cable UTP dañó menos el puerto");
        TicketDto cerrado = crearTicketDtoPrueba(1, "TICK-2026-0001", "Cerrado");
        cerrado.setEncuestaHabilitada(true);

        when(ticketBusinessLayer.aceptarSolucion(eq(1), any(AceptarSolucionDtoIn.class)))
                .thenReturn(cerrado);

        mockMvc.perform(post("/api/v1/tickets/1/aceptar-solucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.estadoNombre").value("Cerrado"))
                .andExpect(jsonPath("$.encuestaHabilitada").value(true));
    }

    @Test
    @DisplayName("5.11 — POST /api/v1/tickets/{id}/aceptar-solucion por admin devuelve 403 Forbidden")
    void aceptarSolucion_Admin_Devuelve403() throws Exception {
        AceptarSolucionDtoIn dto = new AceptarSolucionDtoIn("Lecciones...");

        when(ticketBusinessLayer.aceptarSolucion(eq(1), any(AceptarSolucionDtoIn.class)))
                .thenThrow(new AccesoDenegadoException("Solo el cliente que reportó la falla tiene la facultad de aceptar la solución y cerrar el ticket."));

        mockMvc.perform(post("/api/v1/tickets/1/aceptar-solucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("Solo el cliente que reportó la falla tiene la facultad de aceptar la solución y cerrar el ticket."));
    }

    @Test
    @DisplayName("5.11 — POST /api/v1/tickets/{id}/rechazar-solucion exitoso devuelve 200 OK")
    void rechazarSolucion_Exitoso_Devuelve200() throws Exception {
        RechazarSolucionDtoIn dto = new RechazarSolucionDtoIn("La falla continúa intermitente");
        TicketDto reabierto = crearTicketDtoPrueba(1, "TICK-2026-0001", "En proceso");

        when(ticketBusinessLayer.rechazarSolucion(eq(1), any(RechazarSolucionDtoIn.class)))
                .thenReturn(reabierto);

        mockMvc.perform(post("/api/v1/tickets/1/rechazar-solucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.estadoNombre").value("En proceso"));
    }

    @Test
    @DisplayName("5.11 — POST /api/v1/tickets/{id}/rechazar-solucion sin motivo devuelve 400 Bad Request por validación")
    void rechazarSolucion_SinMotivo_Devuelve400() throws Exception {
        RechazarSolucionDtoIn dto = new RechazarSolucionDtoIn("");

        mockMvc.perform(post("/api/v1/tickets/1/rechazar-solucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("5.11 — POST /api/v1/tickets/{id}/rechazar-solucion cuando no está Resuelto devuelve 409 Conflict")
    void rechazarSolucion_NoResuelto_Devuelve409() throws Exception {
        RechazarSolucionDtoIn dto = new RechazarSolucionDtoIn("Sigue sin funcionar");

        when(ticketBusinessLayer.rechazarSolucion(eq(1), any(RechazarSolucionDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Solo se puede rechazar la solución cuando el ticket se encuentra en estado 'Resuelto'."));

        mockMvc.perform(post("/api/v1/tickets/1/rechazar-solucion")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(dto))
                        .with(user(CLIENTE))
                        .with(csrf()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Solo se puede rechazar la solución cuando el ticket se encuentra en estado 'Resuelto'."));
    }

}
