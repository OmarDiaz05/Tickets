package fes.proyecto.tickets.ptickets.config;

import java.time.LocalDateTime;
import java.time.Year;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.ComentarioTicket;
import fes.proyecto.tickets.ptickets.entities.EncuestaTicket;
import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.HistorialEstado;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.entities.Ticket;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IComentarioTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IEncuestaTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IHistorialEstadoRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.ITicketRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/**
 * Cargador opcional de datos sintéticos para demostración académica (Punto 7.7).
 * Solo se ejecuta al activar el perfil 'demo' (--spring.profiles.active=demo)
 * y únicamente si aún no existen tickets registrados. No contiene datos personales reales.
 */
@Component
@Profile("demo")
public class DemoDataInitializer {

    private static final Logger log = LoggerFactory.getLogger(DemoDataInitializer.class);

    private final IUsuarioRepository usuarioRepository;
    private final ICategoriaFallaRepository categoriaRepository;
    private final IPrioridadRepository prioridadRepository;
    private final IEstadoTicketRepository estadoRepository;
    private final ITicketRepository ticketRepository;
    private final IHistorialEstadoRepository historialRepository;
    private final IComentarioTicketRepository comentarioRepository;
    private final IEncuestaTicketRepository encuestaRepository;
    private final PasswordEncoder passwordEncoder;
    // Contraseñas en texto plano tomadas del entorno (.env); nunca se escriben en el log
    private final String passwordSeedCliente;
    private final String passwordSeedAdmin;
    private final String passwordDemoCliente;
    private final String passwordDemoAdmin;

    public DemoDataInitializer(
            IUsuarioRepository usuarioRepository,
            ICategoriaFallaRepository categoriaRepository,
            IPrioridadRepository prioridadRepository,
            IEstadoTicketRepository estadoRepository,
            ITicketRepository ticketRepository,
            IHistorialEstadoRepository historialRepository,
            IComentarioTicketRepository comentarioRepository,
            IEncuestaTicketRepository encuestaRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.seed.cliente-password:}") String passwordSeedCliente,
            @Value("${app.seed.admin-password:}") String passwordSeedAdmin,
            @Value("${app.demo.cliente-password:}") String passwordDemoCliente,
            @Value("${app.demo.admin-password:}") String passwordDemoAdmin) {
        this.usuarioRepository = usuarioRepository;
        this.categoriaRepository = categoriaRepository;
        this.prioridadRepository = prioridadRepository;
        this.estadoRepository = estadoRepository;
        this.ticketRepository = ticketRepository;
        this.historialRepository = historialRepository;
        this.comentarioRepository = comentarioRepository;
        this.encuestaRepository = encuestaRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordSeedCliente = passwordSeedCliente;
        this.passwordSeedAdmin = passwordSeedAdmin;
        this.passwordDemoCliente = passwordDemoCliente;
        this.passwordDemoAdmin = passwordDemoAdmin;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void cargarDatosDemo() {
        if (ticketRepository.count() > 0) {
            log.info("DemoDataInitializer: ya existen tickets en la base; no se duplican datos de demostración.");
            return;
        }

        Usuario cliente1 = obtenerOCrearUsuario(
                "Cliente Fijo de Prueba", "cliente.fijo@aragon.unam.mx",
                passwordSeedCliente, "APP_SEED_CLIENTE_PASSWORD",
                "CLIENTE", null, "5512345678", "guid-cliente-fijo-001");
        Usuario cliente2 = obtenerOCrearUsuario(
                "Usuario Demo Laboratorios", "cliente.demo@aragon.unam.mx",
                passwordDemoCliente, "APP_DEMO_CLIENTE_PASSWORD",
                "CLIENTE", null, "5511002200", "guid-cliente-demo-002");
        Usuario admin1 = obtenerOCrearUsuario(
                "Administrador Fijo de Prueba", "admin.fijo@aragon.unam.mx",
                passwordSeedAdmin, "APP_SEED_ADMIN_PASSWORD",
                "ADMIN", "100000000", "5587654321", "guid-admin-fijo-001");
        Usuario admin2 = obtenerOCrearUsuario(
                "Soporte Redes Demo", "admin.demo@aragon.unam.mx",
                passwordDemoAdmin, "APP_DEMO_ADMIN_PASSWORD",
                "ADMIN", "100000008", "5588009900", "guid-admin-demo-002");

        // Los tickets de demostración necesitan a los 4 usuarios
        if (cliente1 == null || cliente2 == null || admin1 == null || admin2 == null) {
            log.warn("DemoDataInitializer: no se cargan los tickets de demostración porque falta al menos un usuario de demo.");
            return;
        }

        EstadoTicket abierto = estadoRepository.findByNombreIgnoreCase("Abierto").orElseThrow();
        EstadoTicket registrado = estadoRepository.findByNombreIgnoreCase("Registrado").orElseThrow();
        EstadoTicket enProceso = estadoRepository.findByNombreIgnoreCase("En proceso").orElseThrow();
        EstadoTicket enPausa = estadoRepository.findByNombreIgnoreCase("En pausa").orElseThrow();
        EstadoTicket resuelto = estadoRepository.findByNombreIgnoreCase("Resuelto").orElseThrow();
        EstadoTicket cerrado = estadoRepository.findByNombreIgnoreCase("Cerrado").orElseThrow();

        CategoriaFalla catConectividad = categoriaRepository.findByNombreIgnoreCase("Conectividad").orElseThrow();
        CategoriaFalla catEnrutamiento = categoriaRepository.findByNombreIgnoreCase("Enrutamiento").orElseThrow();
        CategoriaFalla catWeb = categoriaRepository.findByNombreIgnoreCase("Servicio web").orElseThrow();
        CategoriaFalla catDns = categoriaRepository.findByNombreIgnoreCase("DNS").orElseThrow();
        CategoriaFalla catWifi = categoriaRepository.findByNombreIgnoreCase("Red inalámbrica").orElseThrow();

        Prioridad baja = prioridadRepository.findByNombreIgnoreCase("Baja").orElseThrow();
        Prioridad media = prioridadRepository.findByNombreIgnoreCase("Media").orElseThrow();
        Prioridad alta = prioridadRepository.findByNombreIgnoreCase("Alta").orElseThrow();
        Prioridad critica = prioridadRepository.findByNombreIgnoreCase("Crítica").orElseThrow();

        int anio = Year.now().getValue();
        LocalDateTime ahora = LocalDateTime.now();

        // 1. Caso de aceptación FESA-<anio>-001 (Cerrado con encuesta 5 estrellas)
        Ticket t1 = crearTicketBase("FESA-" + anio + "-001", "guid-demo-001", cliente1, admin1,
                catEnrutamiento, alta, cerrado,
                "Pérdida total de conectividad hacia el segmento 192.168.1.0/24 por ausencia de ruta estática en el router de distribución.",
                ahora.minusHours(8), "Laboratorio de Redes - Edificio A2",
                "Conectividad entre subredes / VLANs", "Cableado Ethernet UTP Cat 6", ahora.minusHours(7));
        t1.setFechaCierre(ahora.minusHours(5));
        t1.setCausaRaiz("Ruta estática hacia 192.168.1.0/24 perdida tras reinicio sin respaldo en NVRAM.");
        t1.setAccionesCorrectivas("Configuración de ip route 192.168.1.0 255.255.255.0 10.0.0.2 y guardado persistente en NVRAM.");
        t1.setPruebasPosteriores("Ping y traceroute exitosos hacia 192.168.1.0/24 con 0% de pérdida de paquetes.");
        t1.setLeccionesAprendidas("Respaldar automáticamente la configuración de los routers después de cada ventana de cambio.");
        t1.setDuracionInterrupcionMinutos(120L);
        t1.setDuracionAtencionMinutos(90L);
        t1.setEncuestaHabilitada(true);
        t1 = ticketRepository.save(t1);

        historialRepository.saveAll(List.of(
                crearHistorial(t1, null, abierto, ahora.minusHours(7), cliente1, "Registro inicial del ticket"),
                crearHistorial(t1, abierto, registrado, ahora.minusHours(6).minusMinutes(45), admin1, "Despacho y validación de falla en segmento 192.168.1.0"),
                crearHistorial(t1, registrado, enProceso, ahora.minusHours(6).minusMinutes(30), admin1, "Diagnóstico en tabla de enrutamiento"),
                crearHistorial(t1, enProceso, enPausa, ahora.minusHours(6), admin1, "Espera de ventana breve para aplicar ruta estática"),
                crearHistorial(t1, enPausa, enProceso, ahora.minusHours(5).minusMinutes(45), admin1, "Reanudación y aplicación de comando ip route"),
                crearHistorial(t1, enProceso, resuelto, ahora.minusHours(5).minusMinutes(15), admin1, "Ruta estática restaurada y validada"),
                crearHistorial(t1, resuelto, cerrado, ahora.minusHours(5), cliente1, "Solución aceptada por el cliente titular")
        ));
        comentarioRepository.save(new ComentarioTicket(null, t1, admin1,
                "Se ejecutó show ip route y se confirmó que faltaba la ruta estática hacia 192.168.1.0/24.", ahora.minusHours(6).minusMinutes(15)));
        comentarioRepository.save(new ComentarioTicket(null, t1, cliente1,
                "Confirmamos conectividad estable desde todas las estaciones del Laboratorio de Redes.", ahora.minusHours(5).minusMinutes(5)));
        encuestaRepository.save(new EncuestaTicket(0, t1, 5, "Respuesta rápida y explicación técnica clara.", ahora.minusHours(4).minusMinutes(50)));

        // 2. Ticket Cerrado de DNS con encuesta 4 estrellas (segundo administrador)
        Ticket t2 = crearTicketBase("FESA-" + anio + "-002", "guid-demo-002", cliente2, admin2,
                catDns, media, cerrado,
                "Resolución lenta e intermitente de nombres de dominio internos desde las terminales de consulta.",
                ahora.minusDays(1), "Biblioteca / Sala de Consulta",
                "Resolución de nombres (DNS) / Asignación IP (DHCP)", "Cableado Ethernet UTP Cat 5e", ahora.minusHours(20));
        t2.setFechaCierre(ahora.minusHours(16));
        t2.setCausaRaiz("Caché saturada en el servidor DNS secundario.");
        t2.setAccionesCorrectivas("Limpieza de caché DNS y ajuste de reenviadores institucionales.");
        t2.setPruebasPosteriores("Consultas nslookup respondiendo en menos de 15 ms.");
        t2.setLeccionesAprendidas("Programar monitoreo de latencia DNS por edificio.");
        t2.setDuracionInterrupcionMinutos(240L);
        t2.setDuracionAtencionMinutos(150L);
        t2.setEncuestaHabilitada(true);
        t2 = ticketRepository.save(t2);
        historialRepository.saveAll(List.of(
                crearHistorial(t2, null, abierto, ahora.minusHours(20), cliente2, "Registro inicial del ticket"),
                crearHistorial(t2, abierto, registrado, ahora.minusHours(19), admin2, "Recepción del reporte"),
                crearHistorial(t2, registrado, enProceso, ahora.minusHours(18), admin2, "Revisión de servidor DNS"),
                crearHistorial(t2, enProceso, resuelto, ahora.minusHours(17), admin2, "Servicio DNS estabilizado"),
                crearHistorial(t2, resuelto, cerrado, ahora.minusHours(16), cliente2, "Confirmación de usuario")
        ));
        encuestaRepository.save(new EncuestaTicket(0, t2, 4, "Buen seguimiento durante la atención.", ahora.minusHours(15)));

        // 3. Ticket Resuelto (listo para demostrar Aceptar / Rechazar solución)
        Ticket t3 = crearTicketBase("FESA-" + anio + "-003", "guid-demo-003", cliente1, admin2,
                catWifi, alta, resuelto,
                "Desconexiones constantes de la red Wi-Fi institucional en la planta alta del Edificio A3.",
                ahora.minusHours(5), "Aulas Edificio A3",
                "Acceso a red inalámbrica institucional (Wi-Fi)", "Red Inalámbrica Wi-Fi (2.4 GHz / 5 GHz)", ahora.minusHours(4));
        t3.setCausaRaiz("Interferencia co-canal en puntos de acceso del pasillo norte.");
        t3.setAccionesCorrectivas("Reasignación de canales no solapados en banda 5 GHz y reinicio del AP-A3-02.");
        t3.setPruebasPosteriores("Prueba de roaming y estabilidad de 20 minutos sin desconexiones.");
        t3.setDuracionInterrupcionMinutos(180L);
        t3.setDuracionAtencionMinutos(110L);
        t3 = ticketRepository.save(t3);
        historialRepository.saveAll(List.of(
                crearHistorial(t3, null, abierto, ahora.minusHours(4), cliente1, "Registro inicial del ticket"),
                crearHistorial(t3, abierto, registrado, ahora.minusHours(3).minusMinutes(40), admin2, "Asignación de revisión Wi-Fi"),
                crearHistorial(t3, registrado, enProceso, ahora.minusHours(3), admin2, "Escaneo de espectro inalámbrico"),
                crearHistorial(t3, enProceso, resuelto, ahora.minusHours(1), admin2, "Reconfiguración de canales finalizada")
        ));

        // 4. Ticket En pausa (con motivo documentado)
        Ticket t4 = crearTicketBase("FESA-" + anio + "-004", "guid-demo-004", cliente2, admin1,
                catConectividad, critica, enPausa,
                "Caída del enlace troncal de fibra entre el rack principal y el Centro de Cómputo.",
                ahora.minusHours(3), "Centro de Cómputo",
                "Acceso a servidores internos y bases de datos", "Fibra Óptica Multimodo", ahora.minusHours(2).minusMinutes(30));
        t4 = ticketRepository.save(t4);
        historialRepository.saveAll(List.of(
                crearHistorial(t4, null, abierto, ahora.minusHours(2).minusMinutes(30), cliente2, "Registro inicial del ticket"),
                crearHistorial(t4, abierto, registrado, ahora.minusHours(2).minusMinutes(15), admin1, "Atención prioritaria crítica"),
                crearHistorial(t4, registrado, enProceso, ahora.minusHours(2), admin1, "Verificación de transceiver SFP"),
                crearHistorial(t4, enProceso, enPausa, ahora.minusHours(1).minusMinutes(15), admin1, "En espera de módulo SFP de reemplazo de almacén")
        ));

        // 5. Ticket En proceso
        Ticket t5 = crearTicketBase("FESA-" + anio + "-005", "guid-demo-005", cliente1, admin1,
                catWeb, media, enProceso,
                "Tiempo de espera agotado al consultar el portal académico interno desde el Laboratorio L4.",
                ahora.minusHours(2), "Laboratorio L4 - Edificio A1",
                "Navegación web e intranet académica", "Cableado Ethernet UTP Cat 6", ahora.minusHours(1).minusMinutes(30));
        t5 = ticketRepository.save(t5);
        historialRepository.saveAll(List.of(
                crearHistorial(t5, null, abierto, ahora.minusHours(1).minusMinutes(30), cliente1, "Registro inicial del ticket"),
                crearHistorial(t5, abierto, registrado, ahora.minusHours(1).minusMinutes(10), admin1, "Ticket aceptado"),
                crearHistorial(t5, registrado, enProceso, ahora.minusMinutes(50), admin1, "Inspección de proxy y firewall")
        ));
        comentarioRepository.save(new ComentarioTicket(null, t5, admin1,
                "Estamos revisando las reglas de salida HTTP/HTTPS para la VLAN del Laboratorio L4.", ahora.minusMinutes(30)));

        // 6. Ticket Abierto (recién registrado)
        Ticket t6 = crearTicketBase("FESA-" + anio + "-006", "guid-demo-006", cliente2, admin2,
                catConectividad, baja, abierto,
                "Un puerto de red en la mesa 6 del Laboratorio L1 no negocia enlace Ethernet.",
                ahora.minusMinutes(40), "Laboratorio L1 - Edificio A1",
                "Navegación web e intranet académica", "Cableado Ethernet UTP Cat 6", ahora.minusMinutes(25));
        t6 = ticketRepository.save(t6);
        historialRepository.save(crearHistorial(t6, null, abierto, ahora.minusMinutes(25), cliente2, "Registro inicial del ticket"));

        log.info("DemoDataInitializer: se cargaron 6 tickets sintéticos de demostración y 2 encuestas.");
    }

    /**
     * Devuelve el usuario si ya existe; si no, lo crea con la contraseña tomada
     * del entorno. Si la variable no está definida, no lo crea y devuelve null.
     */
    private Usuario obtenerOCrearUsuario(
            String nombre, String email, String rawPass, String variableEntorno,
            String rol, String numEmp, String tel, String guid) {
        Optional<Usuario> existente = usuarioRepository.findByEmail(email);
        if (existente.isPresent()) {
            return existente.get();
        }
        if (rawPass == null || rawPass.isBlank()) {
            log.warn("DemoDataInitializer: no se creó el usuario {}: falta la variable {}.", email, variableEntorno);
            return null;
        }
        return existente.orElseGet(() -> {
            Usuario u = new Usuario();
            u.setNombre(nombre);
            u.setEmail(email);
            u.setTelefono(tel);
            u.setPassword(passwordEncoder.encode(rawPass));
            u.setRol(rol);
            u.setNumeroEmpleado(numEmp);
            u.setVerificado(true);
            u.setActivo(true);
            u.setFechaRegistro(LocalDateTime.now());
            u.setGuid(guid);
            return usuarioRepository.save(u);
        });
    }

    private Ticket crearTicketBase(
            String folio, String guid, Usuario cliente, Usuario admin,
            CategoriaFalla categoria, Prioridad prioridad, EstadoTicket estado,
            String descripcion, LocalDateTime desdeCuando, String area,
            String servicio, String medio, LocalDateTime fechaRegistro) {
        Ticket t = new Ticket();
        t.setFolio(folio);
        t.setGuid(guid);
        t.setUsuario(cliente);
        t.setAdministradorAsignado(admin);
        t.setCategoria(categoria);
        t.setPrioridad(prioridad);
        t.setEstado(estado);
        t.setDescripcion(descripcion);
        t.setDesdeCuando(desdeCuando);
        t.setAreaAfectada(area);
        t.setServicioImpactado(servicio);
        t.setMedioTransmision(medio);
        t.setFechaRegistro(fechaRegistro);
        t.setEncuestaHabilitada(false);
        t.setActivo(true);
        return t;
    }

    private HistorialEstado crearHistorial(
            Ticket ticket, EstadoTicket anterior, EstadoTicket nuevo,
            LocalDateTime fechaHora, Usuario usuario, String motivo) {
        HistorialEstado h = new HistorialEstado();
        h.setTicket(ticket);
        h.setEstadoAnterior(anterior);
        h.setEstadoNuevo(nuevo);
        h.setFechaHora(fechaHora);
        h.setUsuario(usuario);
        h.setMotivo(motivo);
        return h;
    }
}
