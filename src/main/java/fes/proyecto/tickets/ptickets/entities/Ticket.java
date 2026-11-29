package fes.proyecto.tickets.ptickets.entities;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
@Entity
@Table(name = "tickets")
public class Ticket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(nullable = false, unique = true, length = 30)
    private String folio; // Ejemplo: FESA-2026-001

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario; // Cliente que reporta la falla

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "administrador_asignado_id")
    private Usuario administradorAsignado; // Administrador asignado al azar

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "categoria_id", nullable = false)
    private CategoriaFalla categoria;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "prioridad_id", nullable = false)
    private Prioridad prioridad;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "estado_id", nullable = false)
    private EstadoTicket estado;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String descripcion;

    @Column(name = "desde_cuando", length = 100)
    private String desdeCuando; // Desde cuándo ocurre la falla

    @Column(name = "area_afectada", length = 100)
    private String areaAfectada;

    @Column(name = "servicio_impactado", length = 100)
    private String servicioImpactado;

    @Column(name = "medio_transmision", length = 100)
    private String medioTransmision;

    @Column(name = "fecha_registro", nullable = false)
    private LocalDateTime fechaRegistro;

    @Column(name = "fecha_cierre")
    private LocalDateTime fechaCierre;

    @Column(name = "causa_raiz", columnDefinition = "TEXT")
    private String causaRaiz;

    @Column(name = "acciones_correctivas", columnDefinition = "TEXT")
    private String accionesCorrectivas;

    @Column(name = "pruebas_posteriores", columnDefinition = "TEXT")
    private String pruebasPosteriores;

    @Column(name = "lecciones_aprendidas", columnDefinition = "TEXT")
    private String leccionesAprendidas;

    @Column(name = "duracion_interrupcion_minutos")
    private Long duracionInterrupcionMinutos;

    @Column(name = "duracion_atencion_minutos")
    private Long duracionAtencionMinutos;

    @Column(name = "encuesta_habilitada", nullable = false)
    private boolean encuestaHabilitada;

    @Column(nullable = false)
    private boolean activo;

    @Column(nullable = false, unique = true, length = 64)
    private String guid;
}
