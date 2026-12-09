package fes.proyecto.tickets.ptickets.config;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import fes.proyecto.tickets.ptickets.entities.CategoriaFalla;
import fes.proyecto.tickets.ptickets.entities.EstadoTicket;
import fes.proyecto.tickets.ptickets.entities.NumeroEmpleado;
import fes.proyecto.tickets.ptickets.entities.Prioridad;
import fes.proyecto.tickets.ptickets.entities.Rol;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.ICategoriaFallaRepository;
import fes.proyecto.tickets.ptickets.repositories.IEstadoTicketRepository;
import fes.proyecto.tickets.ptickets.repositories.INumeroEmpleadoRepository;
import fes.proyecto.tickets.ptickets.repositories.IPrioridadRepository;
import fes.proyecto.tickets.ptickets.repositories.IRolRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/**
 * Apartado 4.6 — Carga de datos de prueba al arrancar la aplicación:
 * - Lista de números de empleado autorizados para el registro de administradores (de un solo uso).
 * - Usuarios de prueba fijos (cliente y administrador) para reproducibilidad de reportes y pruebas.
 * - Restringido a entornos que no sean de producción (!prod).
 */
@Component
@Profile("!prod")
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private final IRolRepository rolRepository;
    private final IEstadoTicketRepository estadoTicketRepository;
    private final IPrioridadRepository prioridadRepository;
    private final ICategoriaFallaRepository categoriaFallaRepository;
    private final INumeroEmpleadoRepository numeroEmpleadoRepository;
    private final IUsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    // Contraseñas en texto plano tomadas del entorno (.env); nunca se escriben en el log
    private final String passwordCliente;
    private final String passwordAdmin;

    public DataInitializer(
            IRolRepository rolRepository,
            IEstadoTicketRepository estadoTicketRepository,
            IPrioridadRepository prioridadRepository,
            ICategoriaFallaRepository categoriaFallaRepository,
            INumeroEmpleadoRepository numeroEmpleadoRepository,
            IUsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.seed.cliente-password:}") String passwordCliente,
            @Value("${app.seed.admin-password:}") String passwordAdmin) {
        this.rolRepository = rolRepository;
        this.estadoTicketRepository = estadoTicketRepository;
        this.prioridadRepository = prioridadRepository;
        this.categoriaFallaRepository = categoriaFallaRepository;
        this.numeroEmpleadoRepository = numeroEmpleadoRepository;
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordCliente = passwordCliente;
        this.passwordAdmin = passwordAdmin;
    }

    @Override
    public void run(String... args) {
        try {
            cargarCatalogosIniciales();
            cargarNumerosEmpleadoPrueba();
            cargarUsuariosPruebaFijos();
        } catch (Exception ex) {
            log.warn("No fue posible inicializar los datos de prueba en la base de datos: {}", ex.getMessage());
        }
    }
    private void cargarCatalogosIniciales() { 
        if (rolRepository.count() == 0) {
            rolRepository.saveAll(List.of(
                    new Rol(0, "Cliente"),
                    new Rol(0, "Administrador")
            ));
            log.info("Catálogo 'roles' inicializado.");
        }

        if (estadoTicketRepository.count() == 0) {
            estadoTicketRepository.saveAll(List.of(
                    new EstadoTicket(0, "Abierto", 1),
                    new EstadoTicket(0, "Registrado", 2),
                    new EstadoTicket(0, "En proceso", 3),
                    new EstadoTicket(0, "En pausa", 4),
                    new EstadoTicket(0, "Resuelto", 5),
                    new EstadoTicket(0, "Cerrado", 6)
            ));
            log.info("Catálogo 'estados_ticket' inicializado.");
        }

        if (prioridadRepository.count() == 0) {
            prioridadRepository.saveAll(List.of(
                    new Prioridad(0, "Baja", 1),
                    new Prioridad(0, "Media", 2),
                    new Prioridad(0, "Alta", 3),
                    new Prioridad(0, "Crítica", 4)
            ));
            log.info("Catálogo 'prioridades' inicializado.");
        }

        if (categoriaFallaRepository.count() == 0) {
            categoriaFallaRepository.saveAll(List.of(
                    new CategoriaFalla(0, "Conectividad"),
                    new CategoriaFalla(0, "Enrutamiento"),
                    new CategoriaFalla(0, "Servicio web"),
                    new CategoriaFalla(0, "DNS"),
                    new CategoriaFalla(0, "Red inalámbrica")
            ));
            log.info("Catálogo 'categorias_falla' inicializado.");
        }
    }
    

    private void cargarNumerosEmpleadoPrueba() {
        if (numeroEmpleadoRepository.count() == 0) {
            log.info("Inicializando números de empleado autorizados para pruebas (Apartado 4.6)...");

            List<NumeroEmpleado> lista = List.of(
                crearNumero("100000001", "Ing. Carlos Ruiz", false, true),
                crearNumero("100000002", "Ing. Laura Mendoza", false, true),
                crearNumero("100000003", "Ing. Fernando Álvarez", false, true),
                crearNumero("100000004", "Técnico Soporte Redes", false, true),
                crearNumero("100000005", "Coordinador Infraestructura", false, true),
                // Registro para validar rechazo por número ya utilizado (409 Conflict)
                crearNumero("100000006", "Empleado Ya Registrado Previamente", true, true),
                // Registro para validar rechazo por número no autorizado o inactivo (403 Forbidden)
                crearNumero("100000007", "Empleado Inactivo o Dado de Baja", false, false)
            );

            numeroEmpleadoRepository.saveAll(lista);
            log.info("Se cargaron {} números de empleado de prueba con éxito.", lista.size());
        }
    }

    private NumeroEmpleado crearNumero(String numero, String nombreRef, boolean usado, boolean activo) {
        NumeroEmpleado n = new NumeroEmpleado();
        n.setNumeroEmpleado(numero);
        n.setNombreReferencia(nombreRef);
        n.setUsado(usado);
        n.setActivo(activo);
        n.setFechaRegistro(LocalDateTime.now());
        return n;
    }

    private void cargarUsuariosPruebaFijos() {
        // Usuario CLIENTE fijo de prueba (Fase 4, página 5 del plan de trabajo)
        String emailCliente = "cliente.fijo@aragon.unam.mx";
        if (!usuarioRepository.existsByEmail(emailCliente)) {
            if (estaVacia(passwordCliente)) {
                log.warn("No se creó el usuario cliente de prueba {}: falta la variable APP_SEED_CLIENTE_PASSWORD.", emailCliente);
            } else {
                Usuario cliente = new Usuario();
                cliente.setNombre("Cliente Fijo de Prueba");
                cliente.setEmail(emailCliente);
                cliente.setTelefono("5512345678");
                cliente.setPassword(passwordEncoder.encode(passwordCliente));
                cliente.setRol("CLIENTE");
                cliente.setNumeroEmpleado(null);
                cliente.setVerificado(true);
                cliente.setActivo(true);
                cliente.setFechaRegistro(LocalDateTime.now());
                cliente.setGuid("guid-cliente-fijo-001");
                usuarioRepository.save(cliente);
                log.info("Usuario cliente fijo de prueba creado: {}", emailCliente);
            }
        }

        // Usuario ADMIN fijo de prueba (Fase 4, página 5 del plan de trabajo)
        String emailAdmin = "admin.fijo@aragon.unam.mx";
        if (!usuarioRepository.existsByEmail(emailAdmin)) {
            if (estaVacia(passwordAdmin)) {
                log.warn("No se creó el usuario administrador de prueba {}: falta la variable APP_SEED_ADMIN_PASSWORD.", emailAdmin);
            } else {
                Usuario admin = new Usuario();
                admin.setNombre("Administrador Fijo de Prueba");
                admin.setEmail(emailAdmin);
                admin.setTelefono("5587654321");
                admin.setPassword(passwordEncoder.encode(passwordAdmin));
                admin.setRol("ADMIN");
                admin.setNumeroEmpleado("100000000");
                admin.setVerificado(true);
                admin.setActivo(true);
                admin.setFechaRegistro(LocalDateTime.now());
                admin.setGuid("guid-admin-fijo-001");
                usuarioRepository.save(admin);
                log.info("Usuario administrador fijo de prueba creado: {}", emailAdmin);
            }
        }
    }

    private static boolean estaVacia(String valor) {
        return valor == null || valor.isBlank();
    }
}
