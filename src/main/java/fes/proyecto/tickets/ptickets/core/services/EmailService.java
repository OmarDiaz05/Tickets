package fes.proyecto.tickets.ptickets.core.services;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class EmailService {

    private static final Logger log = LoggerFactory.getLogger(EmailService.class);

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:noreply@aragon.unam.mx}")
    private String remitente;

    @Value("${app.mail.habilitado:false}")
    private boolean mailHabilitado;

    public EmailService(@Autowired(required = false) JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    public void enviarCorreo(String destinatario, String asunto, String cuerpo) {
        if (!mailHabilitado || mailSender == null) {
            log.info("[MODO LOCAL CORREO] Para: {} | Asunto: {} | Mensaje: {}", destinatario, asunto, cuerpo);
            return;
        }

        try {
            SimpleMailMessage mensaje = new SimpleMailMessage();
            mensaje.setFrom(remitente);
            mensaje.setTo(destinatario);
            mensaje.setSubject(asunto);
            mensaje.setText(cuerpo);
            mailSender.send(mensaje);
            log.info("Correo enviado correctamente a {}", destinatario);
        } catch (Exception ex) {
            // Riesgo controlado: un fallo SMTP nunca debe bloquear la operación principal
            log.error("No se pudo enviar el correo a {}: {}", destinatario, ex.getMessage());
        }
    }

    public void enviarCodigoVerificacion(String destinatario, String nombreUsuario, String codigo) {
        String asunto = "Código de verificación - Sistema de Tickets de Redes";
        String cuerpo = String.format(
                "Hola %s,\n\nTu código de verificación de 6 dígitos es: %s\n"
                        + "Este código vence en 10 minutos.\n\n"
                        + "Sistema de Atención a Fallas de Redes - FES Aragón.",
                nombreUsuario, codigo);
        enviarCorreo(destinatario, asunto, cuerpo);
    }
}