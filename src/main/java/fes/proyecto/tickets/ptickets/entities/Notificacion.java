package fes.proyecto.tickets.ptickets.entities;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Aviso de la campana para un usuario (tabla creada por V3__notificaciones.sql). */
@Entity
@Table(name = "notificaciones",
        indexes = @Index(name = "idx_notificaciones_usuario_leida", columnList = "usuario_id, leida"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Notificacion {

    public static final int LONGITUD_TITULO = 150;
    public static final int LONGITUD_MENSAJE = 500;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "usuario_id", nullable = false)
    private Usuario usuario; // destinatario

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ticket_id")
    private Ticket ticket; // opcional

    @Column(name = "titulo", nullable = false, length = LONGITUD_TITULO)
    private String titulo;

    @Column(name = "mensaje", nullable = false, length = LONGITUD_MENSAJE)
    private String mensaje;

    @Column(name = "leida", nullable = false)
    private boolean leida;

    @Column(name = "fecha", nullable = false)
    private LocalDateTime fecha;
}
