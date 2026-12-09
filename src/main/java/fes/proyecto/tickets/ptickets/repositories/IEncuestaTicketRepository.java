package fes.proyecto.tickets.ptickets.repositories;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import fes.proyecto.tickets.ptickets.entities.EncuestaTicket;

public interface IEncuestaTicketRepository extends JpaRepository<EncuestaTicket, Integer> {

    Optional<EncuestaTicket> findByTicketId(int ticketId);

    boolean existsByTicketId(int ticketId);

    @Query("SELECT c.id, c.nombre, AVG(e.estrellas), COUNT(e.id) "
            + "FROM EncuestaTicket e "
            + "JOIN e.ticket t "
            + "JOIN t.categoria c "
            + "WHERE t.activo = true "
            + "GROUP BY c.id, c.nombre "
            + "ORDER BY AVG(e.estrellas) DESC, c.nombre ASC")
    List<Object[]> obtenerPromediosPorCategoria();

    @Query("SELECT a.id, a.nombre, AVG(e.estrellas), COUNT(e.id) "
            + "FROM EncuestaTicket e "
            + "JOIN e.ticket t "
            + "JOIN t.administradorAsignado a "
            + "WHERE t.activo = true "
            + "GROUP BY a.id, a.nombre "
            + "ORDER BY AVG(e.estrellas) DESC, a.nombre ASC")
    List<Object[]> obtenerPromediosPorAdministrador();

    @Query("SELECT AVG(e.estrellas), COUNT(e.id) "
            + "FROM EncuestaTicket e "
            + "JOIN e.ticket t "
            + "WHERE t.activo = true")
    List<Object[]> obtenerResumenGeneral();
}
