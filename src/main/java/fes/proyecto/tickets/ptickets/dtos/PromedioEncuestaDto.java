package fes.proyecto.tickets.ptickets.dtos;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Promedio de calificación de encuestas agrupado por categoría o por administrador (Punto 6.14).
 */
@Setter
@Getter
@AllArgsConstructor
@NoArgsConstructor
public class PromedioEncuestaDto {

    private int id;
    private String nombre;
    private double promedioEstrellas;
    private long totalEncuestas;
}
