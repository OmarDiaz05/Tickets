package fes.proyecto.tickets.ptickets.businessLayer;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.core.services.EmailService;
import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.entities.CodigoVerificacion;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.RecursoNoEncontradoException;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.repositories.ICodigoVerificacionRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

@Service
public class VerificacionCorreoBusinessLayer {

    public static final int MINUTOS_VIGENCIA = 10;
    public static final int MAX_INTENTOS = 5;
    public static final int SEGUNDOS_ESPERA_REENVIO = 60;
    public static final int MINUTOS_BLOQUEO_INTENTOS = 5;

    /** Perfil para pruebas automatizadas (Postman/Newman contra Docker); nunca se activa en producción. */
    public static final String PERFIL_PRUEBAS = "pruebas";

    private static final Logger log = LoggerFactory.getLogger(VerificacionCorreoBusinessLayer.class);

    private final SecureRandom secureRandom = new SecureRandom();
    private final ICodigoVerificacionRepository codigoRepository;
    private final IUsuarioRepository usuarioRepository;
    private final EmailService emailService;
    // Código fijo solo con el perfil "pruebas"; en cualquier otro caso es null y el código es aleatorio
    private final String codigoFijoPruebas;

    @Autowired
    public VerificacionCorreoBusinessLayer(
            ICodigoVerificacionRepository codigoRepository,
            IUsuarioRepository usuarioRepository,
            EmailService emailService,
            Environment environment,
            @Value("${app.pruebas.codigo-verificacion:}") String codigoPruebas) {
        this.codigoRepository = codigoRepository;
        this.usuarioRepository = usuarioRepository;
        this.emailService = emailService;
        this.codigoFijoPruebas = resolverCodigoFijo(environment, codigoPruebas);
    }

    // Constructor de compatibilidad para pruebas unitarias: siempre código aleatorio
    public VerificacionCorreoBusinessLayer(
            ICodigoVerificacionRepository codigoRepository,
            IUsuarioRepository usuarioRepository,
            EmailService emailService) {
        this.codigoRepository = codigoRepository;
        this.usuarioRepository = usuarioRepository;
        this.emailService = emailService;
        this.codigoFijoPruebas = null;
    }

    /**
     * APP_CODIGO_VERIFICACION_PRUEBAS solo se usa si el perfil "pruebas" está activo y el valor tiene
     * 6 dígitos. Fuera de ese perfil se ignora aunque la variable exista.
     */
    private static String resolverCodigoFijo(Environment environment, String codigoPruebas) {
        if (environment == null || !environment.acceptsProfiles(Profiles.of(PERFIL_PRUEBAS))) {
            return null;
        }
        if (codigoPruebas == null || !codigoPruebas.trim().matches("\\d{6}")) {
            log.warn("Perfil 'pruebas' activo sin APP_CODIGO_VERIFICACION_PRUEBAS válido (6 dígitos): el código será aleatorio.");
            return null;
        }
        log.warn("Perfil 'pruebas' activo: los códigos de verificación de correo usan el valor fijo de APP_CODIGO_VERIFICACION_PRUEBAS.");
        return codigoPruebas.trim();
    }

    /** true si los códigos de verificación usan el valor fijo del perfil "pruebas". */
    public boolean usaCodigoFijo() {
        return codigoFijoPruebas != null;
    }

    @Transactional
    public void generarYEnviarCodigo(Usuario usuario) {
        List<CodigoVerificacion> activos = codigoRepository.findByUsuarioIdAndUsadoFalse(usuario.getId());
        for (CodigoVerificacion anterior : activos) {
            anterior.setUsado(true);
        }
        if (!activos.isEmpty()) {
            codigoRepository.saveAll(activos);
        }

        String codigo = codigoFijoPruebas != null
                ? codigoFijoPruebas
                : String.format("%06d", secureRandom.nextInt(1_000_000));
        CodigoVerificacion nuevo = new CodigoVerificacion();
        nuevo.setUsuario(usuario);
        nuevo.setCodigo(codigo);
        nuevo.setVencimiento(LocalDateTime.now().plusMinutes(MINUTOS_VIGENCIA));
        nuevo.setIntentos(0);
        nuevo.setUsado(false);
        codigoRepository.save(nuevo);

        emailService.enviarCodigoVerificacion(usuario.getEmail(), usuario.getNombre(), codigo);
    }

    @Transactional(noRollbackFor = ReglaNegocioException.class)
    public IdDto verificarCodigo(String emailRaw, String codigoRaw) {
        if (emailRaw == null || emailRaw.isBlank()) {
            throw new SolicitudInvalidaException("El correo electrónico es obligatorio.");
        }
        if (codigoRaw == null || !codigoRaw.trim().matches("\\d{6}")) {
            throw new SolicitudInvalidaException("El código de verificación debe tener 6 dígitos.");
        }

        Usuario usuario = usuarioRepository.findByEmail(emailRaw.trim().toLowerCase())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un usuario registrado con ese correo."));

        if (usuario.isVerificado()) {
            return new IdDto(usuario.getId(), "El correo ya estaba verificado previamente.");
        }

        CodigoVerificacion registro = codigoRepository.findTopByUsuarioIdAndUsadoFalseOrderByIdDesc(usuario.getId())
                .orElseThrow(() -> new ReglaNegocioException(
                        "No tienes un código activo. Solicita el reenvío de un nuevo código."));

        LocalDateTime ahora = LocalDateTime.now();
        if (ahora.isAfter(registro.getVencimiento())) {
            registro.setUsado(true);
            codigoRepository.save(registro);
            throw new ReglaNegocioException("El código de verificación ha expirado. Solicita uno nuevo.");
        }

        if (!registro.getCodigo().equals(codigoRaw.trim())) {
            int nuevosIntentos = registro.getIntentos() + 1;
            registro.setIntentos(nuevosIntentos);
            if (nuevosIntentos >= MAX_INTENTOS) {
                registro.setUsado(true);
                codigoRepository.save(registro);
                throw new ReglaNegocioException(
                        "Superaste el límite de 5 intentos fallidos. Espera 5 minutos antes de solicitar un nuevo código.");
            }
            codigoRepository.save(registro);
            int restantes = MAX_INTENTOS - nuevosIntentos;
            throw new ReglaNegocioException("Código incorrecto. Te quedan " + restantes + " intentos.");
        }

        registro.setUsado(true);
        codigoRepository.save(registro);

        usuario.setVerificado(true);
        usuarioRepository.save(usuario);

        return new IdDto(usuario.getId(), "Correo verificado correctamente. Ya puedes iniciar sesión y crear tickets.");
    }

    @Transactional
    public IdDto reenviarCodigo(String emailRaw) {
        if (emailRaw == null || emailRaw.isBlank()) {
            throw new SolicitudInvalidaException("El correo electrónico es obligatorio.");
        }

        Usuario usuario = usuarioRepository.findByEmail(emailRaw.trim().toLowerCase())
                .orElseThrow(() -> new RecursoNoEncontradoException("No existe un usuario registrado con ese correo."));

        if (usuario.isVerificado()) {
            throw new ReglaNegocioException("Esta cuenta ya tiene su correo verificado.");
        }

        codigoRepository.findTopByUsuarioIdOrderByIdDesc(usuario.getId()).ifPresent(ultimo -> {
            LocalDateTime fechaEmision = ultimo.getVencimiento().minusMinutes(MINUTOS_VIGENCIA);
            LocalDateTime ahora = LocalDateTime.now();

            if (ultimo.getIntentos() >= MAX_INTENTOS) {
                long segundosDesdeEmision = Duration.between(fechaEmision, ahora).getSeconds();
                long bloqueoSegundos = MINUTOS_BLOQUEO_INTENTOS * 60L;
                if (segundosDesdeEmision < bloqueoSegundos) {
                    long faltan = bloqueoSegundos - segundosDesdeEmision;
                    throw new ReglaNegocioException(
                            "Cuenta bloqueada temporalmente por intentos fallidos. Intenta de nuevo en " + faltan + " segundos.");
                }
            }

            long segundosTranscurridos = Duration.between(fechaEmision, ahora).getSeconds();
            if (segundosTranscurridos < SEGUNDOS_ESPERA_REENVIO) {
                long faltan = SEGUNDOS_ESPERA_REENVIO - segundosTranscurridos;
                throw new ReglaNegocioException(
                        "Debes esperar " + faltan + " segundos antes de solicitar otro código.");
            }
        });

        generarYEnviarCodigo(usuario);
        return new IdDto(usuario.getId(), "Se ha enviado un nuevo código de verificación a " + usuario.getEmail());
    }
}