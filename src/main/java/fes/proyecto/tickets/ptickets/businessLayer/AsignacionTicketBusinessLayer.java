package fes.proyecto.tickets.ptickets.businessLayer;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.core.services.EmailService;
import fes.proyecto.tickets.ptickets.entities.HistorialEstado;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.IHistorialEstadoRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/**
 * Asignación automática de tickets a administradores:
 * - Tickets pendientes (activos, sin administrador y no cerrados) cuando se registra o reactiva un ADMIN.
 * - Reasignación de los tickets no cerrados de un ADMIN que se desactiva.
 * Ninguna de las dos cambia el estado del ticket; cada cambio de administrador queda en
 * historial_estados con el mismo estado como anterior y nuevo.
 */
@Service
public class AsignacionTicketBusinessLayer {

    public static final String MOTIVO_ASIGNACION_AUTOMATICA = "Asignación automática";
    public static final String MOTIVO_REASIGNACION_BAJA = "Reasignación por baja del administrador";

    private static final Logger log = LoggerFactory.getLogger(AsignacionTicketBusinessLayer.class);

    private final ITicketRepository ticketRepository;
    private final IUsuarioRepository usuarioRepository;
    private final IHistorialEstadoRepository historialRepository;
    private final EmailService emailService;

    public AsignacionTicketBusinessLayer(
            ITicketRepository ticketRepository,
            IUsuarioRepository usuarioRepository,
            IHistorialEstadoRepository historialRepository,
            @Nullable EmailService emailService) {
        this.ticketRepository = ticketRepository;
        this.usuarioRepository = usuarioRepository;
        this.historialRepository = historialRepository;
        this.emailService = emailService;
    }

    /**
     * Asigna al azar, entre los administradores activos, los tickets activos que no tienen
     * administrador y no están cerrados. Devuelve cuántos tickets se asignaron.
     */
    @Transactional
    public int asignarTicketsPendientes() {
        List<Usuario> admins = usuarioRepository.findByRolAndActivoTrue(TicketBusinessLayer.ROL_ADMIN);
        if (admins.isEmpty()) {
            return 0;
        }

        List<Ticket> pendientes = ticketRepository
                .findByAdministradorAsignadoIsNullAndActivoTrueAndEstadoNombreNotOrderByFechaRegistroAsc(
                        TicketBusinessLayer.ESTADO_CERRADO);
        for (Ticket ticket : pendientes) {
            Usuario admin = elegirAlAzar(admins);
            cambiarAdministrador(ticket, admin, admin, MOTIVO_ASIGNACION_AUTOMATICA);
        }
        if (!pendientes.isEmpty()) {
            log.info("Se asignaron {} tickets pendientes entre {} administradores activos.", pendientes.size(), admins.size());
        }
        return pendientes.size();
    }

    /**
     * Reasigna al azar, entre los demás administradores activos, los tickets activos no cerrados
     * del administrador dado de baja. Si no hay otro administrador activo, quedan sin asignar
     * (se asignarán cuando se registre o reactive uno). Devuelve cuántos tickets cambiaron.
     */
    @Transactional
    public int reasignarTicketsDeAdministrador(Usuario adminDadoDeBaja) {
        List<Usuario> otrosAdmins = usuarioRepository.findByRolAndActivoTrue(TicketBusinessLayer.ROL_ADMIN).stream()
                .filter(a -> a.getId() != adminDadoDeBaja.getId())
                .toList();

        List<Ticket> tickets = ticketRepository
                .findByAdministradorAsignadoIdAndActivoTrueAndEstadoNombreNotOrderByFechaRegistroAsc(
                        adminDadoDeBaja.getId(), TicketBusinessLayer.ESTADO_CERRADO);
        for (Ticket ticket : tickets) {
            Usuario nuevo = otrosAdmins.isEmpty() ? null : elegirAlAzar(otrosAdmins);
            // Sin administrador disponible, el movimiento queda registrado a nombre del que se dio de baja
            cambiarAdministrador(ticket, nuevo, nuevo != null ? nuevo : adminDadoDeBaja, MOTIVO_REASIGNACION_BAJA);
        }
        if (!tickets.isEmpty()) {
            log.info("Se reasignaron {} tickets del administrador {} ({} administradores disponibles).",
                    tickets.size(), adminDadoDeBaja.getId(), otrosAdmins.size());
        }
        return tickets.size();
    }

    private void cambiarAdministrador(Ticket ticket, Usuario nuevoAdmin, Usuario usuarioHistorial, String motivo) {
        ticket.setAdministradorAsignado(nuevoAdmin);
        ticketRepository.save(ticket);

        // El estado no cambia: se registra el mismo estado como anterior y nuevo
        HistorialEstado h = new HistorialEstado();
        h.setTicket(ticket);
        h.setEstadoAnterior(ticket.getEstado());
        h.setEstadoNuevo(ticket.getEstado());
        h.setFechaHora(LocalDateTime.now());
        h.setUsuario(usuarioHistorial);
        h.setMotivo(motivo);
        historialRepository.save(h);

        if (emailService != null && nuevoAdmin != null) {
            emailService.enviarNotificacionAsignacion(
                    nuevoAdmin.getEmail(),
                    nuevoAdmin.getNombre(),
                    ticket.getFolio(),
                    ticket.getEstado() != null ? ticket.getEstado().getNombre() : "",
                    motivo);
        }
    }

    private static Usuario elegirAlAzar(List<Usuario> admins) {
        return admins.get(ThreadLocalRandom.current().nextInt(admins.size()));
    }
}
