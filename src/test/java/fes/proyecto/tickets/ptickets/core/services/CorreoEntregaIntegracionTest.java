package fes.proyecto.tickets.ptickets.core.services;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;

import fes.proyecto.tickets.ptickets.core.services.correo.ProveedorCorreo;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

/**
 * Entrega real de correos (MAIL_HABILITADO=true) con un proveedor que siempre falla:
 * las operaciones se confirman igual, y los correos solo salen después del commit.
 * Sin @Transactional en la clase, para que las transacciones se confirmen de verdad.
 */
@SpringBootTest(properties = "app.mail.habilitado=true")
@AutoConfigureMockMvc
class CorreoEntregaIntegracionTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private EmailService emailService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private IUsuarioRepository usuarioRepository;

    @Autowired
    private ITicketRepository ticketRepository;

    @Autowired
    private ICategoriaFallaRepository categoriaRepository;

    @Autowired
    private IPrioridadRepository prioridadRepository;

    @MockitoBean
    private ProveedorCorreo proveedorCorreo;

    @BeforeEach
    void proveedorCaido() {
        when(proveedorCorreo.nombre()).thenReturn("proveedor-de-prueba");
        doThrow(new IllegalStateException("Proveedor de correo caído"))
                .when(proveedorCorreo).enviar(anyString(), anyString(), anyString(), anyString());
    }

    @Test
    void falloDelProveedor_NoImpideCrearTicketNiCambiarEstado() throws Exception {
        Usuario cliente = usuarioRepository.findByEmail("cliente.fijo@aragon.unam.mx").orElseThrow();
        String json = """
                {"categoriaId": %d, "prioridadId": %d, "descripcion": "Prueba con proveedor de correo caído",
                 "desdeCuando": "%s", "areaAfectada": "Laboratorio L1", "servicioImpactado": "Internet",
                 "guid": "%s"}
                """.formatted(categoriaRepository.findByNombreIgnoreCase("Conectividad").orElseThrow().getId(),
                prioridadRepository.findByNombreIgnoreCase("Alta").orElseThrow().getId(),
                LocalDateTime.now().minusMinutes(15).withNano(0), UUID.randomUUID());

        MvcResult creado = mockMvc.perform(post("/api/v1/tickets").with(csrf()).with(sesion(cliente))
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn();
        int ticketId = JsonPath.read(creado.getResponse().getContentAsString(), "$.id");

        Ticket ticket = ticketRepository.buscarDetallePorId(ticketId).orElseThrow();
        Usuario admin = ticket.getAdministradorAsignado();
        // Se intentó el correo de asignación (después del commit) y falló sin afectar el registro
        verify(proveedorCorreo).enviar(eq(admin.getEmail()), anyString(), anyString(), anyString());

        mockMvc.perform(patch("/api/v1/tickets/{id}/estado", ticketId).with(csrf()).with(sesion(admin))
                        .contentType(MediaType.APPLICATION_JSON).content("{\"nuevoEstado\":\"Registrado\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.estadoNombre").value("Registrado"));

        assertEquals("Registrado", ticketRepository.buscarDetallePorId(ticketId).orElseThrow().getEstado().getNombre());
        verify(proveedorCorreo, atLeastOnce()).enviar(eq(cliente.getEmail()), anyString(), anyString(), anyString());
    }

    @Test
    void correo_SoloSaleSiLaTransaccionSeConfirma() {
        TransactionTemplate tx = new TransactionTemplate(transactionManager);

        tx.executeWithoutResult(estado -> {
            emailService.enviarCorreo("revertido@aragon.unam.mx", "No debe salir", "Transacción revertida");
            // Dentro de la transacción todavía no se entrega nada
            verify(proveedorCorreo, never()).enviar(eq("revertido@aragon.unam.mx"), anyString(), anyString(), anyString());
            estado.setRollbackOnly();
        });
        verify(proveedorCorreo, never()).enviar(eq("revertido@aragon.unam.mx"), anyString(), anyString(), anyString());

        tx.executeWithoutResult(estado -> {
            emailService.enviarCorreo("confirmado@aragon.unam.mx", "Sí debe salir", "Transacción confirmada");
            verify(proveedorCorreo, never()).enviar(eq("confirmado@aragon.unam.mx"), anyString(), anyString(), anyString());
        });
        verify(proveedorCorreo, times(1)).enviar(eq("confirmado@aragon.unam.mx"), eq("Sí debe salir"), anyString(), anyString());
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor sesion(Usuario u) {
        return user(new UsuarioAutenticado(u.getId(), u.getEmail(), u.getPassword(), u.getRol(), true));
    }
}
