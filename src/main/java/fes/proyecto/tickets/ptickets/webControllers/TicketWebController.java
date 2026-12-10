package fes.proyecto.tickets.ptickets.webControllers;

import java.util.List;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.lang.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import fes.proyecto.tickets.ptickets.businessLayer.AdjuntoBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.ComentarioBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.EncuestaBusinessLayer;
import fes.proyecto.tickets.ptickets.businessLayer.TicketBusinessLayer;
import fes.proyecto.tickets.ptickets.dtos.AceptarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.AdjuntoTicketDto;
import fes.proyecto.tickets.ptickets.dtos.CambioEstadoDtoIn;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDto;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.HistorialEstadoDto;
import fes.proyecto.tickets.ptickets.dtos.RechazarSolucionDtoIn;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDtoIn;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;
import jakarta.validation.Valid;

/**
 * Controlador web Thymeleaf para las pantallas del Apartado 5.10 y 5.11:
 * - Formulario de creación de tickets
 * - Lista de mis tickets
 * - Detalle del ticket con stepper de progreso
 * - Panel del administrador con filtros sin recargar página
 * - Cambio de estado con cuadros emergentes y acciones cliente/admin
 */
@Controller
@RequestMapping("/tickets")
public class TicketWebController {

    private final TicketBusinessLayer ticketBusinessLayer;
    private final ICategoriaFallaRepository categoriaFallaRepository;
    private final IPrioridadRepository prioridadRepository;
    private final AdjuntoBusinessLayer adjuntoBusinessLayer;
    private final EncuestaBusinessLayer encuestaBusinessLayer;
    private final IEstadoTicketRepository estadoTicketRepository;
    private final IUsuarioRepository usuarioRepository;
    private final ComentarioBusinessLayer comentarioBusinessLayer;

    @Autowired
    public TicketWebController(
            TicketBusinessLayer ticketBusinessLayer,
            ICategoriaFallaRepository categoriaFallaRepository,
            IPrioridadRepository prioridadRepository,
            @Nullable AdjuntoBusinessLayer adjuntoBusinessLayer,
            @Nullable EncuestaBusinessLayer encuestaBusinessLayer,
            @Nullable IEstadoTicketRepository estadoTicketRepository,
            @Nullable IUsuarioRepository usuarioRepository,
            @Nullable ComentarioBusinessLayer comentarioBusinessLayer) {
        this.ticketBusinessLayer = ticketBusinessLayer;
        this.categoriaFallaRepository = categoriaFallaRepository;
        this.prioridadRepository = prioridadRepository;
        this.adjuntoBusinessLayer = adjuntoBusinessLayer;
        this.encuestaBusinessLayer = encuestaBusinessLayer;
        this.estadoTicketRepository = estadoTicketRepository;
        this.usuarioRepository = usuarioRepository;
        this.comentarioBusinessLayer = comentarioBusinessLayer;
    }

    @ModelAttribute
    public void agregarAtributosComunes(Model model) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated()) {
            model.addAttribute("usuarioAutenticadoEmail", auth.getName());
            boolean esAdmin = auth.getAuthorities().stream()
                    .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
            model.addAttribute("esAdmin", esAdmin);
        }
    }

    /** true si la sesión es el administrador asignado al ticket (el único que puede cambiar su estado). */
    private static boolean esAdministradorAsignado(TicketDto ticket) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null
                && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))
                && auth.getPrincipal() instanceof UsuarioAutenticado sesion
                && ticket.getAdministradorAsignadoId() != null
                && ticket.getAdministradorAsignadoId() == sesion.getId();
    }

    private void cargarCatalogos(Model model) {
        model.addAttribute("categorias", categoriaFallaRepository.findAll());
        model.addAttribute("prioridades", prioridadRepository.findAll());
    }

    @GetMapping
    public String index() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()))) {
            return "redirect:/tickets/admin";
        }
        return "redirect:/tickets/mis-tickets";
    }

    @GetMapping("/crear")
    public String vistaCrear(Model model) {
        TicketDtoIn dto = new TicketDtoIn();
        dto.setGuid(UUID.randomUUID().toString());
        model.addAttribute("ticketDtoIn", dto);
        cargarCatalogos(model);
        return "tickets/crear";
    }

    @PostMapping("/crear")
    public String guardarTicket(
            @Valid @ModelAttribute("ticketDtoIn") TicketDtoIn ticketDtoIn,
            BindingResult bindingResult,
            Model model,
            RedirectAttributes redirectAttributes) {

        if (ticketDtoIn.getGuid() == null || ticketDtoIn.getGuid().isBlank()) {
            ticketDtoIn.setGuid(UUID.randomUUID().toString());
        }

        if (bindingResult.hasErrors()) {
            cargarCatalogos(model);
            model.addAttribute("error", "Por favor corrige los campos marcados en rojo antes de enviar el ticket.");
            return "tickets/crear";
        }

        try {
            TicketDto creado = ticketBusinessLayer.crear(ticketDtoIn);
            redirectAttributes.addFlashAttribute("mensaje",
                    "Ticket creado exitosamente con folio " + creado.getFolio() + ".");
            return "redirect:/tickets/" + creado.getId();
        } catch (AccesoDenegadoException | ReglaNegocioException | SolicitudInvalidaException ex) {
            cargarCatalogos(model);
            model.addAttribute("error", ex.getMessage());
            return "tickets/crear";
        } catch (Exception ex) {
            cargarCatalogos(model);
            model.addAttribute("error", "No se pudo registrar el ticket: " + ex.getMessage());
            return "tickets/crear";
        }
    }
    // Endpoint para subir adjuntos de tickets 
        @PostMapping("/{id}/adjuntos")
    public String subirAdjuntoWeb(
            @PathVariable("id") int id,
            @RequestParam("archivo") org.springframework.web.multipart.MultipartFile archivo, // Se utiliza MultipartFile para recibir el archivo desde el formulario web
            RedirectAttributes redirectAttributes) { // Se utiliza RedirectAttributes para enviar mensajes de éxito o error a la vista
        try {
            AdjuntoTicketDto subido = adjuntoBusinessLayer.subirAdjunto(id, archivo); 
            redirectAttributes.addFlashAttribute("mensaje", "Archivo '" + subido.getNombre() + "' adjuntado correctamente.");
        } catch (ReglaNegocioException | SolicitudInvalidaException | AccesoDenegadoException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", "No se pudo subir el archivo: " + ex.getMessage());
        }
        return "redirect:/tickets/" + id;
    }
        @GetMapping("/mis-tickets") // Endpoint para ver los tickets del usuario autenticado
        public String vistaMisTickets(Model model) {
            List<TicketDto> tickets = ticketBusinessLayer.obtenerMisTickets();
            model.addAttribute("tickets", tickets);
            return "tickets/mis-tickets";
        }

    @GetMapping("/admin") // Endpoint para ver todos los tickets (solo para administradores)
    public String vistaAdmin(Model model) {
        List<TicketDto> tickets = ticketBusinessLayer.obtenerTodos();
        model.addAttribute("tickets", tickets);
        cargarCatalogos(model);
        model.addAttribute("estados", estadoTicketRepository != null ? estadoTicketRepository.findAll() : List.of());
        model.addAttribute("administradores", usuarioRepository != null ? usuarioRepository.findByRolAndActivoTrue("ADMIN") : List.of());
        return "tickets/admin";
    }

    @GetMapping("/{id}") // Endpoint para ver el detalle de un ticket específico
    public String vistaDetalle(@PathVariable("id") int id, Model model, RedirectAttributes redirectAttributes) {
        try {
            TicketDto ticket = ticketBusinessLayer.obtenerPorId(id);
            List<HistorialEstadoDto> historial = ticketBusinessLayer.obtenerHistorialPorTicketId(id);
            model.addAttribute("ticket", ticket);
            model.addAttribute("historial", historial);
            model.addAttribute("esAdminAsignado", esAdministradorAsignado(ticket));
            model.addAttribute("adjuntos", adjuntoBusinessLayer != null ? adjuntoBusinessLayer.listarPorTicket(id) : List.of());
            EncuestaTicketDto encuesta = encuestaBusinessLayer != null
                    ? encuestaBusinessLayer.obtenerOpcionalPorTicketId(id).orElse(null)
                    : null;
            model.addAttribute("encuesta", encuesta);
            return "tickets/detalle";
        } catch (AccesoDenegadoException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/tickets/mis-tickets";
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/tickets";
        }
    }

    @PostMapping("/{id}/cambiar-estado") // Endpoint para cambiar el estado de un ticket (solo para administradores)
    public String cambiarEstado(
            @PathVariable("id") int id,
            @RequestParam("nuevoEstado") String nuevoEstado,
            @RequestParam(value = "motivo", required = false) String motivo,
            @RequestParam(value = "motivoGeneral", required = false) String motivoGeneral,
            @RequestParam(value = "causaRaiz", required = false) String causaRaiz,
            @RequestParam(value = "accionesCorrectivas", required = false) String accionesCorrectivas,
            @RequestParam(value = "pruebasPosteriores", required = false) String pruebasPosteriores,
            @RequestParam(value = "leccionesAprendidas", required = false) String leccionesAprendidas,
            RedirectAttributes redirectAttributes) {

        String motivoFinal = (motivo != null && !motivo.trim().isEmpty())
                ? motivo
                : motivoGeneral;

        CambioEstadoDtoIn dtoIn = new CambioEstadoDtoIn();
        dtoIn.setNuevoEstado(nuevoEstado);
        dtoIn.setMotivo(motivoFinal);
        dtoIn.setCausaRaiz(causaRaiz);
        dtoIn.setAccionesCorrectivas(accionesCorrectivas);
        dtoIn.setPruebasPosteriores(pruebasPosteriores);
        dtoIn.setLeccionesAprendidas(leccionesAprendidas);

        try {
            TicketDto actualizado = ticketBusinessLayer.cambiarEstado(id, dtoIn);
            redirectAttributes.addFlashAttribute("mensaje",
                    "Estado actualizado exitosamente a '" + actualizado.getEstadoNombre() + "'.");
        } catch (ReglaNegocioException | SolicitudInvalidaException | AccesoDenegadoException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", "Error inesperado al cambiar estado: " + ex.getMessage());
        }

        return "redirect:/tickets/" + id;
    }

    @PostMapping("/{id}/aceptar-solucion") // Endpoint para aceptar la solución de un ticket (solo para clientes)
    public String aceptarSolucion(
            @PathVariable("id") int id,
            @RequestParam("leccionesAprendidas") String leccionesAprendidas,
            RedirectAttributes redirectAttributes) {
        try {
            ticketBusinessLayer.aceptarSolucion(id, new AceptarSolucionDtoIn(leccionesAprendidas));
            redirectAttributes.addFlashAttribute("mensaje",
                    "Solución aceptada con éxito. El ticket ha sido cerrado y la encuesta de satisfacción fue habilitada.");
        } catch (ReglaNegocioException | SolicitudInvalidaException | AccesoDenegadoException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", "Error inesperado al aceptar solución: " + ex.getMessage());
        }
        return "redirect:/tickets/" + id;
    }

    @PostMapping("/{id}/rechazar-solucion")
    public String rechazarSolucion(
            @PathVariable("id") int id,
            @RequestParam("motivo") String motivo,
            RedirectAttributes redirectAttributes) {
        try {
            ticketBusinessLayer.rechazarSolucion(id, new RechazarSolucionDtoIn(motivo));
            redirectAttributes.addFlashAttribute("mensaje",
                    "Solución rechazada. El ticket regresó a estado 'En proceso' para continuar su atención técnica.");
        } catch (ReglaNegocioException | SolicitudInvalidaException | AccesoDenegadoException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", "Error inesperado al rechazar solución: " + ex.getMessage());
        }
        return "redirect:/tickets/" + id;
    }

    /**
     * Pantalla dedicada de encuesta de satisfacción al cerrar el ticket (Punto 6.16).
     */
    @GetMapping("/{id}/encuesta")
    public String vistaEncuesta(@PathVariable("id") int id, Model model, RedirectAttributes redirectAttributes) {
        try {
            TicketDto ticket = ticketBusinessLayer.obtenerPorId(id);
            EncuestaTicketDto encuesta = encuestaBusinessLayer != null
                    ? encuestaBusinessLayer.obtenerOpcionalPorTicketId(id).orElse(null)
                    : null;
            model.addAttribute("ticket", ticket);
            model.addAttribute("encuesta", encuesta);
            return "tickets/encuesta";
        } catch (AccesoDenegadoException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/tickets/mis-tickets";
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/tickets";
        }
    }

    /**
     * Registro web de la encuesta de satisfacción reutilizando EncuestaBusinessLayer (Puntos 6.13 y 6.16).
     */
    @PostMapping("/{id}/encuesta")
    public String registrarEncuestaWeb(
            @PathVariable("id") int id,
            @RequestParam(value = "estrellas", required = false) Integer estrellas,
            @RequestParam(value = "comentario", required = false) String comentario,
            RedirectAttributes redirectAttributes) {
        if (encuestaBusinessLayer == null) {
            redirectAttributes.addFlashAttribute("error", "El servicio de encuestas no está disponible.");
            return "redirect:/tickets/" + id;
        }
        try {
            encuestaBusinessLayer.registrarEncuesta(id, new EncuestaTicketDtoIn(estrellas, comentario));
            redirectAttributes.addFlashAttribute("mensaje",
                    "Gracias por tu calificación. La encuesta de satisfacción fue registrada correctamente.");
        } catch (ReglaNegocioException | SolicitudInvalidaException | AccesoDenegadoException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", "No se pudo registrar la encuesta: " + ex.getMessage());
        }
        return "redirect:/tickets/" + id;
    }

    /**
     * Vista imprimible de reporte técnico del ticket equivalente al formato FESA-2026-001 (Punto 7.4).
     */
    @GetMapping("/{id}/reporte")
    public String vistaReporte(@PathVariable("id") int id, Model model, RedirectAttributes redirectAttributes) {
        try {
            TicketDto ticket = ticketBusinessLayer.obtenerPorId(id);
            List<HistorialEstadoDto> historial = ticketBusinessLayer.obtenerHistorialPorTicketId(id);
            model.addAttribute("ticket", ticket);
            model.addAttribute("historial", historial);
            model.addAttribute("comentarios", comentarioBusinessLayer != null ? comentarioBusinessLayer.listarPorTicket(id) : List.of());
            model.addAttribute("adjuntos", adjuntoBusinessLayer != null ? adjuntoBusinessLayer.listarPorTicket(id) : List.of());
            EncuestaTicketDto encuesta = encuestaBusinessLayer != null
                    ? encuestaBusinessLayer.obtenerOpcionalPorTicketId(id).orElse(null)
                    : null;
            model.addAttribute("encuesta", encuesta);
            return "tickets/reporte";
        } catch (AccesoDenegadoException ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/tickets/mis-tickets";
        } catch (Exception ex) {
            redirectAttributes.addFlashAttribute("error", ex.getMessage());
            return "redirect:/tickets";
        }
    }
}