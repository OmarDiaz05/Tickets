package fes.proyecto.tickets.ptickets.businessLayer;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.core.io.Resource;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import fes.proyecto.tickets.ptickets.core.services.ArchivoStorageService;
import fes.proyecto.tickets.ptickets.core.services.ArchivoStorageService.ArchivoGuardado;
import fes.proyecto.tickets.ptickets.dtos.AdjuntoTicketDto;
import fes.proyecto.tickets.ptickets.entities.AdjuntoTicket;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.repositories.IAdjuntoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

@Service
public class AdjuntoBusinessLayer {

    public record DescargaAdjunto(AdjuntoTicket metadata, Resource recurso) {
    }

    private final IAdjuntoTicketRepository adjuntoRepository;
    private final ITicketRepository ticketRepository;
    private final IUsuarioRepository usuarioRepository;
    private final ArchivoStorageService storageService;

    public AdjuntoBusinessLayer(
            IAdjuntoTicketRepository adjuntoRepository,
            ITicketRepository ticketRepository,
            IUsuarioRepository usuarioRepository,
            ArchivoStorageService storageService) {
        this.adjuntoRepository = adjuntoRepository;
        this.ticketRepository = ticketRepository;
        this.usuarioRepository = usuarioRepository;
        this.storageService = storageService;
    }

    @Transactional
    public AdjuntoTicketDto subirAdjunto(int ticketId, MultipartFile archivo) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id " + ticketId));

        if (!ticket.isActivo()) {
            throw new ReglaNegocioException("No se pueden agregar archivos a un ticket inactivo.");
        }

        Usuario operador = validarYObtenerOperador(ticket);
        ArchivoGuardado guardado = storageService.guardarArchivo(archivo, ticketId);
        // Si el guardado en la base falla, el archivo recién subido se elimina
        storageService.eliminarSiSeRevierte(guardado.rutaRelativa());

        AdjuntoTicket entidad = new AdjuntoTicket();
        entidad.setTicket(ticket);
        entidad.setUsuario(operador);
        entidad.setNombre(guardado.nombreOriginal());
        entidad.setTipo(guardado.mimeType());
        entidad.setRuta(guardado.rutaRelativa());
        entidad.setTamano(guardado.tamano());
        entidad.setFecha(LocalDateTime.now());

        AdjuntoTicket persistido = adjuntoRepository.save(entidad);
        return toDto(persistido);
    }

    @Transactional(readOnly = true)
    public List<AdjuntoTicketDto> listarPorTicket(int ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id " + ticketId));

        validarYObtenerOperador(ticket);

        return adjuntoRepository.findByTicketIdOrderByFechaDesc(ticketId).stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public DescargaAdjunto prepararDescarga(int adjuntoId) {
        AdjuntoTicket adjunto = adjuntoRepository.findById(adjuntoId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el archivo adjunto con id " + adjuntoId));

        validarYObtenerOperador(adjunto.getTicket());
        Resource recurso = storageService.cargarComoRecurso(adjunto.getRuta());
        return new DescargaAdjunto(adjunto, recurso);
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
            throw new AccesoDenegadoException("No tienes permiso para acceder a los archivos de este ticket.");
        }

        return usuarioRepository.findById(sesion.getId())
                .orElseThrow(() -> new AccesoDenegadoException("Usuario de sesión no encontrado."));
    }

    private AdjuntoTicketDto toDto(AdjuntoTicket a) {
        boolean esImagen = a.getTipo() != null && a.getTipo().startsWith("image/");
        return new AdjuntoTicketDto(
                a.getId(),
                a.getTicket().getId(),
                a.getComentarioId(),
                a.getNombre(),
                a.getTipo(),
                a.getTamano(),
                formatearTamano(a.getTamano()),
                esImagen,
                a.getUsuario() != null ? a.getUsuario().getNombre() : "Usuario",
                a.getFecha(),
                "/api/v1/adjuntos/" + a.getId() + "/descargar",
                "/api/v1/adjuntos/" + a.getId() + "/ver"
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