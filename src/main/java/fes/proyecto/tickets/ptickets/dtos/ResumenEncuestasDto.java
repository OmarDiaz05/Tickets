package fes.proyecto.tickets.ptickets.dtos;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Resumen general de promedios de satisfacción por categoría y administrador (Punto 6.14).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class ResumenEncuestasDto {

    private double promedioGeneral;
    private long totalEncuestas;
    private List<PromedioEncuestaDto> porCategoria;
    private List<PromedioEncuestaDto> porAdministrador;
}
