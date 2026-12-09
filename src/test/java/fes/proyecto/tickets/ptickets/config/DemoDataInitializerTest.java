package fes.proyecto.tickets.ptickets.config;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import fes.proyecto.tickets.ptickets.repositories.IEncuestaTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IHistorialEstadoRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;

@SpringBootTest
@ActiveProfiles("demo")
@DirtiesContext(classMode = DirtiesContext.ClassMode.BEFORE_CLASS)
class DemoDataInitializerTest {

    @Autowired
    private ITicketRepository ticketRepository;

    @Autowired
    private IEncuestaTicketRepository encuestaRepository;

    @Autowired
    private IHistorialEstadoRepository historialRepository;

    @Test
    @DisplayName("7.7 — El perfil demo carga 6 tickets sintéticos en distintos estados y 2 encuestas sin duplicar")
    void perfilDemo_CargaDatosDeDemostracionCompletos() {
        assertEquals(6L, ticketRepository.count());
        assertEquals(2L, encuestaRepository.count());
        assertTrue(historialRepository.count() >= 20L);
    }
}
