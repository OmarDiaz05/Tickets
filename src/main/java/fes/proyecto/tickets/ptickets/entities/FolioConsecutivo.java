package fes.proyecto.tickets.ptickets.entities;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Último consecutivo de folio usado en un año (tabla creada por V5__folios_consecutivos.sql). */
@Entity
@Table(name = "folios_consecutivos")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class FolioConsecutivo {

    @Id
    @Column(name = "anio", nullable = false)
    private Integer anio;

    @Column(name = "ultimo", nullable = false)
    private int ultimo;
}
