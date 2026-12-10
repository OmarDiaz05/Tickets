package fes.proyecto.tickets.ptickets.businessLayer;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import fes.proyecto.tickets.ptickets.dtos.TicketDtoIn;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/**
 * Varios clientes crean tickets al mismo tiempo: todos se registran y cada uno con un folio distinto.
 * Antes, dos creaciones simultáneas calculaban el mismo folio y fallaban (lo detectaron las pruebas
 * de carga y estrés con K6); ahora el consecutivo se reserva con bloqueo de fila (folios_consecutivos).
 * Sin @Transactional: cada creación usa su propia transacción.
 */
@SpringBootTest
class TicketFolioConcurrenciaIntegracionTest {

    private static final int CREACIONES_SIMULTANEAS = 20;

    @Autowired
    private TicketBusinessLayer ticketBusinessLayer;

    @Autowired
    private ITicketRepository ticketRepository;

    @Autowired
    private IUsuarioRepository usuarioRepository;

    @Autowired
    private ICategoriaFallaRepository categoriaRepository;

    @Autowired
    private IPrioridadRepository prioridadRepository;

    @Test
    void creacionesSimultaneas_TodasSeRegistranConFoliosDistintos() throws Exception {
        Usuario cliente = guardarCliente();
        int categoriaId = categoriaRepository.findByNombreIgnoreCase("Conectividad").orElseThrow().getId();
        int prioridadId = prioridadRepository.findByNombreIgnoreCase("Alta").orElseThrow().getId();

        CountDownLatch salida = new CountDownLatch(1);
        ExecutorService hilos = Executors.newFixedThreadPool(CREACIONES_SIMULTANEAS);
        List<Future<Integer>> resultados = new ArrayList<>();
        try {
            for (int i = 0; i < CREACIONES_SIMULTANEAS; i++) {
                int numero = i;
                Callable<Integer> crear = () -> {
                    salida.await(); // todos los hilos arrancan a la vez
                    TicketDtoIn dto = new TicketDtoIn(categoriaId, prioridadId,
                            "Falla simultánea " + numero, LocalDateTime.now().minusHours(1),
                            "Laboratorio L" + numero, "Internet", null, UUID.randomUUID().toString());
                    return ticketBusinessLayer.agregar(dto, cliente.getId()).idDto().getId();
                };
                resultados.add(hilos.submit(crear));
            }
            salida.countDown();

            List<Integer> ids = new ArrayList<>();
            for (Future<Integer> resultado : resultados) {
                ids.add(resultado.get(60, TimeUnit.SECONDS)); // lanza si alguna creación falló
            }

            Set<String> folios = ids.stream()
                    .map(id -> ticketRepository.findById(id).orElseThrow())
                    .map(Ticket::getFolio)
                    .collect(Collectors.toSet());
            assertThat(ids).hasSize(CREACIONES_SIMULTANEAS).doesNotHaveDuplicates();
            assertThat(folios).hasSize(CREACIONES_SIMULTANEAS);
        } finally {
            hilos.shutdownNow();
        }
    }

    private Usuario guardarCliente() {
        String sufijo = UUID.randomUUID().toString().substring(0, 8);
        Usuario u = new Usuario();
        u.setNombre("Cliente Concurrente");
        u.setEmail("concurrente." + sufijo + "@aragon.unam.mx");
        u.setPassword("hash-no-usado");
        u.setRol("CLIENTE");
        u.setVerificado(true);
        u.setActivo(true);
        u.setFechaRegistro(LocalDateTime.now());
        u.setGuid("guid-concurrente-" + sufijo);
        return usuarioRepository.save(u);
    }
}
