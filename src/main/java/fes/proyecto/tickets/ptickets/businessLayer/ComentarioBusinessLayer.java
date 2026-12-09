package fes.proyecto.tickets.ptickets.businessLayer;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import fes.proyecto.tickets.ptickets.core.services.ArchivoStorageService;
import fes.proyecto.tickets.ptickets.core.services.ArchivoStorageService.ArchivoGuardado;
import fes.proyecto.tickets.ptickets.core.services.EmailService;
import fes.proyecto.tickets.ptickets.dtos.AdjuntoTicketDto;
import fes.proyecto.tickets.ptickets.dtos.ComentarioTicketDto;
import fes.proyecto.tickets.ptickets.entities.AdjuntoTicket;
import fes.proyecto.tickets.ptickets.entities.ComentarioTicket;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.repositories.IAdjuntoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IComentarioTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

@Service
public class ComentarioBusinessLayer {

    private final IComentarioTicketRepository comentarioRepository;
    private final ITicketRepository ticketRepository;
    private final IUsuarioRepository usuarioRepository;
    private final IAdjuntoTicketRepository adjuntoRepository;
    private final ArchivoStorageService storageService;
    private final EmailService emailService;

    public ComentarioBusinessLayer(
            IComentarioTicketRepository comentarioRepository,
            ITicketRepository ticketRepository,
            IUsuarioRepository usuarioRepository,
            IAdjuntoTicketRepository adjuntoRepository,
            ArchivoStorageService storageService,
            EmailService emailService) {
        this.comentarioRepository = comentarioRepository;
        this.ticketRepository = ticketRepository;
        this.usuarioRepository = usuarioRepository;
        this.adjuntoRepository = adjuntoRepository;
        this.storageService = storageService;
        this.emailService = emailService;
    }

    @Transactional(readOnly = true)
    public List<ComentarioTicketDto> listarPorTicket(int ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id " + ticketId));

        validarYObtenerOperador(ticket);

        List<ComentarioTicket> comentarios = comentarioRepository.findByTicketIdOrderByFechaAsc(ticketId);
        if (comentarios.isEmpty()) {
            return List.of();
        }

        List<Integer> ids = comentarios.stream().map(ComentarioTicket::getId).toList();
        Map<Integer, AdjuntoTicket> adjuntosPorComentario = new HashMap<>();
        for (AdjuntoTicket adj : adjuntoRepository.findByComentarioIdIn(ids)) {
            if (adj.getComentarioId() != null) {
                adjuntosPorComentario.putIfAbsent(adj.getComentarioId(), adj);
            }
        }

        return comentarios.stream()
                .map(c -> toDto(c, adjuntosPorComentario.get(c.getId())))
                .toList();
    }

    @Transactional
    public ComentarioTicketDto agregarComentario(int ticketId, String texto, MultipartFile archivo) {
        if (texto == null || texto.trim().isEmpty()) {
            throw new SolicitudInvalidaException("El texto del comentario es obligatorio.");
        }

        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id " + ticketId));

        if (!ticket.isActivo()) {
            throw new ReglaNegocioException("No se pueden agregar comentarios a un ticket inactivo.");
        }

        Usuario autor = validarYObtenerOperador(ticket);
        LocalDateTime ahora = LocalDateTime.now();

        ComentarioTicket comentario = new ComentarioTicket();
        comentario.setTicket(ticket);
        comentario.setUsuario(autor);
        comentario.setTexto(texto.trim());
        comentario.setFecha(ahora);
        ComentarioTicket guardado = comentarioRepository.save(comentario);

        AdjuntoTicket adjuntoGuardado = null;
        if (archivo != null && !archivo.isEmpty()) {
            ArchivoGuardado fisico = storageService.guardarArchivo(archivo, ticketId);
            AdjuntoTicket adj = new AdjuntoTicket();
            adj.setTicket(ticket);
            adj.setComentarioId(guardado.getId());
            adj.setUsuario(autor);
            adj.setNombre(fisico.nombreOriginal());
            adj.setTipo(fisico.mimeType());
            adj.setRuta(fisico.rutaRelativa());
            adj.setTamano(fisico.tamano());
            adj.setFecha(ahora);
            adjuntoGuardado = adjuntoRepository.save(adj);
        }

        // Punto 6.11: Notificar al cliente cuando un administrador comenta (y al admin asignado si comenta el cliente)
        if (emailService != null) {
            Usuario cliente = ticket.getUsuario();
            Usuario adminAsignado = ticket.getAdministradorAsignado();
            if (cliente != null && cliente.getId() != autor.getId()) {
                emailService.enviarNotificacionNuevoComentario(
                        cliente.getEmail(),
                        cliente.getNombre(),
                        ticket.getFolio(),
                        autor.getNombre(),
                        guardado.getTexto());
            } else if (adminAsignado != null && adminAsignado.getId() != autor.getId()) {
                emailService.enviarNotificacionNuevoComentario(
                        adminAsignado.getEmail(),
                        adminAsignado.getNombre(),
                        ticket.getFolio(),
                        autor.getNombre(),
                        guardado.getTexto());
            }
        }

        return toDto(guardado, adjuntoGuardado);
    }

    private Usuario validarYObtenerOperador(Ticket ticket) {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || !(auth.getPrincipal() instanceof UsuarioAutenticado sesion)) {
            throw new AccesoDenegadoException("Se requiere una sesión autenticada.");
        }

        boolean esAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        boolean esDueno = ticket.getUsuario() != null && ticket.getUsuario().getId() == sesion.getId();

        if (!esAdmin && !esDueno) {
            throw new AccesoDenegadoException("Solo el dueño del ticket o un administrador pueden ver o publicar comentarios.");
        }

        return usuarioRepository.findById(sesion.getId())
                .orElseThrow(() -> new AccesoDenegadoException("Usuario de sesión no encontrado."));
    }

    private ComentarioTicketDto toDto(ComentarioTicket c, AdjuntoTicket adj) {
        AdjuntoTicketDto adjDto = null;
        if (adj != null) {
            boolean esImagen = adj.getTipo() != null && adj.getTipo().startsWith("image/");
            adjDto = new AdjuntoTicketDto(
                    adj.getId(),
                    adj.getTicket().getId(),
                    adj.getComentarioId(),
                    adj.getNombre(),
                    adj.getTipo(),
                    adj.getTamano(),
                    formatearTamano(adj.getTamano()),
                    esImagen,
                    adj.getUsuario() != null ? adj.getUsuario().getNombre() : "Usuario",
                    adj.getFecha(),
                    "/api/v1/adjuntos/" + adj.getId() + "/descargar",
                    "/api/v1/adjuntos/" + adj.getId() + "/ver"
            );
        }

        return new ComentarioTicketDto(
                c.getId(),
                c.getTicket().getId(),
                c.getUsuario().getId(),
                c.getUsuario().getNombre(),
                c.getUsuario().getRol(),
                c.getTexto(),
                c.getFecha(),
                adjDto
        );
    }

    private String formatearTamano(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        double kb = bytes / 1024.0;
        if (kb < 1024) {
            return String.format("%.1f KB", kb);
        }
        return String.format("%.2f MB", kb / 1024.0);
    }
}