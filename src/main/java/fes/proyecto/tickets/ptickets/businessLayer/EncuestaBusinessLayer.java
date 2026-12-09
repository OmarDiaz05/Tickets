package fes.proyecto.tickets.ptickets.businessLayer;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDto;
import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.PromedioEncuestaDto;
import fes.proyecto.tickets.ptickets.dtos.ResumenEncuestasDto;
import fes.proyecto.tickets.ptickets.entities.EncuestaTicket;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.exceptions.AccesoDenegadoException;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.helpers.Mappers;
import fes.proyecto.tickets.ptickets.repositories.IEncuestaTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.security.UsuarioAutenticado;

/**
 * Reglas de negocio para la encuesta de satisfacción (6.13) y promedios de calidad (6.14).
 */
@Service
public class EncuestaBusinessLayer {

    private final IEncuestaTicketRepository encuestaRepository;
    private final ITicketRepository ticketRepository;

    public EncuestaBusinessLayer(
            IEncuestaTicketRepository encuestaRepository,
            ITicketRepository ticketRepository) {
        this.encuestaRepository = encuestaRepository;
        this.ticketRepository = ticketRepository;
    }

    /**
     * Registra la calificación de 1 a 5 estrellas con comentario opcional,
     * una sola vez por ticket cerrado y únicamente por el cliente titular (Punto 6.13).
     */
    @Transactional
    public EncuestaTicketDto registrarEncuesta(int ticketId, EncuestaTicketDtoIn dtoIn) {
        if (dtoIn == null || dtoIn.getEstrellas() == null) {
            throw new SolicitudInvalidaException("La calificación en estrellas es obligatoria.");
        }
        int estrellas = dtoIn.getEstrellas();
        if (estrellas < 1 || estrellas > 5) {
            throw new SolicitudInvalidaException("La calificación debe estar entre 1 y 5 estrellas.");
        }

        String comentarioLimpio = null;
        if (dtoIn.getComentario() != null && !dtoIn.getComentario().isBlank()) {
            comentarioLimpio = dtoIn.getComentario().trim();
            if (comentarioLimpio.length() > 1000) {
                throw new SolicitudInvalidaException("El comentario no debe exceder 1000 caracteres.");
            }
        }

        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id " + ticketId));

        if (!ticket.isActivo()) {
            throw new ReglaNegocioException("No se puede calificar un ticket inactivo.");
        }

        validarClienteTitular(ticket);

        String estadoActual = ticket.getEstado() != null ? ticket.getEstado().getNombre() : "";
        if (!TicketBusinessLayer.ESTADO_CERRADO.equalsIgnoreCase(estadoActual) || !ticket.isEncuestaHabilitada()) {
            throw new ReglaNegocioException(
                    "La encuesta solo se habilita cuando el ticket está en estado Cerrado.");
        }

        if (encuestaRepository.existsByTicketId(ticketId)) {
            throw new ReglaNegocioException(
                    "Este ticket ya cuenta con una encuesta de satisfacción registrada.");
        }

        EncuestaTicket encuesta = new EncuestaTicket();
        encuesta.setTicket(ticket);
        encuesta.setEstrellas(estrellas);
        encuesta.setComentario(comentarioLimpio);
        encuesta.setFecha(LocalDateTime.now());

        EncuestaTicket guardada = encuestaRepository.save(encuesta);
        return Mappers.toDto(guardada);
    }

    /**
     * Obtiene la encuesta de un ticket específico. Solo accesible por el cliente titular o un administrador.
     */
    @Transactional(readOnly = true)
    public EncuestaTicketDto obtenerPorTicketId(int ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id " + ticketId));

        validarAccesoConsulta(ticket);

        EncuestaTicket encuesta = encuestaRepository.findByTicketId(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException(
                        "El ticket con id " + ticketId + " aún no tiene encuesta registrada."));

        return Mappers.toDto(encuesta);
    }

    /**
     * Variante opcional para vistas web: devuelve vacío si aún no se ha respondido la encuesta.
     */
    @Transactional(readOnly = true)
    public Optional<EncuestaTicketDto> obtenerOpcionalPorTicketId(int ticketId) {
        Ticket ticket = ticketRepository.findById(ticketId)
                .orElseThrow(() -> new RecursoNoEncontradoException("No se encontró el ticket con id " + ticketId));

        validarAccesoConsulta(ticket);
        return encuestaRepository.findByTicketId(ticketId).map(Mappers::toDto);
    }

    /**
     * Consulta de promedios de satisfacción por categoría de falla (Punto 6.14).
     */
    @Transactional(readOnly = true)
    public List<PromedioEncuestaDto> obtenerPromediosPorCategoria() {
        validarRolAdmin();
        return convertirFilasPromedio(encuestaRepository.obtenerPromediosPorCategoria());
    }

    /**
     * Consulta de promedios de satisfacción por administrador asignado (Punto 6.14).
     */
    @Transactional(readOnly = true)
    public List<PromedioEncuestaDto> obtenerPromediosPorAdministrador() {
        validarRolAdmin();
        return convertirFilasPromedio(encuestaRepository.obtenerPromediosPorAdministrador());
    }

    /**
     * Resumen general de calidad con promedio global, por categoría y por administrador (Punto 6.14).
     */
    @Transactional(readOnly = true)
    public ResumenEncuestasDto obtenerResumenPromedios() {
        validarRolAdmin();

        double promedioGeneral = 0.0;
        long totalEncuestas = 0L;
        List<Object[]> resumen = encuestaRepository.obtenerResumenGeneral();
        if (resumen != null && !resumen.isEmpty()) {
            Object[] fila = resumen.get(0);
            if (fila != null && fila.length >= 2) {
                if (fila[0] instanceof Number promedio) {
                    promedioGeneral = redondearDosDecimales(promedio.doubleValue());
                }
                if (fila[1] instanceof Number total) {
                    totalEncuestas = total.longValue();
                }
            }
        }

        List<PromedioEncuestaDto> porCategoria = convertirFilasPromedio(encuestaRepository.obtenerPromediosPorCategoria());
        List<PromedioEncuestaDto> porAdministrador = convertirFilasPromedio(encuestaRepository.obtenerPromediosPorAdministrador());

        return new ResumenEncuestasDto(promedioGeneral, totalEncuestas, porCategoria, porAdministrador);
    }

    private List<PromedioEncuestaDto> convertirFilasPromedio(List<Object[]> filas) {
        List<PromedioEncuestaDto> resultado = new ArrayList<>();
        if (filas == null) {
            return resultado;
        }
        for (Object[] fila : filas) {
            if (fila == null || fila.length < 4) {
                continue;
            }
            int id = ((Number) fila[0]).intValue();
            String nombre = fila[1] != null ? fila[1].toString() : "";
            double promedio = fila[2] instanceof Number num ? redondearDosDecimales(num.doubleValue()) : 0.0;
            long total = fila[3] instanceof Number num ? num.longValue() : 0L;
            resultado.add(new PromedioEncuestaDto(id, nombre, promedio, total));
        }
        return resultado;
    }

    private double redondearDosDecimales(double valor) {
        return Math.round(valor * 100.0) / 100.0;
    }

    private void validarClienteTitular(Ticket ticket) {
        Authentication auth = obtenerAutenticacion();
        boolean esCliente = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_CLIENTE".equals(a.getAuthority()));
        if (!esCliente) {
            throw new AccesoDenegadoException(
                    "Solo el cliente titular del ticket puede responder la encuesta de satisfacción.");
        }
        UsuarioAutenticado sesion = extraerUsuario(auth);
        boolean esDueno = ticket.getUsuario() != null && ticket.getUsuario().getId() == sesion.getId();
        if (!esDueno) {
            throw new AccesoDenegadoException(
                    "No tienes permiso para responder la encuesta de un ticket que no te pertenece.");
        }
    }

    private void validarAccesoConsulta(Ticket ticket) {
        Authentication auth = obtenerAutenticacion();
        boolean esAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (esAdmin) {
            return;
        }
        UsuarioAutenticado sesion = extraerUsuario(auth);
        boolean esDueno = ticket.getUsuario() != null && ticket.getUsuario().getId() == sesion.getId();
        if (!esDueno) {
            throw new AccesoDenegadoException(
                    "No tienes permiso para consultar la encuesta de este ticket.");
        }
    }

    private void validarRolAdmin() {
        Authentication auth = obtenerAutenticacion();
        boolean esAdmin = auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
        if (!esAdmin) {
            throw new AccesoDenegadoException(
                    "Acceso restringido a administradores para consultar promedios de encuestas.");
        }
    }

    private Authentication obtenerAutenticacion() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            throw new AccesoDenegadoException("Se requiere una sesión autenticada.");
        }
        return auth;
    }

    private UsuarioAutenticado extraerUsuario(Authentication auth) {
        if (!(auth.getPrincipal() instanceof UsuarioAutenticado sesion)) {
            throw new AccesoDenegadoException("Se requiere una sesión autenticada válida.");
        }
        return sesion;
    }
}
