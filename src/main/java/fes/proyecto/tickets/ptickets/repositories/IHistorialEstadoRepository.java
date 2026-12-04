package fes.proyecto.tickets.ptickets.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import fes.proyecto.tickets.ptickets.entities.HistorialEstado;

public interface IHistorialEstadoRepository extends JpaRepository<HistorialEstado, Integer> {
    List<HistorialEstado> findByTicketIdOrderByFechaHoraAsc(int ticketId);
    List<HistorialEstado> findByTicketGuidOrderByFechaHoraAsc(String guid);
}
