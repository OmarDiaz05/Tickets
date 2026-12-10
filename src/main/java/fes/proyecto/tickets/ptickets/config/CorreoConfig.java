package fes.proyecto.tickets.ptickets.config;

import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.client.RestClient;

import fes.proyecto.tickets.ptickets.core.services.correo.BrevoProveedorCorreo;
import fes.proyecto.tickets.ptickets.core.services.correo.ProveedorCorreo;
import fes.proyecto.tickets.ptickets.core.services.correo.SmtpProveedorCorreo;

/** Elige el proveedor de correo según MAIL_PROVEEDOR (app.mail.proveedor): "smtp" o "brevo". */
@Configuration
public class CorreoConfig {

    public static final String PROVEEDOR_SMTP = "smtp";
    public static final String PROVEEDOR_BREVO = "brevo";

    private static final Logger log = LoggerFactory.getLogger(CorreoConfig.class);

    @Bean
    public ProveedorCorreo proveedorCorreo(
            @Value("${app.mail.proveedor:smtp}") String proveedor,
            @Value("${app.mail.habilitado:false}") boolean habilitado,
            ObjectProvider<JavaMailSender> mailSender,
            ObjectProvider<RestClient.Builder> restClientBuilder,
            @Value("${spring.mail.username:}") String usuarioSmtp,
            @Value("${app.mail.remitente:}") String remitente,
            @Value("${app.mail.remitente-nombre:}") String nombreRemitente,
            @Value("${app.mail.brevo.url:" + BrevoProveedorCorreo.URL_API + "}") String urlBrevo,
            @Value("${app.mail.brevo.api-key:}") String apiKeyBrevo) {

        String elegido = proveedor == null || proveedor.isBlank()
                ? PROVEEDOR_SMTP
                : proveedor.trim().toLowerCase(Locale.ROOT);

        switch (elegido) {
            case PROVEEDOR_SMTP -> {
                String desde = remitente != null && !remitente.isBlank() ? remitente : usuarioSmtp;
                log.info("Proveedor de correo: SMTP (envío {}).", habilitado ? "habilitado" : "deshabilitado, solo log");
                return new SmtpProveedorCorreo(mailSender.getIfAvailable(), desde, nombreRemitente);
            }
            case PROVEEDOR_BREVO -> {
                if (habilitado && (apiKeyBrevo == null || apiKeyBrevo.isBlank())) {
                    log.warn("MAIL_PROVEEDOR=brevo sin BREVO_API_KEY: los correos fallarán y solo se registrarán en el log.");
                }
                log.info("Proveedor de correo: Brevo API (envío {}).", habilitado ? "habilitado" : "deshabilitado, solo log");
                return new BrevoProveedorCorreo(restClientBuilder.getIfAvailable(RestClient::builder),
                        urlBrevo, apiKeyBrevo, remitente, nombreRemitente);
            }
            default -> throw new IllegalStateException(
                    "MAIL_PROVEEDOR inválido: '" + proveedor + "'. Valores permitidos: smtp o brevo.");
        }
    }
}
