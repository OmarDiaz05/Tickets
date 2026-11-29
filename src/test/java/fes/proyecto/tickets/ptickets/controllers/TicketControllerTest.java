package fes.proyecto.tickets.ptickets.controllers;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.fasterxml.jackson.databind.ObjectMapper;

import fes.proyecto.tickets.ptickets.businessLayer.TicketBusinessLayer;
import fes.proyecto.tickets.ptickets.dtos.AceptarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.CambioEstadoDtoIn;
import fes.proyecto.tickets.ptickets.dtos.HistorialEstadoDto;
import fes.proyecto.tickets.ptickets.dtos.RechazarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDtoIn;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.GlobalExceptionHandler;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;

@ExtendWith(MockitoExtension.class)
class TicketControllerTest {

    private MockMvc mockMvc;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private TicketBusinessLayer ticketBusinessLayer;

    @InjectMocks
    private TicketController ticketController;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(ticketController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private TicketDto crearTicketDtoPrueba(int id, String folio, String estado) {
        TicketDto dto = new TicketDto();
        dto.setId(id);
        dto.setFolio(folio);
        dto.setEstadoNombre(estado);
        dto.setUsuarioId(10);
        dto.setUsuarioNombre("Cliente Prueba");
        dto.setFechaRegistro(LocalDateTime.now());
        dto.setActivo(true);
        dto.setTransicionesPermitidas(Set.of("En pausa", "Resuelto"));
        return dto;
    }

    @Test
    @DisplayName("5.5 — PATCH /api/v1/tickets/{id}/estado exitoso devuelve 200 OK")
    void cambiarEstado_Exitoso_Devuelve200() throws Exception {
        CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
        dtoIn.setNuevoEstado("En proceso");
        dtoIn.setMotivo("Iniciando revisión técnica");

        TicketDto resultado = crearTicketDtoPrueba(1, "TICK-2026-0001", "En proceso");
        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class))).thenReturn(resultado);

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.estadoNombre").value("En proceso"))
                .andExpect(jsonPath("$.folio").value("TICK-2026-0001"));
    }

    @Test
    @DisplayName("5.5 — PATCH /api/v1/tickets/{id}/estado con salto no permitido devuelve 409 Conflict")
    void cambiarEstado_SaltoInvalido_Devuelve409() throws Exception {
        CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
        dtoIn.setNuevoEstado("Resuelto");

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Salto de estado rechazado: no se permite la transición de 'Abierto' a 'Resuelto'."));

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Salto de estado rechazado: no se permite la transición de 'Abierto' a 'Resuelto'."));
    }

    @Test
    @DisplayName("5.5 — PATCH /api/v1/tickets/{id}/estado a 'En pausa' sin motivo devuelve 409 Conflict")
    void cambiarEstado_PausaSinMotivo_Devuelve409() throws Exception {
        CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
        dtoIn.setNuevoEstado("En pausa");

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new ReglaNegocioException("El motivo es obligatorio para cambiar el estado a 'En pausa'."));

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("El motivo es obligatorio para cambiar el estado a 'En pausa'."));
    }

    @Test
    @DisplayName("5.5 — PATCH /api/v1/tickets/{id}/estado Admin cerrando ticket devuelve 403 Forbidden")
    void cambiarEstado_AdminCerrandoTicket_Devuelve403() throws Exception {
        CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
        dtoIn.setNuevoEstado("Cerrado");

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new AccesoDenegadoException("Solo el cliente que reportó la falla puede confirmar la solución y cerrar el ticket."));

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("Solo el cliente que reportó la falla puede confirmar la solución y cerrar el ticket."));
    }

    @Test
    @DisplayName("5.5 — PATCH /api/v1/tickets/{id}/estado con ticket inexistente devuelve 404 Not Found")
    void cambiarEstado_TicketNoExiste_Devuelve404() throws Exception {
        CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
        dtoIn.setNuevoEstado("Registrado");

        when(ticketBusinessLayer.cambiarEstado(eq(999), any(CambioEstadoDtoIn.class)))
                .thenThrow(new RecursoNoEncontradoException("No se encontró el ticket con id: 999"));

        mockMvc.perform(patch("/api/v1/tickets/999/estado")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("No se encontró el ticket con id: 999"));
    }

    @Test
    @DisplayName("GET /api/v1/tickets/{id} devuelve 200 OK cuando el usuario tiene acceso")
    void obtenerPorId_Existe_Devuelve200() throws Exception {
        TicketDto dto = crearTicketDtoPrueba(1, "TICK-2026-0001", "Registrado");
        when(ticketBusinessLayer.obtenerPorId(1)).thenReturn(dto);

        mockMvc.perform(get("/api/v1/tickets/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.folio").value("TICK-2026-0001"));
    }

    @Test
    @DisplayName("IDOR — GET /api/v1/tickets/{id} ticket ajeno devuelve 403 Forbidden")
    void obtenerPorId_TicketAjeno_Devuelve403() throws Exception {
        when(ticketBusinessLayer.obtenerPorId(1))
                .thenThrow(new AccesoDenegadoException("No tienes permiso para consultar información de tickets de otros usuarios."));

        mockMvc.perform(get("/api/v1/tickets/1"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para consultar información de tickets de otros usuarios."));
    }

    @Test
    @DisplayName("IDOR — GET /api/v1/tickets/{id} ticket inexistente devuelve 404 Not Found")
    void obtenerPorId_Inexistente_Devuelve404() throws Exception {
        when(ticketBusinessLayer.obtenerPorId(999))
                .thenThrow(new RecursoNoEncontradoException("No se encontró el ticket con id: 999"));

        mockMvc.perform(get("/api/v1/tickets/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.mensaje").value("No se encontró el ticket con id: 999"));
    }

    @Test
    @DisplayName("POST /api/v1/tickets crea ticket y devuelve 201 Created")
    void crear_Valido_Devuelve201() throws Exception {
        TicketDtoIn dtoIn = new TicketDtoIn();
        dtoIn.setCategoriaId(1);
        dtoIn.setPrioridadId(2);
        dtoIn.setDescripcion("Falla en switch de laboratorio");

        TicketDto creado = crearTicketDtoPrueba(5, "TICK-2026-0005", "Abierto");
        when(ticketBusinessLayer.crear(any(TicketDtoIn.class))).thenReturn(creado);

        mockMvc.perform(post("/api/v1/tickets")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.estadoNombre").value("Abierto"));
    }

    @Test
    @DisplayName("5.6 — GET /api/v1/tickets/{id}/historial devuelve lista de estados ordenados 200 OK")
    void obtenerHistorial_Existe_Devuelve200() throws Exception {
        HistorialEstadoDto h1 = new HistorialEstadoDto(1, 1, "TICK-2026-0001", null, "Abierto", LocalDateTime.now().minusHours(1), 10, "Juan", "Apertura");
        HistorialEstadoDto h2 = new HistorialEstadoDto(2, 1, "TICK-2026-0001", "Abierto", "Registrado", LocalDateTime.now(), 20, "Laura", "Asignado");

        when(ticketBusinessLayer.obtenerHistorialPorTicketId(1)).thenReturn(List.of(h1, h2));

        mockMvc.perform(get("/api/v1/tickets/1/historial"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].estadoNuevo").value("Abierto"))
                .andExpect(jsonPath("$[1].estadoNuevo").value("Registrado"))
                .andExpect(jsonPath("$[1].usuarioNombre").value("Laura"));
    }

    @Test
    @DisplayName("5.6 — GET /api/v1/tickets/{id}/historial acceso denegado devuelve 403 Forbidden")
    void obtenerHistorial_NoAutorizado_Devuelve403() throws Exception {
        when(ticketBusinessLayer.obtenerHistorialPorTicketId(1))
                .thenThrow(new AccesoDenegadoException("No tienes permiso para consultar el historial de tickets de otros usuarios."));

        mockMvc.perform(get("/api/v1/tickets/1/historial"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("No tienes permiso para consultar el historial de tickets de otros usuarios."));
    }

    @Test
    @DisplayName("5.7 — PATCH /api/v1/tickets/{id}/estado a Resuelto sin causa raíz devuelve 409 Conflict")
    void cambiarEstado_AResuelto_SinCausaRaiz_Devuelve409() throws Exception {
        CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
        dtoIn.setNuevoEstado("Resuelto");

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Para resolver el ticket es obligatorio registrar la causa raíz, las acciones correctivas y las pruebas posteriores."));

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Para resolver el ticket es obligatorio registrar la causa raíz, las acciones correctivas y las pruebas posteriores."));
    }

    @Test
    @DisplayName("5.7 — PATCH /api/v1/tickets/{id}/estado a Cerrado sin lecciones aprendidas devuelve 409 Conflict")
    void cambiarEstado_ACerrado_SinLecciones_Devuelve409() throws Exception {
        CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
        dtoIn.setNuevoEstado("Cerrado");

        when(ticketBusinessLayer.cambiarEstado(eq(1), any(CambioEstadoDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Para cerrar el ticket es obligatorio registrar las lecciones aprendidas."));

        mockMvc.perform(patch("/api/v1/tickets/1/estado")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Para cerrar el ticket es obligatorio registrar las lecciones aprendidas."));
    }

    @Test
    @DisplayName("5.11 — POST /api/v1/tickets/{id}/aceptar-solucion exitoso devuelve 200 OK")
    void aceptarSolucion_Exitoso_Devuelve200() throws Exception {
        AceptarSolucionDtoIn dtoIn = new AceptarSolucionDtoIn("Servicio restablecido correctamente");
        TicketDto cerrado = crearTicketDtoPrueba(1, "TICK-2026-0001", "Cerrado");
        cerrado.setEncuestaHabilitada(true);

        when(ticketBusinessLayer.aceptarSolucion(eq(1), any(AceptarSolucionDtoIn.class))).thenReturn(cerrado);

        mockMvc.perform(post("/api/v1/tickets/1/aceptar-solucion")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.estadoNombre").value("Cerrado"))
                .andExpect(jsonPath("$.encuestaHabilitada").value(true));
    }

    @Test
    @DisplayName("5.11 — POST /api/v1/tickets/{id}/aceptar-solucion por admin devuelve 403 Forbidden")
    void aceptarSolucion_Admin_Devuelve403() throws Exception {
        AceptarSolucionDtoIn dtoIn = new AceptarSolucionDtoIn("Lecciones");

        when(ticketBusinessLayer.aceptarSolucion(eq(1), any(AceptarSolucionDtoIn.class)))
                .thenThrow(new AccesoDenegadoException("Solo el cliente que reportó la falla tiene la facultad de aceptar la solución."));

        mockMvc.perform(post("/api/v1/tickets/1/aceptar-solucion")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.mensaje").value("Solo el cliente que reportó la falla tiene la facultad de aceptar la solución."));
    }

    @Test
    @DisplayName("5.11 — POST /api/v1/tickets/{id}/rechazar-solucion exitoso devuelve 200 OK")
    void rechazarSolucion_Exitoso_Devuelve200() throws Exception {
        RechazarSolucionDtoIn dtoIn = new RechazarSolucionDtoIn("El router sigue sin encender");
        TicketDto reabierto = crearTicketDtoPrueba(1, "TICK-2026-0001", "En proceso");

        when(ticketBusinessLayer.rechazarSolucion(eq(1), any(RechazarSolucionDtoIn.class))).thenReturn(reabierto);

        mockMvc.perform(post("/api/v1/tickets/1/rechazar-solucion")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.estadoNombre").value("En proceso"));
    }

    @Test
    @DisplayName("5.11 — POST /api/v1/tickets/{id}/rechazar-solucion sin motivo devuelve 400 Bad Request por validación")
    void rechazarSolucion_SinMotivo_Devuelve400() throws Exception {
        RechazarSolucionDtoIn dtoIn = new RechazarSolucionDtoIn("   ");

        mockMvc.perform(post("/api/v1/tickets/1/rechazar-solucion")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.mensaje").value("Datos de solicitud inválidos"));
    }

    @Test
    @DisplayName("5.11 — POST /api/v1/tickets/{id}/rechazar-solucion cuando no está Resuelto devuelve 409 Conflict")
    void rechazarSolucion_NoResuelto_Devuelve409() throws Exception {
        RechazarSolucionDtoIn dtoIn = new RechazarSolucionDtoIn("Falla no resuelta");

        when(ticketBusinessLayer.rechazarSolucion(eq(1), any(RechazarSolucionDtoIn.class)))
                .thenThrow(new ReglaNegocioException("Solo se puede rechazar la solución cuando el ticket se encuentra en estado 'Resuelto'."));

        mockMvc.perform(post("/api/v1/tickets/1/rechazar-solucion")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(dtoIn)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.mensaje").value("Solo se puede rechazar la solución cuando el ticket se encuentra en estado 'Resuelto'."));
    }
}
