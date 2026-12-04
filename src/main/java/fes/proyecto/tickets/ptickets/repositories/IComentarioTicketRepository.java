package fes.proyecto.tickets.ptickets.repositories;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import fes.proyecto.tickets.ptickets.entities.ComentarioTicket;

public interface IComentarioTicketRepository extends JpaRepository<ComentarioTicket, Integer> {

    List<ComentarioTicket> findByTicketIdOrderByFechaAsc(int ticketId);
}