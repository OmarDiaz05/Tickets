package fes.proyecto.tickets.ptickets.dtos;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Conteo de tickets activos agrupados por estado para gráficas del panel administrador (Punto 7.2).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class ConteoEstadoDto {

    private String estado;
    private long total;
}
