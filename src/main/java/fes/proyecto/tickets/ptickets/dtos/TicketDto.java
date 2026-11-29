package fes.proyecto.tickets.ptickets.dtos;

import java.time.LocalDateTime;
import java.util.Set;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * DTO para la visualización y transferencia de datos de un ticket (Fase 5).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class TicketDto {
    private int id;
    private String guid;
    private String folio;
    private int usuarioId;
    private String usuarioNombre;
    private String usuarioEmail;
    private Integer administradorAsignadoId;
    private String administradorAsignadoNombre;
    private int categoriaId;
    private String categoriaNombre;
    private int prioridadId;
    private String prioridadNombre;
    private int estadoId;
    private String estadoNombre;
    private String descripcion;
    private String desdeCuando;
    private String areaAfectada;
    private String servicioImpactado;
    private String medioTransmision;
    private LocalDateTime fechaRegistro;
    private LocalDateTime fechaCierre;
    private String causaRaiz;
    private String accionesCorrectivas;
    private String pruebasPosteriores;
    private String leccionesAprendidas;
    private Long duracionInterrupcionMinutos;
    private Long duracionAtencionMinutos;
    private boolean encuestaHabilitada;
    private boolean activo;
    private Set<String> transicionesPermitidas;
}
