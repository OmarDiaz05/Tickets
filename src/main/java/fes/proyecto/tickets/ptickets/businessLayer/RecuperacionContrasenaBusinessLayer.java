package fes.proyecto.tickets.ptickets.businessLayer;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.lang.Nullable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import fes.proyecto.tickets.ptickets.core.services.EmailService;
import fes.proyecto.tickets.ptickets.dtos.IdDto;
import fes.proyecto.tickets.ptickets.entities.CodigoRecuperacion;
import fes.proyecto.tickets.ptickets.entities.Usuario;
import fes.proyecto.tickets.ptickets.exceptions.ReglaNegocioException;
import fes.proyecto.tickets.ptickets.exceptions.SolicitudInvalidaException;
import fes.proyecto.tickets.ptickets.repositories.ICodigoRecuperacionRepository;
import fes.proyecto.tickets.ptickets.repositories.IUsuarioRepository;

/**
 * Recuperación de contraseña con un código de 6 dígitos enviado al correo (clientes y administradores).
 * - Al solicitar el código la respuesta es siempre la misma, exista o no la cuenta, para no revelar
 *   qué correos están registrados.
 * - El código se guarda con hash BCrypt, vence en 10 minutos y admite 5 intentos.
 * - Entre solicitudes hay 60 segundos de espera y como máximo 5 códigos por hora por cuenta.
 * - Al cambiar la contraseña se avisa por correo al titular.
 */
@Service
public class RecuperacionContrasenaBusinessLayer {

    public static final int MINUTOS_VIGENCIA = 10;
    public static final int MAX_INTENTOS = 5;
    public static final int SEGUNDOS_ESPERA_REENVIO = 60;
    public static final int MAX_CODIGOS_POR_HORA = 5;
    public static final int LARGO_MINIMO_PASSWORD = 6;

    public static final String MENSAJE_SOLICITUD =
            "Si el correo está registrado, te enviamos un código de 6 dígitos para restablecer tu contraseña. "
                    + "Revisa tu bandeja de entrada y la carpeta de spam.";
    public static final String MENSAJE_CODIGO_INVALIDO =
            "El código es incorrecto o ya venció. Si hiciste varios intentos, solicita un código nuevo.";
    public static final String MENSAJE_EXITO =
            "Tu contraseña se actualizó correctamente. Ya puedes iniciar sesión con la nueva contraseña.";

    private static final Logger log = LoggerFactory.getLogger(RecuperacionContrasenaBusinessLayer.class);

    private final SecureRandom secureRandom = new SecureRandom();
    private final ICodigoRecuperacionRepository codigoRepository;
    private final IUsuarioRepository usuarioRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;

    public RecuperacionContrasenaBusinessLayer(
            ICodigoRecuperacionRepository codigoRepository,
            IUsuarioRepository usuarioRepository,
            PasswordEncoder passwordEncoder,
            @Nullable EmailService emailService) {
        this.codigoRepository = codigoRepository;
        this.usuarioRepository = usuarioRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
    }

    /**
     * Envía un código de recuperación si el correo pertenece a una cuenta activa.
     * Siempre devuelve el mismo mensaje, para no revelar si la cuenta existe.
     */
    @Transactional
    public IdDto solicitarCodigo(String emailRaw) {
        String email = normalizarEmail(emailRaw);
        Optional<Usuario> cuenta = usuarioRepository.findByEmail(email).filter(Usuario::isActivo);
        if (cuenta.isEmpty()) {
            log.info("Solicitud de recuperación para un correo sin cuenta activa; no se envía código.");
            return respuestaGenerica();
        }
        Usuario usuario = cuenta.get();
        LocalDateTime ahora = LocalDateTime.now();

        // Límites anti abuso: se aplican en silencio para no revelar que la cuenta existe
        Optional<CodigoRecuperacion> ultimo = codigoRepository.findTopByUsuarioIdOrderByIdDesc(usuario.getId());
        if (ultimo.isPresent()
                && Duration.between(ultimo.get().getFechaCreacion(), ahora).getSeconds() < SEGUNDOS_ESPERA_REENVIO) {
            log.info("Solicitud de recuperación del usuario {} dentro del tiempo de espera; no se envía otro código.", usuario.getId());
            return respuestaGenerica();
        }
        if (codigoRepository.countByUsuarioIdAndFechaCreacionAfter(usuario.getId(), ahora.minusHours(1)) >= MAX_CODIGOS_POR_HORA) {
            log.warn("El usuario {} alcanzó el máximo de {} códigos de recuperación por hora.", usuario.getId(), MAX_CODIGOS_POR_HORA);
            return respuestaGenerica();
        }

        invalidarCodigosVigentes(usuario.getId());

        String codigo = String.format("%06d", secureRandom.nextInt(1_000_000));
        CodigoRecuperacion nuevo = new CodigoRecuperacion();
        nuevo.setUsuario(usuario);
        nuevo.setCodigoHash(passwordEncoder.encode(codigo));
        nuevo.setFechaCreacion(ahora);
        nuevo.setVencimiento(ahora.plusMinutes(MINUTOS_VIGENCIA));
        nuevo.setIntentos(0);
        nuevo.setUsado(false);
        codigoRepository.save(nuevo);

        if (emailService != null) {
            emailService.enviarCodigoRecuperacion(usuario.getEmail(), usuario.getNombre(), codigo);
        }
        return respuestaGenerica();
    }

    /** Valida el código y, si es correcto, guarda la nueva contraseña con hash BCrypt. */
    @Transactional(noRollbackFor = ReglaNegocioException.class)
    public IdDto restablecer(String emailRaw, String codigoRaw, String nuevaPassword) {
        String email = normalizarEmail(emailRaw);
        if (codigoRaw == null || !codigoRaw.trim().matches("\\d{6}")) {
            throw new SolicitudInvalidaException("El código debe tener exactamente 6 dígitos.");
        }
        validarPassword(nuevaPassword);

        Usuario usuario = usuarioRepository.findByEmail(email).filter(Usuario::isActivo)
                .orElseThrow(() -> new ReglaNegocioException(MENSAJE_CODIGO_INVALIDO));
        CodigoRecuperacion registro = codigoRepository.findTopByUsuarioIdAndUsadoFalseOrderByIdDesc(usuario.getId())
                .orElseThrow(() -> new ReglaNegocioException(MENSAJE_CODIGO_INVALIDO));

        if (LocalDateTime.now().isAfter(registro.getVencimiento())) {
            registro.setUsado(true);
            codigoRepository.save(registro);
            throw new ReglaNegocioException(MENSAJE_CODIGO_INVALIDO);
        }

        if (!passwordEncoder.matches(codigoRaw.trim(), registro.getCodigoHash())) {
            int intentos = registro.getIntentos() + 1;
            registro.setIntentos(intentos);
            if (intentos >= MAX_INTENTOS) {
                registro.setUsado(true); // con 5 fallos el código deja de servir
            }
            codigoRepository.save(registro);
            throw new ReglaNegocioException(MENSAJE_CODIGO_INVALIDO);
        }

        usuario.setPassword(passwordEncoder.encode(nuevaPassword));
        usuarioRepository.save(usuario);
        invalidarCodigosVigentes(usuario.getId());

        if (emailService != null) {
            emailService.enviarAvisoCambioContrasena(usuario.getEmail(), usuario.getNombre());
        }
        log.info("El usuario {} restableció su contraseña con un código de recuperación.", usuario.getId());
        return new IdDto(usuario.getId(), MENSAJE_EXITO);
    }

    private void invalidarCodigosVigentes(int usuarioId) {
        List<CodigoRecuperacion> vigentes = codigoRepository.findByUsuarioIdAndUsadoFalse(usuarioId);
        vigentes.forEach(c -> c.setUsado(true));
        if (!vigentes.isEmpty()) {
            codigoRepository.saveAll(vigentes);
        }
    }

    private static void validarPassword(String password) {
        if (password == null || password.isBlank()) {
            throw new SolicitudInvalidaException("La nueva contraseña es obligatoria.");
        }
        if (password.length() < LARGO_MINIMO_PASSWORD) {
            throw new SolicitudInvalidaException("La contraseña debe tener al menos " + LARGO_MINIMO_PASSWORD + " caracteres.");
        }
        // BCrypt solo considera 72 bytes; una contraseña más larga se rechaza en lugar de recortarse
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new SolicitudInvalidaException("La contraseña no puede exceder 72 bytes.");
        }
    }

    private static String normalizarEmail(String emailRaw) {
        if (emailRaw == null || emailRaw.isBlank()) {
            throw new SolicitudInvalidaException("El correo electrónico es obligatorio.");
        }
        return emailRaw.trim().toLowerCase();
    }

    private static IdDto respuestaGenerica() {
        return new IdDto(0, MENSAJE_SOLICITUD);
    }
}
