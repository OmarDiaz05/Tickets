package fes.proyecto.tickets.ptickets.businessLayer;

import java.time.LocalDateTime;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.core.services.EmailService;
import fes.proyecto.tickets.ptickets.dtos.ConteoNotificacionesDto;
import fes.proyecto.tickets.ptickets.dtos.NotificacionDto;
import fes.proyecto.tickets.ptickets.dtos.PaginaDto;
import fes.proyecto.tickets.ptickets.entities.Notificacion;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.helpers.Mappers;
import fes.proyecto.tickets.ptickets.repositories.INotificacionRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

/**
 * Avisos a usuarios por la campana de la aplicación y por correo.
 * Cada evento (asignación, cambio de estado, comentario, solución aceptada o rechazada) crea la
 * notificación en la transacción de la operación y programa el correo, que EmailService entrega
 * después de confirmarla. También atiende las consultas de la campana del usuario de la sesión.
 */
@Service
public class NotificacionBusinessLayer {

    public static final int TAMANIO_MAXIMO_PAGINA = 50;

    private final INotificacionRepository notificacionRepository;
    private final EmailService emailService;

    public NotificacionBusinessLayer(INotificacionRepository notificacionRepository, @Nullable EmailService emailService) {
        this.notificacionRepository = notificacionRepository;
        this.emailService = emailService;
    }

    // ---------- Eventos que generan aviso ----------

    /** Ticket asignado a un administrador: al crearlo, por asignación automática o por baja de otro admin. */
    public void notificarTicketAsignado(Ticket ticket, Usuario admin, String motivo) {
        if (admin == null) {
            return;
        }
        String estado = nombreEstado(ticket);
        crear(admin, ticket,
                "Ticket asignado: " + ticket.getFolio(),
                "Se te asignó el ticket " + ticket.getFolio() + " (estado: " + estado + "). Motivo: " + motivo + ".");
        if (emailService != null) {
            emailService.enviarNotificacionAsignacion(admin.getEmail(), admin.getNombre(), ticket.getFolio(), estado, motivo);
        }
    }

    /** Cambio de estado hecho por el soporte: avisa al cliente dueño del ticket. */
    public void notificarCambioEstado(Ticket ticket, String estadoAnterior, String estadoNuevo, String motivo) {
        Usuario cliente = ticket.getUsuario();
        if (cliente == null) {
            return;
        }
        String detalle = motivo != null && !motivo.isBlank() ? " Motivo: " + motivo.trim() : "";
        crear(cliente, ticket,
                "Tu ticket " + ticket.getFolio() + " está " + estadoNuevo,
                "Cambió de '" + estadoAnterior + "' a '" + estadoNuevo + "'." + detalle);
        if (emailService != null) {
            emailService.enviarNotificacionCambioEstado(cliente.getEmail(), cliente.getNombre(),
                    ticket.getFolio(), estadoAnterior, estadoNuevo, motivo);
        }
    }

    /** Comentario nuevo: si comenta el cliente, avisa al admin asignado; si comenta un admin, al cliente. */
    public void notificarComentario(Ticket ticket, Usuario autor, String texto) {
        Usuario cliente = ticket.getUsuario();
        Usuario adminAsignado = ticket.getAdministradorAsignado();
        Usuario destinatario;
        if (cliente != null && cliente.getId() != autor.getId()) {
            destinatario = cliente;
        } else if (adminAsignado != null && adminAsignado.getId() != autor.getId()) {
            destinatario = adminAsignado;
        } else {
            return;
        }
        crear(destinatario, ticket,
                "Nuevo comentario en " + ticket.getFolio(),
                autor.getNombre() + ": " + texto);
        if (emailService != null) {
            emailService.enviarNotificacionNuevoComentario(destinatario.getEmail(), destinatario.getNombre(),
                    ticket.getFolio(), autor.getNombre(), texto);
        }
    }

    /** El cliente aceptó la solución y cerró el ticket: avisa al admin asignado. */
    public void notificarSolucionAceptada(Ticket ticket) {
        Usuario admin = ticket.getAdministradorAsignado();
        if (admin == null) {
            return;
        }
        String cliente = ticket.getUsuario() != null ? ticket.getUsuario().getNombre() : "El cliente";
        crear(admin, ticket,
                "Solución aceptada: " + ticket.getFolio(),
                cliente + " confirmó la solución y cerró el ticket.");
        if (emailService != null) {
            emailService.enviarNotificacionCambioEstado(admin.getEmail(), admin.getNombre(), ticket.getFolio(),
                    TicketBusinessLayer.ESTADO_RESUELTO, TicketBusinessLayer.ESTADO_CERRADO,
                    "El cliente confirmó la solución y cerró el ticket.");
        }
    }

    /** El cliente rechazó la solución y el ticket regresó a En proceso: avisa al admin asignado. */
    public void notificarSolucionRechazada(Ticket ticket, String motivo) {
        Usuario admin = ticket.getAdministradorAsignado();
        if (admin == null) {
            return;
        }
        String cliente = ticket.getUsuario() != null ? ticket.getUsuario().getNombre() : "El cliente";
        String motivoTexto = motivo != null ? motivo.trim() : "";
        crear(admin, ticket,
                "Solución rechazada: " + ticket.getFolio(),
                cliente + " rechazó la solución y el ticket regresó a En proceso. Motivo: " + motivoTexto);
        if (emailService != null) {
            emailService.enviarNotificacionCambioEstado(admin.getEmail(), admin.getNombre(), ticket.getFolio(),
                    TicketBusinessLayer.ESTADO_RESUELTO, TicketBusinessLayer.ESTADO_EN_PROCESO,
                    "Solución rechazada por el cliente: " + motivoTexto);
        }
    }

    private void crear(Usuario destinatario, Ticket ticket, String titulo, String mensaje) {
        Notificacion n = new Notificacion();
        n.setUsuario(destinatario);
        n.setTicket(ticket);
        n.setTitulo(recortar(titulo, Notificacion.LONGITUD_TITULO));
        n.setMensaje(recortar(mensaje, Notificacion.LONGITUD_MENSAJE));
        n.setLeida(false);
        n.setFecha(LocalDateTime.now());
        notificacionRepository.save(n);
    }

    // ---------- Campana del usuario de la sesión ----------

    @Transactional(readOnly = true)
    public PaginaDto<NotificacionDto> listar(int page, int size, UsuarioAutenticado sesion) {
        if (page < 0) {
            throw new SolicitudInvalidaException("El parámetro page no puede ser negativo");
        }
        if (size < 1) {
            throw new SolicitudInvalidaException("El parámetro size debe ser mayor o igual a 1");
        }
        Pageable pageable = PageRequest.of(page, Math.min(size, TAMANIO_MAXIMO_PAGINA),
                Sort.by(Sort.Direction.DESC, "fecha").and(Sort.by(Sort.Direction.DESC, "id")));
        LocalDateTime ahora = LocalDateTime.now();
        var pagina = notificacionRepository.findByUsuarioId(sesion.getId(), pageable);
        return new PaginaDto<>(
                pagina.getContent().stream().map(n -> Mappers.toDto(n, ahora)).toList(),
                pagina.getNumber(),
                pagina.getSize(),
                pagina.getTotalElements(),
                pagina.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ConteoNotificacionesDto contarNoLeidas(UsuarioAutenticado sesion) {
        long noLeidas = notificacionRepository.countByUsuarioIdAndLeidaFalse(sesion.getId());
        return new ConteoNotificacionesDto(noLeidas, "Notificaciones sin leer");
    }

    @Transactional
    public NotificacionDto marcarComoLeida(int id, UsuarioAutenticado sesion) {
        Notificacion n = notificacionRepository.findById(id)
                .orElseThrow(() -> new RecursoNoEncontradoException("Notificación no encontrada con id " + id));
        if (n.getUsuario().getId() != sesion.getId()) {
            throw new AccesoDenegadoException("No tienes permiso para modificar notificaciones de otro usuario");
        }
        if (!n.isLeida()) {
            n.setLeida(true);
            notificacionRepository.save(n);
        }
        return Mappers.toDto(n, LocalDateTime.now());
    }

    @Transactional
    public ConteoNotificacionesDto marcarTodasComoLeidas(UsuarioAutenticado sesion) {
        int marcadas = notificacionRepository.marcarTodasComoLeidas(sesion.getId());
        return new ConteoNotificacionesDto(marcadas, "Notificaciones marcadas como leídas");
    }

    // ---------- Utilidades ----------

    private static String nombreEstado(Ticket ticket) {
        return ticket.getEstado() != null ? ticket.getEstado().getNombre() : "";
    }

    /**
     * Recorta a {@code max} unidades UTF-16 (cabe en la columna en PostgreSQL y en H2) sin partir
     * un emoji: nunca corta entre las dos mitades de un par sustituto ni deja un unidor (ZWJ) o
     * selector de variación colgando al final.
     */
    static String recortar(String texto, int max) {
        if (texto == null) {
            return "";
        }
        if (texto.length() <= max) {
            return texto;
        }
        int fin = max - 1; // espacio para "…"
        if (Character.isLowSurrogate(texto.charAt(fin)) && Character.isHighSurrogate(texto.charAt(fin - 1))) {
            fin--;
        }
        while (fin > 0 && (texto.charAt(fin - 1) == '\u200D' || texto.charAt(fin - 1) == '\uFE0F')) {
            fin--;
        }
        return texto.substring(0, fin) + "…";
    }
}
