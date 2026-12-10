package fes.proyecto.tickets.ptickets.config;

import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import fes.proyecto.tickets.ptickets.entities.NumeroEmpleado;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.repositories.INumeroEmpleadoRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/**
 * Apartado 4.6 — Carga de datos de prueba al arrancar la aplicación:
 * - Lista de números de empleado autorizados para el registro de administradores (de un solo uso).
 * - Usuarios de prueba fijos y verificados: cliente.fijo y admin.fijo, y además cliente2.fijo y
 *   admin2.fijo (para probar permisos entre usuarios del mismo rol, por ejemplo con Postman).
 * - Solo con el perfil "pruebas": 50 clientes verificados para pruebas de rendimiento con K6
 *   (carga01..carga50@aragon.unam.mx, contraseña APP_SEED_CARGA_PASSWORD).
 * - Restringido a entornos que no sean de producción (!prod).
 * Los catálogos (roles, estados, prioridades y categorías) los carga Flyway con V2__catalogos.sql.
 */
@Component
@Profile("!prod")
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private final INumeroEmpleadoRepository numeroEmpleadoRepository;
    private final IUsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    // Contraseñas en texto plano tomadas del entorno (.env); nunca se escriben en el log
    private final String passwordCliente;
    private final String passwordAdmin;
    private final String passwordCliente2;
    private final String passwordAdmin2;
    // Usuarios de carga para K6: solo se crean con el perfil "pruebas"
    private final boolean perfilPruebas;
    private final String passwordCarga;

    public static final int USUARIOS_CARGA = 50;

    @Autowired
    public DataInitializer(
            INumeroEmpleadoRepository numeroEmpleadoRepository,
            IUsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.seed.cliente-password:}") String passwordCliente,
            @Value("${app.seed.admin-password:}") String passwordAdmin,
            @Value("${app.seed.cliente2-password:}") String passwordCliente2,
            @Value("${app.seed.admin2-password:}") String passwordAdmin2,
            Environment environment,
            @Value("${app.seed.carga-password:}") String passwordCarga) {
        this.numeroEmpleadoRepository = numeroEmpleadoRepository;
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.passwordCliente = passwordCliente;
        this.passwordAdmin = passwordAdmin;
        this.passwordCliente2 = passwordCliente2;
        this.passwordAdmin2 = passwordAdmin2;
        this.perfilPruebas = environment != null && environment.acceptsProfiles(Profiles.of("pruebas"));
        this.passwordCarga = passwordCarga;
    }

    // Constructor de compatibilidad: cuatro usuarios fijos, sin usuarios de carga
    public DataInitializer(
            INumeroEmpleadoRepository numeroEmpleadoRepository,
            IUsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            String passwordCliente,
            String passwordAdmin,
            String passwordCliente2,
            String passwordAdmin2) {
        this(numeroEmpleadoRepository, usuarioRepository, passwordEncoder, passwordCliente, passwordAdmin,
                passwordCliente2, passwordAdmin2, null, null);
    }

    // Constructor de compatibilidad: solo los dos usuarios fijos originales
    public DataInitializer(
            INumeroEmpleadoRepository numeroEmpleadoRepository,
            IUsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            String passwordCliente,
            String passwordAdmin) {
        this(numeroEmpleadoRepository, usuarioRepository, passwordEncoder, passwordCliente, passwordAdmin, null, null, null, null);
    }

    @Override
    public void run(String... args) {
        try {
            cargarNumerosEmpleadoPrueba();
            cargarUsuariosPruebaFijos();
            cargarUsuariosDeCarga();
        } catch (Exception ex) {
            log.warn("No fue posible inicializar los datos de prueba en la base de datos: {}", ex.getMessage());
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
        crearUsuarioFijo("cliente.fijo@aragon.unam.mx", "Cliente Fijo de Prueba", "CLIENTE", null,
                "5512345678", "guid-cliente-fijo-001", passwordCliente, "APP_SEED_CLIENTE_PASSWORD");
        crearUsuarioFijo("admin.fijo@aragon.unam.mx", "Administrador Fijo de Prueba", "ADMIN", "100000000",
                "5587654321", "guid-admin-fijo-001", passwordAdmin, "APP_SEED_ADMIN_PASSWORD");
        // Segundo cliente y segundo administrador, opcionales (sin su variable no se crean)
        crearUsuarioFijo("cliente2.fijo@aragon.unam.mx", "Cliente Fijo de Prueba Dos", "CLIENTE", null,
                "5512345679", "guid-cliente-fijo-002", passwordCliente2, "APP_SEED_CLIENTE2_PASSWORD");
        crearUsuarioFijo("admin2.fijo@aragon.unam.mx", "Administrador Fijo de Prueba Dos", "ADMIN", "100000010",
                "5587654322", "guid-admin-fijo-002", passwordAdmin2, "APP_SEED_ADMIN2_PASSWORD");
    }

    /** 50 clientes verificados para K6, solo con el perfil "pruebas" (nunca en otros perfiles). */
    private void cargarUsuariosDeCarga() {
        if (!perfilPruebas) {
            return;
        }
        if (estaVacia(passwordCarga)) {
            log.warn("No se crearon los usuarios de carga: falta la variable APP_SEED_CARGA_PASSWORD.");
            return;
        }
        String hash = null; // un solo hash BCrypt para los 50 (misma contraseña), así el arranque no se alarga
        int creados = 0;
        for (int i = 1; i <= USUARIOS_CARGA; i++) {
            String email = String.format("carga%02d@aragon.unam.mx", i);
            if (usuarioRepository.existsByEmail(email)) {
                continue;
            }
            if (hash == null) {
                hash = passwordEncoder.encode(passwordCarga);
            }
            Usuario usuario = new Usuario();
            usuario.setNombre(String.format("Cliente de Carga %02d", i));
            usuario.setEmail(email);
            usuario.setPassword(hash);
            usuario.setRol("CLIENTE");
            usuario.setVerificado(true);
            usuario.setActivo(true);
            usuario.setFechaRegistro(LocalDateTime.now());
            usuario.setGuid(String.format("guid-carga-%02d", i));
            usuarioRepository.save(usuario);
            creados++;
        }
        if (creados > 0) {
            log.info("Usuarios de carga para K6 creados: {} (carga01..carga{}@aragon.unam.mx).", creados, USUARIOS_CARGA);
        }
    }

    /** Crea el usuario fijo (verificado y activo) si no existe y su contraseña está definida en el entorno. */
    private void crearUsuarioFijo(String email, String nombre, String rol, String numeroEmpleado,
                                  String telefono, String guid, String password, String variableEntorno) {
        if (usuarioRepository.existsByEmail(email)) {
            return;
        }
        if (estaVacia(password)) {
            log.warn("No se creó el usuario de prueba {}: falta la variable {}.", email, variableEntorno);
            return;
        }
        Usuario usuario = new Usuario();
        usuario.setNombre(nombre);
        usuario.setEmail(email);
        usuario.setTelefono(telefono);
        usuario.setPassword(passwordEncoder.encode(password));
        usuario.setRol(rol);
        usuario.setNumeroEmpleado(numeroEmpleado);
        usuario.setVerificado(true);
        usuario.setActivo(true);
        usuario.setFechaRegistro(LocalDateTime.now());
        usuario.setGuid(guid);
        usuarioRepository.save(usuario);
        log.info("Usuario fijo de prueba creado: {} ({})", email, rol);
    }

    private static boolean estaVacia(String valor) {
        return valor == null || valor.isBlank();
    }
}
