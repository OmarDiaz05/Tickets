package fes.proyecto.tickets.ptickets.repositories;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import fes.proyecto.tickets.ptickets.entities.Notificacion;

public interface INotificacionRepository extends JpaRepository<Notificacion, Integer> {

    /** Notificaciones del usuario con su ticket (para el folio) en la misma consulta. */
    @EntityGraph(attributePaths = {"ticket"})
    Page<Notificacion> findByUsuarioId(int usuarioId, Pageable pageable);

    long countByUsuarioIdAndLeidaFalse(int usuarioId);

    /** Marca como leídas todas las notificaciones pendientes del usuario; devuelve cuántas cambiaron. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notificacion n SET n.leida = true WHERE n.usuario.id = :usuarioId AND n.leida = false")
    int marcarTodasComoLeidas(@Param("usuarioId") int usuarioId);
}
