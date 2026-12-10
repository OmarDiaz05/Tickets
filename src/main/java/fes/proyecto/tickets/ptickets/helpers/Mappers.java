package fes.proyecto.tickets.ptickets.helpers;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import org.springframework.data.domain.Page;

import fes.proyecto.tickets.ptickets.dtos.EncuestaTicketDto;
import fes.proyecto.tickets.ptickets.dtos.HistorialEstadoDto;
import fes.proyecto.tickets.ptickets.dtos.NotificacionDto;
import fes.proyecto.tickets.ptickets.dtos.PaginaDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDto;
import fes.proyecto.tickets.ptickets.dtos.TicketDtoIn;
import fes.proyecto.tickets.ptickets.dtos.UsuarioDto;
import fes.proyecto.tickets.ptickets.dtos.UsuarioDtoIn;
import fes.proyecto.tickets.ptickets.entities.EncuestaTicket;
import fes.proyecto.tickets.ptickets.entities.HistorialEstado;
import fes.proyecto.tickets.ptickets.entities.Notificacion;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;

public class Mappers {

    public static UsuarioDto toDto(Usuario entity) {
        if (entity == null) {
            return null;
        }
        return new UsuarioDto(
                entity.getId(),
                entity.getNombre(),
                entity.getEmail(),
                entity.getTelefono(),
                entity.getRol(),
                entity.getNumeroEmpleado(),
                entity.isVerificado(),
                entity.getFechaRegistro(),
                entity.isActivo()
        );
    }

    public static TicketDto toDto(Ticket entity) {
        return toDto(entity, Collections.emptySet());
    }

    public static TicketDto toDto(Ticket entity, Set<String> transicionesPermitidas) {
        if (entity == null) {
            return null;
        }
        TicketDto dto = new TicketDto();
        dto.setId(entity.getId());
        dto.setGuid(entity.getGuid());
        dto.setFolio(entity.getFolio());

        Usuario cliente = entity.getUsuario();
        if (cliente != null) {
            dto.setUsuarioId(cliente.getId());
            dto.setUsuarioNombre(cliente.getNombre());
            dto.setUsuarioEmail(cliente.getEmail());
            dto.setNombreCliente(cliente.getNombre());
            dto.setCorreoCliente(cliente.getEmail());
        }

        Usuario admin = entity.getAdministradorAsignado();
        if (admin != null) {
            dto.setAdministradorAsignadoId(admin.getId());
            dto.setAdministradorAsignadoNombre(admin.getNombre());
            dto.setAdministradorAsignado(admin.getNombre());
        } else {
            dto.setAdministradorAsignado(null);
        }

        if (entity.getCategoria() != null) {
            dto.setCategoriaId(entity.getCategoria().getId());
            dto.setCategoriaNombre(entity.getCategoria().getNombre());
            dto.setCategoria(entity.getCategoria().getNombre());
        }

        if (entity.getPrioridad() != null) {
            dto.setPrioridadId(entity.getPrioridad().getId());
            dto.setPrioridadNombre(entity.getPrioridad().getNombre());
            dto.setPrioridad(entity.getPrioridad().getNombre());
        }

        if (entity.getEstado() != null) {
            dto.setEstadoId(entity.getEstado().getId());
            dto.setEstadoNombre(entity.getEstado().getNombre());
            dto.setEstado(entity.getEstado().getNombre());
        }

        dto.setDescripcion(entity.getDescripcion());
        dto.setDesdeCuando(entity.getDesdeCuando());
        dto.setAreaAfectada(entity.getAreaAfectada());
        dto.setServicioImpactado(entity.getServicioImpactado());
        dto.setMedioTransmision(entity.getMedioTransmision());
        dto.setFechaRegistro(entity.getFechaRegistro());

        dto.setFechaCierre(entity.getFechaCierre());
        dto.setCausaRaiz(entity.getCausaRaiz());
        dto.setAccionesCorrectivas(entity.getAccionesCorrectivas());
        dto.setPruebasPosteriores(entity.getPruebasPosteriores());
        dto.setLeccionesAprendidas(entity.getLeccionesAprendidas());

        dto.setDuracionInterrupcionMinutos(entity.getDuracionInterrupcionMinutos());
        dto.setDuracionAtencionMinutos(entity.getDuracionAtencionMinutos());
        dto.setEncuestaHabilitada(entity.isEncuestaHabilitada());
        dto.setActivo(entity.isActivo());
        dto.setTransicionesPermitidas(transicionesPermitidas != null ? transicionesPermitidas : Collections.emptySet());
        return dto;
    }

    public static PaginaDto<TicketDto> toPaginaDto(Page<Ticket> page) {
        List<TicketDto> contenido = page.getContent().stream()
                .map(ticket -> toDto(ticket))
                .toList();
        return new PaginaDto<>(contenido, page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }

    public static Ticket toEntity(TicketDtoIn dtoIn) {
        if (dtoIn == null) {
            return null;
        }
        String medio = (dtoIn.getMedioTransmision() != null && !dtoIn.getMedioTransmision().isBlank())
                ? dtoIn.getMedioTransmision().trim()
                : null;

        Ticket entity = new Ticket();
        entity.setDescripcion(dtoIn.getDescripcion().trim());
        entity.setDesdeCuando(dtoIn.getDesdeCuando());
        entity.setAreaAfectada(dtoIn.getAreaAfectada().trim());
        entity.setServicioImpactado(dtoIn.getServicioImpactado().trim());
        entity.setMedioTransmision(medio);
        entity.setGuid(dtoIn.getGuid().trim());
        entity.setActivo(true);
        return entity;
    }

    /**
     * @param passwordHash contraseña ya codificada con el PasswordEncoder;
     *                     la contraseña en texto plano del dtoIn no se copia.
     */
    public static Usuario toEntity(UsuarioDtoIn dtoIn, String passwordHash) {
        if (dtoIn == null) {
            return null;
        }
        String rolNormalizado = dtoIn.getRol().trim().toUpperCase();
        String numEmpleado = "ADMIN".equals(rolNormalizado) ? dtoIn.getNumeroEmpleado() : null;
        String tel = (dtoIn.getTelefono() != null && !dtoIn.getTelefono().isBlank())
                ? dtoIn.getTelefono().trim()
                : null;

        Usuario entity = new Usuario();
        entity.setNombre(dtoIn.getNombre().trim());
        entity.setEmail(dtoIn.getEmail().trim().toLowerCase());
        entity.setTelefono(tel);
        entity.setPassword(passwordHash);
        entity.setRol(rolNormalizado);
        entity.setNumeroEmpleado(numEmpleado);
        entity.setVerificado(false);
        entity.setFechaRegistro(LocalDateTime.now());
        entity.setActivo(true);
        entity.setGuid(dtoIn.getGuid().trim());
        return entity;
    }

    public static HistorialEstadoDto toDto(HistorialEstado entity) {
        if (entity == null) {
            return null;
        }
        HistorialEstadoDto dto = new HistorialEstadoDto();
        dto.setId(entity.getId());
        if (entity.getTicket() != null) {
            dto.setTicketId(entity.getTicket().getId());
            dto.setTicketFolio(entity.getTicket().getFolio());
        }
        dto.setEstadoAnterior(entity.getEstadoAnteriorNombre());
        dto.setEstadoNuevo(entity.getEstadoNuevoNombre());
        dto.setFechaHora(entity.getFechaHora());
        if (entity.getUsuario() != null) {
            dto.setUsuarioId(entity.getUsuario().getId());
            dto.setUsuarioNombre(entity.getUsuario().getNombre());
        }
        dto.setMotivo(entity.getMotivo());
        return dto;
    }

    public static EncuestaTicketDto toDto(EncuestaTicket entity) {
        if (entity == null) {
            return null;
        }
        EncuestaTicketDto dto = new EncuestaTicketDto();
        dto.setId(entity.getId());
        if (entity.getTicket() != null) {
            dto.setTicketId(entity.getTicket().getId());
            dto.setTicketFolio(entity.getTicket().getFolio());
            if (entity.getTicket().getCategoria() != null) {
                dto.setCategoriaNombre(entity.getTicket().getCategoria().getNombre());
            }
            if (entity.getTicket().getAdministradorAsignado() != null) {
                dto.setAdministradorAsignadoNombre(entity.getTicket().getAdministradorAsignado().getNombre());
            }
        }
        dto.setEstrellas(entity.getEstrellas());
        dto.setComentario(entity.getComentario());
        dto.setFecha(entity.getFecha());
        return dto;
    }

    /** {@code ahora} es la hora del servidor con la que se calcula la fecha relativa ("hace 5 min"). */
    public static NotificacionDto toDto(Notificacion n, LocalDateTime ahora) {
        NotificacionDto dto = new NotificacionDto();
        dto.setId(n.getId());
        dto.setTitulo(n.getTitulo());
        dto.setMensaje(n.getMensaje());
        if (n.getTicket() != null) {
            dto.setTicketId(n.getTicket().getId());
            dto.setTicketFolio(n.getTicket().getFolio());
        }
        dto.setLeida(n.isLeida());
        dto.setFecha(n.getFecha());
        dto.setFechaRelativa(fechaRelativa(n.getFecha(), ahora));
        return dto;
    }

    /** Texto corto en español: "hace un momento", "hace 5 min", "hace 3 h", "hace 2 días" o la fecha. */
    public static String fechaRelativa(LocalDateTime fecha, LocalDateTime ahora) {
        if (fecha == null) {
            return "";
        }
        long minutos = Math.max(0, Duration.between(fecha, ahora).toMinutes());
        if (minutos < 1) {
            return "hace un momento";
        }
        if (minutos < 60) {
            return "hace " + minutos + " min";
        }
        long horas = minutos / 60;
        if (horas < 24) {
            return "hace " + horas + " h";
        }
        long dias = horas / 24;
        if (dias < 7) {
            return dias == 1 ? "hace 1 día" : "hace " + dias + " días";
        }
        return fecha.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
    }
}
