package fes.proyecto.tickets.ptickets.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import fes.proyecto.tickets.ptickets.entities.AdjuntoTicket;

public interface IAdjuntoTicketRepository extends JpaRepository<AdjuntoTicket, Integer> {

    List<AdjuntoTicket> findByTicketIdOrderByFechaDesc(int ticketId);
    List<AdjuntoTicket> findByComentarioIdIn(List<Integer> comentarioIds);
}