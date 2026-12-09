package fes.proyecto.tickets.ptickets.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import fes.proyecto.tickets.ptickets.entities.CodigoVerificacion;

public interface ICodigoVerificacionRepository extends JpaRepository<CodigoVerificacion, Integer> {

    Optional<CodigoVerificacion> findTopByUsuarioIdOrderByIdDesc(int usuarioId);

    Optional<CodigoVerificacion> findTopByUsuarioIdAndUsadoFalseOrderByIdDesc(int usuarioId);

    List<CodigoVerificacion> findByUsuarioIdAndUsadoFalse(int usuarioId);
}