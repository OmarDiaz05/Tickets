package fes.proyecto.tickets.ptickets.repositories;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import fes.proyecto.tickets.ptickets.entities.Ticket;

public interface ITicketRepository extends JpaRepository<Ticket, Integer> {
    Optional<Ticket> findByGuid(String guid);
    Optional<Ticket> findByFolio(String folio);
    boolean existsByFolio(String folio);
    boolean existsByGuid(String guid);
    List<Ticket> findByActivoTrueOrderByFechaRegistroDesc();
    List<Ticket> findByUsuarioIdAndActivoTrueOrderByFechaRegistroDesc(int usuarioId);
    List<Ticket> findByAdministradorAsignadoIdAndActivoTrueOrderByFechaRegistroDesc(int administradorId);
    long countByFechaRegistroBetween(LocalDateTime inicio, LocalDateTime fin);
}
