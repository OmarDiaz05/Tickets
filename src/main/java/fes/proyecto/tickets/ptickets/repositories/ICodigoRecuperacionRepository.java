package fes.proyecto.tickets.ptickets.repositories;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import fes.proyecto.tickets.ptickets.entities.CodigoRecuperacion;

public interface ICodigoRecuperacionRepository extends JpaRepository<CodigoRecuperacion, Integer> {

    /** Código vigente más reciente del usuario (el único que se puede usar). */
    Optional<CodigoRecuperacion> findTopByUsuarioIdAndUsadoFalseOrderByIdDesc(int usuarioId);

    /** Última solicitud del usuario, usada o no (para el tiempo de espera entre envíos). */
    Optional<CodigoRecuperacion> findTopByUsuarioIdOrderByIdDesc(int usuarioId);

    List<CodigoRecuperacion> findByUsuarioIdAndUsadoFalse(int usuarioId);

    long countByUsuarioIdAndFechaCreacionAfter(int usuarioId, LocalDateTime desde);
}
